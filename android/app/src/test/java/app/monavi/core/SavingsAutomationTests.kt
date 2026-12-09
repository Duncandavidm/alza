package app.monavi.core

import app.monavi.core.savings.SavingsAutomationMath
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** «Págate primero» y «Redondeo» (1.1.5). */
class SavingsAutomationTests {
    @Before
    fun setUp() = resetCountry(AppCountry.PANAMA)

    @Test
    fun testPayYourselfFirstIsTenPercentRoundedDown() {
        assertDec(45, SavingsAutomationMath.payYourselfFirstAmount(income = d(455)))
        assertDec(100, SavingsAutomationMath.payYourselfFirstAmount(income = d(1_000)))
    }

    @Test
    fun testSmallIncomeIsNotOffered() {
        assertNull(SavingsAutomationMath.payYourselfFirstAmount(income = d(15)))
    }

    @Test
    fun testRoundUpDifference() {
        assertDec("0.65", SavingsAutomationMath.roundUpDifference(expense = d("-4.35")))
        assertDec(0, SavingsAutomationMath.roundUpDifference(expense = d(-5)))
        assertDec(0, SavingsAutomationMath.roundUpDifference(expense = d(0)))
    }

    @Test
    fun testColombiaUnits() {
        AppCountry.current = AppCountry.COLOMBIA
        assertDec(234_000, SavingsAutomationMath.payYourselfFirstAmount(income = d(2_345_000)))
        assertNull(SavingsAutomationMath.payYourselfFirstAmount(income = d(80_000)))
        assertDec(700, SavingsAutomationMath.roundUpDifference(expense = d(-12_300)))
    }
}
