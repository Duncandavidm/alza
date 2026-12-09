package app.monavi.core

import java.math.BigDecimal

// Port de la logica pura de MonAvi/Features/Dashboard/DayJournalViewModel.swift

/** Resumen de cierre del dia: buen dia, dia normal o dia flojo. */
object DaySummary {
    enum class Mood {
        GOOD, NORMAL, SLOW;

        val title: String
            get() = when (this) {
                GOOD -> L("¡Buen día!")
                NORMAL -> L("Día normal")
                SLOW -> L("Día flojo")
            }

        val message: String
            get() = when (this) {
                GOOD -> L("Te fue mejor que en un día normal. ¡Sigue así!")
                NORMAL -> L("Un día como cualquier otro. Todo en orden.")
                SLOW -> L("Estuvo más flojo de lo normal, pero ya quedó anotado.")
            }

        val emoji: String
            get() = when (this) {
                GOOD -> "🎉"
                NORMAL -> "👍"
                SLOW -> "😕"
            }
    }

    /** Neto de hoy contra el promedio de los dias anteriores (±10%). */
    fun mood(todayNet: BigDecimal, pastNets: List<BigDecimal>): Mood {
        if (pastNets.isEmpty()) return if (todayNet.signum() > 0) Mood.NORMAL else Mood.SLOW
        val average = pastNets.sumDecimal().dividedBy(pastNets.size)
        val scale = maxOf(average.abs(), BigDecimal.ONE)
        val relativeDiff = todayNet.subtract(average).dividedBy(scale)
        return when {
            relativeDiff >= BigDecimal("0.1") -> Mood.GOOD
            relativeDiff >= BigDecimal("-0.1") -> Mood.NORMAL
            else -> Mood.SLOW
        }
    }
}
