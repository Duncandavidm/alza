import Foundation
import Supabase

/// Ingresos extra (1.1.7): lo que entra aparte de los ingresos fijos.
/// «Págate primero» parte de los ingresos fijos; si los pagos fijos y las
/// deudas se los llevan, se quedaba callado aunque entrara dinero extra.
/// Ahora, al anotar un ingreso que no es de los fijos, MonAvi dice qué
/// hacer con él (con los datos de la persona): primero la deuda más cara,
/// luego su meta o fondo de emergencia. En Hoy queda una tarjeta con lo
/// extra del mes que todavía no tiene plan.
struct ExtraIncomePlan: Equatable {
    let extra: Decimal
    let debt: Debt?
    let debtAmount: Decimal
    let goal: SavingsGoal?
    let saveAmount: Decimal
    let keepAmount: Decimal

    var hasActions: Bool { debtAmount > 0 || saveAmount > 0 }
}

/// Cuentas puras (ExtraIncomeTests).
enum ExtraIncomeLogic {
    /// Un ingreso es de los fijos si se parece (±10 %) a uno de ellos.
    static let fixedTolerance = Decimal(1) / Decimal(10)
    /// Con deuda: esta parte va a la deuda más cara.
    static let debtShare = Decimal(8) / Decimal(10)
    /// Sin deuda: esta parte va a la meta; el resto, libre.
    static let goalShare = Decimal(7) / Decimal(10)

    static func isFixed(_ amount: Decimal, fixedAmounts: [Decimal]) -> Bool {
        let value = abs(amount)
        return fixedAmounts.contains { fixed in
            let fixed = abs(fixed)
            return fixed > 0 && abs(value - fixed) <= fixed * fixedTolerance
        }
    }

    /// Ingresos que no son de los fijos. Sin ingresos fijos guardados no se
    /// puede saber qué es extra: nada.
    static func extraIncomes(_ transactions: [FinanceTransaction], fixedAmounts: [Decimal]) -> [FinanceTransaction] {
        guard !fixedAmounts.isEmpty else { return [] }
        return transactions.filter {
            $0.movementType == .ingreso && $0.amount > 0 && !isFixed($0.amount, fixedAmounts: fixedAmounts)
        }
    }

    /// La deuda que más cobra (sin tasa cuenta como 0). Si cobran igual, la
    /// más chica: se termina antes y libera ese pago.
    static func worstDebt(_ debts: [Debt]) -> Debt? {
        debts
            .filter { $0.status == .active && $0.balance > 0 }
            .max { lhs, rhs in
                let left = lhs.interestRateMonthly ?? 0
                let right = rhs.interestRateMonthly ?? 0
                return left == right ? lhs.balance > rhs.balance : left < right
            }
    }

    static func plan(extra: Decimal, debts: [Debt], goal: SavingsGoal?, unit: Decimal = SavingsAutomationMath.roundUpUnit) -> ExtraIncomePlan? {
        guard extra >= SavingsAutomationMath.minimumIncome else { return nil }
        let goal = goal.flatMap { $0.remainingAmount > 0 ? $0 : nil }
        if let debt = worstDebt(debts) {
            let debtAmount = min(roundDown(extra * debtShare, unit: unit), debt.balance)
            let rest = extra - debtAmount
            let save = goal.map { min(rest, $0.remainingAmount) } ?? 0
            return ExtraIncomePlan(extra: extra, debt: debt, debtAmount: debtAmount,
                                   goal: save > 0 ? goal : nil, saveAmount: save, keepAmount: rest - save)
        }
        if let goal {
            let save = min(roundDown(extra * goalShare, unit: unit), goal.remainingAmount)
            return ExtraIncomePlan(extra: extra, debt: nil, debtAmount: 0,
                                   goal: goal, saveAmount: save, keepAmount: extra - save)
        }
        return ExtraIncomePlan(extra: extra, debt: nil, debtAmount: 0, goal: nil, saveAmount: 0, keepAmount: extra)
    }

    static func roundDown(_ value: Decimal, unit: Decimal) -> Decimal {
        guard unit > 0 else { return value }
        var quotient = value / unit
        var rounded = Decimal()
        NSDecimalRound(&rounded, &quotient, 0, .down)
        return rounded * unit
    }

    static func title(_ plan: ExtraIncomePlan, monthly: Bool) -> String {
        monthly
            ? L("Este mes te entraron %@ extra", plan.extra.formatted(.appCurrency))
            : L("Te entraron %@ extra", plan.extra.formatted(.appCurrency))
    }

