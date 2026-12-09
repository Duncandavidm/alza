import Foundation

/// Metas que caben en el bolsillo (1.1.5): cuánto apartar al mes para cada
/// meta según lo que de verdad le queda libre a la persona (lo que entra
/// menos pagos fijos y mínimos de deudas), y cuándo llega.
///
/// - La mitad de lo libre queda para el día a día que no se anota como
///   fijo (comida, transporte, imprevistos).
/// - Con deudas en mora, caras (3 % al mes o más) o que pesan mucho, el
///   ahorro es mínimo (el 10 % de lo libre) y el resto va a las deudas;
///   cuando termina de pagarlas, lo que pagaba en ellas pasa a sus metas.
/// - Las metas se reparten en orden: la primera toma lo que necesita para
///   llegar en su plazo y las siguientes, lo que quede.
///
/// Lógica pura, sin red (GoalPlannerTests).
enum GoalPlanner {
    struct Request: Equatable {
        let target: Decimal
        /// Plazo que eligió, en meses (12 = 1 año).
        let preferredMonths: Int
    }

    struct Plan: Equatable {
        /// Lo que aparta al mes cuando empieza (0 si no puede).
        let monthly: Decimal
        /// Mes en que empieza a apartar (1 = el mes que viene; 0 = nunca).
        let startMonth: Int
        /// Lo que aparta cuando termina de pagar sus deudas, si sube.
        let laterMonthly: Decimal?
        /// Meses hasta quedar sin deudas (solo cuando primero van las deudas).
        let debtFreeMonths: Int?
        /// Meses hasta llegar. nil si con lo de hoy no llega nunca.
        let months: Int?
        let preferredMonths: Int
        /// Lo que le queda libre al mes después de pagos fijos y deudas.
        let freeMoney: Decimal
        let debtsFirst: Bool

        var onTime: Bool { months.map { $0 <= preferredMonths } ?? false }

        /// Más allá de esto no es un plan: primero hay que liberar dinero.
        var limitMonths: Int { max(120, preferredMonths * 3) }

        var tooFar: Bool { months.map { $0 > limitMonths } ?? true }
    }

    /// Lo que se puede apartar al mes antes y después de las deudas.
    struct Capacity: Equatable {
        let free: Decimal
        let debtsFirst: Bool
        let before: Decimal
        let after: Decimal
        let debtFreeMonths: Int?
    }

    static let maxMonths = 600

    /// Menos que esto al mes no vale la pena proponerlo.
    static var minimumMonthly: Decimal { SavingsAutomationMath.roundUpFlushAmount }

    private static var unit: Decimal { SavingsAutomationMath.roundUpUnit }

    /// Primero las deudas: en mora, caras o que ya pesan demasiado.
    static func debtsFirst(_ snapshot: FinancialSnapshot) -> Bool {
        !snapshot.overdueDebts.isEmpty || !snapshot.expensiveDebts.isEmpty || snapshot.debtLevel >= .high
    }

    /// Lo libre al mes: con movimientos reales, lo que de verdad sobra.
    static func freeMoney(_ snapshot: FinancialSnapshot) -> Decimal {
        if snapshot.usesRealData, let spending = snapshot.realSpending, spending > 0 {
            return snapshot.income - max(spending, snapshot.commitments)
        }
        return snapshot.freeMoney
    }

    static func capacity(_ snapshot: FinancialSnapshot, committed: Decimal = 0) -> Capacity {
        let free = freeMoney(snapshot)
        let first = debtsFirst(snapshot)
        let half = floorToUnit(max(free, 0) / 2)
        var before = half
        var after = half
        var debtFree: Int?
        if first {
            before = floorToUnit(max(free, 0) / 10)
            let extra = max(half - before, 0)
            debtFree = DebtPayoffPlanner.simulate(debtItems(snapshot), extra: extra, strategy: .avalanche).months
            after = debtFree == nil ? before : floorToUnit(max(free + snapshot.debtPayments, 0) / 2)
        }
        return Capacity(
            free: free,
            debtsFirst: first,
            before: meaningful(before - committed),
            after: meaningful(after - committed),
            debtFreeMonths: debtFree
        )
    }

