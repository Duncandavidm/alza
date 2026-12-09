package app.monavi.core.budgets

import app.monavi.core.Dec
import app.monavi.core.L
import app.monavi.core.dividedBy
import app.monavi.core.foldedLowercase
import app.monavi.core.roundedTo
import app.monavi.core.sumDecimal
import app.monavi.core.swiftRounded
import app.monavi.data.model.TransactionCategory
import java.math.BigDecimal
import java.math.RoundingMode

// Port de MonAvi/Features/Budgets/BudgetRecommender.swift (BudgetRecommender)

/**
 * Presupuesto recomendado (1.1.2) con el reparto 60/10/10/10/10 sobre el
 * ingreso neto del mes. Los pagos fijos reales reemplazan el porcentaje de su
 * categoria; si los basicos pasan del 60 % se recorta en orden lujos,
 * inversion, formacion y, al final, el ahorro (que se queda en al menos un 5 %
 * mientras alcance). Lo que sobra va al ahorro. Logica pura.
 */
object BudgetRecommender {
    enum class Group {
        BASICS, LUXURIES, EDUCATION, SAVINGS;

        val id: Int get() = ordinal

        val title: String
            get() = when (this) {
                BASICS -> L("Gastos básicos")
                LUXURIES -> L("Lujos")
                EDUCATION -> L("Formación")
                SAVINGS -> L("Ahorro e inversión")
            }

        val detail: String
            get() = when (this) {
                BASICS -> L("Vivienda, súper, servicios, transporte, salud y pagos de deudas. Lo ideal: máximo el 60 % de lo que te entra.")
                LUXURIES -> L("Comer fuera, salir, ropa, compras y entretenimiento.")
                EDUCATION -> L("Cursos, libros y todo lo que te haga crecer.")
                SAVINGS -> L("Apártalo apenas te paguen, antes de gastar.")
            }
    }

    data class Line(
        /** rawValue de la categoria, o "_savings" / "_invest" / "_debts". */
        val id: String,
        val group: Group,
        val amount: BigDecimal,
        /** Sale de un pago fijo o de los minimos de deudas (no del porcentaje). */
        val isFixed: Boolean,
    ) {
        /** Solo las categorias se vuelven presupuestos; ahorro, inversion y deudas son metas. */
        val isBudget: Boolean get() = !id.startsWith("_")
        val category: TransactionCategory? get() = TransactionCategory.fromRaw(id)

        val label: String
            get() = when (id) {
                "_savings" -> L("Ahorro")
                "_invest" -> L("Inversión")
                "_debts" -> L("Pagos mínimos de deudas")
                else -> category?.displayName ?: id
            }

        val emoji: String
            get() = when (id) {
                "_savings" -> "🐷"
                "_invest" -> "📈"
                "_debts" -> "💳"
                else -> category?.emoji ?: "🏷️"
            }
    }

    data class Recommendation(
        val income: BigDecimal,
        val lines: List<Line>,
        /** Aviso cuando el plan se tuvo que ajustar. */
        val note: String?,
    ) {
        fun total(group: Group): BigDecimal = lines.filter { it.group == group }.map { it.amount }.sumDecimal()
    }

    /** Porcentajes exactos (en milesimas, sin pasar por Double). */
    private fun perMille(value: Int): BigDecimal = BigDecimal(value).dividedBy(1000)
    fun perMilleValue(value: Int): BigDecimal = perMille(value)

    val basicsShares: List<Pair<TransactionCategory, BigDecimal>> = listOf(
        TransactionCategory.HOUSING to perMille(300), TransactionCategory.GROCERIES to perMille(120),
        TransactionCategory.UTILITIES to perMille(70), TransactionCategory.TRANSPORT to perMille(70),
        TransactionCategory.HEALTH to perMille(40),
    )
    val luxuriesShares: List<Pair<TransactionCategory, BigDecimal>> = listOf(
        TransactionCategory.FOOD to perMille(30), TransactionCategory.GOING_OUT to perMille(20),
        TransactionCategory.SHOPPING to perMille(10), TransactionCategory.CLOTHING to perMille(10),
        TransactionCategory.ENTERTAINMENT to perMille(10), TransactionCategory.SUBSCRIPTIONS to perMille(10),
        TransactionCategory.TRAVEL to perMille(5), TransactionCategory.GIFTS to perMille(5),
    )
    val educationShare: BigDecimal = perMille(100)
    val savingsShare: BigDecimal = perMille(100)
    val investShare: BigDecimal = perMille(100)
    /** Lo minimo que se intenta apartar aunque los basicos sean altos. */
    val savingsFloorShare: BigDecimal = perMille(50)

    /** Pagos fijos que no son gasto del mes (no se presupuestan). */
    val notBudgeted: Set<String> = setOf(
        TransactionCategory.INCOME.raw, TransactionCategory.TRANSFERS.raw,
        TransactionCategory.SAVINGS.raw, TransactionCategory.SUPPLIERS.raw,
    )

