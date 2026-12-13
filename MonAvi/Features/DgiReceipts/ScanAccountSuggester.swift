import Foundation

/// Cuenta que se sugiere al confirmar una factura escaneada. La factura de
/// la DGI dice la forma de pago ("Tarjeta Crédito", "Tarjeta Débito",
/// "Efectivo", "ACH"...): si es una sola y la persona tiene una cuenta de
/// ese tipo, se sugiere esa; si no (pago mixto, sin forma de pago o sin
/// cuenta de ese tipo), la principal. Siempre se puede cambiar.
enum ScanAccountSuggester {
    /// Cuentas que se ofrecen para un gasto: todas menos préstamos (la
    /// tarjeta de crédito sí). La principal primero.
    static func options(from accounts: [Account], primaryId: UUID?) -> [Account] {
        let list = accounts.filter { $0.type != .loan }
        guard let primaryId, let index = list.firstIndex(where: { $0.id == primaryId }) else { return list }
        var result = list
        result.insert(result.remove(at: index), at: 0)
        return result
    }

    /// Tipo de cuenta que corresponde a la forma de pago, o nil si no se
    /// puede saber (vacía, mixta o desconocida).
    static func accountType(forPaymentMethods methods: [String]) -> AccountType? {
        let types = Set(methods.compactMap { accountType(forPaymentMethod: $0) })
        let unknown = methods.contains { accountType(forPaymentMethod: $0) == nil }
        guard types.count == 1, !unknown else { return nil }
        return types.first
    }

    static func accountType(forPaymentMethod method: String) -> AccountType? {
        let text = method.folding(options: [.caseInsensitive, .diacriticInsensitive], locale: Locale(identifier: "es"))
            .lowercased()
        if text.contains("tarjeta") && text.contains("credito") { return .creditCard }
        if text.contains("debito") || text.contains("clave") || text.contains("ach") || text.contains("transferencia") {
            return .checking
        }
        if text.contains("efectivo") { return .cash }
        return nil
    }

    /// La cuenta a marcar. `options` ya viene sin préstamos y con la
    /// principal primero.
    static func suggestedAccount(paymentMethods: [String], options: [Account], primaryId: UUID?) -> Account? {
        let primary = options.first { $0.id == primaryId }
        if let type = accountType(forPaymentMethods: paymentMethods) {
            if let primary, primary.type == type { return primary }
            if let match = options.first(where: { $0.type == type }) { return match }
        }
        return primary
            ?? options.first { !$0.type.isReserve && !$0.type.isLiability }
            ?? options.first
    }
}
