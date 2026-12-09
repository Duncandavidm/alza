package app.monavi.features.dgi

import app.monavi.core.i18n.tr
import app.monavi.system.reminders.Reminders
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.monavi.core.dgi.CufeParser
import app.monavi.core.dgi.DgiCategorySplitLine
import app.monavi.core.dgi.DgiInvoiceDetails
import app.monavi.core.dgi.DgiInvoiceLookupLogic
import app.monavi.core.dgi.DgiLookupOutcome
import app.monavi.core.dgi.DgiReceiptValidation
import app.monavi.core.dgi.DgiResult
import app.monavi.core.dgi.DgiUrlParseError
import app.monavi.core.dgi.ParsedDgiReceipt
import app.monavi.data.model.Account
import app.monavi.data.model.DgiReceipt
import app.monavi.data.model.DgiReceiptDateFormat
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.Merchant
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewDgiReceipt
import app.monavi.data.model.NewTransaction
import app.monavi.data.model.TransactionCategory
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.DgiLookupCall
import app.monavi.data.repo.DgiReceiptsRepository
import app.monavi.data.repo.ProfileRepository
import app.monavi.data.repo.TransactionsRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.math.BigDecimal
import java.time.Instant

// Port de MonAvi/Features/DgiReceipts/DgiReceiptsViewModel.swift (ScanDraft y el view model).

/** Texto claro por cada motivo de rechazo del parser — nunca un error técnico crudo. */
val DgiUrlParseError.userMessage: String
    get() = when (this) {
        DgiUrlParseError.NOT_DGI_HOST -> tr("Ese código no es de una factura electrónica.")
        DgiUrlParseError.MISSING_PARAMS -> tr("El código QR está incompleto.")
        DgiUrlParseError.NOT_PRODUCTION -> tr("Ese código es de ambiente de pruebas, no de una factura real.")
        DgiUrlParseError.CUFE_WRONG_LENGTH, DgiUrlParseError.CUFE_BAD_PREFIX, DgiUrlParseError.CUFE_MALFORMED ->
            tr("El código de la factura (CUFE) no tiene el formato esperado.")
        DgiUrlParseError.AMBIENTE_MISMATCH, DgiUrlParseError.JWT_FIELD_MISMATCH ->
            tr("Los datos del código QR no coinciden entre sí — podría estar alterado.")
        DgiUrlParseError.JWT_MALFORMED -> tr("No se pudo leer la firma del código QR.")
    }

/** Lo que pide el flujo de facturas al servidor (falso en las pruebas). */
interface DgiBackend {
    suspend fun fetchReceipts(userId: String): List<DgiReceipt>
    suspend fun hasConsent(userId: String): Boolean
    suspend fun giveConsent(userId: String)
    suspend fun isAlreadyScannedByMe(cufe: String, userId: String): Boolean
    suspend fun merchant(ruc: String): Merchant?
    suspend fun lookup(cufe: String, timeoutSeconds: Double): DgiLookupOutcome
    suspend fun duplicateCandidate(userId: String, date: Instant, amount: BigDecimal): FinanceTransaction?
    suspend fun addTransaction(new: NewTransaction): FinanceTransaction
    suspend fun updateTransaction(transaction: FinanceTransaction, magnitude: BigDecimal)
    suspend fun addReceipt(new: NewDgiReceipt): DgiReceipt
    suspend fun deleteReceipt(receipt: DgiReceipt)
    suspend fun fetchAccounts(userId: String): List<Account>
}

object SupabaseDgiBackend : DgiBackend {
    override suspend fun fetchReceipts(userId: String) = DgiReceiptsRepository.fetchAll(userId)
    override suspend fun hasConsent(userId: String) = ProfileRepository.hasDgiScanConsent(userId)
    override suspend fun giveConsent(userId: String) = ProfileRepository.giveDgiScanConsent(userId)
    override suspend fun isAlreadyScannedByMe(cufe: String, userId: String) = DgiReceiptsRepository.isAlreadyScannedByMe(cufe, userId)
    override suspend fun merchant(ruc: String) = DgiReceiptsRepository.merchant(ruc)
    override suspend fun lookup(cufe: String, timeoutSeconds: Double): DgiLookupOutcome =
        when (val call = DgiReceiptsRepository.lookup(cufe, timeoutSeconds)) {
            is DgiLookupCall.Response -> DgiInvoiceLookupLogic.outcome(call.response.toCore())
            DgiLookupCall.RateLimited -> DgiLookupOutcome.RateLimited
            DgiLookupCall.Failed -> DgiLookupOutcome.Failed
        }
    override suspend fun duplicateCandidate(userId: String, date: Instant, amount: BigDecimal) =
        DgiReceiptsRepository.duplicateCandidate(userId, date, amount)
    override suspend fun addTransaction(new: NewTransaction) = TransactionsRepository.add(new)
    override suspend fun updateTransaction(transaction: FinanceTransaction, magnitude: BigDecimal) {
        TransactionsRepository.update(transaction, magnitude, transaction.movementType, transaction.category, transaction.description)
    }
    override suspend fun addReceipt(new: NewDgiReceipt) = DgiReceiptsRepository.add(new)
    override suspend fun deleteReceipt(receipt: DgiReceipt) = DgiReceiptsRepository.delete(receipt)
    override suspend fun fetchAccounts(userId: String) = AccountsRepository.fetchAll(userId)
}

