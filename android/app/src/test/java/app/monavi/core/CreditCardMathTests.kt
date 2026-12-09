package app.monavi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class CreditCardMathTests {
    @Before
    fun setUp() = resetCountry()

    @Test
    fun testAvailableAndUtilization() {
        assertDec(1400, CreditCardMath.available(d(2000), d(600)))
        assertEquals(0.3, CreditCardMath.utilization(d(2000), d(600)) ?: 0.0, 0.0001)
        assertEquals("Disponible $1,400 · usas el 30% del cupo", CreditCardMath.summary(d(2000), d(600)))
        assertNull(CreditCardMath.summary(null, d(600)))
        assertEquals("Te pasaste del cupo por $150", CreditCardMath.summary(d(500), d(650)))
    }

    @Test
    fun testRateConversion() {
        assertDec(2, CreditCardMath.monthlyRate("24", InterestPeriod.ANNUAL))
        assertDec(2, CreditCardMath.monthlyRate("2", InterestPeriod.MONTHLY))
        assertDec("1.5", CreditCardMath.monthlyRate("18%", InterestPeriod.ANNUAL))
        assertDec(24, CreditCardMath.annualRate(d(2)))
        assertEquals("2% al mes (24% al año)", CreditCardMath.rateText(d(2)))
        assertNull(CreditCardMath.monthlyRate("", InterestPeriod.ANNUAL))
    }

    @Test
    fun testZeroIsAllowed() {
        assertDec(0, CreditCardMath.parse("0"))
        assertDec("1250.5", CreditCardMath.parse("1,250.50"))
    }
}
