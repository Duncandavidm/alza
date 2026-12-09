import XCTest
@testable import MonAvi

/// «Págate primero» y «Redondeo» (1.1.5).
final class SavingsAutomationTests: XCTestCase {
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

    func testPayYourselfFirstIsTenPercentRoundedDown() {
        XCTAssertEqual(SavingsAutomationMath.payYourselfFirstAmount(income: 455), 45)
        XCTAssertEqual(SavingsAutomationMath.payYourselfFirstAmount(income: 1_000), 100)
    }

    func testSmallIncomeIsNotOffered() {
        XCTAssertNil(SavingsAutomationMath.payYourselfFirstAmount(income: 15))
    }

    func testRoundUpDifference() {
        XCTAssertEqual(SavingsAutomationMath.roundUpDifference(expense: Decimal(string: "-4.35")!), Decimal(string: "0.65")!)
        XCTAssertEqual(SavingsAutomationMath.roundUpDifference(expense: -5), 0)
        XCTAssertEqual(SavingsAutomationMath.roundUpDifference(expense: 0), 0)
    }

    func testColombiaUnits() {
        AppCountry.current = .colombia
        XCTAssertEqual(SavingsAutomationMath.payYourselfFirstAmount(income: 2_345_000), 234_000)
        XCTAssertNil(SavingsAutomationMath.payYourselfFirstAmount(income: 80_000))
        XCTAssertEqual(SavingsAutomationMath.roundUpDifference(expense: -12_300), 700)
    }
}
