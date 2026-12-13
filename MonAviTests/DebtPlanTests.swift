import XCTest
@testable import MonAvi

/// «Tu plan en 4 pasos» > Salir de deudas (1.1.7).
final class DebtPlanTests: XCTestCase {
    private var savedCountry: AppCountry = .panama
    private let small = UUID()
    private let big = UUID()
    private var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "America/Panama")!
        return calendar
    }

    override func setUp() {
        super.setUp()
        savedCountry = AppCountry.current
        AppCountry.current = .panama
    }

    override func tearDown() {
        AppCountry.current = savedCountry
        super.tearDown()
    }

    /// Dos deudas al 2 % al mes, sin mínimo anotado (3 %: $54 y $120).
    private var sameRateDebts: [DebtPayoffPlanner.Item] {
        [
            .init(id: small, name: "Deuda A", balance: Decimal(string: "1801.24")!, monthlyRate: 2, payment: 54),
            .init(id: big, name: "Deuda B", balance: 4_000, monthlyRate: 2, payment: 120),
        ]
    }

    private func date(_ text: String) -> Date {
        let formatter = DateFormatter()
        formatter.calendar = calendar
        formatter.timeZone = calendar.timeZone
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter.date(from: text)!
    }

    func testSameRatesCostTheSameAndSmallerGoesFirst() {
        let options = DebtPlanMath.options(sameRateDebts, extra: 200)
        XCTAssertEqual(options.count, 3)
        for option in options {
            XCTAssertEqual(option.result.months, 19)
            XCTAssertEqual(option.firstPaidMonth, 8)
            XCTAssertEqual(option.firstDebt?.id, small)
            XCTAssertEqual(option.result.totalInterest, 1_214)
        }
        XCTAssertEqual(DebtPlanMath.recommended(options)?.strategy, .snowball)
        XCTAssertEqual(DebtPlanMath.monthlyBudget(sameRateDebts, extra: 200), 374)
        let minimumsOnly = DebtPayoffPlanner.run(DebtPlanMath.order(sameRateDebts, strategy: .snowball, extra: 0), recordMonths: 0).result
        XCTAssertEqual(minimumsOnly.months, 56)
    }

    func testAvalancheWinsWhenTheBigDebtIsExpensive() {
        let items: [DebtPayoffPlanner.Item] = [
            .init(id: small, name: "Préstamo", balance: 1_000, monthlyRate: 1, payment: 50),
            .init(id: big, name: "Tarjeta", balance: 4_000, monthlyRate: 4, payment: 200),
        ]
        let options = DebtPlanMath.options(items, extra: 100)
        let best = DebtPlanMath.recommended(options)
        XCTAssertEqual(best?.firstDebt?.id, big)
        XCTAssertNotEqual(best?.strategy, .snowball)
        let avalanche = options.first { $0.strategy == .avalanche }!
        let snowball = options.first { $0.strategy == .snowball }!
        XCTAssertLessThan(avalanche.result.totalInterest, snowball.result.totalInterest)
        XCTAssertFalse(DebtPlanMath.recommendationText(options, items: items).isEmpty)
    }

    func testHybridPutsAQuickWinFirst() {
        let items: [DebtPayoffPlanner.Item] = [
            .init(id: big, name: "Tarjeta", balance: 5_000, monthlyRate: 4, payment: 200),
            .init(id: small, name: "Tienda", balance: 300, monthlyRate: 1, payment: 30),
        ]
        XCTAssertEqual(DebtPlanMath.order(items, strategy: .hybrid, extra: 100).first?.id, small)
        XCTAssertEqual(DebtPlanMath.order(items, strategy: .avalanche, extra: 100).first?.id, big)
        // Sin extra no se termina en 3 meses: manda la tasa.
        XCTAssertEqual(DebtPlanMath.order(items, strategy: .hybrid, extra: 0).first?.id, big)
    }

    func testPhasesSayWhatToPayEachMonth() {
        let ordered = DebtPlanMath.order(sameRateDebts, strategy: .snowball, extra: 200)
        let phases = DebtPlanMath.phases(ordered, extra: 200)
        XCTAssertEqual(phases.count, 2)
        XCTAssertEqual(phases[0].fromMonth, 1)
        XCTAssertEqual(phases[0].toMonth, 8)
        XCTAssertEqual(phases[0].payments.map(\.amount), [254, 120])
        XCTAssertEqual(phases[0].finished.map(\.id), [small])
        XCTAssertFalse(phases[0].isLast)
        XCTAssertEqual(phases[1].fromMonth, 9)
        XCTAssertEqual(phases[1].toMonth, 19)
        XCTAssertEqual(phases[1].payments.map(\.amount), [374])
        XCTAssertTrue(phases[1].isLast)
    }

    func testNoPhasesWhenItNeverEnds() {
        let items: [DebtPayoffPlanner.Item] = [.init(id: big, name: "Tarjeta", balance: 10_000, monthlyRate: 5, payment: 100)]
        XCTAssertTrue(DebtPlanMath.phases(items, extra: 0).isEmpty)
        XCTAssertNil(DebtPlanMath.recommended(DebtPlanMath.options(items, extra: 0)))
    }

    private func plan() -> SavedDebtPlan {
        SavedDebtPlan(
            userId: UUID(),
            strategy: .snowball,
            extra: 200,
            monthlyBudget: 374,
            startedOn: "2026-12-13",
            startDebts: sameRateDebts.map {
                .init(id: $0.id, name: $0.name, balance: $0.balance, monthlyRate: $0.monthlyRate, payment: $0.payment)
            },
            monthBalances: ["2026-12": Decimal(string: "5801.24")!]
        )
    }

    func testMonthIndexCountsFromTheNextMonth() {
        let start = date("2026-12-13")
        XCTAssertEqual(DebtPlanTracking.monthIndex(of: date("2026-12-20"), startedOn: start, calendar: calendar), 1)
        XCTAssertEqual(DebtPlanTracking.monthIndex(of: date("2027-01-31"), startedOn: start, calendar: calendar), 1)
        XCTAssertEqual(DebtPlanTracking.monthIndex(of: date("2027-02-01"), startedOn: start, calendar: calendar), 2)
        XCTAssertEqual(DebtPlanTracking.key(date("2027-01-05"), calendar: calendar), "2027-01")
    }

    func testPayingThePlanIsOnTrack() {
        let current: [DebtPayoffPlanner.Item] = [
            .init(id: small, name: "Deuda A", balance: Decimal(string: "1583.26")!, monthlyRate: 2, payment: 54),
            .init(id: big, name: "Deuda B", balance: 3_960, monthlyRate: 2, payment: 120),
        ]
        let progress = DebtPlanTracking.progress(
            plan: plan(),
            currentItems: current,
            payments: [.init(date: date("2027-01-10"), amount: 374)],
            now: date("2027-01-20"),
            calendar: calendar
        )
        XCTAssertEqual(progress.status, .onTrack)
        XCTAssertEqual(progress.currentIndex, 1)
        XCTAssertEqual(progress.dueThisMonth, 0)
        XCTAssertEqual(progress.paidThisMonth, 374)
        XCTAssertEqual(progress.rows.first?.paid, 374)
        XCTAssertGreaterThanOrEqual(progress.rows.count, 4)
        XCTAssertTrue(progress.rows.last?.isProjection ?? false)
        XCTAssertEqual(progress.monthsLeft, 18)
        XCTAssertGreaterThan(progress.share, 0)
    }

    func testNotPayingIsBehind() {
        let progress = DebtPlanTracking.progress(
            plan: plan(),
            currentItems: sameRateDebts,
            payments: [],
            now: date("2027-02-15"),
            calendar: calendar
        )
        guard case .behind(let amount) = progress.status else {
            return XCTFail("Debería ir atrasado: \(progress.status)")
        }
        XCTAssertGreaterThan(amount, 200)
        XCTAssertEqual(progress.currentIndex, 2)
        XCTAssertEqual(progress.dueThisMonth, 374)
        XCTAssertEqual(progress.rows.first?.paid, 0)
    }

    func testPayingMoreIsAhead() {
        let current: [DebtPayoffPlanner.Item] = [
            .init(id: small, name: "Deuda A", balance: 1_100, monthlyRate: 2, payment: 54),
            .init(id: big, name: "Deuda B", balance: 3_960, monthlyRate: 2, payment: 120),
        ]
        let progress = DebtPlanTracking.progress(
            plan: plan(),
            currentItems: current,
            payments: [.init(date: date("2027-01-10"), amount: 860)],
            now: date("2027-01-20"),
            calendar: calendar
        )
        guard case .ahead = progress.status else {
            return XCTFail("Debería ir adelantado: \(progress.status)")
        }
    }
}
