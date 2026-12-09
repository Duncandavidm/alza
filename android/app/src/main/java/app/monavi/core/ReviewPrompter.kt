package app.monavi.core

import app.monavi.data.model.MonAviJson
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

/**
 * Parte pura de `ReviewPrompter` (MonAvi/Core/ReviewPrompter.swift): cuando
 * pedir la reseña de la tienda en un momento feliz. Cada momento cuenta una
 * sola vez por persona en el dispositivo y se pide como maximo una vez por
 * version de la app. Pedir la reseña (StoreKit / Play In-App Review) y la
 * espera de 2 s quedan en la capa de UI.
 */
object ReviewPrompter {
    enum class Moment(val raw: String) {
        FIRST_INVOICE("firstInvoice"),
        FIRST_CASHBACK("firstCashback"),
        SAVINGS_GOAL("savingsGoal"),
        BUDGET_MONTH("budgetMonth"),
        WELCOME_MISSION("welcomeMission"),
    }

    const val MOMENTS_KEY = "monavi.review.moments"
    const val ASKED_VERSION_KEY = "monavi.review.askedVersion"

    /** Delay antes de pedirla, para no tapar la celebracion. */
    const val DELAY_MILLIS = 2_000L

    private val listSerializer = ListSerializer(String.serializer())

    private fun seenMoments(store: KeyValueStore): MutableSet<String> {
        val raw = store.getString(MOMENTS_KEY) ?: return linkedSetOf()
        return runCatching { MonAviJson.decodeFromString(listSerializer, raw).toMutableSet() }.getOrDefault(linkedSetOf())
    }

    /**
     * Registra el momento y dice si hay que pedir la reseña: false si el
     * momento ya se habia contado o si ya se pidio en esta version.
     */
    fun happyMoment(moment: Moment, appVersion: String, store: KeyValueStore = MonAviStores.standard): Boolean {
        val seen = seenMoments(store)
        if (!seen.add(moment.raw)) return false
        store.putString(MOMENTS_KEY, MonAviJson.encodeToString(listSerializer, seen.toList()))
        return store.getString(ASKED_VERSION_KEY) != appVersion
    }

    /** Llamar justo antes de mostrar el dialogo de reseña. */
    fun markAsked(appVersion: String, store: KeyValueStore = MonAviStores.standard) {
        store.putString(ASKED_VERSION_KEY, appVersion)
    }
}
