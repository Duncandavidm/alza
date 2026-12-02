import SwiftUI
import Supabase

/// Pasar dinero de una cuenta propia a otra (ej. el ahorro que se liberó a
/// la cuenta principal). Con "Pasar todo", la cuenta de origen queda en $0.
/// No cuenta como gasto ni como ingreso.
struct AccountTransferView: View {
    @EnvironmentObject private var appState: AppState
    @Environment(\.dismiss) private var dismiss
    var sourceAccountId: UUID? = nil
    /// Se llama al terminar (para recargar la pantalla que la abrió).
    var onDone: (() -> Void)? = nil

    @State private var accounts: [Account] = []
    @State private var fromId: UUID?
    @State private var toId: UUID?
    @State private var amountText = ""
    @State private var isSaving = false
    @State private var errorMessage: String?

    private var source: Account? { accounts.first { $0.id == fromId } }
    private var destination: Account? { accounts.first { $0.id == toId } }
    private var amount: Decimal { RecurringAmountParser.parse(amountText) ?? 0 }
    private var sources: [Account] { accounts.filter { !$0.type.isLiability } }
    private var destinations: [Account] { accounts.filter { $0.id != fromId } }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Picker("Desde", selection: $fromId) {
                        ForEach(sources) { account in
                            Text("\(account.name) · \(account.balance.formatted(.currency(code: account.currency)))")
                                .tag(Optional(account.id))
                        }
                    }
                    Picker("Hacia", selection: $toId) {
                        ForEach(destinations) { account in
                            Text(account.type == .creditCard ? L("%@ (abono a la tarjeta)", "\(account.name)") : account.name)
                                .tag(Optional(account.id))
                        }
                    }
                    if let source, SavingsAvailability.isLocked(source), let label = SavingsAvailability.label(source.availableOn) {
                        Text("Ojo: marcaste que este dinero está bloqueado hasta el \(label).")
                            .font(.caption)
                            .foregroundStyle(.orange)
                    }
                }

                Section {
                    AmountField(placeholder: L("¿Cuánto pasas?"), text: $amountText)
                    if let source, source.balance > 0 {
                        Button("Pasar todo (\(source.balance.formatted(.currency(code: source.currency))))") {
                            amountText = NSDecimalNumber(decimal: source.balance).stringValue
                        }
                    }
                } footer: {
                    if let source, let destination, amount > 0 {
                        let left = source.balance - amount
                        Text(left <= 0
                             ? L("%@ queda en $0 y %@ sube %@.", "\(source.name)", "\(destination.name)", "\(amount.formatted(.appCurrency))")
                             : L("%@ queda en %@ y %@ sube %@.", "\(source.name)", "\(left.formatted(.appCurrency))", "\(destination.name)", "\(amount.formatted(.appCurrency))"))
                    } else {
                        Text("Es dinero tuyo que cambia de cuenta: no cuenta como gasto ni como ingreso.")
                    }
                }

                if let source, amount > source.balance {
                    Text("Es más de lo que tiene \(source.name).")
                        .foregroundStyle(MonAviBrand.alert)
                }
                if let errorMessage {
                    Text(errorMessage).foregroundStyle(MonAviBrand.alert)
                }
            }
            .navigationTitle("Pasar a otra cuenta")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancelar") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Pasar") { Task { await save() } }
                        .disabled(isSaving || amount <= 0 || source == nil || destination == nil || amount > (source?.balance ?? 0))
                }
            }
            .task { await load() }
        }
    }

    private func load() async {
        guard let userId = appState.currentUserId else { return }
        accounts = (try? await SupabaseManager.shared.client
            .from("accounts")
            .select()
            .eq("user_id", value: userId)
            .order("created_at", ascending: true)
            .execute()
            .value) ?? []
        fromId = fromId ?? sources.first { $0.id == sourceAccountId }?.id ?? sources.first { $0.type.isReserve }?.id ?? sources.first?.id
        // Destino por defecto: la cuenta principal (la primera que no es
        // ahorro ni tarjeta).
        toId = toId ?? accounts.first { $0.id != fromId && !$0.type.isReserve && !$0.type.isLiability }?.id
            ?? destinations.first?.id
        if amountText.isEmpty, let source, SavingsAvailability.isDue(source) {
            amountText = NSDecimalNumber(decimal: source.balance).stringValue
        }
    }

    private func save() async {
        guard let userId = appState.currentUserId, let source, let destination else { return }
        isSaving = true
        defer { isSaving = false }
        do {
            try await AccountTransfers.transfer(amount: amount, from: source, to: destination, userId: userId)
            NotificationCenter.default.post(name: .recurringLoggedFromNotification, object: nil)
            onDone?()
            dismiss()
        } catch {
            errorMessage = L("No se pudo hacer la transferencia: %@", "\(error.localizedDescription)")
        }
    }
}

