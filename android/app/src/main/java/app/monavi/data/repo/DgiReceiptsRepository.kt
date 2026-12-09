package app.monavi.data.repo

import app.monavi.core.i18n.tr
import app.monavi.data.model.DgiLookupResponse
import app.monavi.data.model.DgiReceipt
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.InvoiceMonthSummary
import app.monavi.data.model.Merchant
import app.monavi.data.model.NewDgiReceipt
import app.monavi.data.model.Purchase
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

/** DgiReceiptError.alreadyScanned de iOS. */
class DgiReceiptAlreadyScannedException :
    Exception(tr("Esta factura ya fue registrada (por ti o por otra cuenta)."))

/** Resultado crudo de `lookup-dgi-receipt` (DgiInvoiceLookupService.lookup). */
sealed class DgiLookupCall {
    data class Response(val response: DgiLookupResponse) : DgiLookupCall()
    /** 429: demasiadas consultas seguidas. */
    data object RateLimited : DgiLookupCall()
    /** Red, timeout o cualquier otro error: cae al flujo manual. */
    data object Failed : DgiLookupCall()
}

/**
 * Core/Supabase/DgiReceiptsRepository.swift (+ PurchasesView,
 * InvoiceMonthSummaryView y DgiInvoiceLookup.swift): facturas DGI de Panama.
 */
object DgiReceiptsRepository {

    suspend fun fetchAll(userId: String): List<DgiReceipt> =
        db.from("dgi_receipts").select {
            filter { eq("user_id", userId) }
            order("scanned_at", Order.DESCENDING)
        }.decodeList()

    /** Comercio por RUC (null si no esta o falla). */
    suspend fun merchant(ruc: String): Merchant? = runCatching {
        db.from("merchants").select { filter { eq("ruc", ruc) } }.decodeSingleOrNull<Merchant>()
    }.getOrNull()

    suspend fun isAlreadyScannedByMe(cufe: String, userId: String): Boolean {
        val existing = runCatching {
            db.from("dgi_receipts").select {
                filter {
                    eq("user_id", userId)
                    eq("cufe", cufe)
                }
            }.decodeList<DgiReceipt>()
        }.getOrDefault(emptyList())
        return existing.isNotEmpty()
    }

    /**
     * Un movimiento de ese dia (local) con el mismo monto (± tolerancia)
     * que todavia no este ligado a otra factura: posible duplicado.
     */
    suspend fun duplicateCandidate(
        userId: String,
        date: Instant,
        amount: BigDecimal,
        tolerance: BigDecimal = BigDecimal("0.5"),
        zone: ZoneId = ZoneId.systemDefault(),
    ): FinanceTransaction? {
        val (start, end) = localDayBounds(date, zone)
        val candidates = runCatching {
            db.from("transactions").select {
                filter {
                    eq("user_id", userId)
                    gte("occurred_at", filterDate(start))
                    lt("occurred_at", filterDate(end))
                }
            }.decodeList<FinanceTransaction>()
        }.getOrNull() ?: return null
        val existing = runCatching { fetchAll(userId) }.getOrDefault(emptyList())
        val linkedIds = existing.mapNotNull { it.transactionId }.toSet()
        return candidates.firstOrNull { it.id !in linkedIds && (it.amount.abs() - amount).abs() <= tolerance }
    }

    /** Guarda la factura; si ya existe (unica por CUFE) lanza `DgiReceiptAlreadyScannedException`. */
    suspend fun add(new: NewDgiReceipt): DgiReceipt =
        try {
            db.from("dgi_receipts").insert(new) {
                select()
                single()
            }.decodeAs()
        } catch (e: Exception) {
            val text = e.message.orEmpty()
            if (text.lowercase().contains("duplicate") || text.contains("23505")) throw DgiReceiptAlreadyScannedException()
            throw e
        }

    suspend fun delete(receipt: DgiReceipt) {
        db.from("dgi_receipts").delete { filter { eq("id", receipt.id) } }
    }

    /** PurchasesView: productos comprados (RPC `my_purchases`). */
    suspend fun fetchPurchases(): List<Purchase> = db.postgrest.rpc("my_purchases").decodeList()

    /** InvoiceMonthSummaryView: resumen de un mes "yyyy-MM" (RPC `my_invoice_month_summary`). null si falla. */
    suspend fun fetchMonthSummary(month: String): InvoiceMonthSummary? = runCatching {
        decodeOne<InvoiceMonthSummary>(
            db.postgrest.rpc("my_invoice_month_summary", buildJsonObject { put("p_month", "$month-01") }).data
        )
    }.getOrNull()

    /** Edge Function `lookup-dgi-receipt` con tope de 15 s. Nunca lanza. */
    suspend fun lookup(cufe: String, timeoutSeconds: Double = 15.0): DgiLookupCall =
        try {
            val response = withTimeout((timeoutSeconds * 1000).toLong()) {
                invokeFunctionDecoding<DgiLookupResponse>("lookup-dgi-receipt", buildJsonObject { put("cufe", cufe) })
            }
            DgiLookupCall.Response(response)
        } catch (e: Exception) {
            if (functionStatusCode(e) == 429) DgiLookupCall.RateLimited else DgiLookupCall.Failed
        }
}
