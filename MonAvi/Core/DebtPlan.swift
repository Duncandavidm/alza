import Foundation
import Supabase

/// «Tu plan en 4 pasos» > Salir de deudas (1.1.7): compara bola de nieve,
/// avalancha e híbrida, recomienda una, arma el plan mes a mes y sigue si
/// la persona va adelantada o atrasada. Lógica pura en `DebtPlanMath` y
/// `DebtPlanTracking` (DebtPlanTests); guardar y leer en `DebtPlanRepository`.
enum DebtPlanStrategy: String, CaseIterable, Identifiable, Codable {
    case snowball
    case avalanche
    case hybrid

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .snowball: return L("Bola de nieve")
        case .avalanche: return L("Avalancha")
        case .hybrid: return L("Híbrida")
        }
    }

    var explanation: String {
        switch self {
        case .snowball: return L("La más pequeña primero: terminas una pronto y ganas impulso.")
        case .avalanche: return L("La de interés más alto primero: pagas menos intereses.")
        case .hybrid: return L("La de interés más alto primero, pero si una se termina en 3 meses o menos, va antes.")
        }
    }
}

enum DebtPlanMath {
    typealias Item = DebtPayoffPlanner.Item

    /// Híbrida: una deuda que se termina en estos meses (con su pago más lo
    /// extra) va primero, para tener una victoria rápida.
    static let quickWinMonths: Decimal = 3

    static func order(_ items: [Item], strategy: DebtPlanStrategy, extra: Decimal) -> [Item] {
        switch strategy {
        case .snowball:
            return DebtPayoffPlanner.order(items, strategy: .snowball)
        case .avalanche:
            return DebtPayoffPlanner.order(items, strategy: .avalanche)
        case .hybrid:
            let quick = items
                .filter { $0.balance <= ($0.payment + max(extra, 0)) * quickWinMonths }
                .sorted { $0.balance != $1.balance ? $0.balance < $1.balance : $0.monthlyRate > $1.monthlyRate }
            let quickIds = Set(quick.map(\.id))
            return quick + DebtPayoffPlanner.order(items.filter { !quickIds.contains($0.id) }, strategy: .avalanche)
        }
    }

    /// Lo que se paga en total al mes: los pagos de cada deuda más lo extra.
    static func monthlyBudget(_ items: [Item], extra: Decimal) -> Decimal {
        items.reduce(0) { $0 + $1.payment } + max(extra, 0)
    }

    struct Option: Identifiable, Equatable {
        let strategy: DebtPlanStrategy
        let ordered: [Item]
        let result: DebtPayoffPlanner.Result
        /// Mes en que termina la primera deuda.
        let firstPaidMonth: Int?

        var id: String { strategy.id }
        var firstDebt: Item? { ordered.first }
    }

    static func options(_ items: [Item], extra: Decimal) -> [Option] {
        DebtPlanStrategy.allCases.map { strategy in
            let ordered = order(items, strategy: strategy, extra: extra)
            let result = DebtPayoffPlanner.run(ordered, extra: extra, recordMonths: 0).result
            return Option(
                strategy: strategy,
                ordered: ordered,
                result: result,
                firstPaidMonth: result.monthsByDebt.values.min()
            )
        }
    }

    /// Diferencias de intereses menores a esto se toman como iguales.
    static func interestTolerance(_ options: [Option]) -> Decimal {
        let top = options.map(\.result.totalInterest).max() ?? 0
        return max(1, (top / 200).roundedTo(0))
    }

    /// La que menos intereses cobra; si cuestan lo mismo, la que da antes
    /// la primera victoria (en el orden bola de nieve, híbrida, avalancha).
    /// nil si con lo que paga no termina ninguna.
    static func recommended(_ options: [Option]) -> Option? {
        let finishing = options.filter(\.result.debtFree)
        guard let cheapest = finishing.map(\.result.totalInterest).min() else { return nil }
        let tolerance = interestTolerance(finishing)
        let preference: [DebtPlanStrategy] = [.snowball, .hybrid, .avalanche]
        return finishing
            .filter { $0.result.totalInterest - cheapest <= tolerance }
            .min { lhs, rhs in
                let left = lhs.firstPaidMonth ?? Int.max
                let right = rhs.firstPaidMonth ?? Int.max
                if left != right { return left < right }
                return (preference.firstIndex(of: lhs.strategy) ?? 0) < (preference.firstIndex(of: rhs.strategy) ?? 0)
            }
    }

