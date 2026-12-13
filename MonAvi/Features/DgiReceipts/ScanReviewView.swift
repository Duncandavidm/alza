import SwiftUI

/// Pantalla de confirmacion despues de un escaneo valido. Si pudimos leer
/// la factura, el monto, el comercio, la fecha y la categoria ya vienen
/// llenos (el monto bloqueado, con opcion de "Editar"); si no, el usuario
/// escribe el monto como siempre. Si hay un gasto parecido ese mismo dia,
/// decide si fusionar en vez de duplicar.
struct ScanReviewView: View {
    @EnvironmentObject private var appState: AppState
    @ObservedObject var viewModel: DgiReceiptsViewModel
    let accounts: [Account]
    @Environment(\.dismiss) private var dismiss
    var onSaved: () -> Void

    @State var draft: ScanDraft
    @State private var selectedAccountId: UUID?
    /// La persona tocó «Cuenta» ella misma: ya no se le pregunta al guardar.
    @State private var accountWasChosen = false
    @State private var isAskingAccount = false
    @State private var isSaving = false
    @State private var errorMessage: String?
    @State private var checkedMergeForAmount: Decimal?
    /// «¿Es la factura de este gasto?»: un gasto del mismo monto ese día
    /// sin factura (ej. el que anotó Wallet). Se pregunta una sola vez.
    @State private var mergeOffer: FinanceTransaction?
    @State private var mergeAsked = false
    /// La pregunta salió al tocar «Aceptar»: al responder, se guarda.
    @State private var saveAfterMergeAnswer = false
    @State private var isShowingIncomeForm = false
    @StateObject private var incomeViewModel = DashboardViewModel()

    private var amount: Decimal {
        Decimal(string: draft.amountText.replacingOccurrences(of: ",", with: ".")) ?? 0
    }

    /// Solo se puede unir con un gasto existente cuando NO se separa por
    /// categoria.
    private var isSplitting: Bool {
        draft.linkedTransaction == nil && draft.splitByCategory && draft.canSplitByCategory
    }

    private var splitPreview: [DgiCategorySplitLine] {
        DgiInvoiceLookupLogic.splitLines(breakdown: draft.invoiceDetails?.breakdown ?? [], total: amount)
    }

    private var paymentMethods: [String] {
        draft.invoiceDetails?.paymentMethods ?? []
    }

    /// Cuentas para el gasto (sin préstamos), la principal primero.
    private var accountOptions: [Account] {
        ScanAccountSuggester.options(from: accounts, primaryId: PrimaryAccount.id)
    }

    private var suggestedAccount: Account? {
        ScanAccountSuggester.suggestedAccount(paymentMethods: paymentMethods, options: accountOptions, primaryId: PrimaryAccount.id)
    }

    /// Con dos o más cuentas se pregunta de cuál salió antes de guardar.
    private var needsAccountQuestion: Bool {
        draft.linkedTransaction == nil && accountOptions.count >= 2 && !accountWasChosen
    }

    private var accountSelection: Binding<UUID?> {
        Binding(
            get: { selectedAccountId },
            set: { newValue in
                selectedAccountId = newValue
                accountWasChosen = true
            }
        )
    }

    private var dateText: String {
        if let authorizedAt = draft.authorizedAt {
            return authorizedAt.formatted(Date.FormatStyle(date: .abbreviated, time: .shortened, locale: .monavi))
        }
        return DgiReceiptDateFormat.date(from: draft.parsed.fields.fechaISO)
            .formatted(Date.FormatStyle(date: .abbreviated, time: .omitted, locale: .monavi))
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Factura") {
                    LabeledContent("Comercio", value: draft.merchantDisplayName ?? L("Sin identificar (RUC %@)", "\(draft.parsed.fields.ruc)"))
                    LabeledContent("Fecha", value: dateText)
                    LabeledContent("Sucursal", value: draft.parsed.fields.sucursal)
                    if let details = draft.invoiceDetails, !details.paymentMethods.isEmpty {
                        LabeledContent(
                            details.paymentMethods.count > 1 ? L("Formas de pago") : L("Forma de pago"),
                            value: details.paymentMethods.joined(separator: ", ")
                        )
                    }
                }

