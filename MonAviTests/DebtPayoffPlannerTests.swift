import XCTest
@testable import MonAvi

/// «Tu fecha de libertad» (1.1.5): cuándo se termina cada deuda, todas
/// juntas, y cuánto cambia pagando algo extra.
final class DebtPayoffPlannerTests: XCTestCase {
    private func item(_ name: String, _ balance: Decimal, rate: Decimal = 0, payment: Decimal) -> DebtPayoffPlanner.Item {
        DebtPayoffPlanner.Item(id: UUID(), name: name, balance: balance, monthlyRate: rate, payment: payment)
    }

    func testNoInterestIsSimpleDivision() {
        let result = DebtPayoffPlanner.simulate([item("Préstamo", 1000, payment: 100)], strategy: .avalanche)
        XCTAssertEqual(result.months, 10)
        XCTAssertEqual(result.totalInterest, 0)
    }

    func testInterestAddsMonths() {
        let result = DebtPayoffPlanner.simulate([item("Visa", 1000, rate: 2, payment: 100)], strategy: .avalanche)
        XCTAssertEqual(result.months, 12)
        XCTAssertGreaterThan(result.totalInterest, 100)
        XCTAssertLessThan(result.totalInterest, 150)
    }

    func testPaymentBelowInterestNeverEnds() {
        let result = DebtPayoffPlanner.simulate([item("Tarjeta", 1000, rate: 5, payment: 40)], strategy: .avalanche)
        XCTAssertNil(result.months)
        XCTAssertFalse(result.debtFree)
        XCTAssertTrue(result.monthsByDebt.isEmpty)
    }

    func testFreedPaymentRollsToTheNextDebt() {
        let small = item("Celular", 300, payment: 100)
        let big = item("Préstamo", 1000, payment: 100)
        let result = DebtPayoffPlanner.simulate([big, small], strategy: .snowball)
        XCTAssertEqual(result.monthsByDebt[small.id], 3)
        // Desde el mes 4 el préstamo recibe 200 al mes.
        XCTAssertEqual(result.monthsByDebt[big.id], 7)
        XCTAssertEqual(result.months, 7)
    }

    func testStrategiesOrderDifferently() {
        let small = item("Celular", 300, rate: 1, payment: 30)
        let expensive = item("Tarjeta", 2000, rate: 3.5, payment: 80)
        XCTAssertEqual(DebtPayoffPlanner.order([small, expensive], strategy: .avalanche).first?.id, expensive.id)
        XCTAssertEqual(DebtPayoffPlanner.order([small, expensive], strategy: .snowball).first?.id, small.id)
        // Avalancha paga menos intereses que bola de nieve.
        let avalanche = DebtPayoffPlanner.simulate([small, expensive], extra: 100, strategy: .avalanche)
        let snowball = DebtPayoffPlanner.simulate([small, expensive], extra: 100, strategy: .snowball)
        XCTAssertLessThanOrEqual(avalanche.totalInterest, snowball.totalInterest)
    }

    func testExtraPaymentEndsSoonerAndSavesInterest() {
        let comparison = DebtPayoffPlanner.compare([item("Visa", 3000, rate: 2.5, payment: 120)], extra: 50, strategy: .avalanche)
        XCTAssertGreaterThan(comparison.monthsSooner ?? 0, 0)
        XCTAssertGreaterThan(comparison.interestSaved, 0)
    }

    func testExtraCanRescueADebtThatNeverEnds() {
        let comparison = DebtPayoffPlanner.compare([item("Tarjeta", 1000, rate: 5, payment: 40)], extra: 50, strategy: .avalanche)
        XCTAssertNil(comparison.base.months)
        XCTAssertNotNil(comparison.withExtra.months)
        XCTAssertNil(comparison.monthsSooner)
    }

    func testDurationText() {
        XCTAssertEqual(DebtPayoffPlanner.durationText(1), "1 mes")
        XCTAssertEqual(DebtPayoffPlanner.durationText(12), "1 año")
        XCTAssertEqual(DebtPayoffPlanner.durationText(27), "2 años y 3 meses")
    }
}
