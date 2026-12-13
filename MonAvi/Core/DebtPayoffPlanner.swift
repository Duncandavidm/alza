import Foundation

/// «Tu fecha de libertad» (1.1.5): mes a mes, cuándo termina de pagar cada
/// deuda y todas juntas, y cuánto cambia si paga algo extra. Cuando una
/// deuda se termina, lo que se pagaba en ella pasa a la siguiente (según
/// la estrategia: la de más interés o la más pequeña primero).
/// Lógica pura, sin red (DebtPayoffPlannerTests).
enum DebtPayoffPlanner {
    struct Item: Equatable {
        let id: UUID
        let name: String
        let balance: Decimal
        /// % al mes (ej. 2 = 2% al mes). 0 si no la anotó.
        let monthlyRate: Decimal
        /// Lo que paga cada mes en esta deuda.
        let payment: Decimal
    }

    struct Result: Equatable {
        /// Meses hasta terminar cada deuda (1 = el mes que viene). nil si
        /// con lo que paga no termina nunca (el interés se come el pago).
        let monthsByDebt: [UUID: Int]
        /// Meses hasta quedar sin deudas. nil si alguna no termina nunca.
        let months: Int?
        let totalInterest: Decimal

        var debtFree: Bool { months != nil }
    }

    /// Más de 50 años: se toma como «no termina nunca».
    static let maxMonths = 600

    static func items(from debts: [Debt]) -> [Item] {
        debts
            .filter { $0.status != .paidOff && $0.balance > 0 }
            .map {
                Item(
                    id: $0.id,
                    name: $0.creditor,
                    balance: $0.balance,
                    monthlyRate: max($0.interestRateMonthly ?? 0, 0),
                    payment: $0.estimatedMinimum
                )
            }
    }

    /// Orden en que se le pone lo extra a cada deuda.
    static func order(_ items: [Item], strategy: DebtPayoffStrategy) -> [Item] {
        switch strategy {
        case .avalanche:
            return items.sorted {
                $0.monthlyRate != $1.monthlyRate ? $0.monthlyRate > $1.monthlyRate : $0.balance < $1.balance
            }
        case .snowball:
            return items.sorted {
                $0.balance != $1.balance ? $0.balance < $1.balance : $0.monthlyRate > $1.monthlyRate
            }
        }
    }

    static func simulate(_ items: [Item], extra: Decimal = 0, strategy: DebtPayoffStrategy) -> Result {
        run(order(items, strategy: strategy), extra: extra, recordMonths: 0).result
    }

    /// Un mes del plan: lo que se paga a cada deuda y lo que queda debiendo.
    struct Month: Equatable {
        /// 1 = el primer mes.
        let number: Int
        let payments: [UUID: Decimal]
        /// Lo que queda debiendo en total al final del mes.
        let remaining: Decimal

        var paid: Decimal { payments.values.reduce(0, +) }
    }

    /// Simula con las deudas ya en el orden en que reciben lo extra.
    /// `recordMonths`: cuántos meses guardar en detalle (0 = ninguno).
    static func run(_ ordered: [Item], extra: Decimal = 0, recordMonths: Int = maxMonths) -> (result: Result, months: [Month]) {
        guard !ordered.isEmpty else { return (Result(monthsByDebt: [:], months: 0, totalInterest: 0), []) }

        var balances = ordered.map { NSDecimalNumber(decimal: $0.balance).doubleValue }
        let rates = ordered.map { NSDecimalNumber(decimal: $0.monthlyRate).doubleValue / 100 }
        let payments = ordered.map { NSDecimalNumber(decimal: $0.payment).doubleValue }
        let budget = payments.reduce(0, +) + max(NSDecimalNumber(decimal: extra).doubleValue, 0)
        var done: [UUID: Int] = [:]
        var interest = 0.0
        var month = 0
        var months: [Month] = []
        let epsilon = 0.005

        while month < maxMonths, balances.contains(where: { $0 > epsilon }) {
            month += 1
            var paid = [Double](repeating: 0, count: balances.count)
            for index in balances.indices where balances[index] > epsilon {
                let charge = balances[index] * rates[index]
                balances[index] += charge
                interest += charge
            }
            var available = budget
            // Primero el pago de cada deuda...
            for index in balances.indices where balances[index] > epsilon {
                let pay = min(payments[index], balances[index], available)
                balances[index] -= pay
                available -= pay
                paid[index] += pay
            }
            // ...y lo que sobra (lo extra y lo que se liberó) a la que toca.
            for index in balances.indices where balances[index] > epsilon && available > epsilon {
                let pay = min(available, balances[index])
                balances[index] -= pay
                available -= pay
                paid[index] += pay
            }
            for index in balances.indices where balances[index] <= epsilon && done[ordered[index].id] == nil {
                done[ordered[index].id] = month
            }
            if month <= recordMonths {
                var byDebt: [UUID: Decimal] = [:]
                for index in paid.indices where paid[index] > epsilon {
                    byDebt[ordered[index].id] = Decimal(paid[index]).roundedTo(2)
                }
                let left = balances.reduce(0) { $0 + max($1, 0) }
                months.append(Month(number: month, payments: byDebt, remaining: Decimal(left).roundedTo(2)))
            }
        }

        let allDone = done.count == ordered.count
        let result = Result(
            monthsByDebt: done,
            months: allDone ? (done.values.max() ?? 0) : nil,
            totalInterest: Decimal(interest).roundedTo(0)
        )
        return (result, months)
    }

    /// Lo que cambia al pagar `extra` más al mes.
    struct Comparison: Equatable {
        let base: Result
        let withExtra: Result

        /// Meses que se adelanta (nil si alguna de las dos no termina).
        var monthsSooner: Int? {
            guard let before = base.months, let after = withExtra.months else { return nil }
            return before - after
        }

        var interestSaved: Decimal { max(base.totalInterest - withExtra.totalInterest, 0) }
    }

    static func compare(_ items: [Item], extra: Decimal, strategy: DebtPayoffStrategy) -> Comparison {
        Comparison(
            base: simulate(items, strategy: strategy),
            withExtra: simulate(items, extra: extra, strategy: strategy)
        )
    }

    /// El mes en que termina: hoy + `months` meses.
    static func date(afterMonths months: Int, from now: Date = Date(), calendar: Calendar = .current) -> Date {
        calendar.date(byAdding: .month, value: months, to: now) ?? now
    }

    /// «agosto de 2028».
    static func monthText(_ date: Date) -> String {
        date.formatted(.dateTime.month(.wide).year().locale(Locale.monavi))
    }

    /// Montos para el simulador de «pagar más al mes».
    static var extraOptions: [Decimal] {
        AppCountry.current == .colombia ? [50_000, 100_000, 200_000, 500_000] : [25, 50, 100, 200]
    }

    /// «2 años y 3 meses».
    static func durationText(_ months: Int) -> String {
        let years = months / 12
        let rest = months % 12
        let yearText = years == 1 ? L("1 año") : L("%@ años", "\(years)")
        let monthText = rest == 1 ? L("1 mes") : L("%@ meses", "\(rest)")
        if years == 0 { return monthText }
        if rest == 0 { return yearText }
        return L("%@ y %@", yearText, monthText)
    }
}