private val lookupJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; explicitNulls = false }

/** La respuesta de la capa de datos con la forma que usa core (mismos campos JSON). */
internal fun app.monavi.data.model.DgiLookupResponse.toCore(): app.monavi.core.dgi.DgiLookupResponse =
    lookupJson.decodeFromJsonElement(
        app.monavi.core.dgi.DgiLookupResponse.serializer(),
        lookupJson.encodeToJsonElement(app.monavi.data.model.DgiLookupResponse.serializer(), this),
    )

/** Fecha del QR ("yyyy-MM-dd") como instante. */
val ParsedDgiReceipt.fechaDate: Instant get() = DgiReceiptDateFormat.date(fields.fechaISO)

/** La fila de `dgi_receipts` que se inserta (status queda en 'pendiente'). */
fun ParsedDgiReceipt.toNewReceipt(userId: String, transactionId: String?, merchantId: String?) = NewDgiReceipt(
    userId = userId,
    transactionId = transactionId,
    merchantId = merchantId,
    cufe = cufe,
    iAmb = iAmb,
    digestValue = digestValue,
    jwt = jwt,
    tipoDoc = fields.tipoDoc,
    tipoContribuyente = fields.tipoContribuyente,
    ruc = fields.ruc,
    dv = fields.dv,
    sucursal = fields.sucursal,
    fechaFactura = fields.fechaISO,
    numeroDocumento = fields.numeroDocumento,
    puntoFacturacion = fields.puntoFacturacion,
    tipoEmision = fields.tipoEmision,
    numeroSeguridad = fields.numeroSeguridad,
    digitoVerificador = fields.digitoVerificador,
)

/**
 * Lo que se arma después de escanear y validar, antes de guardarlo (el usuario todavía confirma
 * o edita el monto y la cuenta). `id` = el CUFE.
 */
data class ScanDraft(
    val parsed: ParsedDgiReceipt,
    val merchant: Merchant? = null,
    val amountText: String = "",
    val category: TransactionCategory? = null,
    val mergeCandidate: FinanceTransaction? = null,
    /** La factura siempre se registra como gasto nuevo (no se pregunta si unirla). */
    val mergeWithCandidate: Boolean = false,
    /** «¿Te dieron factura?» después de anotar un gasto: la factura se une a ESE gasto. */
    val linkedTransaction: FinanceTransaction? = null,
    /** Resultado de `lookup-dgi-receipt`; Failed = flujo manual de siempre. */
    val lookup: DgiLookupOutcome = DgiLookupOutcome.Failed,
    val invoiceMerchantName: String? = null,
    val authorizedAt: Instant? = null,
    /** Con el monto leído de la factura, el campo queda bloqueado hasta "Editar". */
    val isAmountEditable: Boolean = true,
    /** "Separar por categoría": un gasto por cada categoría del desglose. */
    val splitByCategory: Boolean = true,
    val cashbackTier: DgiReceiptValidation.CashbackTier = DgiReceiptValidation.CashbackTier.FULL,
) {
    val id: String get() = parsed.cufe

    val merchantDisplayName: String? get() = invoiceMerchantName ?: merchant?.name

    val invoiceDetails: DgiInvoiceDetails? get() = (lookup as? DgiLookupOutcome.Confirmed)?.details

    val isDuplicate: Boolean get() = lookup is DgiLookupOutcome.Duplicate

    /** Desglose por categoría (≥2) disponible para separar. */
    val canSplitByCategory: Boolean
        get() {
            val details = invoiceDetails ?: return false
            return details.breakdown.filter { it.amount.signum() > 0 }.map { it.categoryName }.toSet().size >= 2
        }

    /** Se separa en un gasto por categoría (y entonces no se une con otro). */
    val isSplitting: Boolean get() = linkedTransaction == null && splitByCategory && canSplitByCategory

    /** Monto escrito ("12,50" o "12.50"); 0 si no se entiende. */
    val amount: BigDecimal get() = amountText.replace(",", ".").trim().toBigDecimalOrNull() ?: BigDecimal.ZERO

    fun splitPreview(): List<DgiCategorySplitLine> =
        DgiInvoiceLookupLogic.splitLines(invoiceDetails?.breakdown ?: emptyList(), amount)

    /** Aplica lo que devolvió `lookup-dgi-receipt`. */
    fun applying(outcome: DgiLookupOutcome): ScanDraft {
        var draft = copy(lookup = outcome)
        val details = (outcome as? DgiLookupOutcome.Confirmed)?.details ?: return draft
        val amount = details.amount
        if (amount != null && amount.signum() > 0) {
            draft = draft.copy(amountText = DgiInvoiceLookupLogic.amountText(amount), isAmountEditable = false)
        }
        details.merchantName?.let { draft = draft.copy(invoiceMerchantName = it) }
        draft = draft.copy(authorizedAt = details.authorizedAt)
        details.suggestedCategory?.let { draft = draft.copy(category = it) }
        return draft
    }
}

