import SwiftUI

/// Mejora #2: ingreso ultra-rapido. Solo pregunta "¿cuanto?" y "¿que fue?" —
/// el tipo de movimiento esta ahi para diferenciarlo (mejora #3) pero es un
/// toque opcional, no un formulario. Sin categoria obligatoria.
struct QuickAddView: View {
    @EnvironmentObject private var appState: AppState
    @ObservedObject var viewModel: DayJournalViewModel
    /// true cuando se abre desde el boton grande de microfono del
    /// dashboard — empieza a escuchar de una vez, sin que el usuario tenga
    /// que tocar el boton de voz otra vez adentro.
    var autoStartVoice: Bool = false
    /// Si no es nil, esta hoja edita este movimiento en vez de crear uno
    /// nuevo — mismo formulario, precargado (patron ya usado en
    /// AddSavingsGoalView). La cuenta no se puede cambiar aqui a proposito
    /// (ver TransactionsRepository.update); para eso hay que borrar y
    /// anotar de nuevo.
    var existingTransaction: FinanceTransaction? = nil
    /// «¿Te dieron factura?»: despues de anotar un gasto a mano, ofrece
    /// escanear su factura para ganar cashback. Hoy recibe el gasto y abre
    /// la camara cuando esta hoja termina de cerrarse.
    var onScanInvoice: ((FinanceTransaction) -> Void)? = nil
    /// «Anotar el ingreso» desde el guardián de Hoy: abre ya como ingreso
    /// y en la cuenta que quedó en negativo.
    var initialMovementType: MovementType? = nil
    var initialAccountId: UUID? = nil
    @AppStorage("monavi.askInvoiceAfterExpense") private var askInvoiceAfterExpense = true
    @State private var expenseAwaitingInvoice: FinanceTransaction?
    /// Primer gasto anotado (y nunca ha escaneado una factura): en vez de la
    /// pregunta chica, una hoja destacada que invita a escanear la primera.
    @AppStorage("monavi.firstInvoiceOffered") private var firstInvoiceOffered = false
    @State private var firstInvoiceOffer: FinanceTransaction?
    @StateObject private var voiceRecognizer = VoiceTransactionRecognizer()
    @StateObject private var budgetsViewModel = BudgetsViewModel()
    @Environment(\.dismiss) private var dismiss
    @FocusState private var descriptionFocused: Bool
    @State private var showingCategoryPicker = false
    /// Pantalla de escucha a pantalla completa (al tocar el microfono):
    /// tapa el formulario y el teclado hasta que hay un resultado.
    @State private var isVoiceMode = false
    /// Corta la grabacion sola tras un silencio, sin tener que tocar nada.
    @State private var silenceTask: Task<Void, Never>?

    @State private var movementType: MovementType = .gasto
    /// De que cuenta sale (o a cual entra) el dinero. nil = la de siempre
    /// (`viewModel.defaultAccountId`). Solo se muestra si tiene 2+ cuentas.
    @State private var selectedAccountId: UUID?
    @State private var amountText = ""
    @State private var description = ""
    /// Opcional a proposito — la idea de quick-add es rapidez, asi que la
    /// categoria sigue sin ser obligatoria. Si la marcas, de una vez ves
    /// cuanto presupuesto te queda en esa categoria.
    @State private var category: CategoryChoice?
    /// "Pagué la tarjeta $100" dicho en el micrófono (1.1.2): abre "Pagar tarjeta".
    @State private var voiceDebtPayment: VoiceDebtPayment?
    /// true si el usuario toco una categoria a mano (o vino de la voz o del
    /// movimiento que se edita): entonces la sugerencia automatica por la
    /// descripcion ya no la pisa.
    @State private var userPickedCategory = false
    /// Espera ~0.4 s sin escribir antes de sugerir categoria.
    @State private var suggestionTask: Task<Void, Never>?
    @ObservedObject private var userCategories = UserCategoriesStore.shared
    /// Lo que el usuario suele anotar (ultimos ~300 movimientos): la mejor
    /// señal para sugerir categoria. Se carga una vez al abrir.
    @State private var historyLearner = CategoryHistoryLearner(entries: [])
    @State private var historyLoaded = false
    @State private var sortedCategories: [TransactionCategory] = TransactionCategory.allCases
    @State private var isSaving = false
    @State private var showingSavingAnimation = false
    @State private var errorMessage: String?
    @State private var showingAdvice = false
    @State private var adviceText = ""
    @State private var adviceItems: [PaymentAdviceItem] = []
    /// El gasto dejaria la cuenta en negativo: se pregunta de donde sale el
    /// dinero antes de guardar.
    @State private var showingNoMoneyDialog = false
    /// Eligio «Guardar igual» para este monto y esta cuenta.
    @State private var negativeConfirmed = false
    /// «Primero anoto el ingreso»: recordatorio de anotar luego el gasto.
    @State private var guardNote: String?

