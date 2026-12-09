package app.monavi.core.dgi

import app.monavi.core.L
import app.monavi.core.trimSwift
import app.monavi.data.model.TransactionCategory
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

// Port de MonAvi/Features/DgiReceipts/DgiInvoiceLookup.swift (solo la
// parte pura; la llamada a la Edge Function vive en la capa de datos).

/** Un producto de la factura tal como lo devuelve `lookup-dgi-receipt`. */
@Serializable
data class DgiLookupItem(
    val description: String,
    val quantity: Double? = null,
    val total: Double? = null,
    val category: String? = null,
)

/** Monto por categoria que sugiere `lookup-dgi-receipt`. */
@Serializable
data class DgiLookupBreakdownEntry(
    val category: String,
    val amount: Double,
)

/**
 * Cuerpo JSON de `lookup-dgi-receipt`. Todos los campos menos `status`
 * son opcionales porque cada estado trae un subconjunto distinto.
 */
@Serializable
data class DgiLookupResponse(
    val status: String,
    @SerialName("merchant_name") val merchantName: String? = null,
    val amount: Double? = null,
    @SerialName("authorized_at") val authorizedAt: String? = null,
    @SerialName("payment_methods") val paymentMethods: List<String>? = null,
    val items: List<DgiLookupItem>? = null,
    @SerialName("suggested_category") val suggestedCategory: String? = null,
    val breakdown: List<DgiLookupBreakdownEntry>? = null,
    @SerialName("income_total") val incomeTotal: Double? = null,
    @SerialName("backed_total") val backedTotal: Double? = null,
    @SerialName("income_backs_purchase") val incomeBacksPurchase: Boolean? = null,
    val mine: Boolean? = null,
    val message: String? = null,
)

/** Producto ya listo para mostrar en la seccion "Productos". */
data class DgiInvoiceItem(
    val id: Int,
    val description: String,
    val quantity: Double?,
    val total: BigDecimal?,
)

/** Una linea del desglose por categoria. */
data class DgiCategorySplitLine(
    /** Nombre tal como vino (raw de `TransactionCategory`, o texto libre). */
    val categoryName: String,
    val category: TransactionCategory?,
    val amount: BigDecimal,
) {
    val id: String get() = categoryName
}

/** Datos de la factura cuando ya esta disponible (status "confirmada"). */
data class DgiInvoiceDetails(
    val merchantName: String?,
    val amount: BigDecimal?,
    val authorizedAt: Instant?,
    val paymentMethods: List<String>,
    val items: List<DgiInvoiceItem>,
    val suggestedCategory: TransactionCategory?,
    val breakdown: List<DgiCategorySplitLine>,
    val incomeBacksPurchase: Boolean,
)

sealed class DgiLookupOutcome {
    /** Factura leida: se prellenan monto, comercio, fecha y categoria. */
    data class Confirmed(val details: DgiInvoiceDetails) : DgiLookupOutcome()

    /** Aun no aparece, o el servicio no respondio: flujo manual. */
    data class Manual(val incomeTotal: BigDecimal?) : DgiLookupOutcome() {
        // `Decimal` de Swift compara por valor (0 == 0.00).
        override fun equals(other: Any?): Boolean =
            other is Manual && (if (incomeTotal == null || other.incomeTotal == null) incomeTotal == other.incomeTotal
            else incomeTotal.compareTo(other.incomeTotal) == 0)

        override fun hashCode(): Int = incomeTotal?.stripTrailingZeros()?.hashCode() ?: 0
    }

    /** Demasiadas consultas: flujo manual con una nota suave. */
    data object RateLimited : DgiLookupOutcome()

    /** Ya registrada (por el usuario u otra cuenta): no se puede guardar. */
    data class Duplicate(val message: String, val mine: Boolean) : DgiLookupOutcome()

    /** Error de red / timeout / respuesta rara: flujo manual sin nota. */
    data object Failed : DgiLookupOutcome()

    /** Mostrar el aviso de "registra tus ingresos para recibir el cashback". */
    val showsIncomeNotice: Boolean
        get() = when (this) {
            is Confirmed -> !details.incomeBacksPurchase
            is Manual -> (incomeTotal ?: BigDecimal.ONE).signum() <= 0
            RateLimited, is Duplicate, Failed -> false
        }
}

object DgiInvoiceLookupLogic {
    /** "Supermercado" -> GROCERIES. Desconocido, vacio o "Ingreso" -> null. */
    fun category(from: String?): TransactionCategory? {
        val trimmed = from?.trimSwift()
        if (trimmed.isNullOrEmpty()) return null
        val category = TransactionCategory.fromRaw(trimmed) ?: return null
        return if (category == TransactionCategory.INCOME) null else category
    }

    /** Dolares (Double del JSON) -> Decimal redondeado a centavos. */
    fun decimal(fromDollars: Double): BigDecimal {
        // `(value * 100).rounded()` de Swift: al mas cercano, empates lejos de 0.
        val cents = BigDecimal(fromDollars * 100).setScale(0, RoundingMode.HALF_UP).toLong()
        return centsToDecimal(cents)
    }

    /** Monto para el campo de texto: siempre "12.50" (punto, 2 decimales). */
    fun amountText(amount: BigDecimal): String {
        val amountCents = cents(amount)
        val sign = if (amountCents < 0) "-" else ""
        val absolute = Math.abs(amountCents)
        val fraction = absolute % 100
        return "$sign${absolute / 100}.${if (fraction < 10) "0" else ""}$fraction"
    }

