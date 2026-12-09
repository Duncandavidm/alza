import XCTest
@testable import MonAvi

/// Metas que caben en el bolsillo (1.1.5): la cuota sale de lo que le
/// queda libre y, con deudas caras, primero van las deudas.
final class GoalPlannerTests: XCTestCase {
    private var savedCountry: AppCountry = .panama

    override func setUp() {
        super.setUp()
        savedCountry = AppCountry.current
        AppCountry.current = .panama
    }

    override func tearDown() {
        AppCountry.current = savedCountry
        super.tearDown()
    }

    private func snapshot(income: Decimal, fixed: Decimal, debts: [FinancialSnapshot.DebtInput] = []) -> FinancialSnapshot {
        FinancialSnapshot(monthlyIncome: income, fixedExpenses: fixed, debts: debts, cash: 0, savings: 0)
    }

    private func plan(_ target: Decimal, months: Int, _ snapshot: FinancialSnapshot) -> GoalPlanner.Plan {
        GoalPlanner.plan([GoalPlanner.Request(target: target, preferredMonths: months)], snapshot: snapshot)[0]
    }

    /// Le quedan $10 al mes: no se le piden $200; la meta queda lejísimos
    /// y el mensaje es liberar dinero primero.
    func testTenDollarsLeftIsNotAskedForTwoHundred() {
        let result = plan(2_400, months: 12, snapshot(income: 1_000, fixed: 990))
        XCTAssertLessThanOrEqual(result.monthly, 10)
        XCTAssertFalse(result.onTime)
        XCTAssertTrue(result.tooFar)
        XCTAssertFalse(GoalPlanner.text(for: result).isEmpty)
    }

    func testFitsOnTime() {
        let result = plan(2_400, months: 12, snapshot(income: 2_000, fixed: 1_000))
        XCTAssertEqual(result.monthly, 200)
        XCTAssertEqual(result.months, 12)
        XCTAssertEqual(result.startMonth, 1)
        XCTAssertTrue(result.onTime)
        XCTAssertFalse(result.debtsFirst)
    }

    /// Libres $400: la mitad ($200) va a metas, no los $300 que pide el plazo.
    func testTooTightTakesLonger() {
        let result = plan(3_600, months: 12, snapshot(income: 2_000, fixed: 1_600))
        XCTAssertEqual(result.monthly, 200)
        XCTAssertEqual(result.months, 18)
        XCTAssertFalse(result.onTime)
        XCTAssertFalse(result.tooFar)
    }

    /// Tarjeta al 4 % al mes: mientras la paga aparta poco ($71, el 10 %
    /// de lo libre); al terminar (mes 10) sube a lo que pide la meta.
    func testExpensiveDebtGoesFirst() {
        let card = FinancialSnapshot.DebtInput(name: "Tarjeta", balance: 3_000, minimumPayment: 90, monthlyRate: 4)
        let result = plan(2_400, months: 12, snapshot(income: 1_500, fixed: 700, debts: [card]))
        XCTAssertTrue(result.debtsFirst)
        XCTAssertEqual(result.monthly, 71)
        XCTAssertEqual(result.debtFreeMonths, 10)
        XCTAssertEqual(result.laterMonthly, 200)
        XCTAssertEqual(result.months, 19)
        XCTAssertFalse(result.onTime)
    }

    func testOverdueDebtGoesFirst() {
        let loan = FinancialSnapshot.DebtInput(name: "Préstamo", balance: 500, minimumPayment: 50, isOverdue: true)
        XCTAssertTrue(GoalPlanner.debtsFirst(snapshot(income: 2_000, fixed: 800, debts: [loan])))
    }

    func testCheapDebtDoesNotBlockSaving() {
        let car = FinancialSnapshot.DebtInput(name: "Auto", balance: 1_000, minimumPayment: 100, monthlyRate: 1)
        XCTAssertFalse(GoalPlanner.debtsFirst(snapshot(income: 3_000, fixed: 1_000, debts: [car])))
    }

    func testNoFreeMoney() {
        let tight = snapshot(income: 1_000, fixed: 1_100)
        let result = plan(1_000, months: 12, tight)
        XCTAssertEqual(result.monthly, 0)
        XCTAssertEqual(result.startMonth, 0)
        XCTAssertNil(result.months)
        XCTAssertTrue(result.tooFar)
        XCTAssertFalse(GoalPlanner.text(for: result).isEmpty)
        XCTAssertEqual(GoalPlanner.payYourselfFirstShare(tight), 0)
        XCTAssertNil(SavingsAutomationMath.payYourselfFirstAmount(income: 1_000, share: 0))
    }

    /// Dos metas con $200 libres: la primera toma lo suyo y la segunda
    /// espera a que termine.
    func testSecondGoalWaitsForTheFirst() {
        let plans = GoalPlanner.plan([
            GoalPlanner.Request(target: 2_400, preferredMonths: 12),
            GoalPlanner.Request(target: 600, preferredMonths: 12)
        ], snapshot: snapshot(income: 2_000, fixed: 1_600))
        XCTAssertEqual(plans[0].months, 12)
        XCTAssertEqual(plans[1].startMonth, 13)
        XCTAssertEqual(plans[1].monthly, 50)
        XCTAssertEqual(plans[1].months, 24)
    }

    func testGoalsShareWhatIsLeft() {
        let plans = GoalPlanner.plan([
            GoalPlanner.Request(target: 1_200, preferredMonths: 12),
            GoalPlanner.Request(target: 2_400, preferredMonths: 12)
        ], snapshot: snapshot(income: 2_000, fixed: 1_600))
        XCTAssertEqual(plans[0].monthly, 100)
        XCTAssertEqual(plans[0].months, 12)
        XCTAssertEqual(plans[1].monthly, 100)
        XCTAssertEqual(plans[1].months, 18)
    }

    func testPayYourselfFirstShare() {
        XCTAssertEqual(GoalPlanner.payYourselfFirstShare(snapshot(income: 2_000, fixed: 1_000)), Decimal(1) / Decimal(10))
        XCTAssertEqual(GoalPlanner.payYourselfFirstShare(snapshot(income: 0, fixed: 0)), Decimal(1) / Decimal(10))

        let card = FinancialSnapshot.DebtInput(name: "Tarjeta", balance: 3_000, minimumPayment: 90, monthlyRate: 4)
        let withDebt = snapshot(income: 1_500, fixed: 700, debts: [card])
        let share = GoalPlanner.payYourselfFirstShare(withDebt)
        XCTAssertGreaterThan(share, 0)
        XCTAssertLessThan(share, Decimal(1) / Decimal(10))
        let amount = SavingsAutomationMath.payYourselfFirstAmount(income: 1_500, share: share) ?? 0
        XCTAssertGreaterThanOrEqual(amount, 70)
        XCTAssertLessThanOrEqual(amount, 71)
    }
}
