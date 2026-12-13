import Foundation

/// Cada cuanto se renueva un descuento de aliado (`per_user_period`,
/// migracion 0067). "semana" va de lunes a domingo, en hora de Panama.
enum BenefitPeriod: String, Codable, Hashable {
    case dia
    case semana
    case mes
    case siempre

    /// Tolerante: un valor desconocido cae en `.semana` (el de por defecto).
    init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        let raw = (try? container.decode(String.self)) ?? ""
        self = BenefitPeriod(rawValue: raw.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()) ?? .semana
    }

    /// "por semana", "por día", "por mes", "en total".
    var label: String {
        switch self {
        case .dia: return L("por día")
        case .semana: return L("por semana")
        case .mes: return L("por mes")
        case .siempre: return L("en total")
        }
    }
}

/// Un descuento de aliado tal como lo devuelve `my_benefits()` (0067): el
/// producto con su comercio, cuantas veces ya lo uso esta persona en el
/// periodo, cuando vuelve a estar disponible y el codigo vigente (si ya
/// genero uno en los ultimos 15 minutos).
struct BenefitEntry: Decodable, Identifiable, Hashable {
    var item: RewardItem
    var usesInPeriod: Int
    var availableAgainAt: Date?
    var usedUp: Bool
    var activeRedemption: RewardRedemption?

    var id: UUID { item.id }

    enum CodingKeys: String, CodingKey {
        case item
        case usesInPeriod = "uses_in_period"
        case availableAgainAt = "available_again_at"
        case usedUp = "used_up"
        case activeRedemption = "active_redemption"
    }

    init(
        item: RewardItem,
        usesInPeriod: Int = 0,
        availableAgainAt: Date? = nil,
        usedUp: Bool = false,
        activeRedemption: RewardRedemption? = nil
    ) {
        self.item = item
        self.usesInPeriod = usesInPeriod
        self.availableAgainAt = availableAgainAt
        self.usedUp = usedUp
        self.activeRedemption = activeRedemption
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        item = try container.decode(RewardItem.self, forKey: .item)
        usesInPeriod = (try? container.decodeIfPresent(Int.self, forKey: .usesInPeriod)) ?? 0
        availableAgainAt = try? container.decodeIfPresent(Date.self, forKey: .availableAgainAt)
        usedUp = (try? container.decodeIfPresent(Bool.self, forKey: .usedUp)) ?? false
        // El codigo vigente viene sin embeds: se le pega el producto.
        if var redemption = try? container.decodeIfPresent(RewardRedemption.self, forKey: .activeRedemption) {
            redemption.item = item
            redemption.merchant = item.merchant
            activeRedemption = redemption
        } else {
            activeRedemption = nil
        }
    }
}

/// Respuesta de `my_benefits()`. Desde 0117 los descuentos se abren con
/// las dos cosas: plan pagado y al menos una factura escaneada (`active`).
/// `unlocked` sigue siendo "ya escaneó una factura" para las versiones
/// viejas de la app.
struct BenefitsResponse: Decodable, Hashable {
    var unlocked: Bool
    var benefits: [BenefitEntry]
    /// Plan pagado + factura escaneada (0117). nil con un servidor viejo.
    var active: Bool?
    /// Ya escaneó, pero sigue en la prueba gratis (o sin plan pagado).
    var needsPaidPlan: Bool = false
    /// Cuándo termina la prueba gratis (empieza el plan pagado).
    var trialEndsAt: Date?
    /// Se desbloquearon y la app aún no lo celebra.
    var celebrate: Bool = false
    /// "receipt" (escaneó con el plan pagado), "plan" (empezó el plan ya con
    /// factura) o "existing" (los tenía antes de 1.1.7).
    var unlockVia: String?

    static let empty = BenefitsResponse(unlocked: false, benefits: [])

    /// Los descuentos se pueden usar.
    var isOpen: Bool { active ?? unlocked }

