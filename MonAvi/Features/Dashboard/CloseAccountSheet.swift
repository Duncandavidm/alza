import SwiftUI
import Supabase

/// Por qué se cierra una cuenta (0119, `accounts.closed_reason`).
enum AccountCloseReason: String, CaseIterable, Identifiable {
    case unused
    case purposeDone = "purpose_done"
    case notNeeded = "not_needed"
    case other

    var id: String { rawValue }

    var title: String {
        switch self {
        case .unused: return L("Ya no la uso")
        case .purposeDone: return L("Cumplió su propósito")
        case .notNeeded: return L("No era necesaria")
        case .other: return L("Otra razón")
        }
    }
}

/// Cuentas puras del cierre (CloseAccountTests).
enum CloseAccountLogic {
    /// Tarjetas y préstamos solo se cierran sin deuda.
    static func isBlockedByDebt(_ account: Account) -> Bool {
        account.type.isLiability && account.balance != 0
    }

    /// Hay dinero que pasar a otra cuenta.
    static func hasMoneyToMove(_ account: Account) -> Bool {
        !account.type.isLiability && account.balance > 0
    }

    /// Después de pasar todo un ahorro, ¿preguntar si se cierra?
    static func shouldOfferClose(after amount: Decimal, from source: Account) -> Bool {
        (source.type.isReserve || source.availableOn != nil) && source.balance - amount <= 0
    }

    /// Cuenta que recibe el dinero y lo que dependía de la cerrada: la
    /// principal si es otra; si no, la primera del día a día.
    static func defaultDestination(for account: Account, in others: [Account], primaryId: UUID?) -> Account? {
        let candidates = others.filter { $0.id != account.id && !$0.type.isLiability }
        if let primary = candidates.first(where: { $0.id == primaryId }) { return primary }
        return candidates.first { !$0.type.isReserve } ?? candidates.first ?? others.first { $0.id != account.id }
    }
}

/// «Cerrar cuenta»: pregunta a dónde pasa el dinero y por qué se cierra.
/// La cuenta deja de verse pero su historial se queda.
struct CloseAccountSheet: View {
    @EnvironmentObject private var appState: AppState
    @Environment(\.dismiss) private var dismiss
    let accountId: UUID
    /// Destino ya elegido (al venir de «Pasar a otra cuenta»).
    var presetDestinationId: UUID? = nil
    var onClosed: () -> Void = {}

    @State private var account: Account?
    @State private var others: [Account] = []
    @State private var destinationId: UUID?
    @State private var noLongerHaveMoney = false
    @State private var reason: AccountCloseReason?
    @State private var note = ""
    @State private var isLoading = true
    @State private var isClosing = false
    @State private var errorMessage: String?

    private var destination: Account? { others.first { $0.id == destinationId } }
    private var destinations: [Account] { others.filter { !$0.type.isLiability } }

