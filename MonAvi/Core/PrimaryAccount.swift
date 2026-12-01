import Foundation
import Supabase

extension Notification.Name {
    /// Cambió la cuenta principal: Hoy reordena «Tus cuentas».
    static let primaryAccountChanged = Notification.Name("monavi.primaryAccountChanged")
}

/// Cuenta principal (1.1.2): la que la persona más usa. Se guarda en el
/// perfil (profiles.primary_account_id, 0107) y aquí en caché para leerla
/// al instante (voz, Anotar rápido, Atajos, avisos del banco, pagar tarjeta).
enum PrimaryAccount {
    private static let key = "monavi.primaryAccountId"

    static var id: UUID? {
        UserDefaults.standard.string(forKey: key).flatMap(UUID.init(uuidString:))
    }

    /// La guarda en caché (la del servidor manda al abrir la app).
    static func cache(_ id: UUID?) {
        if let id {
            UserDefaults.standard.set(id.uuidString, forKey: key)
        } else {
            UserDefaults.standard.removeObject(forKey: key)
        }
        NotificationCenter.default.post(name: .primaryAccountChanged, object: nil)
    }

    /// La marca como principal en el servidor y en caché. En el hilo
    /// principal: el aviso de cambio refresca vistas.
    @MainActor
    static func set(_ id: UUID?) async throws {
        struct Params: Encodable {
            let pAccountId: UUID?
            enum CodingKeys: String, CodingKey { case pAccountId = "p_account_id" }
        }
        _ = try await SupabaseManager.shared.client
            .rpc("set_primary_account", params: Params(pAccountId: id))
            .execute()
        cache(id)
    }

    /// La cuenta a usar por defecto: la principal si sigue en la lista; si
    /// no, la primera del día a día (ni ahorros ni tarjetas); si no, la
    /// primera que haya.
    static func defaultAccount(in accounts: [Account]) -> Account? {
        if let id, let primary = accounts.first(where: { $0.id == id }) {
            return primary
        }
        return accounts.first { !$0.type.isReserve && !$0.type.isLiability } ?? accounts.first
    }

    /// Igual, pero un ingreso nunca va a una tarjeta ni a un préstamo, y un
    /// gasto nunca a un préstamo: si la principal es de ese tipo, se usa la
    /// primera del día a día.
    static func defaultAccount(in accounts: [Account], isInflow: Bool) -> Account? {
        let eligible = accounts.filter { isInflow ? !$0.type.isLiability : $0.type != .loan }
        return defaultAccount(in: eligible) ?? defaultAccount(in: accounts)
    }

    /// Principal primero; las demás en su orden.
    static func sorted(_ accounts: [Account]) -> [Account] {
        guard let id, let index = accounts.firstIndex(where: { $0.id == id }) else { return accounts }
        var result = accounts
        let primary = result.remove(at: index)
        result.insert(primary, at: 0)
        return result
    }
}
