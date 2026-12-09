package app.monavi.core.savings

import app.monavi.core.AppCountry
import app.monavi.core.KeyValueStore
import app.monavi.core.L
import app.monavi.core.MonAviCalendar
import app.monavi.core.MonAviStores
import app.monavi.core.MoneyFormat
import app.monavi.core.foldedLowercase
import app.monavi.core.times
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.time.Instant

// Port de MonAvi/Core/SavingsChallenges.swift

/** «Retos de ahorro» (1.1.5): 52 semanas, fin de semana sin gastos y 30 días sin delivery. */
@Serializable
enum class SavingsChallenge(val raw: String) {
    WEEKS52("weeks52"),
    NO_SPEND_WEEKEND("noSpendWeekend"),
    NO_DELIVERY30("noDelivery30");

    val id: String get() = raw

    val emoji: String
        get() = when (this) {
            WEEKS52 -> "📅"
            NO_SPEND_WEEKEND -> "🛑"
            NO_DELIVERY30 -> "🥡"
        }

    val title: String
        get() = when (this) {
            WEEKS52 -> L("52 semanas")
            NO_SPEND_WEEKEND -> L("Fin de semana sin gastos")
            NO_DELIVERY30 -> L("30 días sin delivery")
        }

    val summary: String
        get() = when (this) {
            WEEKS52 -> L(
                "Cada semana apartas un poco más: la semana 1 %@, la 2 %@… Al final del año tienes %@.",
                MoneyFormat.appCurrency(SavingsChallengeMath.weekAmount(1)),
                MoneyFormat.appCurrency(SavingsChallengeMath.weekAmount(2)),
                MoneyFormat.appCurrency(SavingsChallengeMath.weeks52Total),
            )
            NO_SPEND_WEEKEND -> L("Pasa un sábado y domingo sin anotar gastos. La meta: %@ fines de semana.", "${SavingsChallengeMath.WEEKEND_GOAL}")
            NO_DELIVERY30 -> L("Cocina en casa: 30 días seguidos sin pedir comida a domicilio.")
        }

    companion object {
        fun fromRaw(raw: String?): SavingsChallenge? = entries.firstOrNull { it.raw == raw }
    }
}

object SavingsChallengeMath {
    const val WEEKEND_GOAL = 4
    const val DELIVERY_GOAL_DAYS = 30

    /** Lo de cada semana: $1 × semana (Colombia: $2.000 × semana). */
    val weekUnit: BigDecimal
        get() = if (AppCountry.current == AppCountry.COLOMBIA) BigDecimal(2_000) else BigDecimal.ONE

    fun weekAmount(week: Int): BigDecimal = weekUnit * week

    /** 1 + 2 + … + 52 = 1.378 unidades. */
    val weeks52Total: BigDecimal get() = weekUnit * 1_378

    /** La próxima semana por apartar (la más chica que falta). null si ya están las 52. */
    fun nextWeek(done: Set<Int>): Int? = (1..52).firstOrNull { it !in done }

    /**
     * Semanas seguidas (de calendario) con algo apartado, contando hasta la
     * actual. Si esta semana todavía no aparta, la racha sigue viva desde la anterior.
     */
    fun weekStreak(marks: List<Instant>, now: Instant, calendar: MonAviCalendar = MonAviCalendar.current): Int {
        val weeks = marks.map { calendar.startOfWeek(it) }.toSet()
        var cursor = calendar.startOfWeek(now)
        if (cursor !in weeks) cursor = calendar.addDays(cursor, -7)
        var streak = 0
        while (cursor in weeks) {
            streak += 1
            cursor = calendar.addDays(cursor, -7)
        }
        return streak
    }

    data class WeekendResult(
        /** Fines de semana ya terminados sin ningún gasto. */
        val successes: Int,
        /** Seguidos, contando hacia atrás desde el último que terminó. */
        val streak: Int,
    )

    /** Revisa cada fin de semana (sábado y domingo) que empezó después de unirse y que ya terminó. */
    fun weekends(start: Instant, expenseDates: List<Instant>, now: Instant, calendar: MonAviCalendar = MonAviCalendar.current): WeekendResult {
        val spentDays = expenseDates.map { calendar.startOfDay(it) }.toSet()
        val today = calendar.startOfDay(now)
        var day = calendar.startOfDay(start)
        val results = mutableListOf<Boolean>()
        while (day < today) {
            if (calendar.weekday(day) == 7) {
                val sunday = calendar.addDays(day, 1)
                // Terminó si el domingo ya pasó.
                if (sunday >= today) break
                results.add(day !in spentDays && sunday !in spentDays)
            }
            day = calendar.addDays(day, 1)
        }
        val streak = results.reversed().takeWhile { it }.size
        return WeekendResult(successes = results.count { it }, streak = streak)
    }

    private val deliveryWords = listOf(
        "delivery", "domicilio", "pedidosya", "pedidos ya", "uber eats", "ubereats",
        "appetito", "rappi", "didi food", "ifood", "glovo",
    )

    /** ¿Este gasto fue comida a domicilio? Por la descripción o etiquetas. */
    fun isDelivery(description: String?, tags: List<String> = emptyList()): Boolean {
        val text = (listOf(description ?: "") + tags).joinToString(" ").foldedLowercase()
        return deliveryWords.any { text.contains(it) }
    }

    /** Días seguidos sin delivery: desde que se unió o desde el día siguiente al último pedido. */
    fun daysWithoutDelivery(start: Instant, deliveryDates: List<Instant>, now: Instant, calendar: MonAviCalendar = MonAviCalendar.current): Int {
        val startDay = calendar.startOfDay(start)
        var from = startDay
        deliveryDates.filter { it >= startDay }.maxOrNull()?.let { last ->
            from = calendar.addDays(calendar.startOfDay(last), 1)
        }
        return maxOf(0, calendar.daysBetween(from, calendar.startOfDay(now)))
    }
}

/** Lo que cada persona marcó, en el teléfono (fechas en milisegundos). */
@Serializable
data class SavingsChallengeState(
    /** Cuándo se unió a cada reto. */
    val started: Map<SavingsChallenge, Long> = emptyMap(),
    /** 52 semanas: semana → cuándo la apartó. */
    val weeks: Map<Int, Long> = emptyMap(),
    /** Retos ya celebrados (para celebrar una sola vez). */
    val celebrated: Set<SavingsChallenge> = emptySet(),
)

object SavingsChallengeStore {
    private val json = Json { ignoreUnknownKeys = true }

    private fun key(userId: String) = "monavi.savingsChallenges.${userId.uppercase()}"

    fun load(userId: String, store: KeyValueStore = MonAviStores.standard): SavingsChallengeState {
        val raw = store.getString(key(userId)) ?: return SavingsChallengeState()
        return runCatching { json.decodeFromString<SavingsChallengeState>(raw) }.getOrDefault(SavingsChallengeState())
    }

    fun clear(userId: String, store: KeyValueStore = MonAviStores.standard) = store.remove(key(userId))

    fun save(state: SavingsChallengeState, userId: String, store: KeyValueStore = MonAviStores.standard) =
        store.putString(key(userId), json.encodeToString(SavingsChallengeState.serializer(), state))
}
