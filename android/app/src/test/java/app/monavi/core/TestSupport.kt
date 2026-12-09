package app.monavi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

// Ayudas comunes de las pruebas portadas de MonAviTests.

/** `Decimal(string:)` / literal decimal de Swift. */
fun d(text: String): BigDecimal = BigDecimal(text)
fun d(value: Int): BigDecimal = BigDecimal(value)

/** `XCTAssertEqual` entre Decimals: compara el valor, no la escala. */
fun assertDec(expected: BigDecimal?, actual: BigDecimal?, message: String? = null) {
    if (expected == null || actual == null) {
        assertEquals(message, expected, actual)
        return
    }
    if (expected.compareTo(actual) != 0) {
        throw AssertionError((message?.let { "$it: " } ?: "") + "esperado $expected, llegó $actual")
    }
}

fun assertDec(expected: Int, actual: BigDecimal?, message: String? = null) {
    assertNotNull(message ?: "esperado $expected, llegó null", actual)
    assertDec(BigDecimal(expected), actual, message)
}

fun assertDec(expected: String, actual: BigDecimal?, message: String? = null) {
    assertNotNull(message ?: "esperado $expected, llegó null", actual)
    assertDec(BigDecimal(expected), actual, message)
}

val PANAMA: ZoneId = ZoneId.of("America/Panama")
val UTC: ZoneId = ZoneId.of("UTC")

/** El calendario de las pruebas de iOS: gregoriano en America/Panama. */
val panamaCalendar = MonAviCalendar(PANAMA)

/** Deja el país en un almacén limpio (las pruebas de iOS corren en Panamá). */
fun resetCountry(country: AppCountry = AppCountry.PANAMA) {
    MonAviStores.shared = InMemoryKeyValueStore()
    MonAviStores.standard = InMemoryKeyValueStore()
    AppCountry.current = country
}
