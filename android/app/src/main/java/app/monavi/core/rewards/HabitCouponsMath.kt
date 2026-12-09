package app.monavi.core.rewards

import app.monavi.core.L
import app.monavi.data.model.FinancialMonth
import app.monavi.data.model.HabitCouponRule
import app.monavi.data.model.HabitCouponsResponse
import app.monavi.data.model.MonAviJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.math.BigDecimal
import java.math.RoundingMode

/** Port de `HabitCouponsMath` (Features/Rewards/HabitCouponsView.swift). */
object HabitCouponsMath {
    /** `value.rounded() == value ? String(Int(value)) : String(format: "%.1f", value)`. */
    private fun number(value: Double): String {
        if (value.isFinite() && Math.rint(value) == value) return value.toLong().toString()
        // printf de C redondea el valor binario exacto.
        return BigDecimal(value).setScale(1, RoundingMode.HALF_EVEN).toPlainString()
    }

    /** Como va este mes frente a la regla: "Vas en 12% de ahorro (meta 20%)". */
    fun progressText(rule: HabitCouponRule, month: FinancialMonth?): String {
        if (month == null) return L("Empieza a anotar tus movimientos para ver cómo vas.")
        return when (rule.ruleType) {
            "ahorro_ingresos" -> {
                val rate = month.savingsRate
                    ?: return L("Anota tus ingresos del mes para medir tu ahorro (meta %@%%).", number(rule.threshold))
                L("Este mes vas en %@%% de ahorro (meta %@%%).", number(rate), number(rule.threshold))
            }
            "presupuestos" ->
                if (month.budgets == 0) L("Crea al menos %@ presupuestos y cúmplelos este mes.", "${maxOf(1, rule.threshold.toInt())}")
                else L("Vas cumpliendo %@ de %@ presupuestos.", "${month.budgetsMet}", "${month.budgets}")
            "dias_registrados" -> L("Llevas %@ de %@ días anotados este mes.", "${month.loggedDays}", "${rule.threshold.toInt()}")
            "salud_financiera" -> L("Tu salud financiera este mes: %@/100 (meta %@).", number(month.score), number(rule.threshold))
            "todos" ->
                if (rule.earnedCount > 0) L("Ya está en Mis cupones y canjes con su código.")
                else L("Es para todos los clientes de MonAvi: te llega en la próxima entrega.")
            "deuda_pagada" -> L("Termina de pagar una de tus deudas y llévate este cupón.")
            "escalon_emergencia" -> L("Llega a $%@ en tu fondo de emergencia.", number(rule.threshold))
            "meta_a_tiempo" -> L("Llega al monto de una meta de al menos $%@ antes de su fecha.", number(rule.threshold))
            else -> rule.reason
        }
    }

    /** Recordatorio del minimo de dias anotados, o null si ya lo cumple. */
    fun loggedDaysHint(rule: HabitCouponRule, month: FinancialMonth?): String? {
        if (rule.minLoggedDays <= 0 || rule.ruleType == "dias_registrados" || rule.ruleType == "todos") return null
        val logged = month?.loggedDays ?: 0
        if (logged >= rule.minLoggedDays) return null
        return L("Anota tus movimientos al menos %@ días del mes (llevas %@).", "${rule.minLoggedDays}", "$logged")
    }

    /** "¡Ya lo ganaste!" / "Ganado 3 veces" / null. */
    fun earnedText(count: Int): String? = when {
        count < 1 -> null
        count == 1 -> L("¡Ya lo ganaste!")
        else -> L("Ganado %lld veces", count)
    }

    /**
     * `HabitCouponsResponse(from:)` de iOS: tolerante, lo que no se entienda
     * queda vacio (`this_month` -> null, `rules` -> []). Acepta tambien la
     * respuesta envuelta en un arreglo (como la devuelve PostgREST).
     */
    fun decodeResponse(json: String): HabitCouponsResponse {
        val element = runCatching { MonAviJson.parseToJsonElement(json) }.getOrNull() ?: return HabitCouponsResponse.EMPTY
        return decodeResponse(element)
    }

    fun decodeResponse(element: JsonElement): HabitCouponsResponse {
        val obj = (element as? JsonObject)
            ?: (element as? JsonArray)?.firstOrNull() as? JsonObject
            ?: return HabitCouponsResponse.EMPTY
        return HabitCouponsResponse(
            thisMonth = obj["this_month"]?.let {
                runCatching { MonAviJson.decodeFromJsonElement(FinancialMonth.serializer(), it) }.getOrNull()
            },
            rules = obj["rules"]?.let {
                runCatching { MonAviJson.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(HabitCouponRule.serializer()), it) }.getOrNull()
            } ?: emptyList(),
        )
    }
}