    /// Por qué se recomienda, en dos o tres frases.
    static func recommendationText(_ options: [Option], items: [Item]) -> String {
        guard let best = recommended(options), let first = best.firstDebt else {
            return L("Con lo que pagas hoy, el interés se come el pago de alguna deuda y no terminas. Sube lo extra hasta que aparezca una fecha.")
        }
        if items.count == 1 {
            return L("Con una sola deuda no hay que elegir: todo lo extra va a «%@».", first.name)
        }
        let firstText = best.firstPaidMonth.map { DebtPayoffPlanner.durationText($0) } ?? ""
        let start = L("Empieza por «%@»: la terminas en %@ y lo que pagabas en ella pasa sola a la siguiente.", first.name, firstText)
        let finishing = options.filter(\.result.debtFree)
        let interests = finishing.map(\.result.totalInterest)
        let spread = (interests.max() ?? 0) - (interests.min() ?? 0)
        if spread <= interestTolerance(finishing) {
            let rates = Set(items.map(\.monthlyRate))
            if rates.count == 1, let rate = rates.first, rate > 0 {
                return L("Tus deudas cobran el mismo interés (%@), así que las tres formas te cuestan lo mismo.", CreditCardMath.rateText(monthly: rate))
                    + " " + start
            }
            return L("Las tres formas te cuestan casi lo mismo en intereses.") + " " + start
        }
        let worst = interests.max() ?? 0
        let saved = worst - best.result.totalInterest
        return L("%@ te ahorra %@ en intereses frente a la más cara.", best.strategy.displayName, saved.formatted(.appCurrency))
            + " " + start
    }

    // MARK: - Mes a mes

    struct Payment: Equatable {
        let id: UUID
        let name: String
        let amount: Decimal
    }

    /// Un tramo del plan: de tal mes a tal mes se paga lo mismo, hasta que
    /// se termina una deuda.
    struct Phase: Equatable {
        let fromMonth: Int
        let toMonth: Int
        let payments: [Payment]
        /// Las deudas que se terminan en `toMonth`.
        let finished: [Payment]
        let isLast: Bool
    }

    static func phases(_ ordered: [Item], extra: Decimal) -> [Phase] {
        let (result, months) = DebtPayoffPlanner.run(ordered, extra: extra)
        guard result.debtFree, !months.isEmpty else { return [] }
        let finishMonths = Array(Set(result.monthsByDebt.values)).sorted()
        var start = 1
        var phases: [Phase] = []
        for (index, finish) in finishMonths.enumerated() where finish >= start {
            guard let first = months.first(where: { $0.number == start }) else { continue }
            let payments = ordered.compactMap { item -> Payment? in
                guard let amount = first.payments[item.id], amount > 0 else { return nil }
                return Payment(id: item.id, name: item.name, amount: amount)
            }
            let finished = ordered
                .filter { result.monthsByDebt[$0.id] == finish }
                .map { Payment(id: $0.id, name: $0.name, amount: 0) }
            phases.append(Phase(
                fromMonth: start,
                toMonth: finish,
                payments: payments,
                finished: finished,
                isLast: index == finishMonths.count - 1
            ))
            start = finish + 1
        }
        return phases
    }
}

/// El plan que eligió la persona (tabla debt_plans, 0120).
struct SavedDebtPlan: Codable, Equatable {
    struct StartDebt: Codable, Equatable {
        let id: UUID
        let name: String
        let balance: Decimal
        let monthlyRate: Decimal
        let payment: Decimal

        enum CodingKeys: String, CodingKey {
            case id, name, balance, payment
            case monthlyRate = "monthly_rate"
        }

        var item: DebtPayoffPlanner.Item {
            DebtPayoffPlanner.Item(id: id, name: name, balance: balance, monthlyRate: monthlyRate, payment: payment)
        }
    }

    let userId: UUID
    var strategy: DebtPlanStrategy
    var extra: Decimal
    var monthlyBudget: Decimal
    /// yyyy-MM-dd, día local en que lo eligió.
    var startedOn: String
    var startDebts: [StartDebt]
    /// Lo que debía al final de cada mes: {"2027-01": 5543.1}.
    var monthBalances: [String: Decimal]

    enum CodingKeys: String, CodingKey {
        case userId = "user_id"
        case strategy, extra
        case monthlyBudget = "monthly_budget"
        case startedOn = "started_on"
        case startDebts = "start_debts"
        case monthBalances = "month_balances"
    }

    var startItems: [DebtPayoffPlanner.Item] { startDebts.map(\.item) }
    var startDate: Date { DebtPlanTracking.date(from: startedOn) }
}

