import XCTest
@testable import MonAvi

final class NotificationManagerTests: XCTestCase {
    private let calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "America/Panama")!
        return calendar
    }()

    private func date(_ year: Int, _ month: Int, _ day: Int, hour: Int = 12) -> Date {
        calendar.date(from: DateComponents(year: year, month: month, day: day, hour: hour))!
    }

    func testOccurrenceLaterThisMonth() {
        let next = NotificationManager.nextOccurrence(dayOfMonth: 20, now: date(2026, 11, 6), calendar: calendar)
        XCTAssertEqual(next, date(2026, 11, 20, hour: 0))
    }

    func testOccurrenceTodayCountsAsThisMonth() {
        let next = NotificationManager.nextOccurrence(dayOfMonth: 6, now: date(2026, 11, 6), calendar: calendar)
        XCTAssertEqual(next, date(2026, 11, 6, hour: 0))
    }

    func testPassedDayMovesToNextMonth() {
        let next = NotificationManager.nextOccurrence(dayOfMonth: 2, now: date(2026, 11, 6), calendar: calendar)
        XCTAssertEqual(next, date(2026, 12, 2, hour: 0))
    }

    func testDay31InShortMonthFallsOnLastDay() {
        // Noviembre tiene 30 dias: "el 31" cae el 30, no el 1 de diciembre.
        let next = NotificationManager.nextOccurrence(dayOfMonth: 31, now: date(2026, 11, 6), calendar: calendar)
        XCTAssertEqual(next, date(2026, 11, 30, hour: 0))

        // Febrero 2027 (28 dias), pedido despues del 31 de enero.
        let february = NotificationManager.nextOccurrence(dayOfMonth: 31, now: date(2027, 2, 1), calendar: calendar)
        XCTAssertEqual(february, date(2027, 2, 28, hour: 0))
    }

    /// iOS descarta en silencio los avisos locales que pasen de 64. El peor
    /// caso de lo que programamos a la vez debe quedar por debajo, con
    /// holgura para los avisos inmediatos (consejo de pago, sobrante). Este
    /// test evita que subir un tope (ej. maxBills) rompa el limite sin que
    /// nadie se de cuenta.
    func testWorstCaseStaysUnderSystemLimit() {
        XCTAssertEqual(NotificationManager.worstCaseScheduledCount, 62)
        XCTAssertLessThanOrEqual(NotificationManager.worstCaseScheduledCount, 62)
        XCTAssertLessThan(NotificationManager.worstCaseScheduledCount, 64)
    }

    func testDailyLogTimeClamp() {
        XCTAssertEqual(NotificationManager.clampedDailyLogMinutes(7 * 60 + 30), 450)
        XCTAssertEqual(NotificationManager.clampedDailyLogMinutes(0), 0)
        XCTAssertEqual(NotificationManager.clampedDailyLogMinutes(1439), 1439)
        XCTAssertEqual(NotificationManager.clampedDailyLogMinutes(1440), NotificationManager.defaultDailyLogMinutes)
        XCTAssertEqual(NotificationManager.clampedDailyLogMinutes(-5), NotificationManager.defaultDailyLogMinutes)
    }

    /// Con la app abierta solo el aviso de prueba suena y solo el sobrante
    /// se ve como banner; lo demas queda callado en el centro de avisos.
    func testForegroundPresentationIsQuiet() {
        XCTAssertEqual(NotificationManager.foregroundPresentation(for: "test-ABC"), [.banner, .list, .sound])
        XCTAssertEqual(NotificationManager.foregroundPresentation(for: "surplus-advice-ABC"), [.banner, .list])
        for id in ["recurring-123", "bill-123", "daily-log-0", "partner-card-super-2026-11-20", "push-remoto"] {
            XCTAssertEqual(NotificationManager.foregroundPresentation(for: id), [.list], id)
        }
    }

    // MARK: - «Escanea la factura de este pago» (1.1.5)

    private var utc: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        return calendar
    }

    private func at(_ day: Int, _ hour: Int, _ minute: Int = 0) -> Date {
        utc.date(from: DateComponents(year: 2026, month: 12, day: day, hour: hour, minute: minute))!
    }

    func testReceiptScanReminderOneHourLater() {
        XCTAssertEqual(NotificationManager.receiptScanFireDate(paidAt: at(9, 14, 20), calendar: utc), at(9, 15, 20))
    }

    func testReceiptScanReminderWaitsForMorning() {
        // Pagó a las 21:30: a las 22:30 no se avisa, mañana a las 8:30.
        XCTAssertEqual(NotificationManager.receiptScanFireDate(paidAt: at(9, 21, 30), calendar: utc), at(10, 8, 30))
        // Pagó a la 1:00: a las 8:30 de ese mismo día.
        XCTAssertEqual(NotificationManager.receiptScanFireDate(paidAt: at(9, 1, 0), calendar: utc), at(9, 8, 30))
    }

    func testReceiptScanIdDoesNotLookLikeLegacyInvoiceReminder() {
        let id = NotificationManager.receiptScanReminderId(transactionId: UUID())
        XCTAssertFalse(id.hasPrefix("invoice-"))
    }

    // MARK: - Avisos de lo borrado (cuenta reiniciada)

    func testStaleRemindersOfDeletedItemsAreFound() {
        let kept = UUID()
        let deleted = UUID()
        let identifiers = [
            "recurring-\(kept)", "recurring-due-\(kept)",
            "recurring-\(deleted)", "recurring-due-\(deleted)", "recurring-snooze-\(deleted)",
            "recurring-done-\(deleted)", "daily-log-0",
        ]
        let stale = NotificationManager.staleIdentifiers(
            identifiers,
            prefixes: ["recurring-due-", "recurring-snooze-", "recurring-"],
            keeping: [kept]
        )
        XCTAssertEqual(Set(stale), ["recurring-\(deleted)", "recurring-due-\(deleted)", "recurring-snooze-\(deleted)"])
    }
}
