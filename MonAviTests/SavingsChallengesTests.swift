import XCTest
@testable import MonAvi

/// «Retos de ahorro» (1.1.5).
final class SavingsChallengesTests: XCTestCase {
    private var calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        calendar.firstWeekday = 2
        return calendar
    }()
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

    private func day(_ month: Int, _ day: Int, hour: Int = 12) -> Date {
        calendar.date(from: DateComponents(year: 2026, month: month, day: day, hour: hour))!
    }

    func testWeeks52Amounts() {
        XCTAssertEqual(SavingsChallengeMath.weekAmount(1), 1)
        XCTAssertEqual(SavingsChallengeMath.weekAmount(52), 52)
        XCTAssertEqual(SavingsChallengeMath.weeks52Total, 1_378)
        XCTAssertEqual(SavingsChallengeMath.nextWeek(done: [1, 2, 4]), 3)
        XCTAssertNil(SavingsChallengeMath.nextWeek(done: Set(1...52)))
    }

    func testWeekStreakStaysAliveUntilTheWeekEnds() {
        // Miércoles 9 de diciembre: marcó las 3 semanas anteriores, esta todavía no.
        let marks = [day(11, 17), day(11, 24), day(12, 2)]
        XCTAssertEqual(SavingsChallengeMath.weekStreak(marks: marks, now: day(12, 9), calendar: calendar), 3)
        // Si se salta una semana, la racha vuelve a empezar.
        XCTAssertEqual(SavingsChallengeMath.weekStreak(marks: [day(11, 17), day(12, 2)], now: day(12, 9), calendar: calendar), 1)
        XCTAssertEqual(SavingsChallengeMath.weekStreak(marks: [day(11, 17)], now: day(12, 9), calendar: calendar), 0)
    }

    func testWeekendsWithoutSpending() {
        // Se unió el 10 de noviembre. Fines de semana: 14-15, 21-22, 28-29 nov y 5-6 dic.
        let expenses = [day(11, 12), day(11, 22), day(12, 1)]
        let result = SavingsChallengeMath.weekends(start: day(11, 10), expenseDates: expenses, now: day(12, 9), calendar: calendar)
        XCTAssertEqual(result.successes, 3)
        XCTAssertEqual(result.streak, 2)
    }

    func testWeekendInProgressDoesNotCount() {
        // Domingo 6 de diciembre: ese fin de semana todavía no termina.
        let result = SavingsChallengeMath.weekends(start: day(12, 1), expenseDates: [], now: day(12, 6), calendar: calendar)
        XCTAssertEqual(result.successes, 0)
    }

    func testDeliveryDetection() {
        XCTAssertTrue(SavingsChallengeMath.isDelivery(description: "Pedido PedidosYa"))
        XCTAssertTrue(SavingsChallengeMath.isDelivery(description: "Almuerzo", tags: ["domicilio"]))
        XCTAssertFalse(SavingsChallengeMath.isDelivery(description: "Supermercado"))
    }

    func testDaysWithoutDeliveryRestartAfterAnOrder() {
        let start = day(11, 1)
        XCTAssertEqual(SavingsChallengeMath.daysWithoutDelivery(start: start, deliveryDates: [], now: day(11, 11), calendar: calendar), 10)
        XCTAssertEqual(SavingsChallengeMath.daysWithoutDelivery(start: start, deliveryDates: [day(11, 5)], now: day(11, 11), calendar: calendar), 5)
        // Un pedido de antes de unirse no cuenta.
        XCTAssertEqual(SavingsChallengeMath.daysWithoutDelivery(start: start, deliveryDates: [day(10, 20)], now: day(11, 11), calendar: calendar), 10)
    }
}
