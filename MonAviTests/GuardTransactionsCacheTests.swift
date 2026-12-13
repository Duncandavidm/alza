import XCTest
@testable import MonAvi

final class GuardTransactionsCacheTests: XCTestCase {
    private let calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "America/Panama")!
        return calendar
    }()
    private let userId = UUID()
    private let accountId = UUID()

    private func date(_ day: Int, hour: Int = 12) -> Date {
        calendar.date(from: DateComponents(year: 2026, month: 12, day: day, hour: hour))!
    }

    private func tx(_ amount: Decimal, on day: Date, id: UUID = UUID()) -> FinanceTransaction {
        FinanceTransaction(
            id: id, userId: userId, accountId: accountId, amount: -amount,
            movementType: .gasto, category: nil, description: nil, tags: [],
            originalCurrency: nil, originalAmount: nil, occurredAt: day, createdAt: day
        )
    }

    func testFreshForTenMinutes() {
        let fetched = date(13)
        XCTAssertTrue(GuardTransactionsCache.isFresh(fetchedAt: fetched, now: fetched.addingTimeInterval(9 * 60)))
        XCTAssertFalse(GuardTransactionsCache.isFresh(fetchedAt: fetched, now: fetched.addingTimeInterval(11 * 60)))
        XCTAssertFalse(GuardTransactionsCache.isFresh(fetchedAt: nil, now: fetched))
    }

    func testMergeReplacesOnlyThatDay() {
        let old = tx(10, on: date(10))
        let deletedToday = tx(5, on: date(13, hour: 9))
        let editedId = UUID()
        let editedBefore = tx(3, on: date(13, hour: 10), id: editedId)
        let editedAfter = tx(4, on: date(13, hour: 10), id: editedId)
        let newToday = tx(7, on: date(13, hour: 15))

        let merged = GuardTransactionsCache.merge(
            cached: [editedBefore, deletedToday, old],
            day: date(13),
            dayTransactions: [newToday, editedAfter],
            calendar: calendar
        )

        XCTAssertEqual(merged.map(\.id), [newToday.id, editedId, old.id])
        XCTAssertEqual(merged[1].amount, -4)
    }
}