    /// Un plan por meta, en el mismo orden. `committed`: lo que ya aparta
    /// al mes para otras metas.
    static func plan(_ requests: [Request], snapshot: FinancialSnapshot, committed: Decimal = 0) -> [Plan] {
        let limits = capacity(snapshot, committed: committed)
        let debtFree = limits.debtFreeMonths
        let needed = requests.map { ceilToUnit(max($0.target, 0) / Decimal(max($0.preferredMonths, 1))) }
        var remaining = requests.map { max($0.target, 0) }
        var start = [Int?](repeating: nil, count: requests.count)
        var startRate = [Decimal](repeating: 0, count: requests.count)
        var laterRate = [Decimal?](repeating: nil, count: requests.count)
        var done: [Int?] = remaining.map { $0 > 0 ? nil : 0 }

        var month = 0
        while month < maxMonths, remaining.contains(where: { $0 > 0 }) {
            month += 1
            let afterDebts = debtFree.map { month > $0 } ?? false
            var room = afterDebts ? limits.after : limits.before
            for index in requests.indices where remaining[index] > 0 {
                let rate = min(needed[index], room)
                guard rate > 0 else { continue }
                if start[index] == nil {
                    start[index] = month
                    startRate[index] = rate
                }
                if let debtFree, month == debtFree + 1, laterRate[index] == nil {
                    laterRate[index] = rate
                }
                let give = min(rate, remaining[index])
                remaining[index] -= give
                room -= give
                if remaining[index] <= 0 { done[index] = month }
            }
        }

        return requests.indices.map { index in
            let begin = start[index] ?? 0
            var later: Decimal?
            if let debtFree, let rate = laterRate[index], rate > startRate[index], begin <= debtFree {
                later = rate
            }
            return Plan(
                monthly: startRate[index],
                startMonth: begin,
                laterMonthly: later,
                debtFreeMonths: limits.debtsFirst ? debtFree : nil,
                months: done[index],
                preferredMonths: requests[index].preferredMonths,
                freeMoney: limits.free,
                debtsFirst: limits.debtsFirst
            )
        }
    }

    /// Parte de cada ingreso que «Págate primero» propone apartar: el 10 %
    /// como máximo; menos si le queda poco libre o primero van las deudas;
    /// 0 si hoy no puede. Sin ingreso declarado, el 10 % de siempre.
    static func payYourselfFirstShare(_ snapshot: FinancialSnapshot) -> Decimal {
        let tenPercent = Decimal(1) / Decimal(10)
        guard snapshot.income > 0 else { return tenPercent }
        let before = capacity(snapshot).before
        return min(before / snapshot.income, tenPercent)
    }

    /// La explicación de un plan, en una o dos frases.
    static func text(for plan: Plan, now: Date = Date()) -> String {
        func money(_ value: Decimal) -> String { value.formatted(.appCurrency) }
        func when(_ months: Int) -> String {
            DebtPayoffPlanner.monthText(DebtPayoffPlanner.date(afterMonths: months, from: now))
        }

        guard let months = plan.months, !plan.tooFar else {
            if plan.freeMoney <= 0 {
                return L("Hoy tus pagos fijos y deudas se llevan todo lo que te entra: primero hay que liberar dinero, bajando gastos o subiendo ingresos.")
            }
            return L("Con lo que te queda libre hoy (unos %@ al mes), esta meta tardaría más de %@ años: primero baja gastos o deudas.",
                     money(plan.freeMoney), "\(plan.limitMonths / 12)")
        }
        if plan.debtsFirst, let debtFree = plan.debtFreeMonths {
            if let later = plan.laterMonthly {
                return L("Primero tus deudas: mientras las pagas, aparta solo %@ al mes. Cuando termines (%@), sube a %@ y llegas en %@.",
                         money(plan.monthly), when(debtFree), money(later), when(months))
            }
            if plan.startMonth == debtFree + 1 {
                return L("Primero tus deudas: cuando termines (%@), aparta %@ al mes y llegas en %@.",
                         when(debtFree), money(plan.monthly), when(months))
            }
        }
        if plan.startMonth > 1 {
            return L("Cuando completes tu meta anterior, aparta %@ al mes y llegas en %@.", money(plan.monthly), when(months))
        }
        if plan.onTime {
            return L("Aparta %@ al mes y llegas en %@.", money(plan.monthly), when(months))
        }
        return L("Te quedan unos %@ libres al mes: lo realista es apartar %@ y llegar en %@.",
                 money(plan.freeMoney), money(plan.monthly), when(months))
    }

    // MARK: - Ayudas

    static func debtItems(_ snapshot: FinancialSnapshot) -> [DebtPayoffPlanner.Item] {
        snapshot.debts.filter { $0.balance > 0 }.map {
            DebtPayoffPlanner.Item(
                id: UUID(),
                name: $0.name,
                balance: $0.balance,
                monthlyRate: max($0.monthlyRate ?? 0, 0),
                payment: FinancialSnapshot.minimum(for: $0)
            )
        }
    }

    private static func meaningful(_ value: Decimal) -> Decimal {
        value >= minimumMonthly ? value : 0
    }

    static func floorToUnit(_ value: Decimal) -> Decimal {
        guard value > 0 else { return 0 }
        var quotient = value / unit
        var rounded = Decimal()
        NSDecimalRound(&rounded, &quotient, 0, .down)
        return rounded * unit
    }

    static func ceilToUnit(_ value: Decimal) -> Decimal {
        guard value > 0 else { return 0 }
        return EmergencyFundLadder.roundUp(value, to: unit)
    }
}
