package app.monavi.features.dashboard

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.monavi.core.Dec
import app.monavi.core.foldingDiacritics
import app.monavi.core.i18n.AppLanguage
import app.monavi.core.i18n.tr
import app.monavi.core.voice.SimpleVoiceParser
import app.monavi.core.voice.VoiceAnswer
import app.monavi.core.voice.VoiceQuestionDetector
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtStatus
import app.monavi.data.model.ParsedVoiceTransaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.Locale

/**
 * Motor de dictado. En iOS es SFSpeechRecognizer; en Android, [SpeechRecognizer]
 * ([AndroidSpeechEngine]). Las pruebas usan uno falso.
 */
interface SpeechEngine {
    val isAvailable: Boolean
    fun start(onPartial: (String) -> Unit, onEndOfSpeech: () -> Unit, onError: (VoiceError) -> Unit)
    fun stop()
    fun cancel()
}

enum class VoiceError {
    PermissionDenied,
    Unavailable,
    EmptyTranscript,
    ParseFailed,
    AudioSession,
    StartFailed;

    /** El texto en el idioma de la app. */
    val message: String
        get() = when (this) {
            PermissionDenied -> tr("Necesitamos permiso de micrófono y reconocimiento de voz. Actívalos en Ajustes > MonAvi.")
            Unavailable -> tr("El reconocimiento de voz no está disponible ahora mismo. Revisa tu conexión a internet e intenta de nuevo.")
            EmptyTranscript -> tr("No se escuchó nada. Intenta de nuevo.")
            ParseFailed -> tr("No se pudo entender el movimiento. Intenta decirlo de otra forma, con el monto.")
            AudioSession -> tr("No se pudo activar el micrófono.")
            StartFailed -> tr("No se pudo empezar a grabar.")
        }
}

class AndroidSpeechEngine(private val context: Context) : SpeechEngine {
    private var recognizer: SpeechRecognizer? = null

    override val isAvailable: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context)

    override fun start(onPartial: (String) -> Unit, onEndOfSpeech: () -> Unit, onError: (VoiceError) -> Unit) {
        val r = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull() ?: return onError(VoiceError.StartFailed)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = onEndOfSpeech()
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPartial)
            }
            override fun onResults(results: Bundle?) {
                results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPartial)
                onEndOfSpeech()
            }
            override fun onError(error: Int) {
                when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> onError(VoiceError.PermissionDenied)
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> onEndOfSpeech()
                    SpeechRecognizer.ERROR_AUDIO -> onError(VoiceError.AudioSession)
                    else -> onError(VoiceError.Unavailable)
                }
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, AppLanguage.current.speechLocales.first())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1300L)
        }
        runCatching { r.startListening(intent) }.onFailure { onError(VoiceError.StartFailed) }
    }

    override fun stop() {
        recognizer?.stopListening()
        recognizer?.destroy()
        recognizer = null
    }

    override fun cancel() {
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
    }
}

/**
 * VoiceTransactionRecognizer.swift: escucha, y al terminar decide si es una pregunta
 * (ask-finances), una frase simple (SimpleVoiceParser, sin red) o una que necesita la IA
 * (parse-voice-transaction, con permiso de IA).
 */
