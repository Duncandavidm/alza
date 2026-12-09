import XCTest
@testable import MonAvi

/// «Fondo de emergencia por escalones» (1.1.5): $500, luego 1, 3 y 6
/// meses de gastos.
final class EmergencyFundLadderTests: XCTestCase {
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

    func testFourStepsWithRoundAmounts() {
        let steps = EmergencyFundLadder.steps(monthlySpending: 1_453.27)
        XCTAssertEqual(steps.map(\.amount), [500, 1_460, 4_360, 8_720])
        XCTAssertEqual(steps.map(\.number), [1, 2, 3, 4])
    }

    func testWithoutSpendingOnlyTheStarter() {
        let steps = EmergencyFundLadder.steps(monthlySpending: 0)
        XCTAssertEqual(steps.map(\.amount), [500])
    }

    func testSkipsStepsThatDoNotGrow() {
        // Un mes de gastos ($300) es menos que el primer colchón: se salta.
        let steps = EmergencyFundLadder.steps(monthlySpending: 300)
        XCTAssertEqual(steps.map(\.amount), [500, 900, 1_800])
        XCTAssertEqual(steps.map(\.number), [1, 2, 3])
    }

    func testCurrentStepAndCompleted() {
        let steps = EmergencyFundLadder.steps(monthlySpending: 1_000)
        XCTAssertEqual(EmergencyFundLadder.currentStep(saved: 0, steps: steps)?.amount, 500)
        XCTAssertEqual(EmergencyFundLadder.currentStep(saved: 500, steps: steps)?.amount, 1_000)
        XCTAssertEqual(EmergencyFundLadder.completedCount(saved: 500, steps: steps), 1)
        XCTAssertEqual(EmergencyFundLadder.completedCount(saved: 3_500, steps: steps), 3)
        XCTAssertNil(EmergencyFundLadder.currentStep(saved: 6_000, steps: steps))
    }

    func testRoundUp() {
        XCTAssertEqual(EmergencyFundLadder.roundUp(1_453.27, to: 10), 1_460)
        XCTAssertEqual(EmergencyFundLadder.roundUp(1_460, to: 10), 1_460)
        XCTAssertEqual(EmergencyFundLadder.roundUp(1_210_000, to: 50_000), 1_250_000)
    }

    func testColombiaStarter() {
        AppCountry.current = .colombia
        let steps = EmergencyFundLadder.steps(monthlySpending: 1_210_000)
        XCTAssertEqual(steps.map(\.amount), [2_000_000, 3_650_000, 7_300_000])
    }
}