                if let details = draft.invoiceDetails, !details.items.isEmpty {
                    Section {
                        DisclosureGroup("Productos (\(details.items.count))") {
                            ForEach(details.items) { item in
                                itemRow(item)
                            }
                        }
                    }
                }

                lookupNoticeSection

                Section {
                    amountRow

                    if let linked = draft.linkedTransaction {
                        LabeledContent("Se une a tu gasto", value: linked.description ?? L("Gasto de hoy"))
                    } else {
                        // Justo debajo del monto, para que se vea de qué
                        // cuenta sale el gasto.
                        Picker("Cuenta", selection: accountSelection) {
                            ForEach(accountOptions) { account in
                                Text(account.name).tag(Optional(account.id))
                            }
                        }

                        if !isSplitting {
                            Picker("Categoría", selection: $draft.category) {
                                Text("Sin categoría").tag(TransactionCategory?.none)
                                ForEach(TransactionCategory.allCases) { category in
                                    Text("\(category.emoji) \(category.displayName)").tag(Optional(category))
                                }
                            }
                        }
                    }
                } header: {
                    Text("Monto y categoría")
                } footer: {
                    if let tierMessage = DgiReceiptValidation.tierMessage(draft.cashbackTier) {
                        Text(tierMessage)
                    } else {
                        Text("El gasto se registra de una vez. Verificamos tu factura al guardarla: si ya está publicada, tu cashback (1%) se suma enseguida; si no, la volvemos a revisar en 24 horas y queda pendiente hasta confirmarla.")
                    }
                }

                if draft.canSplitByCategory && draft.linkedTransaction == nil {
                    Section {
                        ForEach(splitPreview) { line in
                            LabeledContent {
                                Text(line.amount, format: .currency(code: "USD"))
                            } label: {
                                Text("\(line.category?.emoji ?? "🏷️") \(CategoryDisplay.label(for: line.categoryName))")
                            }
                        }
                    } header: {
                        Text("Gastos que se registran")
                    } footer: {
                        Text("Se registra un gasto por cada categoría, con la misma cuenta y fecha.")
                    }
                }