    /** Decimal -> centavos enteros (redondeo `.plain`). */
    fun cents(value: BigDecimal): Int =
        value.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toInt()

    private fun centsToDecimal(cents: Long): BigDecimal =
        BigDecimal.valueOf(cents, 2).stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }

    private val internetDateTime =
        Regex("^\\d{4}-\\d{2}-\\d{2}[Tt]\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?([Zz]|[+-]\\d{2}:?\\d{2})$")

    /** Fecha de autorizacion ("2026-11-05T14:32:00-05:00"). */
    fun date(fromISO: String?): Instant? {
        if (fromISO.isNullOrEmpty()) return null
        if (!internetDateTime.matches(fromISO)) return null
        var text = fromISO.uppercase()
        // "-0500" -> "-05:00" (ISO8601DateFormatter acepta ambas).
        Regex("([+-]\\d{2})(\\d{2})$").find(text)?.let {
            text = text.substring(0, it.range.first) + it.groupValues[1] + ":" + it.groupValues[2]
        }
        return try {
            OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Reparte `totalCents` en proporcion a `weights` con el metodo del
     * residuo mayor: el resultado SIEMPRE suma exactamente `totalCents`.
     */
    fun allocate(totalCents: Int, weights: List<Int>): List<Int> {
        if (weights.isEmpty()) return emptyList()
        val safeTotal = maxOf(0, totalCents).toLong()
        val safeWeights = weights.map { maxOf(0, it).toLong() }
        val weightSum = safeWeights.sum()

        if (weightSum <= 0) {
            val base = safeTotal / safeWeights.size
            val extra = safeTotal % safeWeights.size
            return safeWeights.indices.map { (base + if (it < extra) 1 else 0).toInt() }
        }

        val shares = LongArray(safeWeights.size)
        val remainders = ArrayList<Pair<Int, Long>>()
        for ((index, weight) in safeWeights.withIndex()) {
            val product = safeTotal * weight
            shares[index] = product / weightSum
            remainders.add(index to product % weightSum)
        }
        var leftover = safeTotal - shares.sum()
        val order = remainders.sortedWith { a, b ->
            if (a.second != b.second) b.second.compareTo(a.second) else a.first.compareTo(b.first)
        }
        var cursor = 0
        while (leftover > 0 && order.isNotEmpty()) {
            shares[order[cursor % order.size].first] += 1
            leftover -= 1
            cursor += 1
        }
        return shares.map { it.toInt() }
    }

    /** Desglose por categoria ajustado a `total`, con suma exacta en centavos. */
    fun splitLines(breakdown: List<DgiCategorySplitLine>, total: BigDecimal): List<DgiCategorySplitLine> {
        data class Group(val name: String, val category: TransactionCategory?, var cents: Int)
        val grouped = ArrayList<Group>()
        for (line in breakdown) {
            val lineCents = cents(line.amount)
            val existing = grouped.firstOrNull { it.name == line.categoryName }
            if (existing != null) existing.cents += lineCents
            else grouped.add(Group(line.categoryName, line.category, lineCents))
        }
        val allocated = allocate(cents(total), grouped.map { it.cents })
        return grouped.zip(allocated).mapNotNull { (entry, amountCents) ->
            if (amountCents <= 0) null
            else DgiCategorySplitLine(entry.name, entry.category, centsToDecimal(amountCents.toLong()))
        }
    }

    /** Indice de la linea mas grande (la primera si hay empate). */
    fun indexOfLargest(amounts: List<BigDecimal>): Int? {
        if (amounts.isEmpty()) return null
        var best = 0
        for (index in amounts.indices) if (amounts[index] > amounts[best]) best = index
        return best
    }

    /** Descripcion de cada gasto separado: "Super Ejemplo · Supermercado". */
    fun splitDescription(merchant: String, categoryName: String): String = "$merchant · $categoryName"

    /** Respuesta cruda -> resultado que usa la UI. */
    fun outcome(from: DgiLookupResponse): DgiLookupOutcome = when (from.status) {
        "confirmada" -> {
            val merchant = from.merchantName?.trimSwift()
            val items = (from.items ?: emptyList()).mapIndexed { index, item ->
                DgiInvoiceItem(index, item.description, item.quantity, item.total?.let { decimal(it) })
            }
            val breakdown = (from.breakdown ?: emptyList()).map { entry ->
                DgiCategorySplitLine(entry.category, category(entry.category), decimal(entry.amount))
            }
            DgiLookupOutcome.Confirmed(
                DgiInvoiceDetails(
                    merchantName = if (merchant.isNullOrEmpty()) null else merchant,
                    amount = from.amount?.let { decimal(it) },
                    authorizedAt = date(from.authorizedAt),
                    paymentMethods = (from.paymentMethods ?: emptyList()).filter { it.isNotEmpty() },
                    items = items,
                    suggestedCategory = category(from.suggestedCategory),
                    breakdown = breakdown,
                    // Sin dato, se asume respaldado (no asustar de mas).
                    incomeBacksPurchase = from.incomeBacksPurchase ?: true,
                ),
            )
        }
        "pendiente", "no_disponible" -> DgiLookupOutcome.Manual(from.incomeTotal?.let { decimal(it) })
        "duplicada" -> {
            val message = from.message?.trimSwift()
            DgiLookupOutcome.Duplicate(
                message = if (message.isNullOrEmpty()) L("Esta factura ya fue registrada.") else message,
                mine = from.mine ?: false,
            )
        }
        else -> DgiLookupOutcome.Failed
    }
}