sealed class ScanProcessResult {
    data class Invalid(val message: String) : ScanProcessResult()
    data class Ready(val draft: ScanDraft) : ScanProcessResult()
}

/** Estado y acciones de "Facturas que suman" (DgiReceiptsViewModel). */
class DgiReceiptsModel(
    private val backend: DgiBackend = SupabaseDgiBackend,
    private val now: () -> Instant = Instant::now,
) {
    var receipts by mutableStateOf<List<DgiReceipt>>(emptyList())
        private set
    var accounts by mutableStateOf<List<Account>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var hasLoaded by mutableStateOf(false)
        private set
    var hasConsented by mutableStateOf<Boolean?>(null)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    suspend fun refresh(userId: String) {
        isLoading = true
        try {
            coroutineScope {
                val consent = async { runCatching { backend.hasConsent(userId) }.getOrDefault(false) }
                val list = async { runCatching { backend.fetchReceipts(userId) }.getOrDefault(emptyList()) }
                val accountsTask = async { runCatching { backend.fetchAccounts(userId) }.getOrDefault(emptyList()) }
                hasConsented = consent.await()
                receipts = list.await()
                accounts = accountsTask.await()
            }
        } finally {
            isLoading = false
            hasLoaded = true
        }
    }

    suspend fun giveConsent(userId: String) {
        try {
            backend.giveConsent(userId)
            hasConsented = true
        } catch (e: Exception) {
            errorMessage = tr("No se pudo guardar tu confirmación: %@", e.localizedMessage ?: e)
        }
    }

    /** Parseo, frescura, duplicado propio y comercio por RUC (sin consultar la DGI). */
    suspend fun processScan(raw: String, userId: String): ScanProcessResult {
        val parsed = when (val result = CufeParser.parse(raw)) {
            is DgiResult.Success -> result.value
            is DgiResult.Failure -> return ScanProcessResult.Invalid(result.error.userMessage)
        }
        val tier = when (val freshness = DgiReceiptValidation.checkFreshness(parsed.fields.fechaISO, now())) {
            DgiReceiptValidation.FreshnessResult.Future ->
                return ScanProcessResult.Invalid(tr("Esta factura tiene fecha futura — revisa que sea el código correcto."))
            DgiReceiptValidation.FreshnessResult.TooOld -> return ScanProcessResult.Invalid(
                tr("Esta factura es de un mes anterior — solo se pueden registrar facturas del mes en curso (o del mes pasado durante los primeros %@ días del mes).", DgiReceiptValidation.PREVIOUS_MONTH_GRACE_DAYS),
            )
            DgiReceiptValidation.FreshnessResult.InvalidDate -> return ScanProcessResult.Invalid(tr("No se pudo leer la fecha de la factura."))
            is DgiReceiptValidation.FreshnessResult.Ok -> freshness.tier
        }
        if (backend.isAlreadyScannedByMe(parsed.cufe, userId)) return ScanProcessResult.Invalid(tr("Ya escaneaste esta factura antes."))
        val merchant = backend.merchant(parsed.fields.ruc)
        return ScanProcessResult.Ready(
            ScanDraft(parsed = parsed, merchant = merchant, cashbackTier = tier, category = TransactionCategory.fromRaw(merchant?.category)),
        )
    }

    /**
     * Escaneo rápido: como [processScan] + la lectura de la factura completa, que arranca apenas
     * se sabe que la factura es válida y nueva, a la vez que se busca el comercio.
     */
    suspend fun scanAndLookup(raw: String, userId: String): ScanProcessResult {
        val parsed = CufeParser.parse(raw).getOrNull()
        val freshness = parsed?.let { DgiReceiptValidation.checkFreshness(it.fields.fechaISO, now()) }
        if (parsed == null || freshness !is DgiReceiptValidation.FreshnessResult.Ok || backend.isAlreadyScannedByMe(parsed.cufe, userId)) {
            // Inválida, vieja o duplicada: processScan arma el mensaje.
            return processScan(raw, userId)
        }
        return coroutineScope {
            val outcome = async { backend.lookup(parsed.cufe, LOOKUP_TIMEOUT) }
            val merchant = backend.merchant(parsed.fields.ruc)
            val draft = ScanDraft(
                parsed = parsed,
                merchant = merchant,
                cashbackTier = freshness.tier,
                category = TransactionCategory.fromRaw(merchant?.category),
            )
            ScanProcessResult.Ready(draft.applying(outcome.await()))
        }
    }

    /** Un gasto parecido ese mismo día para ofrecer unirlos en vez de duplicar. */
    suspend fun mergeCandidate(draft: ScanDraft, userId: String, amount: BigDecimal): FinanceTransaction? =
        runCatching { backend.duplicateCandidate(userId, draft.parsed.fechaDate, amount) }.getOrNull()

    /**
     * Guarda: se une al gasto enlazado, separa por categoría, se fusiona con el candidato o crea
     * un gasto nuevo. Siempre crea la fila de `dgi_receipts` como 'pendiente'.
     */
    suspend fun confirmScan(draft: ScanDraft, userId: String, accountId: String, amount: BigDecimal) {
        val occurredAt = draft.authorizedAt ?: draft.parsed.fechaDate
        // Sin monto también se guarda: el gasto queda en $0 y el servidor lo completa al verificar.
        val merchantName = draft.merchantDisplayName ?: "Factura ${draft.parsed.fields.ruc}"
        val splitLines = if (draft.isSplitting) {
            DgiInvoiceLookupLogic.splitLines(draft.invoiceDetails?.breakdown ?: emptyList(), amount)
        } else {
            emptyList()
        }
        val linked = draft.linkedTransaction
        val candidate = draft.mergeCandidate
        val transactionId: String = when {
            linked != null -> {
                if (amount.signum() > 0 && linked.amount.abs().compareTo(amount) != 0) backend.updateTransaction(linked, amount)
                // Ya tiene su factura: el «Escanea la factura de este pago» sobra.
                Reminders.cancelReceiptScanReminder(linked.id)
                linked.id
            }
            splitLines.size >= 2 -> {
                val ids = splitLines.map { line ->
                    backend.addTransaction(
                        NewTransaction(
                            userId = userId,
                            accountId = accountId,
                            amount = MovementType.GASTO.signedAmount(line.amount),
                            movementType = MovementType.GASTO,
                            category = line.category?.raw,
                            description = DgiInvoiceLookupLogic.splitDescription(merchantName, line.categoryName),
                            occurredAt = occurredAt,
                        ),
                    ).id
                }
                ids[DgiInvoiceLookupLogic.indexOfLargest(splitLines.map { it.amount }) ?: 0]
            }
            draft.mergeWithCandidate && candidate != null -> candidate.id
            else -> backend.addTransaction(
                NewTransaction(
                    userId = userId,
                    accountId = accountId,
                    amount = MovementType.GASTO.signedAmount(amount),
                    movementType = MovementType.GASTO,
                    category = draft.category?.raw,
                    description = merchantName,
                    occurredAt = occurredAt,
                ),
            ).id
        }
        backend.addReceipt(draft.parsed.toNewReceipt(userId, transactionId, draft.merchant?.id))
        receipts = runCatching { backend.fetchReceipts(userId) }.getOrDefault(receipts)
    }

    suspend fun delete(receipt: DgiReceipt) {
        try {
            backend.deleteReceipt(receipt)
            receipts = receipts.filterNot { it.id == receipt.id }
        } catch (e: Exception) {
            errorMessage = tr("No se pudo borrar: %@", e.localizedMessage ?: e)
        }
    }

    companion object {
        /** Si la DGI tarda, la revisión abre sin monto y el servidor lo completa después. */
        const val LOOKUP_TIMEOUT = 8.0
    }
}