/// Ficha de una cuenta (Ajustes > Cuentas): saldo, fecha en que el dinero
/// queda libre (plazo fijo, ahorro navideño) y "Pasar a otra cuenta".
struct AccountDetailView: View {
    @EnvironmentObject private var appState: AppState
    let account: Account
    var onChange: (() -> Void)? = nil

    @State private var isLocked = false
    @State private var availableOn = SavingsAvailability.suggestedDate()
    @State private var isSaving = false
    @State private var message: String?
    @State private var showingTransfer = false
    /// Saldo mostrado (cambia al ajustarlo sin esperar a recargar Hoy).
    @State private var shownAmount: Decimal?
    @State private var isEditingBalance = false
    @State private var balanceText = ""
    @State private var balanceMessage: String?
    @Environment(\.dismiss) private var dismiss

    // Nombre y eliminar (1.0.8)
    @State private var shownName: String?
    @State private var isRenaming = false
    @State private var renameText = ""
    @State private var otherAccounts: [Account] = []
    @State private var movementCount = 0
    @State private var isShowingDeleteOptions = false
    @State private var isShowingLastAccountNotice = false
    @State private var isDeleting = false
    @State private var actionMessage: String?

    // Tipo e historial (1.1.3)
    @State private var shownType: AccountType?
    @State private var typeMessage: String?
    @State private var history: [FinanceTransaction] = []
    @State private var isLoadingHistory = true

    // Cuenta principal (1.1.2)
    @State private var isPrimary = false
    @State private var isSavingPrimary = false
    @State private var primaryMessage: String?

    private var name: String { shownName ?? account.name }