    private var enteredMagnitude: Decimal {
        AppCountry.parseAmount(amountText) ?? 0
    }

    /// Movimiento de una factura: el monto, el tipo y la fecha son los de la
    /// factura (la base de datos tambien lo exige). Solo se cambian la
    /// categoria y la descripcion.
    private var isInvoiceLocked: Bool { existingTransaction?.isFromInvoice == true }

    var body: some View {
        NavigationStack {
            // Arriba: tipo de movimiento (centrado, ancho completo) y el
            // monto en grande, centrado en el espacio libre sobre el panel de
            // abajo (categorias, "¿Qué fue?", teclado y Guardar).
            VStack(spacing: 0) {
                if !isInvoiceLocked {
                    MovementTypePicker(selection: $movementType, types: MovementType.quickAddTypes, compact: true)
                        .padding(.top, 6)
                }

                Spacer(minLength: 8)

                VStack(spacing: 10) {
                    amountDisplay
                    if isInvoiceLocked {
                        Label("Monto de la factura · no se puede cambiar", systemImage: "doc.text.fill")
                            .font(.footnote.weight(.medium))
                            .foregroundStyle(.secondary)
                    }
                    entrySummary
                    if let invoiceTarget = expenseNeedingInvoice {
                        scanInvoiceChip(for: invoiceTarget)
                    }
                    if existingTransaction == nil, viewModel.accounts.count > 1 {
                        accountChip
                    }
                    creditHint
                    balanceHint
                    budgetHint

                    if viewModel.defaultAccountId == nil {
                        Text("Necesitas una cuenta para guardar movimientos — crea una en Ajustes > Cuentas.")
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                    }

                    if let errorMessage {
                        Text(errorMessage).foregroundStyle(.red).font(.footnote)
                            .multilineTextAlignment(.center)
                    }
                }

                Spacer(minLength: 8)
            }
            .padding(.horizontal, 20)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .contentShape(Rectangle())
            .onTapGesture { descriptionFocused = false }
            .navigationTitle(existingTransaction == nil ? L("Anotar movimiento") : L("Editar movimiento"))
            .navigationBarTitleDisplayMode(.inline)
            .safeAreaInset(edge: .bottom) {
                VStack(spacing: 8) {
                    // Categorias y "¿Qué fue?" van pegados al teclado:
                    // siempre a la vista (tambien con el teclado del
                    // sistema arriba), sin tener que hacer scroll.
                    categoryChips
                    descriptionField

                    // El teclado propio se esconde mientras se escribe la
                    // descripcion, para no apilarlo con el del sistema.
                    if !descriptionFocused && !isInvoiceLocked {
                        AmountKeypad(
                            text: $amountText,
                            isInflow: movementType.isInflow,
                            onToggleSign: toggleSign
                        )
                    }
                    saveButton
                }
                .padding(.horizontal, 20)
                .padding(.top, 8)
                .padding(.bottom, 6)
                .frame(maxWidth: .infinity)
                .background(.bar)
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancelar") { dismiss() }
                }
            }
            .sheet(isPresented: $showingCategoryPicker) {
                CategoryPickerSheet(selection: builtInSelection, categories: sortedCategories)
            }
            .onAppear {
                if let existingTransaction {
                    loadExistingTransaction(existingTransaction)
                } else if autoStartVoice {
                    Task { await startVoice() }
                } else {
                    if let initialMovementType { movementType = initialMovementType }
                    if let initialAccountId { selectedAccountId = initialAccountId }
                }
            }
            .onChange(of: amountText) { _, _ in negativeConfirmed = false }
            .onChange(of: selectedAccountId) { _, _ in negativeConfirmed = false }
            .confirmationDialog("Esta cuenta no tiene ese dinero", isPresented: $showingNoMoneyDialog, titleVisibility: .visible) {
                ForEach(alternativeAccounts.prefix(3)) { other in
                    Button("Lo pagué con \(other.name)") {
                        selectedAccountId = other.id
                        Task { await save() }
                    }
                }
                Button("Primero anoto el ingreso") { startIncomeFirst() }
                Button("Guardar igual", role: .destructive) {
                    negativeConfirmed = true
                    Task { await save() }
                }
                Button("Cancelar", role: .cancel) {}
            } message: {
                Text(noMoneyMessage)
            }
            .onDisappear {
                cancelVoice()
                suggestionTask?.cancel()
            }
            .onChange(of: description) { _, _ in
                scheduleCategorySuggestion()
            }
            .onChange(of: movementType) { _, _ in
                scheduleCategorySuggestion(delayNanoseconds: 0)
            }
            .onChange(of: voiceRecognizer.liveTranscript) { _, transcript in
                scheduleAutoStop(after: transcript)
            }
            .onChange(of: voiceRecognizer.endOfSpeechCount) { _, _ in
                // Termino de hablar: se corta y se interpreta solo.
                guard isVoiceMode, voiceRecognizer.isRecording else { return }
                Task { await finishVoice() }
            }
            .overlay {
                if isVoiceMode {
                    VoiceListeningView(
                        recognizer: voiceRecognizer,
                        onFinish: { Task { await finishVoice() } },
                        onRetry: { Task { await startVoice() } },
                        onType: cancelVoice,
                        onClose: { dismiss() }
                    )
                    .transition(.opacity)
                }
            }
            .animation(.easeInOut(duration: 0.2), value: isVoiceMode)
            .task { await refreshBudgets() }
            .task { await refreshSortedCategories() }
            .task { await userCategories.refresh() }
            .task { await loadCategoryHistory() }
            .overlay {
                if showingSavingAnimation {
                    MovementSavingOverlay(
                        movementType: movementType,
                        itemEmoji: category?.emoji ?? movementType.emoji,
                        description: description,
                        amount: enteredMagnitude
                    )
                }
            }
            .alert("¿Te dieron factura?", isPresented: isInvoicePromptShown) {
                Button("Escanear factura") {
                    if let expense = expenseAwaitingInvoice { onScanInvoice?(expense) }
                    expenseAwaitingInvoice = nil
                    dismiss()
                }
                Button("No me dieron") {
                    expenseAwaitingInvoice = nil
                    dismiss()
                }
                Button("No volver a preguntar", role: .destructive) {
                    askInvoiceAfterExpense = false
                    expenseAwaitingInvoice = nil
                    dismiss()
                }
            } message: {
                Text("Escanéala y gana cashback. Se une a este gasto, no se anota dos veces.")
            }
            .sheet(item: $firstInvoiceOffer, onDismiss: { dismiss() }) { expense in
                FirstInvoiceOfferSheet {
                    onScanInvoice?(expense)
                    firstInvoiceOffer = nil
                } onLater: {
                    firstInvoiceOffer = nil
                }
                .presentationDetents([.medium])
                .presentationDragIndicator(.visible)
            }
            .sheet(isPresented: $showingAdvice, onDismiss: { dismiss() }) {
                if let userId = appState.currentUserId {
                    PaymentAdviceView(advice: adviceText, items: adviceItems, userId: userId)
                }
            }
            .background {
                // Hoja aparte para no chocar con las demás.
                Color.clear
                    .sheet(item: $voiceDebtPayment, onDismiss: { dismiss() }) { request in
                        QuickDebtPaymentView(
                            accounts: viewModel.accounts,
                            preselectedDebtId: request.debtId,
                            prefilledAmount: request.amount
                        )
                    }
            }
        }
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
    }

    private var saveButton: some View {
        Button {
            Task { await save() }
        } label: {
            Text(existingTransaction == nil ? L("Guardar") : L("Guardar cambios"))
                .font(.headline)
                .frame(maxWidth: .infinity)
                .frame(height: 48)
        }
        .buttonStyle(.borderedProminent)
        .tint(movementType.tintColor)
        .disabled(enteredMagnitude <= 0 || isSaving || accountId == nil)
    }

    /// El monto en grande, con el signo del tipo de movimiento — se llena
    /// con el teclado propio de abajo.
    private var descriptionField: some View {
        HStack(spacing: 10) {
            Image(systemName: "pencil")
                .foregroundStyle(.secondary)
            TextField("¿Qué fue? ej. Almuerzo", text: $description)
                .font(.body)
                .focused($descriptionFocused)
                .submitLabel(.done)
                .onSubmit { descriptionFocused = false }
            if descriptionFocused {
                Button("Listo") { descriptionFocused = false }
                    .font(.subheadline.weight(.semibold))
            } else if existingTransaction == nil {
                // Dictar el movimiento completo (monto, que fue y categoria).
                Button {
                    Task { await startVoice() }
                } label: {
                    Image(systemName: "mic.fill")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(.white)
                        .frame(width: 34, height: 34)
                        .background(Circle().fill(MonAviBrand.primary))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Dictar movimiento")
            }
        }
        .padding(.leading, 14)
        .padding(.trailing, 8)
        .padding(.vertical, 6)
        .frame(minHeight: 46)
        .background(
            RoundedRectangle(cornerRadius: 12)
                .fill(Color(.secondarySystemBackground))
        )
        .contentShape(Rectangle())
        .onTapGesture { descriptionFocused = true }
    }

    private var accountId: UUID? {
        selectedAccountId
            ?? PrimaryAccount.defaultAccount(in: viewModel.accounts, isInflow: movementType.isInflow)?.id
            ?? viewModel.defaultAccountId
    }

    private var selectedAccount: Account? { viewModel.accounts.first { $0.id == accountId } }

    /// Saldo con el que quedaria la cuenta (banco, efectivo, ahorros) con
    /// este gasto. nil si no aplica: ingresos, ediciones, tarjetas y
    /// prestamos (en esas el saldo es lo que se debe).
    private var balanceAfterSave: Decimal? {
        guard existingTransaction == nil, !movementType.isInflow, enteredMagnitude > 0,
              let account = selectedAccount, !account.type.isLiability else { return nil }
        return account.balance - enteredMagnitude
    }

    /// Otras cuentas que si alcanzan para este gasto (o tarjetas con cupo).
    private var alternativeAccounts: [Account] {
        viewModel.accounts.filter { other in
            guard other.id != accountId, other.type != .loan else { return false }
            if other.type == .creditCard {
                return (viewModel.availableCredit(for: other) ?? 0) >= enteredMagnitude
            }
            return other.balance >= enteredMagnitude
        }
    }

    private var noMoneyMessage: String {
        guard let account = selectedAccount, let after = balanceAfterSave else { return "" }
        let code = account.currency
        return L("«%@» tiene %@ y este gasto es de %@: quedaría en -%@. No se puede gastar dinero que no hay. ¿De dónde salió?", "\(account.name)", "\(account.balance.formatted(.currency(code: code)))", "\(enteredMagnitude.formatted(.currency(code: code)))", "\(abs(after).formatted(.currency(code: code)))")
    }

    /// Cambia a ingreso para anotar primero de donde vino el dinero.
    private func startIncomeFirst() {
        movementType = .ingreso
        amountText = ""
        description = ""
        category = nil
        userPickedCategory = false
        guardNote = L("Anota primero de dónde vino el dinero (sueldo, venta, préstamo…). Después anota el gasto.")
    }

    /// Aviso en vivo: la cuenta quedaria en negativo o casi vacia.
    @ViewBuilder
    private var balanceHint: some View {
        if let after = balanceAfterSave, let account = selectedAccount {
            if after < 0 {
                Label("«\(account.name)» quedaría en -\(abs(after).formatted(.currency(code: account.currency))). ¿De dónde sale este dinero?", systemImage: "exclamationmark.triangle.fill")
                    .font(.footnote.weight(.medium))
                    .foregroundStyle(MonAviBrand.alert)
                    .multilineTextAlignment(.center)
            } else if account.balance > 0, after < account.balance * Decimal(string: "0.1")! {
                Text("Te quedarían solo \(after.formatted(.currency(code: account.currency))) en «\(account.name)».")
                    .font(.footnote)
                    .foregroundStyle(.orange)
                    .multilineTextAlignment(.center)
            }
        }
        if let guardNote, movementType.isInflow {
            Text(guardNote)
                .font(.footnote)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
        }
    }

    private func accountMenuTitle(_ account: Account) -> String {
        let money = account.displayAmount.formatted(.currency(code: account.currency))
        guard account.type == .creditCard else { return "\(account.name) · \(money)" }
        if let available = viewModel.availableCredit(for: account) {
            return L("%@ · disponible %@", account.name, available.formatted(.currency(code: account.currency)))
        }
        return L("%@ · debes %@", account.name, money)
    }

    /// Con la tarjeta elegida: cuanto cupo queda, y aviso si el gasto se
    /// pasa del cupo o la deja muy arriba (mas del 70% usado).
    @ViewBuilder
    private var creditHint: some View {
        if existingTransaction == nil, !movementType.isInflow,
           let account = viewModel.accounts.first(where: { $0.id == accountId }),
           account.type == .creditCard,
           let available = viewModel.availableCredit(for: account),
           let limit = viewModel.debt(for: account)?.creditLimit, limit > 0 {
            let after = available - enteredMagnitude
            Group {
                if enteredMagnitude > available {
                    Text("Este gasto pasa tu cupo disponible (\(available.formatted(.appCurrency))). El banco podría rechazarlo o cobrarte sobregiro.")
                        .foregroundStyle(.red)
                } else if enteredMagnitude > 0, (limit - after) / limit > Decimal(string: "0.7")! {
                    Text("Te quedarían \(after.formatted(.appCurrency)) de cupo: estarías usando más del 70% de tu tarjeta.")
                        .foregroundStyle(.orange)
                } else {
                    Text("Cupo disponible: \(available.formatted(.appCurrency)) de \(limit.formatted(.appCurrency))")
                        .foregroundStyle(.secondary)
                }
            }
            .font(.footnote)
            .multilineTextAlignment(.center)
        }
    }

    /// "De: Cuenta principal ▾" — para elegir de que cuenta salio el dinero
    /// cuando hay varias (banco, efectivo, ahorros, tarjeta...).
    /// Un gasto ya anotado (ej. por Wallet) que todavía no tiene factura:
    /// se puede escanear aquí mismo y queda unida a él (Panamá).
    private var expenseNeedingInvoice: FinanceTransaction? {
        guard let existingTransaction, onScanInvoice != nil,
              existingTransaction.movementType == .gasto,
              !existingTransaction.isFromInvoice,
              AppCountry.current == .panama else { return nil }
        return existingTransaction
    }

    private func scanInvoiceChip(for expense: FinanceTransaction) -> some View {
        Button {
            onScanInvoice?(expense)
            dismiss()
        } label: {
            Label("Escanear la factura de este gasto", systemImage: "qrcode.viewfinder")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(MonAviBrand.primary)
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .background(Capsule().stroke(MonAviBrand.primary, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    private var accountChip: some View {
        let current = viewModel.accounts.first { $0.id == accountId }
        return Menu {
            ForEach(viewModel.accounts) { account in
                Button {
                    selectedAccountId = account.id
                } label: {
                    Label(
                        accountMenuTitle(account),
                        systemImage: account.id == accountId ? "checkmark" : AccountIcon.symbol(for: account.type)
                    )
                }
            }
        } label: {
            HStack(spacing: 6) {
                Image(systemName: AccountIcon.symbol(for: current?.type ?? .checking))
                Text(movementType.isInflow ? L("A:") : L("De:"))
                    .foregroundStyle(.secondary)
                Text(current?.name ?? L("Elegir cuenta"))
                    .fontWeight(.semibold)
                    .lineLimit(1)
                Image(systemName: "chevron.down")
                    .font(.caption2.weight(.bold))
                    .foregroundStyle(.secondary)
            }
            .font(.subheadline)
            .foregroundStyle(.primary)
            .padding(.horizontal, 14)
            .padding(.vertical, 8)
            .background(Capsule().stroke(Color(.separator), lineWidth: 1))
        }
        .accessibilityLabel(L("Cuenta: %@. Toca para cambiar", current?.name ?? L("sin elegir")))
    }

    /// Debajo del monto: la categoria elegida (o sugerida) y lo que se
    /// escribio, para confirmar de un vistazo antes de guardar.
    private var entrySummary: some View {
        HStack(spacing: 6) {
            if let category {
                Text(category.emoji)
                Text(category.title)
                    .fontWeight(.semibold)
            } else {
                Image(systemName: "tag")
                Text("Sin categoría")
            }
            if !description.trimmingCharacters(in: .whitespaces).isEmpty {
                Text("·")
                Text(description)
                    .lineLimit(1)
            }
        }
        .font(.subheadline)
        .foregroundStyle(category == nil ? Color.secondary : Color.primary)
        .padding(.horizontal, 14)
        .padding(.vertical, 8)
        .background(Capsule().fill(Color(.secondarySystemBackground)))
        .animation(.snappy, value: category?.storedValue)
    }

    private var amountDisplay: some View {
        VStack(spacing: 2) {
            Text("¿Cuánto?")
                .font(.subheadline.weight(.medium))
                .foregroundStyle(.secondary)
            HStack(alignment: .firstTextBaseline, spacing: 4) {
                Text(movementType.isInflow ? "+" : "−")
                    .foregroundStyle(movementType.tintColor)
                Text("$")
                    .foregroundStyle(.secondary)
                Text(amountText.isEmpty ? "0" : amountText)
                    .foregroundStyle(amountText.isEmpty ? Color.secondary : Color.primary)
                    .contentTransition(.numericText())
            }
            .font(.system(size: 64, weight: .bold, design: MonAviBrand.fontDesign))
            .lineLimit(1)
            .minimumScaleFactor(0.5)
            .animation(.snappy, value: amountText)
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .combine)
        .accessibilityLabel(L("Monto: %@ dólares", amountText.isEmpty ? "0" : amountText))
    }

    /// +/− del teclado: cambia entre gasto e ingreso.
    private func toggleSign() {
        movementType = movementType.isInflow ? .gasto : .ingreso
    }

    /// Alternativa al llenado manual: dictar el movimiento en voz alta y
    /// que Claude lo interprete (monto, descripcion, tipo). Inspirado en el
    /// reconocimiento de voz de MonAi.
    /// Fila compacta de categorias, en el panel de abajo junto a "¿Qué
    /// fue?". Se desplaza sola hasta la elegida (o la sugerida).
    private var categoryChips: some View {
        ScrollViewReader { proxy in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(chipChoices) { option in
                        let isSelected = category?.id == option.id
                        Button {
                            selectCategory(isSelected ? nil : option)
                        } label: {
                            Text("\(option.emoji) \(option.title)")
                                .font(.caption.weight(.medium))
                                .lineLimit(1)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 7)
                                .background(
                                    Capsule().fill(
                                        isSelected
                                            ? MonAviBrand.primary
                                            : Color(.secondarySystemBackground)
                                    )
                                )
                                .foregroundStyle(isSelected ? .white : .primary)
                        }
                        .buttonStyle(.plain)
                        .id(option.id)
                        .accessibilityAddTraits(isSelected ? .isSelected : [])
                    }

                    Button {
                        showingCategoryPicker = true
                    } label: {
                        HStack(spacing: 4) {
                            Text("Todas")
                            Image(systemName: "chevron.right")
                        }
                        .font(.caption.weight(.semibold))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 7)
                        .background(Capsule().strokeBorder(MonAviBrand.primary, lineWidth: 1.5))
                        .foregroundStyle(MonAviBrand.primary)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Ver todas las categorías")
                }
                .padding(.vertical, 1)
            }
            .onChange(of: category?.id) { _, newId in
                guard let newId else { return }
                withAnimation(.snappy) {
                    proxy.scrollTo(newId, anchor: .center)
                }
            }
        }
        .accessibilityLabel("Categoría")
    }

    /// Fijas relevantes al tipo de movimiento (para ingresos, las de
    /// ingreso primero; para gastos, las que mas usa), luego las propias
    /// del usuario, y la elegida al inicio si no esta entre ellas.
    private var chipChoices: [CategoryChoice] {
        let builtIns: [TransactionCategory]
        if movementType.isInflow {
            builtIns = [.income, .gifts, .savings, .other]
        } else {
            builtIns = Array(sortedCategories.filter { $0 != .income }.prefix(8))
        }

        var chips = builtIns.map { CategoryChoice.builtIn($0) }
        for custom in userCategories.applicable(isInflow: movementType.isInflow) {
            let choice = CategoryChoice(custom)
            if !chips.contains(where: { $0.id == choice.id }) {
                chips.append(choice)
            }
        }
        if let category, !chips.contains(where: { $0.id == category.id }) {
            chips.insert(category, at: 0)
        }
        return chips
    }

    /// Puente para la hoja "Todas" (solo categorias fijas).
    private var builtInSelection: Binding<TransactionCategory?> {
        Binding(
            get: { category?.builtIn },
            set: { newValue in selectCategory(newValue.map { CategoryChoice.builtIn($0) }) }
        )
    }

    /// Eleccion manual: desde aqui la sugerencia automatica ya no la cambia.
    private func selectCategory(_ choice: CategoryChoice?) {
        category = choice
        userPickedCategory = choice != nil
    }

    /// Sugiere categoria por lo escrito en "¿Qué fue?", tras una pausa al
    /// escribir. Solo si el usuario no eligio una a mano.
    private func scheduleCategorySuggestion(delayNanoseconds: UInt64 = 400_000_000) {
        suggestionTask?.cancel()
        guard !userPickedCategory else { return }
        let text = description
        let isInflow = movementType.isInflow
        suggestionTask = Task { @MainActor in
            if delayNanoseconds > 0 {
                try? await Task.sleep(nanoseconds: delayNanoseconds)
            }
            guard !Task.isCancelled, !userPickedCategory else { return }
            withAnimation(.snappy) {
                category = suggestedCategory(for: text, isInflow: isInflow)
            }
        }
    }

    /// En orden: 1) lo que el usuario suele usar para esa descripcion o
    /// primera palabra (historial), 2) una categoria propia cuyo nombre
    /// aparezca en el texto, 3) las palabras clave de las fijas, y 4) (dentro
    /// del mismo CategoryKeywordGuesser) el adivinador de comercios.
    private func suggestedCategory(for text: String, isInflow: Bool) -> CategoryChoice? {
        if let stored = historyLearner.category(for: text, isInflow: isInflow),
           let choice = CategoryChoice(stored: stored),
           isStillAvailable(choice) {
            return choice
        }
        let padded = CategoryKeywordGuesser.normalizedPadded(text)
        for custom in userCategories.applicable(isInflow: isInflow) {
            let name = CategoryKeywordGuesser.normalizedPadded(custom.name).trimmingCharacters(in: .whitespaces)
            if !name.isEmpty, padded.contains(" \(name)") {
                return CategoryChoice(custom)
            }
        }
        return CategoryKeywordGuesser.category(for: text, isInflow: isInflow).map { CategoryChoice.builtIn($0) }
    }

    /// Una categoria propia que el usuario ya borro no se vuelve a sugerir.
    private func isStillAvailable(_ choice: CategoryChoice) -> Bool {
        guard case .custom(let name, _) = choice else { return true }
        let key = CategoryKeywordGuesser.normalizedPadded(name)
        return userCategories.categories.contains {
            CategoryKeywordGuesser.normalizedPadded($0.name) == key
        }
    }

    /// Carga una sola vez los ultimos movimientos para aprender de ellos.
    private func loadCategoryHistory() async {
        guard !historyLoaded, let userId = appState.currentUserId else { return }
        historyLoaded = true
        let recent = (try? await TransactionsRepository.shared.fetchRecent(userId: userId, limit: 300)) ?? []
        historyLearner = CategoryHistoryLearner(transactions: recent)
        // Si ya habia texto escrito (o dictado), re-sugerir con el historial.
        if !description.isEmpty {
            scheduleCategorySuggestion(delayNanoseconds: 0)
        }
    }

    /// "Ve el presupuesto restante al agregar gastos" tambien en el camino
    /// rapido, si el usuario decidio marcar una categoria.
    private var matchingBudgetProgress: BudgetProgress? {
        guard let category = category?.builtIn else { return nil }
        return budgetsViewModel.progresses.first { $0.budget.category == category.rawValue }
    }

    @ViewBuilder
    private var budgetHint: some View {
        if movementType == .gasto, let progress = matchingBudgetProgress {
            let remaining = progress.budget.limitAmount - progress.spent - enteredMagnitude
            HStack(spacing: 6) {
                Image(systemName: remaining >= 0 ? "checkmark.circle.fill" : "exclamationmark.triangle.fill")
                    .foregroundStyle(remaining >= 0 ? MonAviBrand.primary : MonAviBrand.alert)
                if remaining >= 0 {
                    Text("Te quedarian \(remaining, format: .appCurrency).")
                } else {
                    Text("Te pasarias por \(abs(remaining), format: .appCurrency).")
                }
            }
            .font(.caption)
            .foregroundStyle(.secondary)
        }
    }

    private func refreshBudgets() async {
        guard let userId = appState.currentUserId else { return }
        await budgetsViewModel.refresh(userId: userId)
    }

    private func refreshSortedCategories() async {
        guard let userId = appState.currentUserId else { return }
        sortedCategories = await CategoryUsageService.sortedCategories(userId: userId)
    }

    // MARK: - Voz

    private func startVoice() async {
        descriptionFocused = false
        isVoiceMode = true
        guard !voiceRecognizer.isRecording else { return }
        _ = await voiceRecognizer.toggleRecording()
    }

    /// Termina de escuchar y pre-llena el formulario con lo que entendio
    /// Claude. Si falla, la pantalla de escucha muestra el error y deja
    /// reintentar o escribir.
    private func finishVoice() async {
        silenceTask?.cancel()
        silenceTask = nil
        guard voiceRecognizer.isRecording else { return }
        guard let raw = await voiceRecognizer.toggleRecording() else { return }
        let parsed = raw.normalizedForQuickAdd()

        // Pago de tarjeta o deuda: no es un gasto nuevo, va a "Pagar tarjeta".
        if existingTransaction == nil, raw.debtPayment == true,
           let debt = VoiceDebtMatcher.match(raw.debtName, in: viewModel.debts) {
            isVoiceMode = false
            voiceDebtPayment = VoiceDebtPayment(amount: Decimal(parsed.amount), debtId: debt.id)
            return
        }

        movementType = parsed.movementType
        if parsed.amount > 0 {
            let isWhole = parsed.amount.rounded() == parsed.amount
            amountText = String(format: isWhole ? "%.0f" : "%.2f", parsed.amount)
        } else {
            amountText = ""
        }
        description = parsed.description
        if let parsedCategory = parsed.category.flatMap(TransactionCategory.init(rawValue:)) {
            category = .builtIn(parsedCategory)
            userPickedCategory = true
        }
        isVoiceMode = false
    }

    private func cancelVoice() {
        silenceTask?.cancel()
        silenceTask = nil
        voiceRecognizer.cancel()
        isVoiceMode = false
    }

    /// Cada palabra nueva reinicia la cuenta: tras 1.8 s sin hablar, se
    /// corta y se interpreta solo.
    private func scheduleAutoStop(after transcript: String) {
        guard isVoiceMode, voiceRecognizer.isRecording, !transcript.isEmpty else { return }
        silenceTask?.cancel()
        silenceTask = Task {
            try? await Task.sleep(nanoseconds: 1_800_000_000)
            guard !Task.isCancelled else { return }
            await finishVoice()
        }
    }

    private func loadExistingTransaction(_ transaction: FinanceTransaction) {
        // "Pago a proveedor" / "Transferencia" (datos viejos) se cargan como
        // gasto con categoria Proveedores / Transferencias, y asi se guardan.
        let mapping = transaction.movementType.quickAddMapping
        movementType = mapping.movementType
        amountText = NSDecimalNumber(decimal: abs(transaction.amount)).stringValue
        description = transaction.description ?? ""
        // Una categoria propia (o ya borrada) se carga como propia, no se
        // pierde por no ser una de las fijas.
        category = mapping.category.map { CategoryChoice.builtIn($0) } ?? CategoryChoice(stored: transaction.category)
        userPickedCategory = category != nil
    }

    private func save() async {
        guard
            let magnitude = AppCountry.parseAmount(amountText)
        else { return }

        if let existingTransaction {
            await saveEdit(to: existingTransaction, magnitude: magnitude)
            return
        }

        guard
            let userId = appState.currentUserId,
            let accountId = accountId
        else { return }

        // El guardián: no se gasta dinero que no hay sin decir de donde sale.
        if let after = balanceAfterSave, after < 0, !negativeConfirmed {
            UINotificationFeedbackGenerator().notificationOccurred(.warning)
            showingNoMoneyDialog = true
            return
        }

        isSaving = true
        // Que el teclado no tape el recibo / carrito de la animacion.
        descriptionFocused = false
        UIApplication.shared.sendAction(
            #selector(UIResponder.resignFirstResponder),
            to: nil, from: nil, for: nil
        )
        suggestionTask?.cancel()
        showingSavingAnimation = true
        defer { isSaving = false }

        do {
            async let saved: FinanceTransaction = viewModel.quickAdd(
                userId: userId,
                accountId: accountId,
                magnitude: magnitude,
                description: description,
                movementType: movementType,
                category: category?.storedValue
            )
            async let minDelay: Void = Task.sleep(nanoseconds: MovementSavingOverlay.minDisplayNanoseconds(for: movementType))
            let (created, _) = try await (saved, minDelay)

            if movementType == .ingreso, let advice = try? await PaymentAdviceService.fetch(userId: userId, incomeAmount: magnitude),
               advice.hasAdvice {
                adviceText = advice.advice ?? ""
                adviceItems = advice.items ?? []
                showingAdvice = true
                return
            }

            if isRealExpense, onScanInvoice != nil, !firstInvoiceOffered, !Self.hasScannedInvoiceBefore {
                firstInvoiceOffered = true
                showingSavingAnimation = false
                firstInvoiceOffer = created
                return
            }

            if isRealExpense, askInvoiceAfterExpense, onScanInvoice != nil {
                showingSavingAnimation = false
                expenseAwaitingInvoice = created
                return
            }

            dismiss()
        } catch {
            showingSavingAnimation = false
            errorMessage = error.localizedDescription
        }
    }

    /// Solo un gasto de verdad pide factura: no un ingreso ni una transferencia.
    private var isRealExpense: Bool {
        movementType == .gasto && category != .builtIn(.transfers)
    }

    /// Ya guardo una factura en este iPhone (lo recuerda ReviewPrompter).
    private static var hasScannedInvoiceBefore: Bool {
        (UserDefaults.standard.stringArray(forKey: "monavi.review.moments") ?? [])
            .contains(ReviewPrompter.Moment.firstInvoice.rawValue)
    }

    private var isInvoicePromptShown: Binding<Bool> {
        Binding(
            get: { expenseAwaitingInvoice != nil },
            set: { shown in
                // Cerrada sin elegir (no deberia pasar con botones): se cierra la hoja.
                if !shown && expenseAwaitingInvoice != nil {
                    expenseAwaitingInvoice = nil
                    dismiss()
                }
            }
        )
    }

    private func saveEdit(to transaction: FinanceTransaction, magnitude: Decimal) async {
        isSaving = true
        defer { isSaving = false }

        do {
            // Con factura se guardan el monto y el tipo originales: solo
            // cambian la categoria y la descripcion.
            try await viewModel.updateTransaction(
                transaction,
                magnitude: isInvoiceLocked ? abs(transaction.amount) : magnitude,
                movementType: isInvoiceLocked ? transaction.movementType : movementType,
                category: category?.storedValue,
                description: description.isEmpty ? nil : description
            )
            dismiss()
        } catch {
            errorMessage = error.localizedDescription
        }
    }
}

/// Hoja de la primera factura: aparece una sola vez, justo despues del
/// primer gasto anotado, para que escanee su factura y gane cashback.
private struct FirstInvoiceOfferSheet: View {
    let onScan: () -> Void
    let onLater: () -> Void
    @State private var bounce = false

    var body: some View {
        VStack(spacing: 18) {
            Text(verbatim: "🧾")
                .font(.system(size: 64))
                .scaleEffect(bounce ? 1.06 : 0.94)
                .animation(.easeInOut(duration: 0.9).repeatForever(autoreverses: true), value: bounce)
                .accessibilityHidden(true)
                .padding(.top, 24)
            Text("¿Te dieron factura?")
                .font(.system(.title2, design: MonAviBrand.fontDesign, weight: .bold))
            Text("Escanea tu primera factura y empieza a ganar cashback. Se une a este gasto, no se anota dos veces.")
                .font(.body)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 0)
            Button(action: onScan) {
                Label("Escanear mi primera factura", systemImage: "qrcode.viewfinder")
                    .font(.headline)
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 16)
                    .background(Capsule().fill(MonAviBrand.primary))
            }
            .buttonStyle(.plain)
            Button("Ahora no", action: onLater)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(.secondary)
        }
        .padding(.horizontal, 24)
        .padding(.bottom, 16)
        .onAppear { bounce = true }
    }
}
