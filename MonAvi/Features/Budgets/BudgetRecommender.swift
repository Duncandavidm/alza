import Foundation

/// Presupuesto recomendado (1.1.2) con el reparto de Celia Rubio («Hazlo
/// bien con tu dinero», la misma base del Método MonAvi), sobre el ingreso
/// neto del mes:
///   - Gastos básicos, máximo 60 %: Vivienda 30, Supermercado 12,
///     Servicios 7, Transporte 7, Salud 4 (y los pagos mínimos de deudas).
///   - Lujos 10 %: Comida fuera 3, Salir 2, Compras 1, Ropa 1,
///     Entretenimiento 1, Suscripciones 1, Viajes 0.5, Regalos 0.5.
///   - Formación 10 %: Educación (cursos, libros).
///   - Ahorro 10 % e Inversión 10 %.
/// Ajustes: los pagos fijos reales (alquiler, servicios…) reemplazan el
/// porcentaje de su categoría. Si los básicos pasan del 60 %, se recortan en
/// orden lujos, inversión, formación y, al final, el ahorro, que se queda en
/// al menos un 5 % mientras alcance («mejor un 5 % que se cumple que un 20 %
/// que no»). Si los básicos quedan por debajo del 60 %, lo que sobra va al
/// ahorro. Lógica pura (sin red ni vistas).
enum BudgetRecommender {
    enum Group: Int, CaseIterable, Identifiable {
        case basics, luxuries, education, savings
        var id: Int { rawValue }

        var title: String {
            switch self {
            case .basics: return L("Gastos básicos")
            case .luxuries: return L("Lujos")
            case .education: return L("Formación")
            case .savings: return L("Ahorro e inversión")
            }
        }

        var detail: String {
            switch self {
            case .basics: return L("Vivienda, súper, servicios, transporte, salud y pagos de deudas. Lo ideal: máximo el 60 % de lo que te entra.")
            case .luxuries: return L("Comer fuera, salir, ropa, compras y entretenimiento.")
            case .education: return L("Cursos, libros y todo lo que te haga crecer.")
            case .savings: return L("Apártalo apenas te paguen, antes de gastar.")
            }
        }
    }

    struct Line: Identifiable, Hashable {
        /// rawValue de la categoría, o "_savings" / "_invest" / "_debts".
        let id: String
        let group: Group
        var amount: Decimal
        /// Sale de un pago fijo o de los mínimos de deudas (no del porcentaje).
        let isFixed: Bool

        /// Solo las categorías se vuelven presupuestos; ahorro, inversión y
        /// pagos de deudas son metas.
        var isBudget: Bool { !id.hasPrefix("_") }
        var category: TransactionCategory? { TransactionCategory(rawValue: id) }

        var label: String {
            switch id {
            case "_savings": return L("Ahorro")
            case "_invest": return L("Inversión")
            case "_debts": return L("Pagos mínimos de deudas")
            default: return category?.displayName ?? id
            }
        }

        var emoji: String {
            switch id {
            case "_savings": return "🐷"
            case "_invest": return "📈"
            case "_debts": return "💳"
            default: return category?.emoji ?? "🏷️"
            }
        }
    }

    struct Recommendation {
        let income: Decimal
        let lines: [Line]
        /// Aviso cuando el plan se tuvo que ajustar.
        let note: String?

        func total(_ group: Group) -> Decimal {
            lines.filter { $0.group == group }.reduce(0) { $0 + $1.amount }
        }
    }

    static let basicsShares: [(TransactionCategory, Decimal)] = [
        (.housing, 0.30), (.groceries, 0.12), (.utilities, 0.07), (.transport, 0.07), (.health, 0.04),
    ]
    static let luxuriesShares: [(TransactionCategory, Decimal)] = [
        (.food, 0.03), (.goingOut, 0.02), (.shopping, 0.01), (.clothing, 0.01),
        (.entertainment, 0.01), (.subscriptions, 0.01), (.travel, 0.005), (.gifts, 0.005),
    ]
    static let educationShare: Decimal = 0.10
    static let savingsShare: Decimal = 0.10
    static let investShare: Decimal = 0.10
    /// Lo mínimo que se intenta apartar aunque los básicos sean altos.
    static let savingsFloorShare: Decimal = 0.05

    /// Pagos fijos que no son gasto del mes (no se presupuestan).
    private static let notBudgeted: Set<String> = [
        TransactionCategory.income.rawValue, TransactionCategory.transfers.rawValue,
        TransactionCategory.savings.rawValue, TransactionCategory.suppliers.rawValue,
    ]