                if let errorMessage {
                    Text(errorMessage).foregroundStyle(.red)
                }
            }
            .navigationTitle("Confirmar factura")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancelar") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Aceptar") {
                        if let candidate = pendingMergeCandidate {
                            mergeAsked = true
                            saveAfterMergeAnswer = true
                            mergeOffer = candidate
                        } else {
                            continueSaving()
                        }
                    }
                        .disabled(selectedAccountId == nil || isSaving || draft.isDuplicate)
                }
            }
            .onAppear {
                selectedAccountId = selectedAccountId ?? draft.linkedTransaction?.accountId ?? suggestedAccount?.id
            }
            .task {
                // Con el monto ya leido de la factura, ofrecer de una vez
                // unirla al gasto del mismo monto ese dia (ej. el de Wallet).
                await checkMerge()
                if let candidate = pendingMergeCandidate {
                    mergeAsked = true
                    mergeOffer = candidate
                }
            }
            .alert(
                "¿Es la factura de este gasto?",
                isPresented: Binding(get: { mergeOffer != nil }, set: { if !$0 { mergeOffer = nil } }),
                presenting: mergeOffer
            ) { candidate in
                Button("Unir a ese gasto") {
                    draft.linkedTransaction = candidate
                    draft.splitByCategory = false
                    selectedAccountId = candidate.accountId
                    mergeOffer = nil
                    finishMergeAnswer()
                }
                Button("Es otro gasto", role: .cancel) {
                    finishMergeAnswer()
                }
            } message: { candidate in
                Text(mergeMessage(candidate))
            }
            .sheet(isPresented: $isAskingAccount) {
                chooseAccountSheet
                    .presentationDetents([.medium, .large])
                    .presentationDragIndicator(.visible)
            }
            .sheet(isPresented: $isShowingIncomeForm) {
                AddTransactionView(
                    viewModel: incomeViewModel,
                    accounts: accounts,
                    initialMovementType: .ingreso
                )
            }
        }
    }

    /// «¿De qué cuenta salió?»: la cuenta sugerida viene marcada (la de la
    /// forma de pago de la factura, o la principal); se toca otra si fue
    /// esa y se guarda.
    private var chooseAccountSheet: some View {
        VStack(spacing: 14) {
            Text("💸")
                .font(.system(size: 40))
                .padding(.top, 24)
            Text(amount, format: .currency(code: "USD"))
                .font(.system(size: 36, weight: .bold, design: .rounded))
            if let merchant = draft.merchantDisplayName {
                Text(merchant)
                    .font(.title3)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .lineLimit(2)
            }
            Text("¿De qué cuenta salió?")
                .font(.headline)
                .padding(.top, 4)
            ScrollView {
                VStack(spacing: 8) {
                    ForEach(accountOptions) { account in
                        Button {
                            selectedAccountId = account.id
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
                                Image(systemName: selectedAccountId == account.id ? "checkmark.circle.fill" : "circle")
                                    .foregroundStyle(selectedAccountId == account.id ? MonAviBrand.primary : Color.secondary)
                            }
                            .padding(12)
                            .background(
                                RoundedRectangle(cornerRadius: 12)
                                    .fill(selectedAccountId == account.id ? MonAviBrand.primary.opacity(0.12) : Color(.secondarySystemBackground))
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 24)
            }
            Button {
                accountWasChosen = true
                isAskingAccount = false
                Task { await save() }
            } label: {
                Text("Guardar")
                    .bold()
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 6)
            }
            .buttonStyle(.borderedProminent)
            .tint(MonAviBrand.primary)
            .padding(.horizontal, 24)
            .disabled(selectedAccountId == nil || isSaving)
            Text(accountHint)
                .font(.footnote)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 32)
                .padding(.bottom, 16)
        }
    }

    private var accountHint: String {
        if ScanAccountSuggester.accountType(forPaymentMethods: paymentMethods) != nil,
           let suggested = suggestedAccount, suggested.id != PrimaryAccount.id {
            return L("Tu factura dice que pagaste con %@, por eso marcamos %@. Si fue otra cuenta, tócala antes de guardar.",
                     paymentMethods.joined(separator: ", "), suggested.name)
        }
        return L("Tu cuenta principal viene marcada. Si pagaste con otra cuenta o con tu tarjeta, tócala antes de guardar.")
    }

    @ViewBuilder
    private var amountRow: some View {
        if draft.isAmountEditable {
            AmountField(placeholder: L("Monto de la factura"), text: $draft.amountText)
                .onChange(of: draft.amountText) { _, _ in
                    Task { await checkMerge() }
                }
        } else {
            HStack {
                Text("Monto")
                Spacer()
                Text(amount, format: .currency(code: "USD"))
                    .fontWeight(.semibold)
                Button("Editar") {
                    draft.isAmountEditable = true
                }
                .buttonStyle(.borderless)
            }
        }
    }

    @ViewBuilder
    private var lookupNoticeSection: some View {
        switch draft.lookup {
        case .duplicate(let message, _):
            Section {
                Text(message)
                    .foregroundStyle(.red)
            }
        case .rateLimited:
            Section {
                Text("No pudimos leer tu factura ahorita. Puedes guardarla sin monto: la verificamos después y el gasto toma el valor que diga la DGI.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        case .manual:
            Section {
                Label {
                    Text("Tu factura aún no aparece publicada. Puedes guardarla sin escribir el monto: la volvemos a revisar en 24 horas y el gasto se actualiza solo con el valor que diga la DGI. Tu cashback queda pendiente hasta confirmarla.")
                        .font(.footnote)
                        .fixedSize(horizontal: false, vertical: true)
                } icon: {
                    Image(systemName: "clock.fill")
                        .foregroundStyle(.orange)
                }
            }
        case .confirmed, .failed:
            EmptyView()
        }

        if draft.lookup.showsIncomeNotice {
            Section {
                VStack(alignment: .leading, spacing: 10) {
                    Label {
                        Text("Tu gasto se registra igual. Para recibir el cashback de esta factura, registra tus ingresos del mes: el cashback se respalda con lo que ganas.")
                            .font(.subheadline)
                            .fixedSize(horizontal: false, vertical: true)
                    } icon: {
                        Image(systemName: "info.circle.fill")
                            .foregroundStyle(.blue)
                    }
                    Button("Registrar ingreso") {
                        isShowingIncomeForm = true
                    }
                    .buttonStyle(.bordered)
                    .disabled(accounts.isEmpty)
                }
                .padding(.vertical, 4)
            }
        }
    }

    private func itemRow(_ item: DgiInvoiceItem) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 8) {
            VStack(alignment: .leading, spacing: 2) {
                Text(item.description)
                    .font(.subheadline)
                if let quantity = item.quantity {
                    Text("Cant. \(quantity.formatted(.number.precision(.fractionLength(0...3)).locale(.monavi)))")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            Spacer()
            if let total = item.total {
                Text(total, format: .currency(code: "USD"))
                    .font(.subheadline)
            }
        }
    }

    private func checkMerge() async {
        guard draft.linkedTransaction == nil else { return }
        guard let userId = appState.currentUserId, amount > 0, checkedMergeForAmount != amount else { return }
        checkedMergeForAmount = amount
        let candidate = await viewModel.mergeCandidate(for: draft, userId: userId, amount: amount)
        // Solo un gasto que todavía no tiene factura.
        if let candidate, candidate.movementType == .gasto, !candidate.isFromInvoice {
            draft.mergeCandidate = candidate
        } else {
            draft.mergeCandidate = nil
        }
    }

    /// El gasto parecido que todavía no se preguntó (y es del monto actual).
    private var pendingMergeCandidate: FinanceTransaction? {
        guard !mergeAsked, draft.linkedTransaction == nil, checkedMergeForAmount == amount else { return nil }
        return draft.mergeCandidate
    }

    private func mergeMessage(_ candidate: FinanceTransaction) -> String {
        let name = candidate.description ?? L("Un gasto")
        let money = abs(candidate.amount).formatted(.appCurrency)
        let time = candidate.occurredAt.formatted(Date.FormatStyle(date: .omitted, time: .shortened, locale: .monavi))
        return L("Ya anotaste «%@» por %@ a las %@. Si es la misma compra, la factura se une a ese gasto y no se anota dos veces.", name, money, time)
    }

    private func finishMergeAnswer() {
        guard saveAfterMergeAnswer else { return }
        saveAfterMergeAnswer = false
        // Que la alerta termine de cerrarse antes de abrir «¿De qué cuenta salió?».
        Task {
            try? await Task.sleep(nanoseconds: 350_000_000)
            continueSaving()
        }
    }

    private func continueSaving() {
        if needsAccountQuestion {
            isAskingAccount = true
        } else {
            Task { await save() }
        }
    }

    private func save() async {
        guard let userId = appState.currentUserId, let accountId = selectedAccountId, !draft.isDuplicate else { return }
        isSaving = true
        defer { isSaving = false }

        do {
            try await viewModel.confirmScan(draft: draft, userId: userId, accountId: accountId, amount: amount)
            onSaved()
            dismiss()
        } catch {
            errorMessage = error.localizedDescription
        }
    }
}
