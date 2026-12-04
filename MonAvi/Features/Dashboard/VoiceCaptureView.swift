import SwiftUI

/// "Registrar con voz" a pantalla completa, para Siri / Tocar atrás
/// (RecordByVoiceIntent) y "Probar ahora" en VoiceBackTapGuideView.
///
/// A diferencia de la voz dentro de QuickAddView (que solo pre-llena el
/// formulario para revisarlo), aqui se escucha, se interpreta y se GUARDA
/// de una vez. Ingresos: en la cuenta principal, sin preguntar. Gastos con
/// varias cuentas: «¿De qué cuenta salió?» (la principal ya marcada).
/// "Pagué la tarjeta": abre "Pagar tarjeta". Despues se muestra lo que se
/// anoto con "Deshacer", "Editar" y, si es gasto, «¿Te dieron factura?».
struct VoiceCaptureView: View {
    @EnvironmentObject private var appState: AppState
    @Environment(\.dismiss) private var dismiss
    @StateObject private var recognizer = VoiceTransactionRecognizer()
    /// Se reusa para cargar las cuentas, guardar, editar (QuickAddView lo
    /// pide) y deshacer, igual que en Hoy.
    @StateObject private var viewModel = DayJournalViewModel()

    private enum Phase: Equatable {
        case listening
        case saving
        case saved(FinanceTransaction)
        /// Fue una pregunta ("¿cuánto gasté en súper?"): se muestra la respuesta.
        case answered(VoiceAnswer)
        case noAccount
        /// Varias cuentas (1.1.2): «¿De qué cuenta salió?», con la principal
        /// ya marcada. Un toque en Guardar si fue la principal.
        case chooseAccount(ParsedVoiceTransaction)
        case failed(String)
    }

    @State private var phase: Phase = .listening
    @State private var silenceTask: Task<Void, Never>?
    @State private var accountsLoaded = false
    @State private var editingTransaction: FinanceTransaction?
    @State private var isUndoing = false
    @State private var undoError: String?
    @State private var pulse = false
    /// "Pagué la tarjeta $100" (1.1.2): se abre "Pagar tarjeta" con todo listo.
    @State private var debtPayment: VoiceDebtPayment?
    /// Cuenta elegida en «¿De qué cuenta salió?».
    @State private var chosenAccountId: UUID?
    /// Animación del carrito (gasto) o del recibo (ingreso) mientras se
    /// guarda, igual que en «Anotar movimiento».
    private struct SavingAnimation: Equatable {
        let movementType: MovementType
        let emoji: String
        let description: String
        let amount: Decimal
    }
    @State private var savingAnimation: SavingAnimation?
    /// «¿Te dieron factura?» solo para gastos (igual que en Anotar).
    @AppStorage("monavi.askInvoiceAfterExpense") private var askInvoiceAfterExpense = true

    /// Tras este silencio (sin palabras nuevas) se corta y se interpreta
    /// solo, como en QuickAddView.scheduleAutoStop.
    private static let silenceNanoseconds: UInt64 = 2_000_000_000

