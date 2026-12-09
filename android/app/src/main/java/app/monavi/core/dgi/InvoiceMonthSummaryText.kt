package app.monavi.core.dgi

import app.monavi.core.Config
import app.monavi.core.Dec
import app.monavi.core.L
import app.monavi.core.MonAviCalendar
import app.monavi.core.MoneyFormat
import app.monavi.core.SpanishDates
import app.monavi.data.model.InvoiceMonthSummary
import java.math.RoundingMode
import java.time.Instant
import java.util.Locale

/**
 * Port de `InvoiceMonthSummaryText` (Features/DgiReceipts/InvoiceMonthSummaryView.swift):
 * textos del resumen mensual de facturas.
 */
object InvoiceMonthSummaryText {
    val monthNames = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
        "agosto", "septiembre", "octubre", "noviembre", "diciembre",
    )

    /** "2026-11" -> "noviembre" ("November" en inglés). */
    fun monthName(month: String): String {
        val parts = month.split("-").filter { it.isNotEmpty() }
        val number = if (parts.size == 2) parts[1].toIntOrNull() else null
        if (number == null || number !in 1..12) return L("este mes")
        return SpanishDates.monthName(number)
    }

    /** `String(format: "$%.2f", cents / 100)`. */
    fun money(cents: Int): String = String.format(Locale.US, "$%.2f", cents.toDouble() / 100)

    /** NumberFormatter en_US, 2 decimales: "$1,234.50". */
    fun money(amount: Double): String =
        "$" + MoneyFormat.number(Dec.fromDouble(amount), ',', '.', 2, 2, RoundingMode.HALF_EVEN)

    /** "Este mes" o "En octubre". */
    fun `when`(month: String, isCurrent: Boolean): String =
        if (isCurrent) L("Este mes") else L("En %@", monthName(month))

    /** Titular de la tarjeta para compartir. */
    fun headline(summary: InvoiceMonthSummary, isCurrent: Boolean): String {
        val whenText = `when`(summary.month, isCurrent)
        if (summary.cashbackCents > 0) {
            return L("%@ gané %@ de cashback con mis facturas", whenText, money(cents = summary.cashbackCents))
        }
        val facturas = if (summary.receipts == 1) L("1 factura") else L("%@ facturas", "${summary.receipts}")
        return L("%@ escaneé %@ con MonAvi", whenText, facturas)
    }

    fun shareText(summary: InvoiceMonthSummary, isCurrent: Boolean, code: String?): String {
        var text = headline(summary, isCurrent) + " 💸"
        text += if (!code.isNullOrEmpty()) {
            L("\nÚnete a MonAvi con mi código %@ y gana cashback tú también: %@", code, Config.APP_STORE_URL)
        } else {
            L("\nDescarga MonAvi y gana cashback con tus facturas: %@", Config.APP_STORE_URL)
        }
        return text
    }

    /** Meses para elegir: el actual y los anteriores ("2026-11", ...). */
    fun recentMonths(from: Instant = Instant.now(), count: Int = 6, calendar: MonAviCalendar = MonAviCalendar.current): List<String> =
        (0 until count).map { offset ->
            val day = calendar.addMonths(from, -offset)
            String.format(Locale.US, "%04d-%02d", calendar.year(day), calendar.month(day))
        }
}
