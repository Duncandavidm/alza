import Foundation
import Supabase
import WatchConnectivity

/// El iPhone recibe los gastos que se anotan en el Apple Watch (MonAviWatch)
/// y los guarda igual que «Anotar gasto rápido»: en la primera cuenta de uso
/// diario, con la sesión del iPhone (el reloj nunca toca la base).
/// - sendMessage: el reloj espera la respuesta ("Anotado: ...").
/// - transferUserInfo: si el iPhone no estaba cerca, llega después; el id
///   de cada gasto evita anotarlo dos veces.
final class WatchBridge: NSObject, WCSessionDelegate {
    static let shared = WatchBridge()

    private static let processedKey = "monavi.watch.processedIds"

    func activate() {
        guard WCSession.isSupported() else { return }
        WCSession.default.delegate = self
        WCSession.default.activate()
    }

    /// Moneda y categorías para el reloj (se actualiza al activar).
    private func publishContext(_ session: WCSession) {
        guard session.activationState == .activated, session.isPaired, session.isWatchAppInstalled else { return }
        try? session.updateApplicationContext(["currency": AppCountry.current.currencyCode])
    }

    // MARK: - WCSessionDelegate

    func session(_ session: WCSession, activationDidCompleteWith activationState: WCSessionActivationState, error: Error?) {
        publishContext(session)
    }

    func sessionDidBecomeInactive(_ session: WCSession) {}

    func sessionDidDeactivate(_ session: WCSession) {
        // Cambio de reloj: se vuelve a activar para el nuevo.
        session.activate()
    }

    func sessionWatchStateDidChange(_ session: WCSession) {
        publishContext(session)
    }

    func session(_ session: WCSession, didReceiveMessage message: [String: Any], replyHandler: @escaping ([String: Any]) -> Void) {
        let payload = WatchExpensePayload(message)
        Task { @MainActor in
            replyHandler(await Self.save(payload))
        }
    }

    func session(_ session: WCSession, didReceiveUserInfo userInfo: [String: Any] = [:]) {
        let payload = WatchExpensePayload(userInfo)
        Task { @MainActor in
            _ = await Self.save(payload)
        }
    }

    // MARK: - Guardar

    @MainActor
    private static func save(_ payload: WatchExpensePayload?) async -> [String: Any] {
        guard let payload else {
            return ["ok": false, "message": L("No se pudo leer el gasto. Intenta de nuevo.")]
        }
        let defaults = UserDefaults.standard
        var processed = defaults.stringArray(forKey: processedKey) ?? []
        if processed.contains(payload.id) {
            return ["ok": true, "message": L("Ya estaba anotado.")]
        }

        let supabase = SupabaseManager.shared.client
        guard let session = try? await supabase.auth.session else {
            return ["ok": false, "message": L("Abre MonAvi en tu iPhone e inicia sesión primero.")]
        }
        let userId = session.user.id

        struct Row: Decodable { let id: UUID; let type: String }
        let rows: [Row] = (try? await supabase
            .from("accounts")
            .select("id, type")
            .eq("user_id", value: userId)
            .order("created_at", ascending: true)
            .execute()
            .value) ?? []
        // La cuenta principal (1.1.2) si no es un préstamo; si no, la primera del día a día.
        let primary = rows.first { $0.id == PrimaryAccount.id && $0.type != "loan" }
        let everyday = rows.first { !["credit_card", "loan", "savings", "investment"].contains($0.type) }
        guard let accountId = (primary ?? everyday ?? rows.first)?.id else {
            return ["ok": false, "message": L("Crea una cuenta en MonAvi antes de anotar desde el reloj.")]
        }

        do {
            _ = try await TransactionsRepository.shared.add(
                NewTransaction(
                    userId: userId,
                    accountId: accountId,
                    amount: MovementType.gasto.signedAmount(from: payload.amount),
                    movementType: .gasto,
                    category: payload.category,
                    description: payload.note,
                    occurredAt: payload.date
                )
            )
        } catch {
            return ["ok": false, "message": L("No se pudo anotar. Revisa la conexión de tu iPhone.")]
        }

        processed.append(payload.id)
        defaults.set(Array(processed.suffix(100)), forKey: processedKey)

        let label = TransactionCategory(rawValue: payload.category ?? "").map { "\($0.emoji) \($0.displayName)" } ?? L("Gasto")
        return ["ok": true, "message": L("Anotado: %@ en %@.", payload.amount.formatted(.appCurrency), label)]
    }
}

/// Lo que manda el reloj (ver MonAviWatch/PhoneConnector.swift).
struct WatchExpensePayload {
    let id: String
    let amount: Decimal
    let category: String?
    let note: String?
    let date: Date

    init?(_ dictionary: [String: Any]) {
        guard dictionary["kind"] as? String == "expense",
              let id = dictionary["id"] as? String,
              let amountText = dictionary["amount"] as? String,
              let amount = Decimal(string: amountText, locale: Locale(identifier: "en_US_POSIX")),
              amount > 0
        else { return nil }
        self.id = id
        self.amount = amount
        let category = (dictionary["category"] as? String)?.trimmingCharacters(in: .whitespaces)
        self.category = (category?.isEmpty == false) ? category : nil
        let note = (dictionary["note"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
        self.note = (note?.isEmpty == false) ? note : nil
        if let seconds = dictionary["date"] as? Double {
            // Un gasto que llega tarde (iPhone lejos) conserva su hora.
            self.date = min(Date(timeIntervalSince1970: seconds), Date())
        } else {
            self.date = Date()
        }
    }
}
