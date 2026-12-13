import Foundation

/// «Tu plan en 4 pasos» > Ahorro automático (1.1.7): en qué orden ahorrar
/// (colchón inicial, deudas, fondo de 3 a 6 meses, metas), cuánto apartar
/// de cada ingreso (pequeño 5 %, medio 10 %, agresivo 20 %) y a dónde
/// llega en 6 y 12 meses. Al elegir un nivel, «Págate primero» propone ese
/// porcentaje. Lógica pura (AutoSavingsTests).
enum AutoSavingsLevel: Int, CaseIterable, Identifiable {
    case small = 5
    case medium = 10
    case aggressive = 20

    var id: Int { rawValue }

    var share: Decimal { Decimal(rawValue) / Decimal(100) }

    var title: String {
        switch self {
        case .small: return L("Pequeño")
        case .medium: return L("Medio")
        case .aggressive: return L("Agresivo")
        }
    }

    /// «10 %».
    var percentText: String { "\(rawValue) %" }

    var next: AutoSavingsLevel? {
        switch self {
        case .small: return .medium
        case .medium: return .aggressive
        case .aggressive: return nil
        }
    }
}

enum AutoSavingsPlanner {
    static let levelKey = "monavi.payYourselfFirst.percent"

    /// El nivel que eligió (nil = nunca eligió: «Págate primero» propone
    /// según lo que le queda libre, hasta el 10 %).
    static var chosenLevel: AutoSavingsLevel? {
        let raw = UserDefaults.standard.integer(forKey: levelKey)
        return AutoSavingsLevel(rawValue: raw)
    }

    static func setLevel(_ level: AutoSavingsLevel?) {
        if let level {
            UserDefaults.standard.set(level.rawValue, forKey: levelKey)
            UserDefaults.standard.set(true, forKey: "monavi.payYourselfFirst")
        } else {
            UserDefaults.standard.removeObject(forKey: levelKey)
        }
    }

    /// Lo que aparta al mes con ese nivel, redondeado hacia abajo.
    static func monthly(income: Decimal, level: AutoSavingsLevel) -> Decimal {
        GoalPlanner.floorToUnit(max(income, 0) * level.share)
    }

    struct Simulation: Equatable {
        let level: AutoSavingsLevel
        let monthly: Decimal
        let sixMonths: Decimal
        let twelveMonths: Decimal
        /// Meses hasta llegar a `target` (nil si no aparta nada).
        let monthsToTarget: Int?
    }

    static func simulate(income: Decimal, level: AutoSavingsLevel, saved: Decimal, target: Decimal) -> Simulation {
        let amount = monthly(income: income, level: level)
        var months: Int?
        if saved >= target {
            months = 0
        } else if amount > 0 {
            var quotient = (target - saved) / amount
            var rounded = Decimal()
            NSDecimalRound(&rounded, &quotient, 0, .up)
            months = NSDecimalNumber(decimal: rounded).intValue
        }
        return Simulation(
            level: level,
            monthly: amount,
            sixMonths: saved + amount * 6,
            twelveMonths: saved + amount * 12,
            monthsToTarget: months
        )
    }

    /// El nivel que le cabe hoy según lo que le queda libre: con deudas
    /// caras o poco libre, el pequeño.
    static func suggestedLevel(_ snapshot: FinancialSnapshot) -> AutoSavingsLevel {
        guard snapshot.income > 0 else { return .medium }
        let capacity = GoalPlanner.capacity(snapshot).before
        let share = capacity / snapshot.income
        if share >= AutoSavingsLevel.aggressive.share { return .aggressive }
        if share >= AutoSavingsLevel.medium.share { return .medium }
        return .small
    }

    // MARK: - En qué orden ahorrar

    enum Status: Equatable {
        case done
        case current
        case upcoming
    }

    struct Step: Equatable, Identifiable {
        let number: Int
        let title: String
        let detail: String
        let status: Status

        var id: Int { number }
    }

    /// Lo que debería tener en el fondo de 3 meses.
    static func threeMonthFund(monthlySpending: Decimal) -> Decimal {
        guard monthlySpending > 0 else { return 0 }
        // Mismo redondeo que los escalones del fondo de emergencia.
        let unit: Decimal = AppCountry.current == .colombia ? 50_000 : 10
        return EmergencyFundLadder.roundUp(monthlySpending * 3, to: unit)
    }

    /// La próxima meta del fondo: el colchón inicial y luego 3 meses.
    static func nextTarget(saved: Decimal, monthlySpending: Decimal) -> Decimal {
        let starter = EmergencyFundLadder.starterAmount
        if saved < starter { return starter }
        return max(threeMonthFund(monthlySpending: monthlySpending), starter)
    }

    static func hierarchy(saved: Decimal, monthlySpending: Decimal, totalDebt: Decimal, hasGoals: Bool) -> [Step] {
        let starter = EmergencyFundLadder.starterAmount
        let fund = threeMonthFund(monthlySpending: monthlySpending)
        let done = [
            saved >= starter,
            totalDebt <= 0,
            fund > 0 && saved >= fund,
            false,
        ]
        let details = [
            saved >= starter
                ? L("Tienes %@ para imprevistos chicos.", saved.formatted(.appCurrency))
                : L("Llevas %@ de %@ para imprevistos chicos.", saved.formatted(.appCurrency), starter.formatted(.appCurrency)),
            totalDebt <= 0
                ? L("Sin deudas 🎉")
                : L("Debes %@: sigue tu plan de «Salir de deudas».", totalDebt.formatted(.appCurrency)),
            fund > 0
                ? L("%@ (3 meses de gastos). Después, hasta 6 meses.", fund.formatted(.appCurrency))
                : L("3 a 6 meses de gastos. Anota tus gastos para calcularlo."),
            hasGoals
                ? L("Lo que sobra va a tus metas de ahorro.")
                : L("Crea una meta: un viaje, un carro, tu casa."),
        ]
        let titles = [L("Colchón inicial"), L("Deudas"), L("Fondo de 3 a 6 meses"), L("Tus metas")]
        let current = done.firstIndex(of: false)
        return titles.indices.map { index in
            Step(
                number: index + 1,
                title: titles[index],
                detail: details[index],
                status: done[index] ? .done : (index == current ? .current : .upcoming)
            )
        }
    }
}
