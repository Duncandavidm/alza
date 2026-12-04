import Foundation
import Speech
import AVFoundation
import Supabase

/// Resultado de parse-voice-transaction: los campos con los que se
/// pre-llena el formulario de "Anotar movimiento" para que el usuario los
/// revise (no se guarda automaticamente).
struct ParsedVoiceTransaction: Decodable, Equatable {
    let amount: Double
    let description: String
    let movementType: MovementType
    let category: String?
    /// 1.1.2: "pagué la tarjeta $100". La app abre "Pagar tarjeta" en vez de
    /// guardarlo como gasto. Opcionales: el servidor viejo no los manda.
    var debtPayment: Bool? = nil
    var debtName: String? = nil
}

extension ParsedVoiceTransaction {
    /// pago_proveedor → gasto + Proveedores, transferencia → gasto +
    /// Transferencias (ver MovementType.quickAddMapping). Idempotente.
    func normalizedForQuickAdd() -> ParsedVoiceTransaction {
        let mapping = movementType.quickAddMapping
        guard let forced = mapping.category else { return self }
        return ParsedVoiceTransaction(
            amount: amount,
            description: description,
            movementType: mapping.movementType,
            category: forced.rawValue
        )
    }
}

enum VoiceRecognitionError: LocalizedError {
    case permissionDenied
    case recognizerUnavailable
    case emptyTranscript
    case parseFailed

    var errorDescription: String? {
        switch self {
        case .permissionDenied:
            return L("Necesitamos permiso de micrófono y reconocimiento de voz. Actívalos en Ajustes > MonAvi.")
        case .recognizerUnavailable:
            return L("El reconocimiento de voz no está disponible ahora mismo. Revisa tu conexión a internet e intenta de nuevo.")
        case .emptyTranscript:
            return L("No se escuchó nada. Intenta de nuevo.")
        case .parseFailed:
            return L("No se pudo entender el movimiento. Intenta decirlo de otra forma, con el monto.")
        }
    }
}

/// Graba, transcribe (on-device cuando es posible) y le pide a Claude que
/// interprete un movimiento dicho en voz alta. Inspirado en el ingreso por
/// voz de MonAi.
@MainActor
final class VoiceTransactionRecognizer: NSObject, ObservableObject {
    @Published private(set) var isRecording = false
    @Published private(set) var isProcessing = false
    @Published private(set) var liveTranscript = ""
    @Published var errorMessage: String?
    /// Respuesta a una pregunta por voz ("¿cuánto gasté en súper este
    /// mes?"). Cuando la hay, toggleRecording devuelve nil sin error.
    @Published private(set) var answer: VoiceAnswer?
    /// true mientras se busca la respuesta (para el texto de la pantalla).
    @Published private(set) var isAnswering = false
    /// Sube cada vez que se detecta que la persona termino de hablar
    /// (silencio despues de haber dicho algo). Las pantallas lo observan
    /// con onChange para cortar e interpretar solas, sin tocar "Listo".
    @Published private(set) var endOfSpeechCount = 0

    // Deteccion de fin de habla: nivel del microfono + cambios del texto.
    private var lastVoiceAt = Date()
    private var lastTranscriptChangeAt = Date()
    private var recordingStartedAt = Date()
    private var noiseFloor: Float = -60
    private var calibrationSamples: [Float] = []
    private var endOfSpeechTask: Task<Void, Never>?
    /// Silencio (sin voz ni palabras nuevas) que se toma como "termino".
    private static let endOfSpeechSilence: TimeInterval = 1.3
    /// Si no dice nada en este tiempo, se corta (mensaje "No se escuchó nada").
    private static let noSpeechTimeout: TimeInterval = 7
    /// Tope de una grabacion.
    private static let maxDuration: TimeInterval = 20

    private let audioEngine = AVAudioEngine()
    private let speechRecognizer = VoiceTransactionRecognizer.makeSpanishRecognizer()

    /// "es-419" no siempre existe como reconocedor (en el simulador casi
    /// nunca): se usa el español del dispositivo si esta soportado, y si
    /// no, el primero disponible de una lista de variantes cercanas.
    private nonisolated static func makeSpanishRecognizer() -> SFSpeechRecognizer? {
        let normalize = { (id: String) in id.replacingOccurrences(of: "_", with: "-").lowercased() }
        let supported = Set(SFSpeechRecognizer.supportedLocales().map { normalize($0.identifier) })

        // Idioma de la app (1.1.0): en inglés se escucha en inglés.
        let language = AppLanguage.current
        var candidates: [String] = []
        if Locale.current.language.languageCode?.identifier == language.rawValue {
            candidates.append(Locale.current.identifier)
        }
        candidates += language.speechLocales

        for identifier in candidates where supported.contains(normalize(identifier)) {
            if let recognizer = SFSpeechRecognizer(locale: Locale(identifier: identifier)) {
                return recognizer
            }
        }
        return SFSpeechRecognizer(locale: Locale(identifier: language == .english ? "en-US" : "es-MX"))
    }
    private var recognitionRequest: SFSpeechAudioBufferRecognitionRequest?
    private var recognitionTask: SFSpeechRecognitionTask?