    var body: some View {
        Form {
            if account.type != .loan {
            Section {
                if isPrimary {
                    Label("Es tu cuenta principal", systemImage: "star.fill")
                        .foregroundStyle(MonAviBrand.primary)
                } else {
                    Button {
                        Task { await markAsPrimary() }
                    } label: {
                        Label(isSavingPrimary ? L("Guardando…") : L("Marcar como principal"), systemImage: "star")
                    }
                    .disabled(isSavingPrimary)
                }
                if let primaryMessage {
                    Text(primaryMessage).font(.footnote).foregroundStyle(MonAviBrand.alert)
                }
            } footer: {
                Text("La cuenta principal es la que más usas: ahí se anota lo que dices por voz, lo de Anotar rápido y los atajos, y de ahí sale el pago de tus tarjetas, a menos que elijas otra.")
            }
            }

            Section {
                if account.type.isLiability {
                    LabeledContent("Tipo", value: account.type.displayName)
                } else {
                    // Se puede cambiar entre los tipos de dinero propio (no a
                    // tarjeta ni préstamo, que llevan su deuda).
                    Picker("Tipo", selection: typeBinding) {
                        ForEach(Self.editableTypes) { type in
                            Text(type.displayName).tag(type)
                        }
                    }
                    if let typeMessage {
                        Text(typeMessage).font(.footnote).foregroundStyle(.secondary)
                    }
                }
                LabeledContent(account.type == .creditCard ? L("Debes") : L("Saldo"), value: (shownAmount ?? account.displayAmount).formatted(.currency(code: account.currency)))
                if isEditingBalance {
                    AmountField(placeholder: account.type == .creditCard ? L("Lo que debes hoy") : L("Saldo de hoy"), text: $balanceText)
                    Button(isSaving ? L("Guardando…") : L("Guardar saldo")) { Task { await saveBalance() } }
                        .disabled(isSaving || RecurringAmountParser.parse(balanceText) == nil)
                } else {
                    Button {
                        balanceText = DgiInvoiceLookupLogic.amountText(for: shownAmount ?? account.displayAmount)
                        balanceMessage = nil
                        isEditingBalance = true
                    } label: {
                        Label("Ajustar saldo", systemImage: "pencil")
                    }
                }
                if let balanceMessage {
                    Text(balanceMessage).font(.footnote).foregroundStyle(.secondary)
                }
                Button {
                    renameText = name
                    isRenaming = true
                } label: {
                    Label("Cambiar nombre", systemImage: "character.cursor.ibeam")
                }
            } footer: {
                Text(account.type == .creditCard
                     ? L("Escribe lo que debes según tu banco. No se anota como gasto ni como pago.")
                     : L("Escribe el saldo que ves en tu banco. No se anota como gasto ni como ingreso."))
            }

            if !account.type.isLiability {
                Section {
                    Toggle("El dinero está bloqueado hasta una fecha", isOn: $isLocked)
                    if isLocked {
                        DatePicker("Disponible desde", selection: $availableOn, displayedComponents: .date)
                    }
                    Button(isSaving ? L("Guardando…") : L("Guardar")) { Task { await saveAvailability() } }
                        .disabled(isSaving)
                    if let message {
                        Text(message).font(.footnote).foregroundStyle(.secondary)
                    }
                } header: {
                    Text("¿Cuándo está disponible?")
                } footer: {
                    Text("Para plazos fijos o ahorros que se liberan en una fecha (ej. diciembre). Ese día te preguntamos si ya está disponible y te ayudamos a pasarlo a otra cuenta. Si no tiene bloqueo, el dinero siempre está disponible.")
                }

                Section {
                    Button {
                        showingTransfer = true
                    } label: {
                        Label("Pasar a otra cuenta", systemImage: "arrow.left.arrow.right")
                    }
                    .disabled(account.balance <= 0)
                }
            }

            Section {
                if isLoadingHistory {
                    ProgressView()
                } else if history.isEmpty {
                    Text("Todavía no hay movimientos en esta cuenta.")
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(history) { transaction in
                        historyRow(transaction)
                    }
                }
            } header: {
                Text("Movimientos")
            } footer: {
                if history.count >= Self.historyLimit {
                    Text("Se muestran los últimos \(Self.historyLimit).")
                }
            }

            Section {
                Button(role: .destructive) {
                    if otherAccounts.isEmpty {
                        isShowingLastAccountNotice = true
                    } else {
                        isShowingDeleteOptions = true
                    }
                } label: {
                    Label(isDeleting ? L("Eliminando…") : L("Eliminar esta cuenta"), systemImage: "trash")
                }
                .disabled(isDeleting)
                if let actionMessage {
                    Text(actionMessage).font(.footnote).foregroundStyle(.secondary)
                }
            }
        }
        .navigationTitle(name)
        .onAppear { isPrimary = PrimaryAccount.id == account.id }
        .task { await loadDeleteContext() }
        .task { await loadHistory() }
        .alert("Cambiar nombre", isPresented: $isRenaming) {
            TextField("Nombre de la cuenta", text: $renameText)
            Button("Guardar") { Task { await rename() } }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Ponle el nombre que quieras, ej. \"Ahorro viaje\".")
        }
        .alert("No se puede eliminar", isPresented: $isShowingLastAccountNotice) {
            Button("OK", role: .cancel) {}
        } message: {
            Text("Necesitas al menos una cuenta en MonAvi. Crea otra antes de eliminar esta.")
        }
        .confirmationDialog("¿Eliminar \(name)?", isPresented: $isShowingDeleteOptions, titleVisibility: .visible) {
            if movementCount > 0 {
                ForEach(otherAccounts.prefix(4)) { other in
                    Button("Pasar movimientos a \(other.name) y eliminar") {
                        Task { await delete(moveTo: other.id) }
                    }
                }
            }
            Button(movementCount > 0 ? L("Eliminar con sus movimientos") : L("Eliminar"), role: .destructive) {
                Task { await delete(moveTo: nil) }
            }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text(deleteMessage)
        }
        .onAppear {
            if let date = SavingsAvailability.date(from: account.availableOn) {
                isLocked = true
                availableOn = date
            }
        }
        .sheet(isPresented: $showingTransfer) {
            AccountTransferView(sourceAccountId: account.id) { onChange?() }
        }
    }

    static let editableTypes: [AccountType] = [.checking, .savings, .cash, .investment, .other]
    static let historyLimit = 50

    private var typeBinding: Binding<AccountType> {
        Binding(
            get: { shownType ?? account.type },
            set: { newType in Task { await changeType(to: newType) } }
        )
    }

    private func historyRow(_ transaction: FinanceTransaction) -> some View {
        HStack(alignment: .top, spacing: 10) {
            Text(CategoryDisplay.emoji(for: transaction.category) ?? transaction.movementType.emoji)
            VStack(alignment: .leading, spacing: 2) {
                Text(transaction.description ?? CategoryDisplay.name(for: transaction.category).map { CategoryDisplay.label(for: $0) } ?? transaction.movementType.displayName)
                    .lineLimit(1)
                Text(transaction.occurredAt.formatted(Date.FormatStyle(date: .abbreviated, time: .shortened, locale: .monavi)))
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            Spacer()
            Text(transaction.amount, format: .appCurrency)
                .fontWeight(.semibold)
                .foregroundStyle(transaction.movementType.tintColor)
        }
    }

    private func loadHistory() async {
        defer { isLoadingHistory = false }
        history = (try? await SupabaseManager.shared.client
            .from("transactions")
            .select()
            .eq("account_id", value: account.id)
            .order("occurred_at", ascending: false)
            .limit(Self.historyLimit)
            .execute()
            .value) ?? []
    }

    private func changeType(to newType: AccountType) async {
        guard newType != (shownType ?? account.type) else { return }
        let previous = shownType
        shownType = newType
        do {
            try await SupabaseManager.shared.client
                .from("accounts").update(["type": newType.rawValue]).eq("id", value: account.id).execute()
            typeMessage = newType == .savings || newType == .investment
                ? L("Listo. Como es dinero apartado, no se suma a lo que tienes para gastar.")
                : L("Listo: tipo actualizado.")
            onChange?()
        } catch {
            shownType = previous
            typeMessage = L("No se pudo cambiar el tipo: %@", "\(error.localizedDescription)")
        }
    }

    private var deleteMessage: String {
        var parts: [String] = []
        if movementCount > 0 {
            parts.append(movementCount == 1 ? L("Tiene 1 movimiento. Puedes pasarlo a otra cuenta para no perder tu historial (el saldo de esa cuenta no cambia).") : L("Tiene %@ movimientos. Puedes pasarlos a otra cuenta para no perder tu historial (el saldo de esa cuenta no cambia).", "\(movementCount)"))
        }
        if !account.type.isLiability, account.balance != 0 {
            parts.append(L("Su saldo deja de contarse; si ese dinero sigue existiendo, pásalo antes con «Pasar a otra cuenta»."))
        }
        parts.append(L("Esto no se puede deshacer."))
        return parts.joined(separator: " ")
    }

    private struct DeleteParams: Encodable {
        let pAccountId: UUID
        let pMoveTo: UUID?
        enum CodingKeys: String, CodingKey {
            case pAccountId = "p_account_id"
            case pMoveTo = "p_move_to"
        }
    }

    private func markAsPrimary() async {
        isSavingPrimary = true
        primaryMessage = nil
        defer { isSavingPrimary = false }
        do {
            try await PrimaryAccount.set(account.id)
            isPrimary = true
            onChange?()
        } catch {
            primaryMessage = L("No se pudo marcar como principal. Revisa tu conexión e inténtalo de nuevo.")
        }
    }

    private func loadDeleteContext() async {
        guard let userId = appState.currentUserId else { return }
        let supabase = SupabaseManager.shared.client
        if let accounts: [Account] = try? await supabase
            .from("accounts").select().eq("user_id", value: userId).execute().value {
            otherAccounts = accounts.filter { $0.id != account.id }
        }
        if let response = try? await supabase
            .from("transactions").select("id", head: true, count: .exact)
            .eq("account_id", value: account.id).execute() {
            movementCount = response.count ?? 0
        }
    }

    private func rename() async {
        let trimmed = String(renameText.trimmingCharacters(in: .whitespacesAndNewlines).prefix(80))
        guard !trimmed.isEmpty, trimmed != name else { return }
        do {
            try await SupabaseManager.shared.client
                .from("accounts").update(["name": trimmed]).eq("id", value: account.id).execute()
            shownName = trimmed
            actionMessage = nil
            onChange?()
        } catch {
            actionMessage = L("No se pudo cambiar el nombre: %@", "\(error.localizedDescription)")
        }
    }

    private func delete(moveTo: UUID?) async {
        isDeleting = true
        defer { isDeleting = false }
        do {
            try await SupabaseManager.shared.client
                .rpc("delete_finance_account", params: DeleteParams(pAccountId: account.id, pMoveTo: moveTo))
                .execute()
            onChange?()
            dismiss()
        } catch {
            actionMessage = L("No se pudo eliminar: %@", "\(error.localizedDescription)")
        }
    }

    private func saveBalance() async {
        guard let entered = RecurringAmountParser.parse(balanceText) else { return }
        isSaving = true
        defer { isSaving = false }
        do {
            try await AccountBalanceAdjustment.save(entered: entered, account: account)
            shownAmount = account.type == .creditCard ? abs(entered) : entered
            isEditingBalance = false
            balanceMessage = L("Listo: saldo actualizado.")
            onChange?()
        } catch {
            balanceMessage = L("No se pudo guardar: %@", "\(error.localizedDescription)")
        }
    }

    private func saveAvailability() async {
        isSaving = true
        defer { isSaving = false }
        do {
            try await AccountTransfers.setAvailableOn(isLocked ? availableOn : nil, accountId: account.id)
            if isLocked, let label = SavingsAvailability.label(SavingsAvailability.string(from: availableOn)) {
                message = L("Listo: el %@ te preguntamos si ya está disponible.", "\(label)")
            } else {
                message = L("Listo: sin bloqueo, el dinero siempre está disponible.")
            }
            onChange?()
        } catch {
            message = L("No se pudo guardar: %@", "\(error.localizedDescription)")
        }
    }
}