    init(unlocked: Bool, benefits: [BenefitEntry], active: Bool? = nil, needsPaidPlan: Bool = false,
         trialEndsAt: Date? = nil, celebrate: Bool = false, unlockVia: String? = nil) {
        self.unlocked = unlocked
        self.benefits = benefits
        self.active = active
        self.needsPaidPlan = needsPaidPlan
        self.trialEndsAt = trialEndsAt
        self.celebrate = celebrate
        self.unlockVia = unlockVia
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        unlocked = (try? container.decodeIfPresent(Bool.self, forKey: .unlocked)) ?? false
        benefits = (try? container.decodeIfPresent([BenefitEntry].self, forKey: .benefits)) ?? []
        active = try? container.decodeIfPresent(Bool.self, forKey: .active)
        needsPaidPlan = (try? container.decodeIfPresent(Bool.self, forKey: .needsPaidPlan)) ?? false
        trialEndsAt = try? container.decodeIfPresent(Date.self, forKey: .trialEndsAt)
        celebrate = (try? container.decodeIfPresent(Bool.self, forKey: .celebrate)) ?? false
        unlockVia = try? container.decodeIfPresent(String.self, forKey: .unlockVia)
    }

    enum CodingKeys: String, CodingKey {
        case unlocked
        case benefits
        case active
        case needsPaidPlan = "needs_paid_plan"
        case trialEndsAt = "trial_ends_at"
        case celebrate
        case unlockVia = "unlock_via"
    }
}

/// Que puede hacer la persona con un descuento ahora mismo.
enum BenefitState: Equatable {
    /// Aun no escanea su primera factura.
    case locked
    /// Ya escaneó; se abre cuando empiece su plan pagado («🔒 Pronto»).
    case pendingPlan
    /// Ya genero un codigo que sigue vigente.
    case active(RewardRedemption)
    /// Lo puede usar.
    case available
    /// Ya lo uso en este periodo; vuelve a estar disponible en esa fecha.
    case cooldown(Date)
    /// Era de una sola vez y ya lo uso.
    case usedUp
}

/// Logica pura de los descuentos (sin red ni UI) para probarla aparte.
enum BenefitsMath {
    /// Vigencia del codigo de un descuento (lo fija `use_benefit`).
    static let codeLifetime: TimeInterval = 15 * 60

    static func state(of entry: BenefitEntry, unlocked: Bool, waitingForPlan: Bool = false, now: Date = Date()) -> BenefitState {
        guard unlocked else { return waitingForPlan ? .pendingPlan : .locked }
        if let redemption = entry.activeRedemption, redemption.isUsable(now: now) {
            return .active(redemption)
        }
        if entry.usedUp { return .usedUp }
        if let again = entry.availableAgainAt, again > now { return .cooldown(again) }
        return .available
    }

    /// "1 vez por semana", "2 veces por mes", "1 vez en total".
    static func limitText(limit: Int?, period: BenefitPeriod?) -> String {
        let times = max(1, limit ?? 1)
        return "\(times) \(times == 1 ? "vez" : "veces") \((period ?? .semana).label)"
    }

    /// "Disponible de nuevo el lun 23 nov".
    static func availableAgainText(_ date: Date, calendar: Calendar = .current) -> String {
        let style = Date.FormatStyle(locale: .monavi, calendar: calendar, timeZone: calendar.timeZone)
            .weekday(.abbreviated).day().month(.abbreviated)
        let day = date.formatted(style)
        return L("Disponible de nuevo el %@", "\(day)")
    }

    /// Cuenta regresiva del codigo: "14:32" (minutos:segundos), o nil si
    /// ya vencio.
    static func countdownText(until expiresAt: Date, now: Date = Date()) -> String? {
        let remaining = Int(expiresAt.timeIntervalSince(now).rounded(.down))
        guard remaining > 0 else { return nil }
        return String(format: "%d:%02d", remaining / 60, remaining % 60)
    }

