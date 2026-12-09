package app.monavi.core

import app.monavi.data.model.MovementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Exportar/importar CSV: comas y comillas dentro de una descripcion, filas de movimiento y de recurrente. */
class CSVTests {
    // MARK: - CSV crudo (comillas/comas)

    @Test
    fun testFieldQuotesOnlyWhenNeeded() {
        assertEquals("simple", CSV.field("simple"))
        assertEquals("\"a,b\"", CSV.field("a,b"))
        assertEquals("\"dice \"\"hola\"\"\"", CSV.field("dice \"hola\""))
    }

    @Test
    fun testFieldParseLineRoundTrip() {
        val values = listOf("Café, \"el bueno\"", "Comida", "", "sin comillas")
        val encoded = CSV.row(values).trim('\n', '\r')
        assertEquals(values, CSV.parseLine(encoded))
    }

    // MARK: - CSVTransactions.parse (import)

    @Test
    fun testParseMovementAndRecurringRows() {
        // Las comillas dobles del CSV van tal cual (en Swift con #"""..."""#).
        val csv = listOf(
            "tipo,fecha,dia_del_mes,nombre,categoria,tipo_movimiento,monto,etiquetas",
            "movimiento,2023-11-14T22:13:20Z,,\"Café, \"\"el bueno\"\"\",Comida,gasto,-12.5,cine|viaje",
            "recurrente,,15,Netflix,Entretenimiento,gasto,10.99,",
        ).joinToString("\n")

        val rows = CSVTransactions.parse(csv)
        assertEquals(2, rows.size)

        val movement = rows[0]
        assertFalse(movement.isRecurring)
        assertEquals("Café, \"el bueno\"", movement.name)
        assertEquals("Comida", movement.category)
        assertEquals(MovementType.GASTO, movement.movementType)
        assertDec("-12.5", movement.amount)
        assertEquals(listOf("cine", "viaje"), movement.tags)
        assertNotNull(movement.occurredAt)

        val recurring = rows[1]
        assertTrue(recurring.isRecurring)
        assertEquals(15, recurring.dayOfMonth)
        assertEquals("Netflix", recurring.name)
        assertDec("10.99", recurring.amount)
        assertTrue(recurring.tags.isEmpty())
        assertNull(recurring.occurredAt)
    }

    // Filas incompletas o con tipo desconocido no tumban la importacion.
    @Test
    fun testParseSkipsShortRowsAndDefaultsUnknownType() {
        val csv = listOf(
            "tipo,fecha,dia_del_mes,nombre,categoria,tipo_movimiento,monto,etiquetas",
            "movimiento,,,Fila corta",
            "movimiento,,,Raro,Otro,xxxx,5,",
        ).joinToString("\n")
        val rows = CSVTransactions.parse(csv)
        assertEquals(1, rows.size) // la fila corta (4 campos) se salta
        assertEquals(MovementType.GASTO, rows[0].movementType) // "xxxx" -> default
        assertDec(5, rows[0].amount)
    }

    @Test
    fun testEmptyOrHeaderOnlyIsEmpty() {
        assertTrue(CSVTransactions.parse("").isEmpty())
        assertTrue(CSVTransactions.parse("tipo,fecha,dia_del_mes,nombre,categoria,tipo_movimiento,monto,etiquetas").isEmpty())
    }
}
