import Foundation

/// «Retos de ahorro» (1.1.5): 52 semanas, fin de semana sin gastos y 30
/// días sin delivery, con racha y progreso a la vista. Las cuentas son
/// puras (SavingsChallengesTests); lo que la persona marcó vive en el
/// teléfono (`SavingsChallengeStore`).
enum SavingsChallenge: String, CaseIterable, Identifiable, Codable {
    case weeks52
    case noSpendWeekend
    case noDelivery30

    var id: String { rawValue }

    var emoji: String {
        switch self {
        case .weeks52: return "📅"
        case .noSpendWeekend: return "🛑"
        case .noDelivery30: return "🥡"
        }
    }

    var title: String {
        switch self {
        case .weeks52: return L("52 semanas")
        case .noSpendWeekend: return L("Fin de semana sin gastos")
        case .noDelivery30: return L("30 días sin delivery")
        }
    }

    var summary: String {
        switch self {
        case .weeks52:
            return L("Cada semana apartas un poco más: la semana 1 %@, la 2 %@… Al final del año tienes %@.",
                     SavingsChallengeMath.weekAmount(1).formatted(.appCurrency),
                     SavingsChallengeMath.weekAmount(2).formatted(.appCurrency),
                     SavingsChallengeMath.weeks52Total.formatted(.appCurrency))
        case .noSpendWeekend:
            return L("Pasa un sábado y domingo sin anotar gastos. La meta: %@ fines de semana.", "\(SavingsChallengeMath.weekendGoal)")
        case .noDelivery30:
            return L("Cocina en casa: 30 días seguidos sin pedir comida a domicilio.")
        }
    }
}

enum SavingsChallengeMath {
    static let weekendGoal = 4
    static let deliveryGoalDays = 30

    /// Lo de cada semana: $1 × semana (Colombia: $2.000 × semana).
    static var weekUnit: Decimal { AppCountry.current == .colombia ? 2_000 : 1 }

    static func weekAmount(_ week: Int) -> Decimal { weekUnit * Decimal(week) }

    /// 1 + 2 + … + 52 = 1.378 unidades.
    static var weeks52Total: Decimal { weekUnit * 1_378 }

    /// La próxima semana por apartar (la más chica que falta). nil si ya
    /// están las 52.
    static func nextWeek(done: Set<Int>) -> Int? {
        (1...52).first { !done.contains($0) }
    }

    /// Semanas seguidas (de calendario) con algo apartado, contando hasta
    /// la actual. Si esta semana todavía no aparta, la racha sigue viva
    /// desde la anterior.
    static func weekStreak(marks: [Date], now: Date, calendar: Calendar = .current) -> Int {
        let weeks = Set(marks.compactMap { calendar.dateInterval(of: .weekOfYear, for: $0)?.start })
        guard var cursor = calendar.dateInterval(of: .weekOfYear, for: now)?.start else { return 0 }
        if !weeks.contains(cursor) {
            guard let previous = calendar.date(byAdding: .weekOfYear, value: -1, to: cursor) else { return 0 }
            cursor = previous
        }
        var streak = 0
        while weeks.contains(cursor) {
            streak += 1
            guard let previous = calendar.date(byAdding: .weekOfYear, value: -1, to: cursor) else { break }
            cursor = previous
        }
        return streak
    }

    struct WeekendResult: Equatable {
        /// Fines de semana ya terminados sin ningún gasto.
        let successes: Int
        /// Seguidos, contando hacia atrás desde el último que terminó.
        let streak: Int
    }

    /// Revisa cada fin de semana (sábado y domingo) que empezó después de
    /// unirse y que ya terminó.
    static func weekends(start: Date, expenseDates: [Date], now: Date, calendar: Calendar = .current) -> WeekendResult {
        let spentDays = Set(expenseDates.map { calendar.startOfDay(for: $0) })
        let today = calendar.startOfDay(for: now)
        var day = calendar.startOfDay(for: start)
        var results: [Bool] = []
        while day < today {
            if calendar.component(.weekday, from: day) == 7, let sunday = calendar.date(byAdding: .day, value: 1, to: day) {
                // Terminó si el domingo ya pasó.
                guard sunday < today else { break }
                results.append(!spentDays.contains(day) && !spentDays.contains(sunday))
            }
            guard let next = calendar.date(byAdding: .day, value: 1, to: day) else { break }
            day = next
        }
        let streak = results.reversed().prefix(while: { $0 }).count
        return WeekendResult(successes: results.filter { $0 }.count, streak: streak)
    }

    private static let deliveryWords = [
        "delivery", "domicilio", "pedidosya", "pedidos ya", "uber eats", "ubereats",
        "appetito", "rappi", "didi food", "ifood", "glovo",
    ]

    /// ¿Este gasto fue comida a domicilio? Por la descripción o etiquetas.
    static func isDelivery(description: String?, tags: [String] = []) -> Bool {
        let text = ([description ?? ""] + tags).joined(separator: " ")
            .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: nil)
            .lowercased()
        return deliveryWords.contains { text.contains($0) }
    }

    /// Días seguidos sin delivery: desde que se unió o desde el día
    /// siguiente al último pedido.
    static func daysWithoutDelivery(start: Date, deliveryDates: [Date], now: Date, calendar: Calendar = .current) -> Int {
        let startDay = calendar.startOfDay(for: start)
        var from = startDay
        if let last = deliveryDates.filter({ $0 >= startDay }).max(),
           let dayAfter = calendar.date(byAdding: .day, value: 1, to: calendar.startOfDay(for: last)) {
            from = dayAfter
        }
        let days = calendar.dateComponents([.day], from: from, to: calendar.startOfDay(for: now)).day ?? 0
        return max(0, days)
    }
}

/// Lo que cada persona marcó, en el teléfono.
struct SavingsChallengeState: Codable, Equatable {
    /// Cuándo se unió a cada reto.
    var started: [SavingsChallenge: Date] = [:]
    /// 52 semanas: semana → cuándo la apartó.
    var weeks: [Int: Date] = [:]
    /// Retos ya celebrados (para celebrar una sola vez).
    var celebrated: Set<SavingsChallenge> = []
}

@MainActor
enum SavingsChallengeStore {
    private static func key(_ userId: UUID) -> String { "monavi.savingsChallenges.\(userId.uuidString)" }

    static func load(userId: UUID) -> SavingsChallengeState {
        guard let data = UserDefaults.standard.data(forKey: key(userId)),
              let state = try? JSONDecoder().decode(SavingsChallengeState.self, from: data) else { return SavingsChallengeState() }
        return state
    }

    static func clear(userId: UUID) {
        UserDefaults.standard.removeObject(forKey: key(userId))
    }

    static func save(_ state: SavingsChallengeState, userId: UUID) {
        if let data = try? JSONEncoder().encode(state) {
            UserDefaults.standard.set(data, forKey: key(userId))
        }
    }
}
