import Foundation

/// Un movimiento detectado en un aviso del banco que espera que el usuario
/// lo confirme ("Movimiento detectado… Toca para registrar"). Solo se
/// guardan los datos leidos, nunca el texto completo del aviso.
struct DetectedMovement: Codable, Identifiable, Hashable {
    let id: UUID
    var amount: Decimal
    var isIncome: Bool
    var counterpart: String?
    var last4: String?
    /// App o banco de donde vino el aviso, si el atajo lo manda (ej. su app de pagos).
    var source: String?
    let detectedAt: Date
    /// Ya habia un movimiento igual (mismo monto, pocos minutos antes).
    var possibleDuplicate: Bool
    /// Cuenta elegida en la automatizacion (ej. la de Apple Pay), si la hay.
    var accountId: UUID? = nil
    /// Comercio aliado donde se pago (para recordar escanear la factura).
    var partnerName: String? = nil
    /// Tarjeta de Wallet con la que se pagó (la variable «Tarjeta o pase»
    /// de la automatización), ej. "Tarjeta azul". 1.1.2.
    var cardName: String? = nil

    /// Con qué se recuerda la cuenta de esta tarjeta: los 4 dígitos (avisos
    /// del banco) o el nombre de la tarjeta de Wallet.
    var cardKey: String? { DetectedMovementStore.cardKey(last4: last4, cardName: cardName) }

    /// "•4021" o "Tarjeta azul", para mostrar.
    var cardLabel: String? {
        if let last4 { return "•\(last4)" }
        let name = cardName?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return name.isEmpty ? nil : name
    }

    /// "Café La Esquina", o "Compra" / "Dinero recibido" si el aviso no
    /// trae el nombre.
    var title: String {
        if let counterpart, !counterpart.isEmpty { return counterpart }
        return isIncome ? L("Dinero recibido") : L("Compra")
    }

    var signedAmount: Decimal { isIncome ? abs(amount) : -abs(amount) }

    var amountText: String {
        (isIncome ? "+" : "−") + abs(amount).formatted(.appCurrency)
    }

    /// "Pago detectado" / "Ingreso detectado".
    var notificationTitle: String { isIncome ? L("Ingreso detectado") : L("Pago detectado") }

    /// "Café La Esquina · $12.40 (•4021)".
    var notificationBody: String {
        var body = "\(title) · \(abs(amount).formatted(.appCurrency))"
        if let cardLabel { body += " (\(cardLabel))" }
        return body
    }

    /// Gasto chico (hasta $10): "gasto hormiga", poco a poco suma.
    var isSmallExpense: Bool { !isIncome && abs(amount) <= 10 }
}

/// Movimientos por confirmar, guardados en el dispositivo. Los escribe la
/// accion de Atajos (DetectBankMovementIntent), aunque la app este cerrada,
/// y los muestra Hoy.
@MainActor
final class DetectedMovementStore: ObservableObject {
    static let shared = DetectedMovementStore()

    private static let storageKey = "monavi.detectedMovements"
    private static let cardAccountsKey = "monavi.detectedMovements.cardAccounts"
    /// Nombre visible de cada tarjeta recordada (clave → "Tarjeta azul").
    private static let cardNamesKey = "monavi.detectedMovements.cardNames"
    /// Los que nadie confirmo en dos semanas se descartan solos.
    static let maxAge: TimeInterval = 14 * 24 * 3600
    static let maxCount = 50
    /// Dos avisos del mismo movimiento (la notificacion de la app y el SMS)
    /// llegan casi juntos: dentro de esta ventana, mismo monto, mismo tipo
    /// y misma tarjeta se cuentan como uno solo.
    static let sameAlertWindow: TimeInterval = 15 * 60

    @Published private(set) var pending: [DetectedMovement] = []