    var body: some View {
        ZStack(alignment: .topTrailing) {
            Group {
                switch phase {
                case .listening, .saving:
                    listeningContent
                case .saved(let transaction):
                    savedContent(transaction)
                case .answered(let answer):
                    VoiceAnswerContent(
                        answer: answer,
                        onDone: close,
                        onAskAgain: { Task { await startListening() } },
                        onType: { Task { await startListening() } }
                    )
                case .noAccount:
                    noAccountContent
                case .chooseAccount(let parsed):
                    chooseAccountContent(parsed)
                case .failed(let message):
                    failedContent(message)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .transition(.opacity)

            if !isSaved {
                Button {
                    close()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(.secondary)
                        .frame(width: 36, height: 36)
                        .background(Circle().fill(Color(.secondarySystemBackground)))
                }
                .padding(.trailing, 20)
                .padding(.top, 8)
                .accessibilityLabel("Cerrar")
                .disabled(phase == .saving)
            }

            if let savingAnimation {
                ZStack {
                    MovementSavingOverlay(
                        movementType: savingAnimation.movementType,
                        itemEmoji: savingAnimation.emoji,
                        description: savingAnimation.description,
                        amount: savingAnimation.amount
                    )
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .transition(.opacity)
            }
        }
        .background(Color(.systemBackground).ignoresSafeArea())
        .animation(.easeInOut(duration: 0.25), value: phase)
        .sensoryFeedback(.success, trigger: isSaved) { _, saved in saved }
        .task { await loadAccounts() }
        .task { await startListening() }
        .onAppear { pulse = true }
        .onDisappear {
            silenceTask?.cancel()
            silenceTask = nil
            recognizer.cancel()
        }
        .onChange(of: recognizer.liveTranscript) { _, transcript in
            scheduleAutoStop(after: transcript)
        }
        .onChange(of: recognizer.endOfSpeechCount) { _, _ in
            // Termino de hablar: se corta, se interpreta y se guarda solo.
            Task { await finish() }
        }
        .sheet(item: $editingTransaction, onDismiss: refreshSavedTransaction) { transaction in
            QuickAddView(viewModel: viewModel, existingTransaction: transaction)
        }
        .background {
            // Hoja aparte (en el fondo) para no chocar con la de Editar.
            Color.clear
                .sheet(item: $debtPayment, onDismiss: close) { request in
                    QuickDebtPaymentView(
                        accounts: viewModel.accounts,
                        preselectedDebtId: request.debtId,
                        prefilledAmount: request.amount
                    )
                }
        }
    }

    private var isSaved: Bool {
        if case .saved = phase { return true }
        return false
    }

    // MARK: - Escuchando

    private var isBusy: Bool { recognizer.isProcessing || phase == .saving }

    private var listeningTitle: String {
        if phase == .saving { return L("Anotando…") }
        if recognizer.isAnswering { return L("Buscando la respuesta…") }
        if recognizer.isProcessing { return L("Entendiendo lo que dijiste…") }
        if recognizer.isRecording { return recognizer.liveTranscript.isEmpty ? L("Te escucho…") : L("Sigue, te escucho…") }
        return L("Preparando el micrófono…")
    }

    private var listeningContent: some View {
        VStack(spacing: 24) {
            Spacer()

            micCircle

            VStack(spacing: 10) {
                Text(listeningTitle)
                    .font(.title2.weight(.bold))
                    .multilineTextAlignment(.center)

                if !recognizer.liveTranscript.isEmpty {
                    Text("“\(recognizer.liveTranscript)”")
                        .font(.title3)
                        .multilineTextAlignment(.center)
                        .foregroundStyle(.primary)
                        .lineLimit(4)
                        .animation(.default, value: recognizer.liveTranscript)
                } else {
                    Text("Di algo como «Gasté 12 dólares en almuerzo» o pregunta «¿Cuánto gasté en súper este mes?».")
                        .font(.body)
                        .multilineTextAlignment(.center)
                        .foregroundStyle(.secondary)
                }
            }
            .padding(.horizontal, 28)

            Spacer()

            VStack(spacing: 12) {
                if recognizer.isRecording {
                    Button {
                        Task { await finish() }
                    } label: {
                        Text("Listo")
                            .font(.headline)
                            .frame(maxWidth: .infinity)
                            .frame(height: 50)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(MonAviBrand.primary)
                    .disabled(recognizer.liveTranscript.isEmpty)
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 24)
        }
    }

    private var micCircle: some View {
        ZStack {
            Circle()
                .fill(MonAviBrand.primary.opacity(0.15))
                .frame(width: 180, height: 180)
                .scaleEffect(recognizer.isRecording && pulse ? 1.12 : 0.92)
                .animation(
                    recognizer.isRecording
                        ? .easeInOut(duration: 0.9).repeatForever(autoreverses: true)
                        : .default,
                    value: pulse && recognizer.isRecording
                )

            Circle()
                .fill(MonAviBrand.primary)
                .frame(width: 110, height: 110)

            if isBusy {
                ProgressView()
                    .controlSize(.large)
                    .tint(.white)
            } else {
                Image(systemName: recognizer.isRecording ? "waveform" : "mic.fill")
                    .font(.system(size: 44, weight: .semibold))
                    .foregroundStyle(.white)
                    .symbolEffect(.variableColor.iterative, isActive: recognizer.isRecording)
            }
        }
        .accessibilityHidden(true)
    }

    // MARK: - Anotado

    private func savedContent(_ transaction: FinanceTransaction) -> some View {
        VStack(spacing: 24) {
            Spacer()

            Image(systemName: "checkmark.circle.fill")
                .font(.system(size: 110, weight: .semibold))
                .foregroundStyle(transaction.movementType.tintColor)
                .symbolEffect(.bounce, value: transaction.id)
                .accessibilityHidden(true)

            VStack(spacing: 10) {
                Text(summary(for: transaction))
                    .font(.title2.weight(.bold))
                    .multilineTextAlignment(.center)

                if let category = transaction.category.flatMap(TransactionCategory.init(rawValue:)) {
                    Text("\(category.emoji) \(category.displayName)")
                        .font(.subheadline.weight(.medium))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(Capsule().fill(Color(.secondarySystemBackground)))
                }

                if let undoError {
                    Text(undoError)
                        .font(.footnote)
                        .multilineTextAlignment(.center)
                        .foregroundStyle(MonAviBrand.alert)
                }
            }
            .padding(.horizontal, 28)

            if asksForInvoice(transaction) {
                invoicePrompt(transaction)
                    .padding(.horizontal, 20)
            }

            Spacer()

            VStack(spacing: 12) {
                Button {
                    close()
                } label: {
                    Text("Listo")
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                        .frame(height: 50)
                }
                .buttonStyle(.borderedProminent)
                .tint(MonAviBrand.primary)
                .disabled(isUndoing)

                HStack(spacing: 12) {
                    Button {
                        Task { await undo(transaction) }
                    } label: {
                        Group {
                            if isUndoing {
                                ProgressView()
                            } else {
                                Label("Deshacer", systemImage: "arrow.uturn.backward")
                            }
                        }
                        .font(.subheadline.weight(.semibold))
                        .frame(maxWidth: .infinity)
                        .frame(height: 44)
                    }
                    .buttonStyle(.bordered)
                    .tint(MonAviBrand.alert)

                    Button {
                        editingTransaction = transaction
                    } label: {
                        Label("Editar", systemImage: "pencil")
                            .font(.subheadline.weight(.semibold))
                            .frame(maxWidth: .infinity)
                            .frame(height: 44)
                    }
                    .buttonStyle(.bordered)
                    .tint(MonAviBrand.primary)
                }
                .disabled(isUndoing)
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 24)
        }
    }

    /// Solo un gasto de verdad (no un ingreso ni una transferencia) pide factura.
    private func asksForInvoice(_ transaction: FinanceTransaction) -> Bool {
        askInvoiceAfterExpense
            && transaction.movementType == .gasto
            && transaction.category != TransactionCategory.transfers.rawValue
    }

    private func invoicePrompt(_ transaction: FinanceTransaction) -> some View {
        VStack(spacing: 10) {
            Text("¿Te dieron factura?")
                .font(.headline)
            Text("Escanéala y gana cashback. Se une a este gasto, no se anota dos veces.")
                .font(.footnote)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
            Button {
                NotificationRouter.shared.invoiceForExpense = transaction
                close()
            } label: {
                Label("Escanear factura", systemImage: "qrcode.viewfinder")
                    .font(.subheadline.weight(.semibold))
                    .frame(maxWidth: .infinity)
                    .frame(height: 44)
            }
            .buttonStyle(.bordered)
            .tint(MonAviBrand.primary)
            Button("No volver a preguntar") {
                askInvoiceAfterExpense = false
            }
            .font(.caption)
            .foregroundStyle(.secondary)
        }
        .padding(14)
        .background(RoundedRectangle(cornerRadius: 16).fill(Color(.secondarySystemBackground)))
    }

    /// "Anotado: Almuerzo · $12.00 (gasto)"
    private func summary(for transaction: FinanceTransaction) -> String {
        let rawDescription = (transaction.description ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let description: String
        if rawDescription.isEmpty {
            description = transaction.movementType.displayName
        } else {
            description = rawDescription.prefix(1).uppercased() + String(rawDescription.dropFirst())
        }
        let amount = abs(transaction.amount).formatted(.appCurrency)
        return L("Anotado: %@ · %@ (%@)", description, amount, transaction.movementType.displayName.lowercased())
    }

    // MARK: - Sin cuenta / error

    /// «¿De qué cuenta salió?»: la principal viene marcada; si fue otra
    /// (otra cuenta o la tarjeta), se toca y se guarda ahí.
    private func chooseAccountContent(_ parsed: ParsedVoiceTransaction) -> some View {
        let options = accountOptions(for: parsed)
        let isInflow = parsed.normalizedForQuickAdd().movementType.isInflow
        return VStack(spacing: 14) {
            Spacer(minLength: 24)
            Text(isInflow ? "💰" : "💸")
                .font(.system(size: 44))
            Text(Decimal(parsed.amount), format: .appCurrency)
                .font(.system(size: 40, weight: .bold, design: .rounded))
            if !parsed.description.isEmpty {
                Text(parsed.description)
                    .font(.title3)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
            }
            Text(isInflow ? L("¿A qué cuenta entró?") : L("¿De qué cuenta salió?"))
                .font(.headline)
                .padding(.top, 8)
            ScrollView {
                VStack(spacing: 8) {
                    ForEach(options) { account in
                        Button {
                            chosenAccountId = account.id
                        } label: {
                            HStack(spacing: 10) {
                                Image(systemName: AccountIcon.symbol(for: account.type))
                                    .foregroundStyle(MonAviBrand.primary)
                                    .frame(width: 24)
                                Text(account.name)
                                    .foregroundStyle(.primary)
                                    .lineLimit(1)
                                if account.id == PrimaryAccount.id {
                                    Text("Principal")
                                        .font(.caption2.weight(.semibold))
                                        .padding(.horizontal, 6)
                                        .padding(.vertical, 2)
                                        .background(Capsule().fill(Color.yellow.opacity(0.3)))
                                }
                                Spacer()
                                Image(systemName: chosenAccountId == account.id ? "checkmark.circle.fill" : "circle")
                                    .foregroundStyle(chosenAccountId == account.id ? MonAviBrand.primary : Color.secondary)
                            }
                            .padding(12)
                            .background(
                                RoundedRectangle(cornerRadius: 12)
                                    .fill(chosenAccountId == account.id ? MonAviBrand.primary.opacity(0.12) : Color(.secondarySystemBackground))
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 24)
            }
            .frame(maxHeight: 280)
            Button {
                Task { await save(parsed, accountId: chosenAccountId) }
            } label: {
                Text("Guardar")
                    .bold()
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 6)
            }
            .buttonStyle(.borderedProminent)
            .tint(MonAviBrand.primary)
            .padding(.horizontal, 24)
            .disabled(chosenAccountId == nil)
            Text("Tu cuenta principal viene marcada. Si pagaste con otra cuenta o con tu tarjeta, tócala antes de guardar.")
                .font(.footnote)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 32)
            Spacer(minLength: 24)
        }
    }

    /// Cuentas que se ofrecen: para un gasto, todas menos préstamos (la
    /// tarjeta de crédito sí); para un ingreso, ni tarjetas ni préstamos.
    /// La principal primero.
    private func accountOptions(for parsed: ParsedVoiceTransaction) -> [Account] {
        let isInflow = parsed.normalizedForQuickAdd().movementType.isInflow
        let list = viewModel.accounts.filter { isInflow ? !$0.type.isLiability : $0.type != .loan }
        return PrimaryAccount.sorted(list)
    }

    private var noAccountContent: some View {
        messageScreen(
            icon: "creditcard.trianglebadge.exclamationmark",
            iconColor: MonAviBrand.alert,
            title: L("Primero crea una cuenta"),
            message: L("Necesitas una cuenta para guardar movimientos. Créala en Ajustes > Cuentas y vuelve a intentarlo."),
            primaryTitle: L("Entendido"),
            primaryIcon: nil,
            primaryAction: close
        )
    }

    private func failedContent(_ message: String) -> some View {
        messageScreen(
            icon: "mic.slash.fill",
            iconColor: MonAviBrand.alert,
            title: L("No te entendí"),
            message: message,
            primaryTitle: L("Intentar de nuevo"),
            primaryIcon: "mic.fill",
            primaryAction: { Task { await startListening() } }
        )
    }

    private func messageScreen(
        icon: String,
        iconColor: Color,
        title: String,
        message: String,
        primaryTitle: String,
        primaryIcon: String?,
        primaryAction: @escaping () -> Void
    ) -> some View {
        VStack(spacing: 24) {
            Spacer()

            ZStack {
                Circle()
                    .fill(iconColor)
                    .frame(width: 110, height: 110)
                Image(systemName: icon)
                    .font(.system(size: 44, weight: .semibold))
                    .foregroundStyle(.white)
            }
            .accessibilityHidden(true)

            VStack(spacing: 10) {
                Text(title)
                    .font(.title2.weight(.bold))
                    .multilineTextAlignment(.center)
                Text(message)
                    .font(.body)
                    .multilineTextAlignment(.center)
                    .foregroundStyle(.secondary)
            }
            .padding(.horizontal, 28)

            Spacer()

            Button(action: primaryAction) {
                Group {
                    if let primaryIcon {
                        Label(primaryTitle, systemImage: primaryIcon)
                    } else {
                        Text(primaryTitle)
                    }
                }
                .font(.headline)
                .frame(maxWidth: .infinity)
                .frame(height: 50)
            }
            .buttonStyle(.borderedProminent)
            .tint(MonAviBrand.primary)
            .padding(.horizontal, 20)
            .padding(.bottom, 24)
        }
    }

    // MARK: - Logica

    private func loadAccounts() async {
        guard let userId = appState.currentUserId else { return }
        viewModel.errorMessage = nil
        await viewModel.refresh(userId: userId)
        // Si la carga fallo (red), no se concluye "no tiene cuentas": se
        // reintenta al momento de guardar.
        accountsLoaded = viewModel.errorMessage == nil
        if accountsLoaded, viewModel.accounts.isEmpty {
            silenceTask?.cancel()
            recognizer.cancel()
            phase = .noAccount
        }
    }

    private func startListening() async {
        guard phase != .noAccount else { return }
        undoError = nil
        phase = .listening
        guard !recognizer.isRecording else { return }
        _ = await recognizer.toggleRecording()
        // Ya se pudo haber detectado que no hay cuenta mientras se pedian
        // los permisos: no dejar el microfono abierto.
        if phase == .noAccount {
            recognizer.cancel()
            return
        }
        if !recognizer.isRecording, let error = recognizer.errorMessage {
            phase = .failed(error)
        }
    }

    /// Cada palabra nueva reinicia la cuenta: tras ~2 s sin hablar, se
    /// corta y se interpreta solo.
    private func scheduleAutoStop(after transcript: String) {
        guard phase == .listening, recognizer.isRecording, !transcript.isEmpty else { return }
        silenceTask?.cancel()
        silenceTask = Task {
            try? await Task.sleep(nanoseconds: Self.silenceNanoseconds)
            guard !Task.isCancelled else { return }
            await finish()
        }
    }

    private func finish() async {
        silenceTask?.cancel()
        silenceTask = nil
        guard phase == .listening, recognizer.isRecording else { return }

        guard let parsed = await recognizer.toggleRecording()?.normalizedForQuickAdd() else {
            if let answer = recognizer.answer {
                phase = .answered(answer)
                return
            }
            phase = .failed(recognizer.errorMessage ?? VoiceRecognitionError.parseFailed.errorDescription ?? "")
            return
        }
        await save(parsed)
    }

    private func save(_ rawParsed: ParsedVoiceTransaction, accountId chosenId: UUID? = nil) async {
        // pago_proveedor / transferencia → gasto + Proveedores / Transferencias.
        let parsed = rawParsed.normalizedForQuickAdd()
        guard parsed.amount > 0 else {
            phase = .failed(L("No escuché el monto. Intenta de nuevo, por ejemplo: «gasté 12 dólares en almuerzo»."))
            return
        }
        guard let userId = appState.currentUserId else {
            phase = .failed(L("Tu sesión se cerró. Entra de nuevo a MonAvi e inténtalo otra vez."))
            return
        }

        phase = .saving

        if !accountsLoaded {
            await loadAccounts()
            guard accountsLoaded else {
                phase = .failed(L("No se pudieron cargar tus cuentas. Revisa tu conexión a internet e intenta de nuevo."))
                return
            }
        }
        // "Pagué la tarjeta $100": no es un gasto nuevo (las compras ya se
        // contaron). Si tiene tarjetas o deudas anotadas, se registra como
        // pago desde "Pagar tarjeta"; si no, se guarda como antes.
        if chosenId == nil, rawParsed.debtPayment == true,
           let debt = VoiceDebtMatcher.match(rawParsed.debtName, in: viewModel.debts) {
            debtPayment = VoiceDebtPayment(amount: Decimal(parsed.amount), debtId: debt.id)
            return
        }

        // Gasto con varias cuentas: se pregunta de cuál salió (la principal
        // viene marcada). Ingreso, o una sola cuenta: se guarda directo en la
        // principal, sin preguntar (1.1.2).
        let options = accountOptions(for: rawParsed)
        let isInflow = parsed.movementType.isInflow
        let accountId: UUID
        if let chosenId {
            accountId = chosenId
        } else if !isInflow, options.count >= 2 {
            chosenAccountId = PrimaryAccount.defaultAccount(in: options)?.id ?? options.first?.id
            phase = .chooseAccount(rawParsed)
            return
        } else if let only = PrimaryAccount.defaultAccount(in: options)?.id ?? viewModel.defaultAccountId {
            accountId = only
        } else {
            phase = .noAccount
            return
        }

        let description = parsed.description.trimmingCharacters(in: .whitespacesAndNewlines)
        let category = parsed.category.flatMap(TransactionCategory.init(rawValue:))
            ?? (parsed.movementType.isInflow ? nil : MerchantCategoryGuesser.category(for: description))

        let magnitude = Decimal(parsed.amount)
        withAnimation(.easeInOut(duration: 0.2)) {
            savingAnimation = SavingAnimation(
                movementType: parsed.movementType,
                emoji: category?.emoji ?? parsed.movementType.emoji,
                description: description.isEmpty ? parsed.movementType.displayName : description,
                amount: magnitude
            )
        }
        // Que la animación se vea completa aunque guardar sea instantáneo.
        let minimumDisplay = MovementSavingOverlay.minDisplayNanoseconds(for: parsed.movementType)
        let started = DispatchTime.now().uptimeNanoseconds
        func hideAnimation() async {
            let elapsed = DispatchTime.now().uptimeNanoseconds - started
            if elapsed < minimumDisplay {
                try? await Task.sleep(nanoseconds: minimumDisplay - elapsed)
            }
            withAnimation(.easeInOut(duration: 0.2)) { savingAnimation = nil }
        }

        do {
            try await viewModel.quickAdd(
                userId: userId,
                accountId: accountId,
                magnitude: magnitude,
                description: description,
                movementType: parsed.movementType,
                category: category?.rawValue
            )
            await hideAnimation()
            // quickAdd agrega el movimiento recien creado al inicio del dia
            // (la lista va de lo mas nuevo a lo mas viejo).
            guard let created = viewModel.todayTransactions.first else {
                close()
                return
            }
            if created.movementType == .ingreso {
                CelebrationFeedback.playIncome()
            }
            phase = .saved(created)
        } catch {
            withAnimation { savingAnimation = nil }
            phase = .failed(L("No se pudo guardar el movimiento: %@", "\(error.localizedDescription)"))
        }
    }

    private func undo(_ transaction: FinanceTransaction) async {
        isUndoing = true
        undoError = nil
        defer { isUndoing = false }
        do {
            try await viewModel.deleteTransaction(transaction)
            close()
        } catch {
            undoError = L("No se pudo deshacer: %@", "\(error.localizedDescription)")
        }
    }

    /// Despues de "Editar", mostrar los datos corregidos.
    private func refreshSavedTransaction() {
        guard case .saved(let current) = phase,
              let updated = viewModel.todayTransactions.first(where: { $0.id == current.id })
        else { return }
        phase = .saved(updated)
    }

    private func close() {
        silenceTask?.cancel()
        silenceTask = nil
        recognizer.cancel()
        dismiss()
    }
}

/// Pago de tarjeta dicho por voz, listo para "Pagar tarjeta".
struct VoiceDebtPayment: Identifiable {
    let id = UUID()
    let amount: Decimal
    let debtId: UUID?
}

/// Qué tarjeta o deuda se nombró ("la tarjeta azul", "el préstamo del carro"). Sin
/// nombre claro: la tarjeta (si hay), si no la primera deuda activa.
enum VoiceDebtMatcher {
    static func match(_ hint: String?, in debts: [Debt]) -> Debt? {
        let active = debts.filter { $0.status != .paidOff && $0.balance > 0 }
        guard !active.isEmpty else { return nil }
        func fold(_ text: String) -> String {
            text.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: nil).lowercased()
        }
        let generic: Set<String> = [
            "tarjeta", "credito", "del", "las", "los", "mis", "prestamo", "banco", "deuda",
            "card", "credit", "the", "loan", "debt", "my",
        ]
        if let hint, !hint.trimmingCharacters(in: .whitespaces).isEmpty {
            let folded = fold(hint)
            if let exact = active.first(where: {
                let creditor = fold($0.creditor)
                return !creditor.isEmpty && (creditor.contains(folded) || folded.contains(creditor))
            }) {
                return exact
            }
            let words = folded
                .split(whereSeparator: { !$0.isLetter && !$0.isNumber })
                .map(String.init)
                .filter { $0.count >= 3 && !generic.contains($0) }
            if let byWord = active.first(where: { debt in
                let creditor = fold(debt.creditor)
                return words.contains { creditor.contains($0) }
            }) {
                return byWord
            }
            if folded.contains("prestamo") || folded.contains("loan"),
               let loan = active.first(where: { !$0.isCard }) {
                return loan
            }
            // Nombró algo que no coincide: solo una tarjeta (no un préstamo
            // cualquiera); igual se puede cambiar en la pantalla del pago.
            return active.first(where: \.isCard)
        }
        return active.first(where: \.isCard) ?? active.first
    }
}