    /// El descuento mas alto en % para el aviso de desbloqueo ("hasta 20%"),
    /// o nil si no hay descuentos en %.
    static func bestPercentText(_ entries: [BenefitEntry]) -> String? {
        let percents = entries.compactMap { entry -> Int? in
            guard entry.item.kind == .porcentaje else { return nil }
            return RewardsMath.leadingNumber(in: entry.item.name)
        }
        guard let best = percents.max(), best > 0 else { return nil }
        return "hasta \(best)%"
    }

    /// «¡Desbloqueaste tus beneficios!» (o «¡Empezó tu plan y…!» si se
    /// abrieron al empezar el plan pagado) con el mejor descuento.
    static func celebrationTitle(unlockVia: String?) -> String {
        unlockVia == "plan" ? L("¡Empezó tu plan y desbloqueaste tus beneficios!") : L("¡Desbloqueaste tus beneficios!")
    }

    static func celebrationMessage(_ entries: [BenefitEntry]) -> String {
        if let best = bestPercentText(entries) {
            return L("Ya tienes descuentos de %@ en comercios aliados. Los usas en caja desde Premios.", best)
        }
        return L("Ya tienes descuentos en comercios aliados. Los usas en caja desde Premios.")
    }

    /// Título de la tarjeta de Premios mientras espera el plan pagado.
    static func almostReadyTitle(_ entries: [BenefitEntry]) -> String {
        if let best = bestPercentText(entries) {
            return L("Tus descuentos de %@ ya casi están listos", best)
        }
        return L("Tus descuentos ya casi están listos")
    }

    /// Titulo del dialogo antes de generar el codigo.
    static func confirmationTitle(for item: RewardItem) -> String {
        L("¿Usar %@ en %@ ahora?", "\(item.name)", "\(item.merchantName)")
    }
}

extension RewardsMath {
    /// "Mis canjes" sin los codigos de descuento que vencieron sin usarse
    /// (duran 15 minutos: llenarian el historial de "Vencido").
    static func historyRows(_ rows: [RewardRedemption], now: Date = Date()) -> [RewardRedemption] {
        rows.filter { !($0.isBenefit && $0.effectiveStatus(now: now) == .vencido) }
    }

    /// "20% de descuento" -> 20. nil si el texto no empieza con un numero.
    static func leadingNumber(in text: String) -> Int? {
        let digits = text.trimmingCharacters(in: .whitespaces).prefix { $0.isNumber }
        return digits.isEmpty ? nil : Int(digits)
    }
}

/// Categoria de comercio que se administra en el panel (`merchant_categories`,
/// migracion 0068): nombre, emoji y orden.
struct MerchantCategory: Decodable, Hashable {
    var name: String
    var emoji: String?
    var sortOrder: Int

    enum CodingKeys: String, CodingKey {
        case name, emoji
        case sortOrder = "sort_order"
    }
}

extension RewardsMath {
    /// Ordena las categorias como en el panel (sort_order); las que no
    /// estan en el panel van al final, en orden alfabetico.
    static func orderedCategories(_ names: [String], info: [MerchantCategory]) -> [String] {
        let order = Dictionary(info.map { ($0.name, $0.sortOrder) }, uniquingKeysWith: { first, _ in first })
        return names.sorted { lhs, rhs in
            let left = order[lhs] ?? Int.max
            let right = order[rhs] ?? Int.max
            if left != right { return left < right }
            return lhs.localizedLowercase < rhs.localizedLowercase
        }
    }

    /// "🍽️ Restaurantes y cafeterías" (o solo el nombre si no tiene emoji).
    static func categoryTitle(_ name: String, info: [MerchantCategory]) -> String {
        guard let emoji = info.first(where: { $0.name == name })?.emoji?.trimmingCharacters(in: .whitespaces),
              !emoji.isEmpty else { return name }
        return "\(emoji) \(name)"
    }
}
