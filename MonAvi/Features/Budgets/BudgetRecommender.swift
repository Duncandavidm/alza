import Foundation

/// Presupuesto recomendado (1.1.2) con la regla 50/30/20 sobre el ingreso
/// neto del mes:
///   - Necesidades 50 %: Vivienda 25, Supermercado 10, Servicios 6,
///     Transporte 6, Salud 3.
///   - Gustos 30 %: Comida fuera 7, Salir 5, Compras 4, Ropa 2,
///     Entretenimiento 4, Suscripciones 3, Regalos 2, Viajes 3.
///   - Ahorro y deudas 20 %: Ahorro 10 + pago extra de deudas 10 (sin
///     deudas, el 20 % completo va a ahorro).
/// Ajustes: los pagos fijos reales (alquiler, servicios…) reemplazan el
/// porcentaje de su categoría; los pagos mínimos de deudas se cubren primero;
/// si las necesidades pasan del 50 %, se recortan los gustos y el ahorro
/// nunca baja del 10 % mientras alcance. Lógica pura (sin red ni vistas).
enum BudgetRecommender {
    enum Group: Int, CaseIterable, Identifiable {
        case needs, wants, savings
        var id: Int { rawValue }

        var title: String {
            switch self {
            case .needs: return L("Necesidades")
            case .wants: return L("Gustos")
            case .savings: return L("Ahorro y deudas")
            }
        }

        var detail: String {
            switch self {
            case .needs: return L("Vivienda, súper, servicios, transporte y salud.")
            case .wants: return L("Comer fuera, salir, compras y entretenimiento.")
            case .savings: return L("Apártalo apenas te paguen.")
            }
        }
    }

    struct Line: Identifiable, Hashable {
        /// rawValue de la categoría, o "_savings" / "_debts".
        let id: String
        let group: Group
        var amount: Decimal
        /// Sale de un pago fijo que ya anotaste (no del porcentaje).
        let isFixed: Bool

        var isBudget: Bool { !id.hasPrefix("_") }
        var category: TransactionCategory? { TransactionCategory(rawValue: id) }

        var label: String {
            switch id {
            case "_savings": return L("Ahorro")
            case "_debts": return L("Pago de deudas")
            default: return category?.displayName ?? id
            }
        }

