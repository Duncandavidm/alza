package app.monavi.core

import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.RecurringTransaction
import java.math.BigDecimal
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

// Port de MonAvi/Core/CSV.swift y MonAvi/Core/CSVTransactions.swift

/** CSV minimo (RFC 4180). No soporta campos multi-linea al parsear. */
object CSV {
    fun field(value: String): String {
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\""
        }
        return value
    }

    fun row(fields: List<String>): String = fields.joinToString(",") { field(it) } + "\n"

    fun parseLine(line: String): List<String> {
        val fields = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"'); i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    current.append(c)
                }
            } else if (c == '"') {
                inQuotes = true
            } else if (c == ',') {
                fields.add(current.toString()); current.setLength(0)
            } else {
                current.append(c)
            }
            i++
        }
        fields.add(current.toString())
        return fields
    }
}

/** Exportar/importar movimientos y recurrentes como un solo CSV. */
object CSVTransactions {
    val header = listOf("tipo", "fecha", "dia_del_mes", "nombre", "categoria", "tipo_movimiento", "monto", "etiquetas")

    /** `ISO8601DateFormatter` (sin fraccion, en UTC con "Z"). */
    private val iso: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC)

    fun export(transactions: List<FinanceTransaction>, recurring: List<RecurringTransaction>): String {
        val lines = mutableListOf(CSV.row(header))
        for (transaction in transactions) {
            lines.add(
                CSV.row(
                    listOf(
                        "movimiento",
                        iso.format(transaction.occurredAt),
                        "",
                        transaction.description ?: "",
                        transaction.category ?: "",
                        transaction.movementType.raw,
                        transaction.amount.swiftDescription(),
                        transaction.tags.joinToString("|"),
                    ),
                ),
            )
        }
        for (item in recurring) {
            lines.add(
                CSV.row(
                    listOf(
                        "recurrente", "", "${item.dayOfMonth}", item.name, item.category ?: "",
                        item.movementType.raw, item.amount.swiftDescription(), "",
                    ),
                ),
            )
        }
        return lines.joinToString("")
    }

    data class ImportedRow(
        val isRecurring: Boolean,
        val occurredAt: Instant?,
        val dayOfMonth: Int?,
        val name: String,
        val category: String?,
        val movementType: MovementType,
        /** Signado para movimientos, magnitud positiva para recurrentes. */
        val amount: BigDecimal,
        val tags: List<String>,
    )

    fun parse(csvText: String): List<ImportedRow> {
        val lines = csvText.split("\n").filter { it.isNotEmpty() }
        if (lines.size <= 1) return emptyList()
        val rows = mutableListOf<ImportedRow>()
        for (line in lines.drop(1)) {
            val fields = CSV.parseLine(line)
            if (fields.size < 8) continue
            rows.add(
                ImportedRow(
                    isRecurring = fields[0] == "recurrente",
                    occurredAt = if (fields[1].isEmpty()) null else parseIso(fields[1]),
                    dayOfMonth = fields[2].toIntOrNull(),
                    name = fields[3],
                    category = fields[4].ifEmpty { null },
                    movementType = MovementType.fromRaw(fields[5]) ?: MovementType.GASTO,
                    amount = Dec.parse(fields[6]) ?: BigDecimal.ZERO,
                    tags = if (fields[7].isEmpty()) emptyList() else fields[7].split("|").filter { it.isNotEmpty() },
                ),
            )
        }
        return rows
    }

    /** `ISO8601DateFormatter().date(from:)`: sin fraccion de segundos, con zona. */
    private fun parseIso(text: String): Instant? =
        runCatching { OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant() }.getOrNull()
            ?.takeIf { !text.contains('.') }
}