    var body: some View {
        NavigationStack {
            Form {
                if isLoading {
                    ProgressView()
                } else if let account {
                    content(account)
                } else {
                    Text("No encontramos esta cuenta.")
                        .foregroundStyle(.secondary)
                }
            }
            .navigationTitle("Cerrar cuenta")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancelar") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(isClosing ? L("Cerrando…") : L("Cerrar")) { Task { await close() } }
                        .disabled(!canClose)
                }
            }
            .task { await load() }
        }
        .interactiveDismissDisabled(isClosing)
    }

    @ViewBuilder
    private func content(_ account: Account) -> some View {
        if destinations.isEmpty {
            Section {
                Text("Necesitas al menos otra cuenta en MonAvi. Crea otra antes de cerrar esta.")
                    .foregroundStyle(.secondary)
            }
        } else if CloseAccountLogic.isBlockedByDebt(account) {
            Section {
                Text(L("Todavía debes %@ en %@. Págala antes de cerrarla.", account.displayAmount.formatted(.currency(code: account.currency)), account.name))
                    .foregroundStyle(MonAviBrand.alert)
            }
        } else {
            Section {
                Picker(CloseAccountLogic.hasMoneyToMove(account) && !noLongerHaveMoney ? L("Pasar el dinero a") : L("Pasar lo de esta cuenta a"), selection: $destinationId) {
                    ForEach(destinations) { other in
                        Text(other.name).tag(Optional(other.id))
                    }
                }
                if CloseAccountLogic.hasMoneyToMove(account) {
                    Toggle("Ya no tengo ese dinero", isOn: $noLongerHaveMoney)
                }
            } header: {
                if CloseAccountLogic.hasMoneyToMove(account) {
                    Text(L("Tiene %@. ¿A dónde pasa?", account.balance.formatted(.currency(code: account.currency))))
                }
            } footer: {
                Text(moneyFooter(account))
            }

            Section {
                Picker("Razón", selection: $reason) {
                    ForEach(AccountCloseReason.allCases) { option in
                        Text(option.title).tag(Optional(option))
                    }
                }
                .pickerStyle(.inline)
                .labelsHidden()
                if reason == .other {
                    TextField("Cuéntanos la razón (opcional)", text: $note, axis: .vertical)
                        .lineLimit(1...3)
                }
            } header: {
                Text("¿Por qué la cierras?")
            } footer: {
                Text("Sus movimientos se quedan en tu historial y tus resúmenes no cambian.")
            }

            if let errorMessage {
                Text(errorMessage).foregroundStyle(MonAviBrand.alert)
            }
        }
    }

    private func moneyFooter(_ account: Account) -> String {
        let name = destination?.name ?? L("la otra cuenta")
        if CloseAccountLogic.hasMoneyToMove(account) && !noLongerHaveMoney {
            return L("Se pasa como transferencia: no cuenta como gasto ni como ingreso. Sus pagos fijos y metas también pasan a %@.", name)
        }
        if CloseAccountLogic.hasMoneyToMove(account) {
            return L("Queda en $0 sin anotarse como gasto. Sus pagos fijos y metas pasan a %@.", name)
        }
        return L("Sus pagos fijos y metas pasan a %@.", name)
    }

    private var canClose: Bool {
        guard let account, !isClosing, reason != nil, destination != nil else { return false }
        return !CloseAccountLogic.isBlockedByDebt(account)
    }

    private func load() async {
        defer { isLoading = false }
        guard let userId = appState.currentUserId else { return }
        let accounts: [Account] = (try? await SupabaseManager.shared.client
            .from("accounts")
            .select()
            .eq("user_id", value: userId)
            .order("created_at", ascending: true)
            .execute()
            .value) ?? []
        account = accounts.first { $0.id == accountId }
        others = accounts.filter { $0.id != accountId }
        guard let account else { return }
        destinationId = destinations.first { $0.id == presetDestinationId }?.id
            ?? CloseAccountLogic.defaultDestination(for: account, in: others, primaryId: PrimaryAccount.id)?.id
    }

    private struct Params: Encodable {
        let pAccountId: UUID
        let pMoveTo: UUID
        let pReason: String
        let pNote: String?
        let pClearBalance: Bool
        enum CodingKeys: String, CodingKey {
            case pAccountId = "p_account_id"
            case pMoveTo = "p_move_to"
            case pReason = "p_reason"
            case pNote = "p_note"
            case pClearBalance = "p_clear_balance"
        }
    }

    private func close() async {
        guard let account, let destination, let reason, let userId = appState.currentUserId else { return }
        isClosing = true
        errorMessage = nil
        defer { isClosing = false }
        do {
            if CloseAccountLogic.hasMoneyToMove(account) && !noLongerHaveMoney {
                try await AccountTransfers.transfer(amount: account.balance, from: account, to: destination, userId: userId)
            }
            let trimmedNote = note.trimmingCharacters(in: .whitespacesAndNewlines)
            _ = try await SupabaseManager.shared.client
                .rpc("close_finance_account", params: Params(
                    pAccountId: account.id,
                    pMoveTo: destination.id,
                    pReason: reason.rawValue,
                    pNote: reason == .other && !trimmedNote.isEmpty ? trimmedNote : nil,
                    // Saldo negativo, o «Ya no tengo ese dinero»: queda en $0.
                    pClearBalance: noLongerHaveMoney || account.balance < 0
                ))
                .execute()
            if PrimaryAccount.id == account.id {
                PrimaryAccount.cache(destination.id)
            }
            NotificationManager.removeSavingsAvailability(accountId: account.id)
            NotificationCenter.default.post(name: .recurringLoggedFromNotification, object: nil)
            if reason == .purposeDone {
                CelebrationCenter.shared.celebrate(CelebrationEvent(
                    emoji: "🎯",
                    title: L("¡Cumpliste el propósito de %@!", account.name),
                    message: L("Cerraste la cuenta y su historial se queda en MonAvi. ¡Vamos por la siguiente meta!")
                ))
            }
            onClosed()
            dismiss()
        } catch {
            errorMessage = L("No se pudo cerrar la cuenta: %@", error.localizedDescription)
        }
    }
}