        var emoji: String {
            switch id {
            case "_savings": return "🐷"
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

        func share(_ group: Group) -> Double {
            guard income > 0 else { return 0 }
            return NSDecimalNumber(decimal: total(group) / income).doubleValue
        }
    }

    static let needsShares: [(TransactionCategory, Decimal)] = [
        (.housing, 0.25), (.groceries, 0.10), (.utilities, 0.06), (.transport, 0.06), (.health, 0.03),
    ]
    static let wantsShares: [(TransactionCategory, Decimal)] = [
        (.food, 0.07), (.goingOut, 0.05), (.shopping, 0.04), (.clothing, 0.02),
        (.entertainment, 0.04), (.subscriptions, 0.03), (.gifts, 0.02), (.travel, 0.03),
    ]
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
        let fixed = fixedByCategory.filter { $0.value > 0 && !notBudgeted.contains($0.key) }
        let wantsKeys = Set(wantsShares.map(\.0.rawValue))

        // 1. Necesidades: el pago fijo real o el porcentaje.
        var needs: [Line] = needsShares.map { category, share in
            if let amount = fixed[category.rawValue] {
                return Line(id: category.rawValue, group: .needs, amount: amount.roundedTo(2), isFixed: true)
            }
            return Line(id: category.rawValue, group: .needs, amount: nice(income * share), isFixed: false)
        }
        // Pagos fijos de otras categorías (Educación, Mascotas…): también son necesidades.
        let known = Set(needsShares.map(\.0.rawValue)).union(wantsKeys)
        for (key, amount) in fixed.sorted(by: { $0.key < $1.key }) where !known.contains(key) {
            needs.append(Line(id: key, group: .needs, amount: amount.roundedTo(2), isFixed: true))
        }
        let needsTotal = needs.reduce(Decimal(0)) { $0 + $1.amount }

        // 2. Ahorro y deudas: los mínimos de las deudas van primero.
        let hasDebts = debtMinimums > 0
        let floorSavings = nice(income * Decimal(string: "0.10")!)
        var debts = hasDebts ? max(debtMinimums.roundedTo(2), nice(income * Decimal(string: "0.10")!)) : 0
        var savings = hasDebts ? floorSavings : nice(income * Decimal(string: "0.20")!)

        // 3. Gustos: lo que queda, hasta el 30 %.
        let wantsDefault = wantsShares.reduce(Decimal(0)) { $0 + nice(income * $1.1) }
        var room = income - needsTotal - debts - savings
        var note: String?
        if room < 0, savings > floorSavings {
            let cut = min(savings - floorSavings, -room)
            savings -= cut
            room += cut
        }
        if room < 0, hasDebts, debts > debtMinimums {
            let cut = min(debts - debtMinimums, -room)
            debts -= cut
            room += cut
        }
        // No alcanza ni para el 10 %: el ahorro queda en lo que se pueda.
        if room < 0, savings > 0 {
            let cut = min(savings, -room)
            savings -= cut
            room += cut
        }
        let overspent = room < 0

        let wantsBudget = max(room, 0)
        let scale: Decimal = wantsDefault > 0 && wantsBudget < wantsDefault ? wantsBudget / wantsDefault : 1
        var wants: [Line] = wantsShares.map { category, share in
            let base = nice(income * share * scale)
            if let amount = fixed[category.rawValue], amount > base {
                return Line(id: category.rawValue, group: .wants, amount: amount.roundedTo(2), isFixed: true)
            }
            return Line(id: category.rawValue, group: .wants, amount: base, isFixed: false)
        }
        // Un gusto fijo más alto que su porcentaje (ej. suscripciones) o el
        // redondeo pueden pasar del ingreso: se recorta el ahorro hasta el
        // 10 % y luego los gustos más grandes (nunca los fijos).
        var over = needsTotal + wants.reduce(Decimal(0)) { $0 + $1.amount } + debts + savings - income
        if over > 0, savings > floorSavings {
            let cut = min(savings - floorSavings, over)
            savings -= cut
            over -= cut
        }
        while over > 0,
              let index = wants.indices
                .filter({ !wants[$0].isFixed && wants[$0].amount > 0 })
                .max(by: { wants[$0].amount < wants[$1].amount }) {
            var units = over / wholeUnit
            var ceiled = Decimal()
            NSDecimalRound(&ceiled, &units, 0, .up)
            let cut = min(wants[index].amount, ceiled * wholeUnit)
            wants[index].amount -= cut
            over -= cut
        }
        wants.removeAll { $0.amount <= 0 }
        let wantsTotal = wants.reduce(Decimal(0)) { $0 + $1.amount }

        // Si las necesidades dejan espacio de sobra, va al ahorro.
        let leftover = income - needsTotal - wantsTotal - debts - savings
        if leftover >= wholeUnit {
            var units = leftover / wholeUnit
            var floored = Decimal()
            NSDecimalRound(&floored, &units, 0, .down)
            savings += floored * wholeUnit
        }

        if overspent {
            note = L("Tus pagos fijos y deudas pasan de lo que te entra. Revisa si puedes bajar algún pago fijo o anotar algún ingreso que falte.")
        } else if needsTotal > income / 2 {
            note = L("Tus necesidades se llevan el %@ de tus ingresos; por eso los gustos quedan más bajos.", percentText(needsTotal / income))
        }

        var savingsLines: [Line] = []
        if savings > 0 { savingsLines.append(Line(id: "_savings", group: .savings, amount: savings, isFixed: false)) }
        if debts > 0 { savingsLines.append(Line(id: "_debts", group: .savings, amount: debts, isFixed: false)) }
        return Recommendation(income: income, lines: needs + wants + savingsLines, note: note)
    }

    static func percentText(_ ratio: Decimal) -> String {
        "\(Int((NSDecimalNumber(decimal: ratio).doubleValue * 100).rounded()))%"
    }
}