class VoiceTransactionRecognizer(
    private val engine: SpeechEngine,
    private val backend: DashboardBackend,
    private val userId: () -> String?,
    private val scope: CoroutineScope,
) {
    var isRecording by mutableStateOf(false)
    var isProcessing by mutableStateOf(false)
    var liveTranscript by mutableStateOf("")
    var errorMessage by mutableStateOf<String?>(null)
    var answer by mutableStateOf<VoiceAnswer?>(null)
    var isAnswering by mutableStateOf(false)
    /** Sube cada vez que el motor detecta que terminó de hablar. */
    var endOfSpeechCount by mutableIntStateOf(0)

    private var noSpeechJob: Job? = null
    private var maxJob: Job? = null

    fun start(): Boolean {
        errorMessage = null
        answer = null
        liveTranscript = ""
        if (!engine.isAvailable) {
            errorMessage = VoiceError.Unavailable.message
            return false
        }
        isRecording = true
        engine.start(
            onPartial = { liveTranscript = it },
            onEndOfSpeech = { if (isRecording) endOfSpeechCount++ },
            onError = { error ->
                if (isRecording) {
                    cancel()
                    errorMessage = error.message
                }
            },
        )
        // Sin hablar en 7 s, o 20 s en total: se corta solo.
        noSpeechJob = scope.launch { delay(7_000); if (isRecording && liveTranscript.isEmpty()) endOfSpeechCount++ }
        maxJob = scope.launch { delay(20_000); if (isRecording) endOfSpeechCount++ }
        return true
    }

    fun cancel() {
        noSpeechJob?.cancel()
        maxJob?.cancel()
        if (isRecording) engine.cancel()
        isRecording = false
    }

    /** Detiene la grabación e interpreta lo dicho. null si fue pregunta o falló (ver [answer] / [errorMessage]). */
    suspend fun stopAndParse(): ParsedVoiceTransaction? {
        noSpeechJob?.cancel()
        maxJob?.cancel()
        engine.stop()
        isRecording = false
        return interpret(liveTranscript.trim())
    }

    suspend fun interpret(transcript: String): ParsedVoiceTransaction? {
        if (transcript.isEmpty()) {
            errorMessage = VoiceError.EmptyTranscript.message
            return null
        }
        if (VoiceQuestionDetector.isQuestion(transcript)) {
            answerQuestion(transcript)
            return null
        }
        SimpleVoiceParser.parse(transcript)?.let { return it }
        val uid = userId()
        if (uid == null || !backend.hasAIConsent(uid)) {
            errorMessage = tr("Sin permiso de IA solo entiendo frases simples, como \"gasté 12 en almuerzo\". Puedes activarlo en Ajustes > Privacidad.")
            return null
        }
        isProcessing = true
        return try {
            backend.parseVoice(transcript)
        } catch (e: Exception) {
            errorMessage = VoiceError.ParseFailed.message
            null
        } finally {
            isProcessing = false
        }
    }

    private suspend fun answerQuestion(question: String) {
        val uid = userId()
        if (uid == null || !backend.hasAIConsent(uid)) {
            errorMessage = tr("Para responder preguntas necesito tu permiso de IA. Puedes activarlo en Ajustes > Privacidad. Para anotar, di algo como \"gasté 12 en almuerzo\".")
            return
        }
        isProcessing = true
        isAnswering = true
        try {
            val response = backend.askByVoice(question.take(500))
            val text = response.answer.trim()
            if (text.isEmpty()) {
                errorMessage = tr("No pude responder tu pregunta. Intenta decirla de otra forma.")
                return
            }
            answer = VoiceAnswer(
                question = question,
                answer = text,
                total = response.total?.let { Dec.fromDouble(it) },
                breakdown = response.breakdown.orEmpty().filter { it.amount > 0 }.map { VoiceAnswer.CategoryTotal(it.category, Dec.fromDouble(it.amount)) },
            )
        } catch (e: Exception) {
            errorMessage = tr("No pude responder tu pregunta ahora. Revisa tu conexión e intenta de nuevo.")
        } finally {
            isProcessing = false
            isAnswering = false
        }
    }
}

/** "Pagué la tarjeta del banco": a cuál deuda se refiere (VoiceDebtMatcher de VoiceCaptureView.swift). */
object VoiceDebtMatcher {
    private val generic = setOf(
        "tarjeta", "credito", "del", "las", "los", "mis", "prestamo", "banco", "deuda",
        "card", "credit", "the", "loan", "debt", "my",
    )

    private fun fold(text: String): String = text.foldingDiacritics().lowercase(Locale.ROOT)

    fun match(hint: String?, debts: List<Debt>): Debt? {
        val active = debts.filter { it.status != DebtStatus.PAID_OFF && it.balance.signum() > 0 }
        if (active.isEmpty()) return null
        if (hint != null && hint.isNotBlank()) {
            val folded = fold(hint)
            active.firstOrNull { val c = fold(it.creditor); c.isNotEmpty() && (c.contains(folded) || folded.contains(c)) }?.let { return it }
            val words = folded.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 && it !in generic }
            active.firstOrNull { debt -> val c = fold(debt.creditor); words.any { c.contains(it) } }?.let { return it }
            if (folded.contains("prestamo") || folded.contains("loan")) active.firstOrNull { !it.isCard }?.let { return it }
            return active.firstOrNull { it.isCard }
        }
        return active.firstOrNull { it.isCard } ?: active.first()
    }
}

data class VoiceDebtPayment(val amount: BigDecimal, val debtId: String)