enum DebtPlanTracking {
    private static let dayFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd"
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.locale = Locale(identifier: "en_US_POSIX")
        return formatter
    }()

    static func dayString(_ date: Date) -> String { dayFormatter.string(from: date) }
    static func date(from string: String) -> Date { dayFormatter.date(from: string) ?? Date() }

    static func startOfMonth(_ date: Date, calendar: Calendar = .current) -> Date {
        calendar.date(from: calendar.dateComponents([.year, .month], from: date)) ?? date
    }

    /// «2027-01».
    static func key(_ date: Date, calendar: Calendar = .current) -> String {
        let parts = calendar.dateComponents([.year, .month], from: date)
        return String(format: "%04d-%02d", parts.year ?? 0, parts.month ?? 0)
    }

    /// Mes del plan de una fecha: 1 = el mes siguiente al que lo eligió.
    /// Lo pagado el mismo mes en que lo eligió cuenta para el mes 1.
    static func monthIndex(of date: Date, startedOn: Date, calendar: Calendar = .current) -> Int {
        let months = calendar.dateComponents([.month], from: startOfMonth(startedOn, calendar: calendar), to: startOfMonth(date, calendar: calendar)).month ?? 0
        return max(months, 1)
    }

    /// Primer día del mes `index` del plan.
    static func month(_ index: Int, startedOn: Date, calendar: Calendar = .current) -> Date {
        calendar.date(byAdding: .month, value: index, to: startOfMonth(startedOn, calendar: calendar)) ?? startedOn
    }

    struct PaidAmount: Equatable {
        let date: Date
        let amount: Decimal
    }

    struct Row: Identifiable, Equatable {
        let index: Int
        let month: Date
        /// Lo que dice el plan para ese mes.
        let planned: Decimal
        /// Lo que pagó (nil en meses que no han llegado).
        let paid: Decimal?
        /// Lo que debía al final (o debe hoy, o debería según el plan).
        let remaining: Decimal?
        let isProjection: Bool
        let isCurrent: Bool

        var id: Int { index }
    }

    enum Status: Equatable {
        case ahead(Decimal)
        case behind(Decimal)
        case onTrack
    }

    struct Progress: Equatable {
        let rows: [Row]
        let status: Status
        let currentIndex: Int
        /// Lo que falta pagar este mes según el plan.
        let dueThisMonth: Decimal
        let paidThisMonth: Decimal
        /// Meses desde hoy hasta quedar sin deudas con las deudas de hoy.
        let monthsLeft: Int?
        /// Parte del total inicial que ya pagó (0...1).
        let share: Double
    }

    static func progress(
        plan: SavedDebtPlan,
        currentItems: [DebtPayoffPlanner.Item],
        payments: [PaidAmount],
        now: Date = Date(),
        calendar: Calendar = .current
    ) -> Progress {
        let started = plan.startDate
        let startOrdered = DebtPlanMath.order(plan.startItems, strategy: plan.strategy, extra: plan.extra)
        let planned = DebtPayoffPlanner.run(startOrdered, extra: plan.extra).months
        let currentOrdered = DebtPlanMath.order(currentItems, strategy: plan.strategy, extra: plan.extra)
        let (currentResult, projection) = DebtPayoffPlanner.run(currentOrdered, extra: plan.extra)
        let startTotal = plan.startItems.reduce(Decimal(0)) { $0 + $1.balance }
        let currentTotal = currentItems.reduce(Decimal(0)) { $0 + $1.balance }
        let currentIndex = monthIndex(of: now, startedOn: started, calendar: calendar)

        var paidByIndex: [Int: Decimal] = [:]
        for payment in payments where payment.date >= startOfMonth(started, calendar: calendar) {
            paidByIndex[monthIndex(of: payment.date, startedOn: started, calendar: calendar), default: 0] += payment.amount
        }

        func plannedPayment(_ index: Int) -> Decimal {
            index >= 1 && index <= planned.count ? planned[index - 1].paid : 0
        }
        func plannedRemaining(_ index: Int) -> Decimal {
            if index <= 0 { return startTotal }
            return index <= planned.count ? planned[index - 1].remaining : 0
        }

        let lastIndex = max(min(max(currentIndex + 2, 4), max(planned.count, currentIndex)), currentIndex)
        var rows: [Row] = []
        for index in 1...max(lastIndex, 1) {
            let remaining: Decimal?
            var isProjection = false
            if index < currentIndex {
                remaining = plan.monthBalances[key(month(index, startedOn: started, calendar: calendar), calendar: calendar)]
            } else if index == currentIndex {
                remaining = currentTotal
            } else {
                let offset = index - currentIndex
                remaining = offset <= projection.count ? projection[offset - 1].remaining : 0
                isProjection = true
            }
            rows.append(Row(
                index: index,
                month: month(index, startedOn: started, calendar: calendar),
                planned: plannedPayment(index),
                paid: index <= currentIndex ? (paidByIndex[index] ?? 0) : nil,
                remaining: remaining,
                isProjection: isProjection,
                isCurrent: index == currentIndex
            ))
        }

        let paidNow = paidByIndex[currentIndex] ?? 0
        let due = max(plannedPayment(currentIndex) - paidNow, 0)
        // Si ya hizo el pago del mes, se compara con el plan al final del
        // mes; si no, con el final del mes anterior.
        let expected = due <= Decimal(string: "0.5")! ? plannedRemaining(currentIndex) : plannedRemaining(currentIndex - 1)
        let difference = expected - currentTotal
        let tolerance = max(plan.monthlyBudget / 10, SavingsAutomationMath.roundUpUnit)
        let status: Status
        if difference > tolerance {
            status = .ahead(difference.roundedTo(0))
        } else if difference < -tolerance {
            status = .behind((-difference).roundedTo(0))
        } else {
            status = .onTrack
        }
        let share = startTotal > 0
            ? min(max(NSDecimalNumber(decimal: (startTotal - currentTotal) / startTotal).doubleValue, 0), 1)
            : 0

        return Progress(
            rows: rows,
            status: status,
            currentIndex: currentIndex,
            dueThisMonth: due.roundedTo(2),
            paidThisMonth: paidNow,
            monthsLeft: currentResult.months,
            share: share
        )
    }

    /// «ene 2027» / «ene – jul 2027».
    static func monthLabel(_ date: Date) -> String {
        date.formatted(.dateTime.month(.abbreviated).year().locale(Locale.monavi))
    }

    static func rangeLabel(from: Date, to: Date, calendar: Calendar = .current) -> String {
        if calendar.isDate(from, equalTo: to, toGranularity: .month) { return monthLabel(from) }
        if calendar.isDate(from, equalTo: to, toGranularity: .year) {
            return "\(from.formatted(.dateTime.month(.abbreviated).locale(Locale.monavi))) – \(monthLabel(to))"
        }
        return "\(monthLabel(from)) – \(monthLabel(to))"
    }
}

