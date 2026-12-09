package app.monavi.core

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

// Port de MonAvi/Core/Cashback.swift (lo usan los modelos de recompensas).

/**
 * Los puntos canjeables se muestran como cashback en dolares: el ledger
 * guarda enteros donde 1 punto = US$0.01. Locale fijo en_US para que
 * siempre se vea "$6.50".
 */
object Cashback {
    /** Centavos -> "$6.50" (siempre 2 decimales). */
    fun format(cents: Int): String {
        val formatter = NumberFormat.getCurrencyInstance(Locale.US).apply {
            currency = Currency.getInstance("USD")
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        return formatter.format(BigDecimal(cents).movePointLeft(2))
    }
}
