package app.monavi.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Los puntos canjeables son centavos de cashback: 1 punto = US$0.01. */
class CashbackTests {
    @Test
    fun testFormatsCentsAsDollars() {
        assertEquals("$0.00", Cashback.format(0))
        assertEquals("$0.05", Cashback.format(5))
        assertEquals("$0.84", Cashback.format(84))
        assertEquals("$3.50", Cashback.format(350))
        assertEquals("$1,000.00", Cashback.format(100000))
    }
}
