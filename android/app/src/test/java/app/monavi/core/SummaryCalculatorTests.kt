package app.monavi.core

import app.monavi.core.summary.AmountKeypad
import app.monavi.core.summary.SummaryCalculator
import app.monavi.core.summary.SummaryKind
import app.monavi.core.summary.SummaryPeriod
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

class SummaryCalculatorTests {
    private val calendar = MonAviCalendar(PANAMA, firstWeekday = 2)

    private val accountA = UUID.randomUUID().toString()
    private val accountB = UUID.randomUUID().toString()
    private val userId = UUID.randomUUID().toString()

    @Before
    fun setUp() = resetCountry()

    private fun date(year: Int, month: Int, day: Int, hour: Int = 12): Instant = calendar.date(year, month, day, hour)

    private fun transaction(amount: Int, type: MovementType, category: String?, on: Instant, account: String? = null): FinanceTransaction =
        FinanceTransaction(
            id = UUID.randomUUID().toString(),
            userId = userId,
            accountId = account ?: accountA,
            amount = type.signedAmount(BigDecimal(amount)),
            movementType = type,
            category = category,
            description = null,
            tags = emptyList(),
            originalCurrency = null,
            originalAmount = null,
            occurredAt = on,
            createdAt = on,
        )

    private val calculator: SummaryCalculator get() = SummaryCalculator(calendar = calendar, now = date(2026, 11, 15))

    @Test
    fun testMonthIntervalAndPrevious() {
        val current = calculator.interval(SummaryPeriod.MONTH, offset = 0)
        assertEquals(date(2026, 11, 1, hour = 0), current.start)
        assertEquals(date(2026, 12, 1, hour = 0), current.end)

        val previous = calculator.interval(SummaryPeriod.MONTH, offset = -1)
        assertEquals(date(2026, 10, 1, hour = 0), previous.start)
        assertEquals(current.start, previous.end)
    }

    @Test
    fun testMonthHasOneBucketPerDay() {
        val interval = calculator.interval(SummaryPeriod.MONTH, offset = 0)
        assertEquals(30, calculator.bucketIntervals(SummaryPeriod.MONTH, interval).size)
    }

    @Test
    fun testQuarterAndLastSixMonths() {
        val quarter = calculator.interval(SummaryPeriod.QUARTER, offset = 0)
        assertEquals(date(2026, 10, 1, hour = 0), quarter.start)
        assertEquals(date(2027, 1, 1, hour = 0), quarter.end)

        val sixMonths = calculator.interval(SummaryPeriod.LAST_6_MONTHS, offset = 0)
        assertEquals(date(2026, 6, 1, hour = 0), sixMonths.start)
        assertEquals(date(2026, 12, 1, hour = 0), sixMonths.end)
        assertEquals(6, calculator.bucketIntervals(SummaryPeriod.LAST_6_MONTHS, sixMonths).size)
    }

    @Test
    fun testYearToDateComparesSameSpan() {
        val current = calculator.interval(SummaryPeriod.YEAR_TO_DATE, offset = 0)
        val previous = calculator.interval(SummaryPeriod.YEAR_TO_DATE, offset = -1)
        assertEquals(date(2026, 1, 1, hour = 0), current.start)
        assertEquals(date(2025, 1, 1, hour = 0), previous.start)
        assertEquals(previous.duration, current.duration, 3600.0 * 25)
    }

    @Test
    fun testSnapshotTotalsCategoriesAndDelta() {
        val transactions = listOf(
            transaction(100, MovementType.GASTO, category = "Vivienda", on = date(2026, 11, 2)),
            transaction(50, MovementType.GASTO, category = "Comida", on = date(2026, 11, 3)),
            transaction(25, MovementType.GASTO, category = "Comida", on = date(2026, 11, 3)),
            transaction(30, MovementType.PAGO_PROVEEDOR, category = null, on = date(2026, 11, 4)),
            transaction(500, MovementType.INGRESO, category = null, on = date(2026, 11, 5)),
            transaction(999, MovementType.TRANSFERENCIA, category = null, on = date(2026, 11, 5)),
            transaction(205, MovementType.GASTO, category = "Comida", on = date(2026, 10, 10)),
        )

        val snapshot = calculator.snapshot(
            transactions = transactions,
            kind = SummaryKind.EXPENSES,
            period = SummaryPeriod.MONTH,
            offset = 0,
            accountId = null,
        )

        assertDec(205, snapshot.total)
        assertDec(205, snapshot.previousTotal)
        assertDec(0, snapshot.deltaPercent)
        assertEquals(4, snapshot.transactions.size)

        assertEquals(listOf("Vivienda", "Comida", SummaryCalculator.uncategorizedKey), snapshot.categories.map { it.key })
        val food = snapshot.categories.firstOrNull { it.key == "Comida" }
        assertEquals(2, food?.count)
        assertDec(75, food?.total)
        assertDec(205, food?.previousTotal)

        // 15 dias transcurridos (1-15 nov) -> 205 / 15
        assertDec(d(205).dividedBy(d(15)), snapshot.averagePerBucket)
        assertDec(75, snapshot.buckets.firstOrNull { it.label == "3" }?.total)
    }

    @Test
    fun testIncomeAndAccountFilter() {
        val transactions = listOf(
            transaction(500, MovementType.INGRESO, category = null, on = date(2026, 11, 5), account = accountA),
            transaction(300, MovementType.INGRESO, category = "Ingreso", on = date(2026, 11, 6), account = accountB),
            transaction(80, MovementType.GASTO, category = "Comida", on = date(2026, 11, 6), account = accountB),
        )

        val all = calculator.snapshot(transactions = transactions, kind = SummaryKind.INCOME, period = SummaryPeriod.MONTH, offset = 0, accountId = null)
        assertDec(800, all.total)
        assertEquals(listOf("Ingreso"), all.categories.map { it.key })

        val onlyB = calculator.snapshot(transactions = transactions, kind = SummaryKind.INCOME, period = SummaryPeriod.MONTH, offset = 0, accountId = accountB)
        assertDec(300, onlyB.total)
    }

    @Test
    fun testMidnightOfFirstDayBelongsToNewMonth() {
        val transactions = listOf(transaction(10, MovementType.GASTO, category = "Comida", on = date(2026, 11, 1, hour = 0)))
        val november = calculator.snapshot(transactions = transactions, kind = SummaryKind.EXPENSES, period = SummaryPeriod.MONTH, offset = 0, accountId = null)
        val october = calculator.snapshot(transactions = transactions, kind = SummaryKind.EXPENSES, period = SummaryPeriod.MONTH, offset = -1, accountId = null)
        assertDec(10, november.total)
        assertDec(0, october.total)
    }

    @Test
    fun testKeypadRules() {
        assertEquals("5", AmountKeypad.applying(AmountKeypad.Key.Digit(5), ""))
        assertEquals("5", AmountKeypad.applying(AmountKeypad.Key.Digit(5), "0"))
        assertEquals("0.", AmountKeypad.applying(AmountKeypad.Key.Dot, ""))
        assertEquals("12.5", AmountKeypad.applying(AmountKeypad.Key.Dot, "12.5"))
        assertEquals("12.50", AmountKeypad.applying(AmountKeypad.Key.Digit(9), "12.50"))
        assertEquals("123456789", AmountKeypad.applying(AmountKeypad.Key.Digit(9), "123456789"))
        assertEquals("12", AmountKeypad.applying(AmountKeypad.Key.Delete, "12."))
        assertEquals("", AmountKeypad.applying(AmountKeypad.Key.Delete, ""))
    }
}
