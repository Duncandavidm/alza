package app.monavi.features.onboarding

import app.monavi.data.model.TransactionCategory
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer
import kotlin.math.roundToInt

/**
 * El reparto recomendado del presupuesto (Features/Budgets/BudgetRecommender.swift,
 * solo `recommend`): 60 % básicos, 10 % lujos, 10 % formación, 20 % ahorro e inversión.
 * TODO(core): reemplazar por el BudgetRecommender del grupo de Presupuestos / core.
 */
internal object BudgetRecommenderLocal {
    enum class Group { BASICS, LUXURIES, EDUCATION, SAVINGS }

    data class Line(val id: String, val group: Group, val amount: BigDecimal, val isFixed: Boolean)

    data class Recommendation(val income: BigDecimal, val lines: List<Line>, val note: String?)

    private fun perMille(value: Int): BigDecimal = BigDecimal(value).dv(1000)

    private val basicsShares = listOf(
        TransactionCategory.HOUSING to perMille(300), TransactionCategory.GROCERIES to perMille(120),
        TransactionCategory.UTILITIES to perMille(70), TransactionCategory.TRANSPORT to perMille(70),
        TransactionCategory.HEALTH to perMille(40),
    )
    private val luxuriesShares = listOf(
        TransactionCategory.FOOD to perMille(30), TransactionCategory.GOING_OUT to perMille(20),
        TransactionCategory.SHOPPING to perMille(10), TransactionCategory.CLOTHING to perMille(10),
        TransactionCategory.ENTERTAINMENT to perMille(10), TransactionCategory.SUBSCRIPTIONS to perMille(10),
        TransactionCategory.TRAVEL to perMille(5), TransactionCategory.GIFTS to perMille(5),
    )
    private val educationShare = perMille(100)
    private val savingsShare = perMille(100)
    private val investShare = perMille(100)
    private val savingsFloorShare = perMille(50)
    private val notBudgeted = setOf(
        TransactionCategory.INCOME.raw, TransactionCategory.TRANSFERS.raw,
        TransactionCategory.SAVINGS.raw, TransactionCategory.SUPPLIERS.raw,
    )

    private val basicsCategories = setOf(
        TransactionCategory.HOUSING, TransactionCategory.GROCERIES, TransactionCategory.UTILITIES,
        TransactionCategory.TRANSPORT, TransactionCategory.HEALTH, TransactionCategory.PETS, TransactionCategory.OTHER,
    )
    private val luxuriesCategories = setOf(
        TransactionCategory.FOOD, TransactionCategory.GOING_OUT, TransactionCategory.ENTERTAINMENT, TransactionCategory.CLOTHING,
        TransactionCategory.SHOPPING, TransactionCategory.TRAVEL, TransactionCategory.GIFTS, TransactionCategory.SUBSCRIPTIONS,
    )
    private val basicsWords = listOf(
        "alquiler", "renta", "hipoteca", "casa", "hogar", "luz", "agua", "internet", "telefono",
        "celular", "seguro", "colegio", "escuela", "guarderia", "medic", "farmacia", "doctor", "hospital",
        "gasolina", "combustible", "autobus", "metro", "taxi", "pasaje", "peaje", "estacionamiento", "parking",
        "deuda", "prestamo", "cuota", "mascota", "perro", "gato", "veterin", "condominio", "mantenimiento",
        "donacion", "iglesia", "diezmo", "bebe", "panal", "mortgage", "insurance", "school",
        "pharmacy", "fuel", "loan",
    )
    private val educationWords = listOf(
        "curso", "libro", "clase", "idioma", "formacion", "capacitacion", "diplomado",
        "maestria", "universidad", "certificacion", "course", "book", "class", "tuition", "training",
    )
    private val savingsWords = listOf("ahorro", "inversion", "invertir", "saving", "invest", "fondo")

    fun group(key: String): Group? {
        TransactionCategory.fromRaw(key)?.let { category ->
            return when {
                category in basicsCategories -> Group.BASICS
                category in luxuriesCategories -> Group.LUXURIES
                category == TransactionCategory.EDUCATION -> Group.EDUCATION
                else -> null
            }
        }
        val folded = Normalizer.normalize(key, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
        val words = folded.split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }
        fun has(list: List<String>) = words.any { w -> list.any { w.startsWith(it) } }
        if (has(savingsWords)) return null
        if (has(educationWords)) return Group.EDUCATION
        if (has(basicsWords)) return Group.BASICS
        return Group.LUXURIES
    }

    fun percentText(ratio: BigDecimal): String = "${(ratio.toDouble() * 100).roundToInt()}%"