    private let supabase = SupabaseManager.shared.client

    func toggleRecording() async -> ParsedVoiceTransaction? {
        if isRecording {
            return await stopAndParse()
        } else {
            await start()
            return nil
        }
    }

    /// Deja de grabar sin interpretar nada (el usuario prefirio escribir
    /// o cerro la hoja).
    func cancel() {
        endOfSpeechTask?.cancel()
        endOfSpeechTask = nil
        answer = nil
        guard isRecording else { return }
        audioEngine.stop()
        audioEngine.inputNode.removeTap(onBus: 0)
        recognitionRequest?.endAudio()
        recognitionTask?.cancel()
        recognitionTask = nil
        recognitionRequest = nil
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        isRecording = false
        liveTranscript = ""
    }

    private func start() async {
        errorMessage = nil
        answer = nil
        liveTranscript = ""

        let speechStatus = await requestSpeechAuthorization()
        guard speechStatus == .authorized else {
            errorMessage = VoiceRecognitionError.permissionDenied.errorDescription
            return
        }

        let micGranted = await requestMicrophonePermission()
        guard micGranted else {
            errorMessage = VoiceRecognitionError.permissionDenied.errorDescription
            return
        }

        guard let speechRecognizer, speechRecognizer.isAvailable else {
            errorMessage = VoiceRecognitionError.recognizerUnavailable.errorDescription
            return
        }

        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.record, mode: .measurement, options: .duckOthers)
            try session.setActive(true, options: .notifyOthersOnDeactivation)
        } catch {
            errorMessage = L("No se pudo activar el micrófono.")
            return
        }

        let request = SFSpeechAudioBufferRecognitionRequest()
        request.shouldReportPartialResults = true
        // En un iPhone real se prefiere transcribir en el dispositivo
        // (privacidad). En el simulador no hay modelo local, asi que se usa
        // el servidor de Apple.
        #if !targetEnvironment(simulator)
        if speechRecognizer.supportsOnDeviceRecognition {
            request.requiresOnDeviceRecognition = true
        }
        #endif
        recognitionRequest = request

        let inputNode = audioEngine.inputNode
        let format = inputNode.outputFormat(forBus: 0)
        inputNode.removeTap(onBus: 0)
        inputNode.installTap(onBus: 0, bufferSize: 1024, format: format) { [weak self] buffer, _ in
            request.append(buffer)
            let level = Self.decibels(of: buffer)
            Task { @MainActor in self?.noteAudioLevel(level) }
        }

        audioEngine.prepare()
        do {
            try audioEngine.start()
        } catch {
            errorMessage = L("No se pudo empezar a grabar.")
            return
        }

        isRecording = true
        let now = Date()
        recordingStartedAt = now
        lastVoiceAt = now
        lastTranscriptChangeAt = now
        noiseFloor = -60
        calibrationSamples = []

        recognitionTask = speechRecognizer.recognitionTask(with: request) { [weak self] result, _ in
            guard let self, let result else { return }
            Task { @MainActor in
                let text = result.bestTranscription.formattedString
                if text != self.liveTranscript {
                    self.liveTranscript = text
                    self.lastTranscriptChangeAt = Date()
                }
                // Algunos reconocedores marcan el final solos tras una pausa.
                if result.isFinal, !text.isEmpty, self.isRecording {
                    self.signalEndOfSpeech()
                }
            }
        }

        startEndOfSpeechWatchdog()
    }

    // MARK: - Fin de habla automatico

    /// Nivel (dBFS) de un bloque de audio del microfono.
    private nonisolated static func decibels(of buffer: AVAudioPCMBuffer) -> Float {
        guard let channel = buffer.floatChannelData?[0], buffer.frameLength > 0 else { return -100 }
        let count = Int(buffer.frameLength)
        var sum: Float = 0
        for index in 0..<count {
            let sample = channel[index]
            sum += sample * sample
        }
        let rms = (sum / Float(count)).squareRoot()
        return rms > 0 ? 20 * log10(rms) : -100
    }

    /// Los primeros ~0.4 s miden el ruido del lugar; despues, todo lo que
    /// pase claramente por encima de ese ruido cuenta como voz.
    private func noteAudioLevel(_ level: Float) {
        guard isRecording else { return }
        if calibrationSamples.count < 16 {
            calibrationSamples.append(level)
            if calibrationSamples.count == 16 {
                let sorted = calibrationSamples.sorted()
                noiseFloor = sorted[sorted.count / 2]
            }
            return
        }
        let threshold = max(noiseFloor + 10, -50)
        if level > threshold {
            lastVoiceAt = Date()
        }
    }

    private func startEndOfSpeechWatchdog() {
        endOfSpeechTask?.cancel()
        endOfSpeechTask = Task { [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 200_000_000)
                guard let self, self.isRecording else { return }
                let now = Date()
                let hasWords = !self.liveTranscript.trimmingCharacters(in: .whitespaces).isEmpty
                let quietFor = now.timeIntervalSince(max(self.lastVoiceAt, self.lastTranscriptChangeAt))
                let elapsed = now.timeIntervalSince(self.recordingStartedAt)

                if hasWords && quietFor >= Self.endOfSpeechSilence {
                    self.signalEndOfSpeech()
                    return
                }
                if !hasWords && elapsed >= Self.noSpeechTimeout {
                    self.signalEndOfSpeech()
                    return
                }
                if elapsed >= Self.maxDuration {
                    self.signalEndOfSpeech()
                    return
                }
            }
        }
    }

    private func signalEndOfSpeech() {
        endOfSpeechTask?.cancel()
        endOfSpeechTask = nil
        endOfSpeechCount += 1
    }

    private func stopAndParse() async -> ParsedVoiceTransaction? {
        endOfSpeechTask?.cancel()
        endOfSpeechTask = nil
        audioEngine.stop()
        audioEngine.inputNode.removeTap(onBus: 0)
        recognitionRequest?.endAudio()
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)

        isRecording = false
        recognitionTask?.cancel()
        recognitionTask = nil
        recognitionRequest = nil

        let transcript = liveTranscript.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !transcript.isEmpty else {
            errorMessage = VoiceRecognitionError.emptyTranscript.errorDescription
            return nil
        }

        // Preguntas ("¿cuánto gasté en súper este mes?"): se responden con
        // la misma IA de "Pregúntale a tu dinero"; no se anota nada.
        if VoiceQuestionDetector.isQuestion(transcript) {
            await answerQuestion(transcript)
            return nil
        }

        // Frases simples ("gasté 12 dólares en almuerzo") se interpretan
        // en el dispositivo: no gastan cupo de IA ni esperan la red.
        if let local = SimpleVoiceParser.parse(transcript) {
            return local
        }

        // Frase que el telefono no entiende: hace falta la IA (con permiso).
        guard await AIConsentCenter.shared.requestIfNeeded() else {
            errorMessage = L("Sin permiso de IA solo entiendo frases simples, como \"gasté 12 en almuerzo\". Puedes activarlo en Ajustes > Privacidad.")
            return nil
        }

        isProcessing = true
        defer { isProcessing = false }

        do {
            struct Payload: Encodable { let transcript: String }
            let parsed: ParsedVoiceTransaction = try await supabase.functions.invoke(
                "parse-voice-transaction",
                options: FunctionInvokeOptions(body: Payload(transcript: transcript))
            )
            return parsed
        } catch {
            // Cupo de IA agotado / pausa por demanda: el servidor manda el
            // mensaje ya listo en español.
            errorMessage = AIErrorMessage.userMessage(from: error)
                ?? VoiceRecognitionError.parseFailed.errorDescription
            return nil
        }
    }

    private func answerQuestion(_ question: String) async {
        guard await AIConsentCenter.shared.requestIfNeeded() else {
            errorMessage = L("Para responder preguntas necesito tu permiso de IA. Puedes activarlo en Ajustes > Privacidad. Para anotar, di algo como \"gasté 12 en almuerzo\".")
            return
        }

        isProcessing = true
        isAnswering = true
        defer {
            isProcessing = false
            isAnswering = false
        }

        struct Payload: Encodable { let question: String; let source: String }
        struct Response: Decodable {
            struct Item: Decodable { let category: String; let amount: Double }
            let answer: String
            let total: Double?
            let breakdown: [Item]?
        }
        do {
            let response: Response = try await supabase.functions.invoke(
                "ask-finances",
                options: FunctionInvokeOptions(body: Payload(question: String(question.prefix(500)), source: "voz"))
            )
            let text = response.answer.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !text.isEmpty else {
                errorMessage = L("No pude responder tu pregunta. Intenta decirla de otra forma.")
                return
            }
            answer = VoiceAnswer(
                question: question,
                answer: text,
                total: response.total.map { Decimal($0) },
                breakdown: (response.breakdown ?? [])
                    .filter { $0.amount > 0 }
                    .map { VoiceAnswer.CategoryTotal(category: $0.category, amount: Decimal($0.amount)) }
            )
        } catch {
            errorMessage = AIErrorMessage.userMessage(from: error)
                ?? L("No pude responder tu pregunta ahora. Revisa tu conexión e intenta de nuevo.")
        }
    }

    private func requestSpeechAuthorization() async -> SFSpeechRecognizerAuthorizationStatus {
        await withCheckedContinuation { continuation in
            SFSpeechRecognizer.requestAuthorization { status in
                continuation.resume(returning: status)
            }
        }
    }

    private func requestMicrophonePermission() async -> Bool {
        await withCheckedContinuation { continuation in
            AVAudioApplication.requestRecordPermission { granted in
                continuation.resume(returning: granted)
            }
        }
    }
}
