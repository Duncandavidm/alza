import Foundation
import WatchConnectivity

/// Manda los gastos al iPhone (WatchBridge en la app), que los guarda con
/// su sesión. Si el iPhone no está cerca, el gasto queda en cola y se anota
/// solo cuando vuelva a estar cerca.
@MainActor
final class PhoneConnector: NSObject, ObservableObject {
    static let shared = PhoneConnector()

    /// Moneda de la persona (la manda el iPhone).
    @Published private(set) var currency = "USD"

    enum Outcome: Equatable {
        case saved(String)
        case queued
        case failed(String)
    }

    func activate() {
        guard WCSession.isSupported() else { return }
        WCSession.default.delegate = self
        WCSession.default.activate()
        apply(WCSession.default.receivedApplicationContext)
    }

    private func apply(_ context: [String: Any]) {
        if let code = context["currency"] as? String, !code.isEmpty {
            currency = code
        }
    }

    func sendExpense(amount: Decimal, category: String, note: String?) async -> Outcome {
        var payload: [String: Any] = [
            "kind": "expense",
            "id": UUID().uuidString,
            "amount": NSDecimalNumber(decimal: amount).stringValue,
            "category": category,
            "date": Date().timeIntervalSince1970,
        ]
        if let note, !note.isEmpty { payload["note"] = note }

        let session = WCSession.default
        guard session.activationState == .activated else {
            session.transferUserInfo(payload)
            return .queued
        }
        guard session.isReachable else {
            session.transferUserInfo(payload)
            return .queued
        }
        do {
            let reply: [String: Any] = try await withCheckedThrowingContinuation { continuation in
                session.sendMessage(payload, replyHandler: { reply in
                    continuation.resume(returning: reply)
                }, errorHandler: { error in
                    continuation.resume(throwing: error)
                })
            }
            let message = reply["message"] as? String ?? ""
            return (reply["ok"] as? Bool == true) ? .saved(message) : .failed(message)
        } catch {
            // Sin respuesta: queda en cola (el iPhone ignora el repetido).
            session.transferUserInfo(payload)
            return .queued
        }
    }
}

extension PhoneConnector: WCSessionDelegate {
    nonisolated func session(_ session: WCSession, activationDidCompleteWith activationState: WCSessionActivationState, error: Error?) {
        let context = session.receivedApplicationContext
        Task { @MainActor in PhoneConnector.shared.apply(context) }
    }

    nonisolated func session(_ session: WCSession, didReceiveApplicationContext applicationContext: [String: Any]) {
        Task { @MainActor in PhoneConnector.shared.apply(applicationContext) }
    }
}