    fun recommend(
        income: BigDecimal,
        fixedByCategory: Map<String, BigDecimal> = emptyMap(),
        debtMinimums: BigDecimal = BigDecimal.ZERO,
        wholeUnit: BigDecimal = BigDecimal(5),
    ): Recommendation {
        val zero = BigDecimal.ZERO
        if (income.signum() <= 0) return Recommendation(zero, emptyList(), null)
        fun nice(value: BigDecimal): BigDecimal =
            if (value.signum() <= 0) zero else value.dv(wholeUnit).roundedTo(0).multiply(wholeUnit)
        fun floorToUnit(value: BigDecimal): BigDecimal =
            if (value.signum() <= 0) zero else value.dv(wholeUnit).setScale(0, RoundingMode.DOWN).multiply(wholeUnit)

        val fixed = fixedByCategory.filter { it.value.signum() > 0 && it.key !in notBudgeted }
        val educationKey = TransactionCategory.EDUCATION.raw
        val basicsKeys = basicsShares.map { it.first.raw }.toSet()
        val luxuryKeys = luxuriesShares.map { it.first.raw }.toSet()

        val basics = basicsShares.map { (category, share) ->
            val amount = fixed[category.raw]
            if (amount != null) Line(category.raw, Group.BASICS, amount.roundedTo(2), true)
            else Line(category.raw, Group.BASICS, nice(income.multiply(share)), false)
        }.toMutableList()

        val extraLuxuries = mutableListOf<Line>()
        val educationLines = mutableListOf<Line>()
        fixed[educationKey]?.let { educationLines += Line(educationKey, Group.EDUCATION, it.roundedTo(2), true) }
        for ((key, amount) in fixed.entries.sortedBy { it.key }) {
            if (key in basicsKeys || key in luxuryKeys || key == educationKey) continue
            when (group(key) ?: continue) {
                Group.LUXURIES -> extraLuxuries += Line(key, Group.LUXURIES, amount.roundedTo(2), true)
                Group.EDUCATION -> educationLines += Line(key, Group.EDUCATION, amount.roundedTo(2), true)
                Group.BASICS, Group.SAVINGS -> basics += Line(key, Group.BASICS, amount.roundedTo(2), true)
            }
        }
        if (debtMinimums.signum() > 0) basics += Line("_debts", Group.BASICS, debtMinimums.roundedTo(2), true)
        val basicsTotal = basics.fold(zero) { a, l -> a + l.amount }

        var fixedLuxuries = extraLuxuries.fold(zero) { a, l -> a + l.amount }
        var flexibleDefault = zero
        for ((category, share) in luxuriesShares) {
            val amount = fixed[category.raw]
            if (amount != null) fixedLuxuries += amount.roundedTo(2) else flexibleDefault += nice(income.multiply(share))
        }
        val luxuriesDefault = nice(income.multiply(luxuriesShares.fold(zero) { a, p -> a + p.second }))
        var luxuries = maxOf(minOf(flexibleDefault, luxuriesDefault - fixedLuxuries), zero)
        val educationFixed = educationLines.fold(zero) { a, l -> a + l.amount }
        var education = if (fixed[educationKey] != null) zero else maxOf(nice(income.multiply(educationShare)) - educationFixed, zero)
        var invest = nice(income.multiply(investShare))
        var savings = nice(income.multiply(savingsShare))
        val savingsFloor = nice(income.multiply(savingsFloorShare))

        var room = income - basicsTotal - fixedLuxuries - educationFixed - luxuries - education - invest - savings
        fun cut(value: BigDecimal, floor: BigDecimal = zero): BigDecimal {
            if (room.signum() >= 0 || value <= floor) return value
            val amount = minOf(value - floor, room.negate())
            room += amount
            return value - amount
        }
        luxuries = cut(luxuries)
        invest = cut(invest)
        education = cut(education)
        savings = cut(savings, savingsFloor)
        savings = cut(savings)
        val overspent = room.signum() < 0
        invest = floorToUnit(invest)
        education = floorToUnit(education)

        val scale = if (flexibleDefault.signum() > 0) luxuries.dv(flexibleDefault) else zero
        val flexibleShares = luxuriesShares.filter { fixed[it.first.raw] == null }
        val flexibleAmounts = mutableMapOf<TransactionCategory, BigDecimal>()
        for ((category, share) in flexibleShares) {
            flexibleAmounts[category] = if (scale >= BigDecimal.ONE) nice(income.multiply(share)) else floorToUnit(income.multiply(share).multiply(scale))
        }
        var remainder = luxuries - flexibleAmounts.values.fold(zero) { a, b -> a + b }
        fun gap(item: Pair<TransactionCategory, BigDecimal>): BigDecimal =
            income.multiply(item.second).multiply(scale) - (flexibleAmounts[item.first] ?: zero)
        while (remainder >= wholeUnit) {
            val neediest = flexibleShares.maxWithOrNull { a, b -> gap(a).compareTo(gap(b)) } ?: break
            flexibleAmounts[neediest.first] = (flexibleAmounts[neediest.first] ?: zero) + wholeUnit
            remainder -= wholeUnit
        }
        val luxuryLines = luxuriesShares.map { (category, _) ->
            val amount = fixed[category.raw]
            if (amount != null) Line(category.raw, Group.LUXURIES, amount.roundedTo(2), true)
            else Line(category.raw, Group.LUXURIES, flexibleAmounts[category] ?: zero, false)
        }.toMutableList()
        luxuryLines += extraLuxuries
        val luxuriesTotal = luxuryLines.fold(zero) { a, l -> a + l.amount }
        if (fixed[educationKey] == null) educationLines.add(0, Line(educationKey, Group.EDUCATION, education, false))
        val educationTotal = educationLines.fold(zero) { a, l -> a + l.amount }
        val leftover = income - basicsTotal - luxuriesTotal - educationTotal - invest - savings
        if (leftover.signum() > 0) savings += floorToUnit(leftover)

        val note = when {
            overspent -> "Tus pagos fijos, gastos básicos y deudas pasan de lo que te entra. Revisa si puedes bajar algún pago fijo o anotar algún ingreso que falte."
            basicsTotal > income.multiply(perMille(600)) ->
                "Tus gastos básicos se llevan el ${percentText(basicsTotal.dv(income))} de tus ingresos (lo ideal es máximo el 60 %); por eso lo demás queda más bajo."
            else -> null
        }
        val lines = (basics + luxuryLines + educationLines).toMutableList()
        lines += Line("_savings", Group.SAVINGS, savings, false)
        if (invest.signum() > 0) lines += Line("_invest", Group.SAVINGS, invest, false)
        return Recommendation(income, lines, note)
    }
}
