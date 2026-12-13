import XCTest
@testable import MonAvi

/// «Tu plan en 4 pasos» > Ahorro automático (1.1.7).
final class AutoSavingsTests: XCTestCase {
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

    func testLevelsAreFiveTenAndTwentyPercent() {
        XCTAssertEqual(AutoSavingsPlanner.monthly(income: 1_300, level: .small), 65)
        XCTAssertEqual(AutoSavingsPlanner.monthly(income: 1_300, level: .medium), 130)
        XCTAssertEqual(AutoSavingsPlanner.monthly(income: 1_300, level: .aggressive), 260)
        XCTAssertEqual(AutoSavingsLevel.small.next, .medium)
        XCTAssertNil(AutoSavingsLevel.aggressive.next)
    }

    func testSimulationReachesTheTarget() {
        let simulation = AutoSavingsPlanner.simulate(income: 1_300, level: .medium, saved: 0, target: 500)
        XCTAssertEqual(simulation.monthly, 130)
        XCTAssertEqual(simulation.sixMonths, 780)
        XCTAssertEqual(simulation.twelveMonths, 1_560)
        XCTAssertEqual(simulation.monthsToTarget, 4)
        XCTAssertNil(AutoSavingsPlanner.simulate(income: 0, level: .medium, saved: 0, target: 500).monthsToTarget)
        XCTAssertEqual(AutoSavingsPlanner.simulate(income: 1_300, level: .small, saved: 600, target: 500).monthsToTarget, 0)
    }

    func testNextTargetIsStarterThenThreeMonths() {
        XCTAssertEqual(AutoSavingsPlanner.nextTarget(saved: 100, monthlySpending: 1_000), 500)
        XCTAssertEqual(AutoSavingsPlanner.nextTarget(saved: 600, monthlySpending: 1_000), 3_000)
        XCTAssertEqual(AutoSavingsPlanner.threeMonthFund(monthlySpending: 1_234), 3_710)
    }

    func testHierarchyMarksWhereYouAre() {
        let start = AutoSavingsPlanner.hierarchy(saved: 0, monthlySpending: 1_000, totalDebt: 5_800, hasGoals: true)
        XCTAssertEqual(start.map(\.status), [.current, .upcoming, .upcoming, .upcoming])
        let later = AutoSavingsPlanner.hierarchy(saved: 600, monthlySpending: 1_000, totalDebt: 0, hasGoals: false)
        XCTAssertEqual(later.map(\.status), [.done, .done, .current, .upcoming])
    }

    func testPayYourselfFirstAcceptsUpToTwentyPercent() {
        XCTAssertEqual(SavingsAutomationMath.payYourselfFirstAmount(income: 1_000, share: AutoSavingsLevel.aggressive.share), 200)
        XCTAssertEqual(SavingsAutomationMath.payYourselfFirstAmount(income: 1_000, share: Decimal(1) / Decimal(2)), 200)
        XCTAssertEqual(SavingsAutomationMath.payYourselfFirstAmount(income: 1_000, share: AutoSavingsLevel.small.share), 50)
    }
}
