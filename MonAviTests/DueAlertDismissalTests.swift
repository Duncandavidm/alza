import XCTest
@testable import MonAvi

final class DueAlertDismissalTests: XCTestCase {
    private var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "America/Panama")!
        return calendar
    }

    private func date(_ year: Int, _ month: Int, _ day: Int) -> Date {
        calendar.date(from: DateComponents(year: year, month: month, day: day, hour: 12))!
    }

    func testClosedAlertStaysHiddenForThatDueDate() {
        let debt = UUID()
        let due = date(2026, 12, 15)
        let threeDays = DueAlertDismissal.key(debtId: debt, due: due, daysUntil: 3, calendar: calendar)
        let raw = DueAlertDismissal.dismiss(threeDays, raw: "", now: date(2026, 12, 12))
        XCTAssertTrue(DueAlertDismissal.isDismissed(threeDays, raw: raw))
        // Un día después sigue oculto (mismo vencimiento, aún no es el día).
        let twoDays = DueAlertDismissal.key(debtId: debt, due: due, daysUntil: 2, calendar: calendar)
        XCTAssertTrue(DueAlertDismissal.isDismissed(twoDays, raw: raw))
    }

    func testDueDayShowsAgain() {
        let debt = UUID()
        let due = date(2026, 12, 15)
        let before = DueAlertDismissal.key(debtId: debt, due: due, daysUntil: 2, calendar: calendar)
        let raw = DueAlertDismissal.dismiss(before, raw: "", now: date(2026, 12, 13))
        let today = DueAlertDismissal.key(debtId: debt, due: due, daysUntil: 0, calendar: calendar)
        XCTAssertFalse(DueAlertDismissal.isDismissed(today, raw: raw))
        let closedToday = DueAlertDismissal.dismiss(today, raw: raw, now: date(2026, 12, 15))
        XCTAssertTrue(DueAlertDismissal.isDismissed(today, raw: closedToday))
    }

    func testNextMonthAndOtherDebtsStillShow() {
        let debt = UUID()
        let key = DueAlertDismissal.key(debtId: debt, due: date(2026, 12, 15), daysUntil: 3, calendar: calendar)
        let raw = DueAlertDismissal.dismiss(key, raw: "", now: date(2026, 12, 12))
        XCTAssertFalse(DueAlertDismissal.isDismissed(
            DueAlertDismissal.key(debtId: debt, due: date(2027, 1, 15), daysUntil: 3, calendar: calendar), raw: raw))
        XCTAssertFalse(DueAlertDismissal.isDismissed(
            DueAlertDismissal.key(debtId: UUID(), due: date(2026, 12, 15), daysUntil: 3, calendar: calendar), raw: raw))
    }

    func testOldClosesArePruned() {
        let old = DueAlertDismissal.key(debtId: UUID(), due: date(2026, 9, 1), daysUntil: 2, calendar: calendar)
        let raw = DueAlertDismissal.dismiss(old, raw: "", now: date(2026, 8, 30))
        let fresh = DueAlertDismissal.key(debtId: UUID(), due: date(2026, 12, 15), daysUntil: 2, calendar: calendar)
        let updated = DueAlertDismissal.dismiss(fresh, raw: raw, now: date(2026, 12, 13))
        XCTAssertFalse(DueAlertDismissal.isDismissed(old, raw: updated))
        XCTAssertTrue(DueAlertDismissal.isDismissed(fresh, raw: updated))
    }

    func testSavingsCloseComesBackAfterAWeek() {
        let account = UUID()
        let key = DueAlertDismissal.savingsKey(accountId: account, availableOn: "2026-12-02")
        let raw = DueAlertDismissal.dismiss(key, raw: "", now: date(2026, 12, 13))
        let week: TimeInterval = 7 * 24 * 3600
        XCTAssertTrue(DueAlertDismissal.isDismissed(key, raw: raw, within: week, now: date(2026, 12, 19)))
        XCTAssertFalse(DueAlertDismissal.isDismissed(key, raw: raw, within: week, now: date(2026, 12, 21)))
        // Otra fecha marcada es otro aviso.
        let moved = DueAlertDismissal.savingsKey(accountId: account, availableOn: "2026-12-20")
        XCTAssertFalse(DueAlertDismissal.isDismissed(moved, raw: raw, within: week, now: date(2026, 12, 14)))
    }

    func testBadStoredTextIsIgnored() {
        XCTAssertFalse(DueAlertDismissal.isDismissed("x", raw: "no es json"))
    }
}