    private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        load()
    }

    func load() {
        guard let data = defaults.data(forKey: Self.storageKey),
              let decoded = try? JSONDecoder().decode([DetectedMovement].self, from: data) else {
            pending = []
            return
        }
        let cutoff = Date().addingTimeInterval(-Self.maxAge)
        pending = decoded.filter { $0.detectedAt > cutoff }.sorted { $0.detectedAt > $1.detectedAt }
    }

    func movement(id: UUID) -> DetectedMovement? {
        load()
        return pending.first { $0.id == id }
    }

    /// true si se agrego; false si ya habia uno igual por confirmar (el
    /// mismo movimiento avisado dos veces).
    @discardableResult
    func add(_ movement: DetectedMovement) -> Bool {
        load()
        let isRepeat = pending.contains {
            $0.amount == movement.amount && $0.isIncome == movement.isIncome
                && ($0.cardKey == nil || movement.cardKey == nil || $0.cardKey == movement.cardKey)
                && abs($0.detectedAt.timeIntervalSince(movement.detectedAt)) < Self.sameAlertWindow
        }
        guard !isRepeat else { return false }
        pending.insert(movement, at: 0)
        pending = Array(pending.prefix(Self.maxCount))
        save()
        return true
    }

    func remove(id: UUID) {
        load()
        pending.removeAll { $0.id == id }
        save()
    }

    private func save() {
        if let data = try? JSONEncoder().encode(pending) {
            defaults.set(data, forKey: Self.storageKey)
        }
        NotificationCenter.default.post(name: .detectedMovementsChanged, object: nil)
    }

    /// Al cerrar sesion: borra los movimientos por confirmar y lo que se
    /// recordo de cada tarjeta (pertenecen a la cuenta anterior).
    func clearAll() {
        pending = []
        defaults.removeObject(forKey: Self.storageKey)
        defaults.removeObject(forKey: Self.cardAccountsKey)
        defaults.removeObject(forKey: Self.cardNamesKey)
        NotificationCenter.default.post(name: .detectedMovementsChanged, object: nil)
    }

    // MARK: - Tarjeta → cuenta

    /// Los 4 dígitos tal cual (como antes); una tarjeta de Wallet, por su
    /// nombre sin mayúsculas ni tildes ("wallet:visa bac").
    nonisolated static func cardKey(last4: String?, cardName: String?) -> String? {
        if let last4, !last4.isEmpty { return last4 }
        let name = (cardName ?? "")
            .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: nil)
            .lowercased()
            .split(whereSeparator: \.isWhitespace)
            .joined(separator: " ")
        return name.isEmpty ? nil : "wallet:" + name
    }

    /// La cuenta enlazada a esa tarjeta (la que eligió la última vez).
    func accountId(forCard key: String?) -> UUID? {
        guard let key else { return nil }
        let map = defaults.dictionary(forKey: Self.cardAccountsKey) as? [String: String] ?? [:]
        return map[key].flatMap(UUID.init(uuidString:))
    }

    func remember(card key: String?, label: String?, accountId: UUID) {
        guard let key else { return }
        var map = defaults.dictionary(forKey: Self.cardAccountsKey) as? [String: String] ?? [:]
        map[key] = accountId.uuidString
        defaults.set(map, forKey: Self.cardAccountsKey)
        if let label, !label.isEmpty {
            var names = defaults.dictionary(forKey: Self.cardNamesKey) as? [String: String] ?? [:]
            names[key] = label
            defaults.set(names, forKey: Self.cardNamesKey)
        }
        objectWillChange.send()
    }

    func forget(card key: String) {
        var map = defaults.dictionary(forKey: Self.cardAccountsKey) as? [String: String] ?? [:]
        map[key] = nil
        defaults.set(map, forKey: Self.cardAccountsKey)
        var names = defaults.dictionary(forKey: Self.cardNamesKey) as? [String: String] ?? [:]
        names[key] = nil
        defaults.set(names, forKey: Self.cardNamesKey)
        objectWillChange.send()
    }

    struct CardLink: Identifiable, Hashable {
        let key: String
        let label: String
        let accountId: UUID
        var id: String { key }
    }

    /// Las tarjetas enlazadas, para verlas y cambiarlas en Ajustes.
    var cardLinks: [CardLink] {
        let map = defaults.dictionary(forKey: Self.cardAccountsKey) as? [String: String] ?? [:]
        let names = defaults.dictionary(forKey: Self.cardNamesKey) as? [String: String] ?? [:]
        return map.compactMap { key, value in
            guard let id = UUID(uuidString: value) else { return nil }
            let label = names[key] ?? (key.hasPrefix("wallet:") ? String(key.dropFirst(7)).capitalized : "•\(key)")
            return CardLink(key: key, label: label, accountId: id)
        }
        .sorted { $0.label.localizedCaseInsensitiveCompare($1.label) == .orderedAscending }
    }
}

extension Notification.Name {
    /// Cambio la lista de movimientos por confirmar (nuevo, registrado o
    /// descartado): Hoy se actualiza.
    static let detectedMovementsChanged = Notification.Name("MonAviDetectedMovementsChanged")
}
