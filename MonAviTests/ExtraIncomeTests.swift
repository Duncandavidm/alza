import XCTest
@testable import MonAvi

final class ExtraIncomeTests: XCTestCase {
    private func debt(_ name: String, balance: Decimal, rate: Decimal?) -> Debt {
        Debt(
            id: UUID(), userId: UUID(), creditor: name, balance: balance, creditLimit: nil,
            interestRateMonthly: rate, minimumPayment: nil, dueDate: nil, isOverdue: false,
            status: .active, createdAt: Date(), updatedAt: Date(), paymentDay: nil
        )
    }

    private func goal(target: Decimal, current: Decimal = 0) -> SavingsGoal {
        SavingsGoal(
            id: UUID(), userId: UUID(), name: "Fondo", emoji: "🛟", targetAmount: target,
            targetDate: "2027-03-09", currentAmount: current, accountId: nil,
            createdAt: Date(), updatedAt: Date()
        )
    }

    private func income(_ amount: Decimal) -> FinanceTransaction {
        FinanceTransaction(
            id: UUID(), userId: UUID(), accountId: UUID(), amount: amount,
            movementType: .ingreso, category: "Ingreso", description: nil, tags: [],
            originalCurrency: nil, originalAmount: nil, occurredAt: Date(), createdAt: Date()
        )
    }

    func testFixedIncomeIsRecognizedWithTolerance() {
        let fixed: [Decimal] = [650, 650]
        XCTAssertTrue(ExtraIncomeLogic.isFixed(650, fixedAmounts: fixed))
        XCTAssertTrue(ExtraIncomeLogic.isFixed(640, fixedAmounts: fixed))
        XCTAssertFalse(ExtraIncomeLogic.isFixed(375, fixedAmounts: fixed))
    }

    func testExtraIncomesNeedFixedIncomes() {
        let incomes = [income(650), income(375), income(60)]
        XCTAssertEqual(ExtraIncomeLogic.extraIncomes(incomes, fixedAmounts: [650]).map(\.amount), [375, 60])
        // Sin ingresos fijos guardados no se puede saber qué es extra.
        XCTAssertTrue(ExtraIncomeLogic.extraIncomes(incomes, fixedAmounts: []).isEmpty)
    }

    func testWithExpensiveDebtMostGoesToDebtAndRestToGoal() throws {
        let plan = try XCTUnwrap(ExtraIncomeLogic.plan(
            extra: 375,
            debts: [debt("Préstamo", balance: 4000, rate: 2), debt("Tarjeta", balance: 1801.24, rate: 2)],
            goal: goal(target: 500), unit: 1
        ))
        // Misma tasa: la más chica primero.
        XCTAssertEqual(plan.debt?.creditor, "Tarjeta")
        XCTAssertEqual(plan.debtAmount, 300)
        XCTAssertEqual(plan.saveAmount, 75)
        XCTAssertEqual(plan.keepAmount, 0)
        XCTAssertTrue(plan.hasActions)
    }

    func testDebtWithoutGoalKeepsACushion() throws {
        let plan = try XCTUnwrap(ExtraIncomeLogic.plan(extra: 100, debts: [debt("Tarjeta", balance: 50, rate: 3)], goal: nil, unit: 1))
        XCTAssertEqual(plan.debtAmount, 50)
        XCTAssertEqual(plan.saveAmount, 0)
        XCTAssertEqual(plan.keepAmount, 50)
    }

    func testNoDebtGoesToGoalAndRestIsFree() throws {
        let plan = try XCTUnwrap(ExtraIncomeLogic.plan(extra: 300, debts: [], goal: goal(target: 500, current: 400), unit: 1))
        XCTAssertNil(plan.debt)
        XCTAssertEqual(plan.saveAmount, 100)
        XCTAssertEqual(plan.keepAmount, 200)
    }

    func testNothingToDoStillAdvises() throws {
        let plan = try XCTUnwrap(ExtraIncomeLogic.plan(extra: 300, debts: [], goal: nil, unit: 1))
        XCTAssertFalse(plan.hasActions)
        XCTAssertFalse(ExtraIncomeLogic.message(plan).isEmpty)
        XCTAssertNil(ExtraIncomeLogic.plan(extra: 5, debts: [], goal: nil, unit: 1))
    }
}
