package app.monavi.data.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

// Port de MonAvi/Core/Models/InvoiceDateFormat.swift

/**
 * Las columnas `date` de Postgres se manejan como String "yyyy-MM-dd" de
 * punta a punta. Igual que en iOS, el texto se interpreta en UTC
 * (calendario gregoriano, zona "UTC"): "2026-11-30" es la medianoche UTC de
 * ese dia, y una fecha se escribe con su dia en UTC.
 */
object InvoiceDateFormat {
    private val formatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC)

    fun string(date: Instant): String = formatter.format(date)

    fun date(string: String?): Instant? {
        if (string == null) return null
        return runCatching { LocalDate.parse(string, DateTimeFormatter.ISO_LOCAL_DATE).atStartOfDay(ZoneOffset.UTC).toInstant() }
            .getOrNull()
    }
}

/**
 * Inicio del dia local (`Calendar.current.startOfDay(for:)`) de un instante.
 * Ojo: con fechas "yyyy-MM-dd" leidas en UTC, en Panama (UTC-5) cae en el
 * dia anterior, exactamente como en iOS.
 */
internal fun Instant.localDay(zone: ZoneId = ZoneId.systemDefault()): LocalDate = atZone(zone).toLocalDate()