    static func message(_ plan: ExtraIncomePlan) -> String {
        func money(_ value: Decimal) -> String { value.formatted(.appCurrency) }
        if let debt = plan.debt, plan.debtAmount > 0 {
            let why: String
            if let rate = debt.interestRateMonthly, rate > 0 {
                why = L("«%@» te cobra %@ al mes, más de lo que rinde cualquier ahorro.", debt.creditor, "\(rate.formatted(.number.precision(.fractionLength(0...1))))%")
            } else {
                why = L("Salir antes de «%@» te libera dinero cada mes.", debt.creditor)
            }
            let what: String
            if let goal = plan.goal, plan.saveAmount > 0 {
                what = L("Abona %@ a esa deuda y aparta %@ para «%@».", money(plan.debtAmount), money(plan.saveAmount), goal.name)
            } else if plan.keepAmount > 0 {
                what = L("Abona %@ a esa deuda y deja %@ en tu cuenta como colchón.", money(plan.debtAmount), money(plan.keepAmount))
            } else {
                what = L("Abona %@ a esa deuda.", money(plan.debtAmount))
            }
            return why + " " + what
        }
        if let goal = plan.goal, plan.saveAmount > 0 {
            return plan.keepAmount > 0
                ? L("Aparta %@ para «%@» y usa %@ como quieras, sin culpa.", money(plan.saveAmount), goal.name, money(plan.keepAmount))
                : L("Apártalo para «%@»: te acerca a tu meta.", goal.name)
        }
        return L("Guárdalo como colchón para imprevistos. Si aún no tienes fondo de emergencia, créalo en Ahorro.")
    }
}

struct ExtraIncomeOffer: Identifiable, Equatable {
    let id = UUID()
    let userId: UUID
    /// De dónde sale el abono: la cuenta donde entró el dinero.
    let accountId: UUID
    let plan: ExtraIncomePlan
    let transactionIds: [UUID]
    /// La tarjeta de Hoy (todo lo extra del mes) o el aviso al anotar.
    let isMonthly: Bool
}

@MainActor
final class ExtraIncomeAdvisor: ObservableObject {
    static let shared = ExtraIncomeAdvisor()

    /// Aviso justo después de anotar un ingreso extra (RootView).
    @Published var offer: ExtraIncomeOffer?
    /// Lo extra del mes sin plan (tarjeta en Hoy).
    @Published private(set) var pending: ExtraIncomeOffer?

    private let supabase = SupabaseManager.shared.client
    private static let isOnKey = "monavi.extraIncomeAdvice"
    private static func handledKey(_ userId: UUID) -> String { "monavi.extraIncomeHandled.\(userId.uuidString)" }

    static var isOn: Bool { UserDefaults.standard.object(forKey: isOnKey) as? Bool ?? true }

    private func handledIds(_ userId: UUID) -> Set<String> {
        Set(UserDefaults.standard.stringArray(forKey: Self.handledKey(userId)) ?? [])
    }

    private func markHandled(_ ids: [UUID], userId: UUID) {
        var list = UserDefaults.standard.stringArray(forKey: Self.handledKey(userId)) ?? []
        for id in ids.map(\.uuidString) where !list.contains(id) { list.append(id) }
        UserDefaults.standard.set(Array(list.suffix(300)), forKey: Self.handledKey(userId))
    }

    private struct Context {
        let fixedAmounts: [Decimal]
        let debts: [Debt]
        let goal: SavingsGoal?
    }

    private func loadContext(userId: UUID) async -> Context {
        async let recurringRequest: [RecurringTransaction] = (try? await supabase
            .from("recurring_transactions")
            .select()
            .eq("user_id", value: userId)
            .eq("movement_type", value: MovementType.ingreso.rawValue)
            .eq("active", value: true)
            .execute()
            .value) ?? []
        async let debtsRequest: [Debt] = (try? await supabase
            .from("debts")
            .select()
            .eq("user_id", value: userId)
            .eq("status", value: DebtStatus.active.rawValue)
            .execute()
            .value) ?? []
        let goals = SavingsGoalsViewModel()
        await goals.refresh(userId: userId)
        let (recurring, debts) = await (recurringRequest, debtsRequest)
        return Context(
            fixedAmounts: recurring.map(\.amount),
            debts: debts,
            goal: SavingsAutomation.suggestedGoal(in: goals.goals, userId: userId)
        )
    }