    /**
     * @param income lo que entra al mes (neto).
     * @param fixedByCategory pagos fijos al mes por categoria.
     * @param debtMinimums suma de los pagos minimos de tarjetas y prestamos.
     */
    fun recommend(
        income: BigDecimal,
        fixedByCategory: Map<String, BigDecimal> = emptyMap(),
        debtMinimums: BigDecimal = BigDecimal.ZERO,
        wholeUnit: BigDecimal = BigDecimal(5),
    ): Recommendation {
        if (income.signum() <= 0) return Recommendation(BigDecimal.ZERO, emptyList(), null)
        fun nice(value: BigDecimal): BigDecimal {
            if (value.signum() <= 0) return BigDecimal.ZERO
            return value.dividedBy(wholeUnit).roundedTo(0).multiply(wholeUnit)
        }
        fun floorToUnit(value: BigDecimal): BigDecimal {
            if (value.signum() <= 0) return BigDecimal.ZERO
            return value.dividedBy(wholeUnit).setScale(0, RoundingMode.FLOOR).multiply(wholeUnit)
        }
        val fixed = fixedByCategory.filter { it.value.signum() > 0 && it.key !in notBudgeted }
        val educationKey = TransactionCategory.EDUCATION.raw
        val basicsKeys = basicsShares.map { it.first.raw }.toSet()
        val luxuryKeys = luxuriesShares.map { it.first.raw }.toSet()

        // 1. Gastos basicos: el pago fijo real o el porcentaje.
        val basics = basicsShares.map { (category, share) ->
            val amount = fixed[category.raw]
            if (amount != null) Line(category.raw, Group.BASICS, amount.roundedTo(2), true)
            else Line(category.raw, Group.BASICS, nice(income.multiply(share)), false)
        }.toMutableList()
        // Pagos fijos de otras categorias: van al grupo que les toca; si no se sabe, a los basicos.
        val extraLuxuries = mutableListOf<Line>()
        val educationLines = mutableListOf<Line>()
        fixed[educationKey]?.let { educationLines.add(Line(educationKey, Group.EDUCATION, it.roundedTo(2), true)) }
        for ((key, amount) in fixed.entries.sortedBy { it.key }) {
            if (key in basicsKeys || key in luxuryKeys || key == educationKey) continue
            // Sin grupo (una categoria propia de ahorro o inversion): no es gasto.
            val keyGroup = group(key) ?: continue
            when (keyGroup) {
                Group.LUXURIES -> extraLuxuries.add(Line(key, Group.LUXURIES, amount.roundedTo(2), true))
                Group.EDUCATION -> educationLines.add(Line(key, Group.EDUCATION, amount.roundedTo(2), true))
                Group.BASICS, Group.SAVINGS -> basics.add(Line(key, Group.BASICS, amount.roundedTo(2), true))
            }
        }
        // Los pagos minimos de deudas son parte de los basicos.
        if (debtMinimums.signum() > 0) basics.add(Line("_debts", Group.BASICS, debtMinimums.roundedTo(2), true))
        val basicsTotal = basics.map { it.amount }.sumDecimal()

        // 2. Lujos: los gustos fijos cuentan dentro del 10 %; lo que queda se reparte.
        var fixedLuxuries = extraLuxuries.map { it.amount }.sumDecimal()
        var flexibleDefault = BigDecimal.ZERO
        for ((category, share) in luxuriesShares) {
            val amount = fixed[category.raw]
            if (amount != null) fixedLuxuries += amount.roundedTo(2)
            else flexibleDefault += nice(income.multiply(share))
        }
        val luxuriesDefault = nice(income.multiply(luxuriesShares.map { it.second }.sumDecimal()))
        var luxuries = maxOf(minOf(flexibleDefault, luxuriesDefault - fixedLuxuries), BigDecimal.ZERO)

        // Formacion: si ya paga algo fijo, cuenta dentro del 10 %.
        val educationFixed = educationLines.map { it.amount }.sumDecimal()
        var education = if (fixed[educationKey] != null) BigDecimal.ZERO
        else maxOf(nice(income.multiply(educationShare)) - educationFixed, BigDecimal.ZERO)
        var invest = nice(income.multiply(investShare))
        var savings = nice(income.multiply(savingsShare))
        val savingsFloor = nice(income.multiply(savingsFloorShare))

        // 3. Si no alcanza, se recorta en orden: lujos, inversion, formacion y el ahorro.
        var room = income - basicsTotal - fixedLuxuries - educationFixed - luxuries - education - invest - savings
        fun cut(value: BigDecimal, floor: BigDecimal = BigDecimal.ZERO): BigDecimal {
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

        // 4. Lujos por categoria: los fijos con su monto real; los demas, proporcionales.
        val scale = if (flexibleDefault.signum() > 0) luxuries.dividedBy(flexibleDefault) else BigDecimal.ZERO
        val flexibleShares = luxuriesShares.filter { fixed[it.first.raw] == null }
        val flexibleAmounts = HashMap<TransactionCategory, BigDecimal>()
        for ((category, share) in flexibleShares) {
            flexibleAmounts[category] = if (scale >= BigDecimal.ONE) nice(income.multiply(share))
            else floorToUnit(income.multiply(share).multiply(scale, Dec.MC))
        }
        // Lo que se perdio al redondear hacia abajo se reparte de a una unidad.
        var remainder = luxuries - flexibleAmounts.values.toList().sumDecimal()
        fun gap(item: Pair<TransactionCategory, BigDecimal>): BigDecimal =
            income.multiply(item.second).multiply(scale, Dec.MC) - (flexibleAmounts[item.first] ?: BigDecimal.ZERO)
        while (remainder >= wholeUnit) {
            val neediest = flexibleShares.maxByOrNull { gap(it) } ?: break
            flexibleAmounts[neediest.first] = (flexibleAmounts[neediest.first] ?: BigDecimal.ZERO) + wholeUnit
            remainder -= wholeUnit
        }
        val luxuryLines = luxuriesShares.map { (category, _) ->
            val amount = fixed[category.raw]
            if (amount != null) Line(category.raw, Group.LUXURIES, amount.roundedTo(2), true)
            else Line(category.raw, Group.LUXURIES, flexibleAmounts[category] ?: BigDecimal.ZERO, false)
        }.toMutableList()
        // Las de $0 se quedan: asi se ve que existen.
        luxuryLines += extraLuxuries
        val luxuriesTotal = luxuryLines.map { it.amount }.sumDecimal()

        // Formacion siempre aparece (aunque este mes quede en $0).
        if (fixed[educationKey] == null) educationLines.add(0, Line(educationKey, Group.EDUCATION, education, false))
        val educationTotal = educationLines.map { it.amount }.sumDecimal()

        // 5. Lo que sobra va al ahorro.
        val leftover = income - basicsTotal - luxuriesTotal - educationTotal - invest - savings
        if (leftover.signum() > 0) savings += floorToUnit(leftover)

        val note: String? = when {
            overspent -> L("Tus pagos fijos, gastos básicos y deudas pasan de lo que te entra. Revisa si puedes bajar algún pago fijo o anotar algún ingreso que falte.")
            basicsTotal > income.multiply(perMille(600)) ->
                L("Tus gastos básicos se llevan el %@ de tus ingresos (lo ideal es máximo el 60 %%); por eso lo demás queda más bajo.", percentText(basicsTotal.dividedBy(income)))
            else -> null
        }

        val lines = (basics + luxuryLines + educationLines).toMutableList()
        // El ahorro tambien aparece siempre.
        lines.add(Line("_savings", Group.SAVINGS, savings, false))
        if (invest.signum() > 0) lines.add(Line("_invest", Group.SAVINGS, invest, false))
        return Recommendation(income, lines, note)
    }

    fun percentText(ratio: BigDecimal): String = "${(ratio.toDouble() * 100).swiftRounded().toInt()}%"

    // MARK: - En que grupo del reparto entra cada categoria

    val basicsCategories: Set<TransactionCategory> = setOf(
        TransactionCategory.HOUSING, TransactionCategory.GROCERIES, TransactionCategory.UTILITIES,
        TransactionCategory.TRANSPORT, TransactionCategory.HEALTH, TransactionCategory.PETS, TransactionCategory.OTHER,
    )
    val luxuriesCategories: Set<TransactionCategory> = setOf(
        TransactionCategory.FOOD, TransactionCategory.GOING_OUT, TransactionCategory.ENTERTAINMENT,
        TransactionCategory.CLOTHING, TransactionCategory.SHOPPING, TransactionCategory.TRAVEL,
        TransactionCategory.GIFTS, TransactionCategory.SUBSCRIPTIONS,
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

    /** El grupo de una categoria (fija o propia). null para lo que no es un gasto del mes. */
    fun group(key: String): Group? {
        val category = TransactionCategory.fromRaw(key)
        if (category != null) {
            if (category in basicsCategories) return Group.BASICS
            if (category in luxuriesCategories) return Group.LUXURIES
            if (category == TransactionCategory.EDUCATION) return Group.EDUCATION
            return null
        }
        // Categoria propia: por el comienzo de cada palabra; si no se sabe, lujo.
        val words = key.foldedLowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }
        fun has(list: List<String>): Boolean = words.any { word -> list.any { word.startsWith(it) } }
        if (has(savingsWords)) return null
        if (has(educationWords)) return Group.EDUCATION
        if (has(basicsWords)) return Group.BASICS
        return Group.LUXURIES
    }

    /** Lo maximo recomendado para un grupo cada mes. */
    fun cap(group: Group, income: BigDecimal): BigDecimal = when (group) {
        Group.BASICS -> income.multiply(perMille(600))
        Group.LUXURIES -> income.multiply(luxuriesShares.map { it.second }.sumDecimal())
        Group.EDUCATION -> income.multiply(educationShare)
        Group.SAVINGS -> income.multiply(savingsShare + investShare)
    }

    fun capPercent(group: Group): String = when (group) {
        Group.BASICS -> "60%"
        Group.LUXURIES, Group.EDUCATION -> "10%"
        Group.SAVINGS -> "20%"
    }
}