/// Guarda y lee el plan y los pagos (0120).
enum DebtPlanRepository {
    private static var supabase: SupabaseClient { SupabaseManager.shared.client }

    struct PaymentRow: Decodable {
        let debtId: UUID?
        let amount: Decimal
        let paidOn: String

        enum CodingKeys: String, CodingKey {
            case amount
            case debtId = "debt_id"
            case paidOn = "paid_on"
        }
    }

    static func load(userId: UUID) async throws -> SavedDebtPlan? {
        let rows: [SavedDebtPlan] = try await supabase
            .from("debt_plans")
            .select("user_id, strategy, extra, monthly_budget, started_on, start_debts, month_balances")
            .eq("user_id", value: userId)
            .limit(1)
            .execute()
            .value
        return rows.first
    }

    static func save(_ plan: SavedDebtPlan) async throws {
        try await supabase.from("debt_plans").upsert(plan, onConflict: "user_id").execute()
    }

    /// Lo que debe este mes, para la columna «Te queda» de meses pasados.
    static func saveMonthBalance(_ plan: SavedDebtPlan, total: Decimal, now: Date = Date()) async -> SavedDebtPlan {
        let key = DebtPlanTracking.key(now)
        let value = total.roundedTo(2)
        guard plan.monthBalances[key] != value else { return plan }
        var updated = plan
        updated.monthBalances[key] = value
        struct Update: Encodable {
            let monthBalances: [String: Decimal]
            enum CodingKeys: String, CodingKey { case monthBalances = "month_balances" }
        }
        _ = try? await supabase
            .from("debt_plans")
            .update(Update(monthBalances: updated.monthBalances))
            .eq("user_id", value: plan.userId)
            .execute()
        return updated
    }

    static func delete(userId: UUID) async throws {
        try await supabase.from("debt_plans").delete().eq("user_id", value: userId).execute()
    }

    static func payments(userId: UUID, since: Date) async throws -> [DebtPlanTracking.PaidAmount] {
        let rows: [PaymentRow] = try await supabase
            .from("debt_payments")
            .select("debt_id, amount, paid_on")
            .eq("user_id", value: userId)
            .gte("paid_on", value: DebtPlanTracking.dayString(DebtPlanTracking.startOfMonth(since)))
            .order("paid_on", ascending: true)
            .execute()
            .value
        return rows.map { DebtPlanTracking.PaidAmount(date: DebtPlanTracking.date(from: $0.paidOn), amount: $0.amount) }
    }

    /// Lo llama PaymentAdviceActions.payDebt: si falla, el pago igual quedó.
    static func recordPayment(userId: UUID, debtId: UUID, amount: Decimal, on date: Date = Date()) async {
        struct NewPayment: Encodable {
            let userId: UUID
            let debtId: UUID
            let amount: Decimal
            let paidOn: String
            enum CodingKeys: String, CodingKey {
                case amount
                case userId = "user_id"
                case debtId = "debt_id"
                case paidOn = "paid_on"
            }
        }
        guard amount > 0 else { return }
        _ = try? await supabase
            .from("debt_payments")
            .insert(NewPayment(userId: userId, debtId: debtId, amount: abs(amount).roundedTo(2), paidOn: DebtPlanTracking.dayString(date)))
            .execute()
    }
}