    /// Lo llama SavingsAutomation al guardar un ingreso. true si era extra
    /// (entonces no se ofrece además «Págate primero»).
    func offerIfExtra(transactionId: UUID, transaction: NewTransaction) async -> Bool {
        guard Self.isOn else { return false }
        let context = await loadContext(userId: transaction.userId)
        guard !context.fixedAmounts.isEmpty,
              !ExtraIncomeLogic.isFixed(transaction.amount, fixedAmounts: context.fixedAmounts) else { return false }
        guard let plan = ExtraIncomeLogic.plan(extra: transaction.amount, debts: context.debts, goal: context.goal) else { return true }
        // Que la hoja del ingreso termine de cerrarse antes de preguntar.
        try? await Task.sleep(nanoseconds: 700_000_000)
        offer = ExtraIncomeOffer(userId: transaction.userId, accountId: transaction.accountId,
                                 plan: plan, transactionIds: [transactionId], isMonthly: false)
        return true
    }

    /// Tarjeta de Hoy: lo extra de este mes que todavía no tiene plan.
    func refreshPending(userId: UUID, now: Date = Date()) async {
        guard Self.isOn else { pending = nil; return }
        let calendar = Calendar.current
        let monthStart = calendar.date(from: calendar.dateComponents([.year, .month], from: now)) ?? now
        let transactions = (try? await TransactionsRepository.shared.fetchSince(userId: userId, date: monthStart, limit: 500)) ?? []
        let context = await loadContext(userId: userId)
        let handled = handledIds(userId)
        let extras = ExtraIncomeLogic.extraIncomes(transactions, fixedAmounts: context.fixedAmounts)
            .filter { !handled.contains($0.id.uuidString) }
            .sorted { $0.occurredAt > $1.occurredAt }
        let total = extras.reduce(Decimal(0)) { $0 + $1.amount }
        guard let latest = extras.first,
              let plan = ExtraIncomeLogic.plan(extra: total, debts: context.debts, goal: context.goal) else {
            pending = nil
            return
        }
        pending = ExtraIncomeOffer(userId: userId, accountId: latest.accountId, plan: plan,
                                   transactionIds: extras.map(\.id), isMonthly: true)
    }

    /// «Hacerlo»: abona a la deuda y aparta para la meta.
    func accept(_ offer: ExtraIncomeOffer) async {
        if self.offer?.id == offer.id { self.offer = nil }
        let plan = offer.plan
        var didSomething = false
        if let debt = plan.debt, plan.debtAmount > 0 {
            do {
                try await PaymentAdviceActions.payDebt(debtId: debt.id, amount: plan.debtAmount, accountId: offer.accountId,
                                                       creditor: debt.creditor, userId: offer.userId)
                didSomething = true
            } catch {}
        }
        if let goal = plan.goal, plan.saveAmount > 0 {
            let goals = SavingsGoalsViewModel()
            await goals.refresh(userId: offer.userId)
            let fresh = goals.goals.first { $0.id == goal.id } ?? goal
            do {
                try await goals.contribute(to: fresh, amount: plan.saveAmount, userId: offer.userId)
                didSomething = true
            } catch {}
        }
        guard didSomething || !plan.hasActions else { return }
        markHandled(offer.transactionIds, userId: offer.userId)
        clearPendingIfOverlaps(offer)
        NotificationCenter.default.post(name: .recurringLoggedFromNotification, object: nil)
        if didSomething && CelebrationCenter.shared.event == nil {
            CelebrationCenter.shared.celebrate(CelebrationEvent(
                emoji: "💡",
                title: L("¡Buen uso de tu dinero extra!"),
                message: L("Le diste un destino a tu dinero. Así avanzas más rápido.")
            ))
        }
        await refreshPending(userId: offer.userId)
    }

    /// «Ahora no» / la X: no se vuelve a sugerir para esos ingresos.
    func dismiss(_ offer: ExtraIncomeOffer) {
        if self.offer?.id == offer.id { self.offer = nil }
        markHandled(offer.transactionIds, userId: offer.userId)
        clearPendingIfOverlaps(offer)
    }

    private func clearPendingIfOverlaps(_ offer: ExtraIncomeOffer) {
        let ids = Set(offer.transactionIds)
        if let pending, pending.transactionIds.contains(where: { ids.contains($0) }) {
            self.pending = nil
        }
    }

    func neverAskAgain() {
        offer = nil
        pending = nil
        UserDefaults.standard.set(false, forKey: Self.isOnKey)
    }
}
