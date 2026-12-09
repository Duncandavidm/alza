import XCTest
@testable import MonAvi

final class WeeklyDismissalTests: XCTestCase {
    private var calendar: Calendar {
        var calendar = WeeklyDismissal.calendar
        calendar.timeZone = TimeZone(identifier: "America/Panama")!
        return calendar
    }

    private func date(_ y: Int, _ m: Int, _ d: Int, _ h: Int = 12) -> Date {
        calendar.date(from: DateComponents(year: y, month: m, day: d, hour: h))!
    }

    func testNeverDismissedIsVisible() {
        XCTAssertFalse(WeeklyDismissal.isHidden(dismissedAt: 0, now: date(2026, 12, 9), calendar: calendar))
    }

    func testHiddenForTheRestOfTheWeek() {
        // Cerrado el miércoles 9 de diciembre de 2026.
        let dismissed = date(2026, 12, 9).timeIntervalSince1970
        XCTAssertTrue(WeeklyDismissal.isHidden(dismissedAt: dismissed, now: date(2026, 12, 9, 18), calendar: calendar))
        XCTAssertTrue(WeeklyDismissal.isHidden(dismissedAt: dismissed, now: date(2026, 12, 13, 23), calendar: calendar))
    }

    func testShowsAgainOnMonday() {
        let dismissed = date(2026, 12, 13, 22).timeIntervalSince1970 // domingo
        XCTAssertFalse(WeeklyDismissal.isHidden(dismissedAt: dismissed, now: date(2026, 12, 14, 0), calendar: calendar))
    }

    func testWeekStartsOnMonday() {
        let start = WeeklyDismissal.weekStart(of: date(2026, 12, 13), calendar: calendar)
        XCTAssertEqual(calendar.component(.weekday, from: start), 2)
        XCTAssertEqual(calendar.component(.day, from: start), 7)
    }

    func testDismissalInTheFutureDoesNotHide() {
        // Reloj del teléfono cambiado: no ocultar para siempre.
        let dismissed = date(2027, 1, 20).timeIntervalSince1970
        XCTAssertFalse(WeeklyDismissal.isHidden(dismissedAt: dismissed, now: date(2026, 12, 9), calendar: calendar))
    }
}