    /// - Parameters:
    ///   - income: lo que entra al mes (neto).
    ///   - fixedByCategory: pagos fijos al mes por categoría (alquiler en
    ///     "Vivienda", luz y agua en "Servicios"…).
    ///   - debtMinimums: suma de los pagos mínimos de tarjetas y préstamos.
    static func recommend(
        income: Decimal,
        fixedByCategory: [String: Decimal] = [:],
        debtMinimums: Decimal = 0,
        wholeUnit: Decimal = 5
    ) -> Recommendation {
        guard income > 0 else { return Recommendation(income: 0, lines: [], note: nil) }
        func nice(_ value: Decimal) -> Decimal {
            guard value > 0 else { return 0 }
            return (value / wholeUnit).roundedTo(0) * wholeUnit
        }
        func floorToUnit(_ value: Decimal) -> Decimal {
            guard value > 0 else { return 0 }
            var units = value / wholeUnit
            var result = Decimal()
            NSDecimalRound(&result, &units, 0, .down)
            return result * wholeUnit
        }
        let fixed = fixedByCategory.filter { $0.value > 0 && !notBudgeted.contains($0.key) }
        let educationKey = TransactionCategory.education.rawValue
        let luxuryKeys = Set(luxuriesShares.map(\.0.rawValue))

        // 1. Gastos básicos: el pago fijo real o el porcentaje.
        var basics: [Line] = basicsShares.map { category, share in
            if let amount = fixed[category.rawValue] {
                return Line(id: category.rawValue, group: .basics, amount: amount.roundedTo(2), isFixed: true)
            }
            return Line(id: category.rawValue, group: .basics, amount: nice(income * share), isFixed: false)
        }
        // Pagos fijos de otras categorías (Mascotas, Otro…): también son básicos.
        let known = Set(basicsShares.map(\.0.rawValue)).union(luxuryKeys).union([educationKey])
        for (key, amount) in fixed.sorted(by: { $0.key < $1.key }) where !known.contains(key) {
            basics.append(Line(id: key, group: .basics, amount: amount.roundedTo(2), isFixed: true))
        }
        // Los pagos mínimos de deudas son parte de los básicos.
        if debtMinimums > 0 {
            basics.append(Line(id: "_debts", group: .basics, amount: debtMinimums.roundedTo(2), isFixed: true))
        }
        let basicsTotal = basics.reduce(Decimal(0)) { $0 + $1.amount }

        // 2. Lo demás, con sus porcentajes.
        let luxuriesDefault = luxuriesShares.reduce(Decimal(0)) { $0 + nice(income * $1.1) }
        let educationFixed = fixed[educationKey]
        var luxuries = luxuriesDefault
        var education = educationFixed ?? nice(income * educationShare)
        var invest = nice(income * investShare)
        var savings = nice(income * savingsShare)
        let savingsFloor = nice(income * savingsFloorShare)

        // 3. Si los básicos pasan del 60 %, se recorta en orden: lujos,
        // inversión, formación (si no es un pago fijo) y el ahorro hasta el 5 %.
        var room = income - basicsTotal - luxuries - education - invest - savings
        func cut(_ value: inout Decimal, downTo floor: Decimal = 0) {
            guard room < 0, value > floor else { return }
            let amount = min(value - floor, -room)
            value -= amount
            room += amount
        }
        cut(&luxuries)
        cut(&invest)
        if educationFixed == nil { cut(&education) }
        cut(&savings, downTo: savingsFloor)
        cut(&savings)
        let overspent = room < 0

        // 4. Lujos repartidos por categoría (un gusto fijo, como una
        // suscripción, cuenta con su monto real).
        let scale: Decimal = luxuriesDefault > 0 && luxuries < luxuriesDefault ? luxuries / luxuriesDefault : 1
        var luxuryLines: [Line] = luxuriesShares.map { category, share in
            let base = nice(income * share * scale)
            if let amount = fixed[category.rawValue], amount > base {
                return Line(id: category.rawValue, group: .luxuries, amount: amount.roundedTo(2), isFixed: true)
            }
            return Line(id: category.rawValue, group: .luxuries, amount: base, isFixed: false)
        }

        // 5. Que no pase del ingreso (gustos fijos altos o redondeo): se
        // recorta la inversión, el ahorro hasta el 5 % y los lujos más grandes.
        var over = basicsTotal + luxuryLines.reduce(Decimal(0)) { $0 + $1.amount } + education + invest + savings - income
        if over > 0 {
            let fromInvest = min(invest, over)
            invest -= fromInvest
            over -= fromInvest
        }
        if over > 0, savings > savingsFloor {
            let fromSavings = min(savings - savingsFloor, over)
            savings -= fromSavings
            over -= fromSavings
        }
        while over > 0,
              let index = luxuryLines.indices
                .filter({ !luxuryLines[$0].isFixed && luxuryLines[$0].amount > 0 })
                .max(by: { luxuryLines[$0].amount < luxuryLines[$1].amount }) {
            var units = over / wholeUnit
            var ceiled = Decimal()
            NSDecimalRound(&ceiled, &units, 0, .up)
            let amount = min(luxuryLines[index].amount, ceiled * wholeUnit)
            luxuryLines[index].amount -= amount
            over -= amount
        }
        luxuryLines.removeAll { $0.amount <= 0 }
        let luxuriesTotal = luxuryLines.reduce(Decimal(0)) { $0 + $1.amount }

        // 6. Si los básicos quedaron por debajo del 60 %, lo que sobra va al ahorro.
        let leftover = income - basicsTotal - luxuriesTotal - education - invest - savings
        savings += floorToUnit(leftover)

        var note: String?
        if overspent {
            note = L("Tus gastos básicos y deudas pasan de lo que te entra. Revisa si puedes bajar algún pago fijo o anotar algún ingreso que falte.")
        } else if basicsTotal > income * Decimal(string: "0.6")! {
            note = L("Tus gastos básicos se llevan el %@ de tus ingresos (lo ideal es máximo el 60 %%); por eso lo demás queda más bajo.", percentText(basicsTotal / income))
        }

        var lines = basics + luxuryLines
        if education > 0 {
            lines.append(Line(id: educationKey, group: .education, amount: education, isFixed: educationFixed != nil))
        }
        if savings > 0 { lines.append(Line(id: "_savings", group: .savings, amount: savings, isFixed: false)) }
        if invest > 0 { lines.append(Line(id: "_invest", group: .savings, amount: invest, isFixed: false)) }
        return Recommendation(income: income, lines: lines, note: note)
    }

    static func percentText(_ ratio: Decimal) -> String {
        "\(Int((NSDecimalNumber(decimal: ratio).doubleValue * 100).rounded()))%"
    }
}
