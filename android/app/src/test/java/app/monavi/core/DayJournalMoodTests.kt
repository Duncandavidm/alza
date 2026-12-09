package app.monavi.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

/** Logica de "cerrar el dia": clasifica el neto de hoy contra el promedio de los dias anteriores. */
class DayJournalMoodTests {
    private fun mood(todayNet: Int, past: List<Int>): DaySummary.Mood =
        DaySummary.mood(BigDecimal(todayNet), past.map { BigDecimal(it) })

    // Sin historial: solo importa si el dia cerro en positivo.
    @Test
    fun testNoHistoryPositiveIsNormal() {
        assertEquals(DaySummary.Mood.NORMAL, mood(50, listOf()))
    }

    @Test
    fun testNoHistoryZeroOrNegativeIsSlow() {
        assertEquals(DaySummary.Mood.SLOW, mood(0, listOf()))
        assertEquals(DaySummary.Mood.SLOW, mood(-20, listOf()))
    }

    // Con historial: >10% sobre el promedio = buen dia.
    @Test
    fun testWellAboveAverageIsGood() {
        assertEquals(DaySummary.Mood.GOOD, mood(200, listOf(100, 100, 100)))
    }

    // Dentro de ±10% del promedio = dia normal.
    @Test
    fun testAroundAverageIsNormal() {
        assertEquals(DaySummary.Mood.NORMAL, mood(100, listOf(100, 100, 100)))
        assertEquals(DaySummary.Mood.NORMAL, mood(105, listOf(100, 100, 100)))
    }

    // >10% por debajo del promedio = dia flojo.
    @Test
    fun testWellBelowAverageIsSlow() {
        assertEquals(DaySummary.Mood.SLOW, mood(10, listOf(100, 100, 100)))
    }

    // El promedio puede ser negativo: un dia menos malo que el promedio cuenta como bueno.
    @Test
    fun testBetterThanANegativeAverageIsGood() {
        assertEquals(DaySummary.Mood.GOOD, mood(-50, listOf(-100, -100, -100)))
    }
}
