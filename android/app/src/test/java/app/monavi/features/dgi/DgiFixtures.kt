package app.monavi.features.dgi

import app.monavi.core.dgi.CufeParser
import app.monavi.core.dgi.DgiCategorySplitLine
import app.monavi.core.dgi.DgiInvoiceDetails
import app.monavi.core.dgi.DgiInvoiceItem
import app.monavi.core.dgi.DgiLookupOutcome
import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.DgiReceipt
import app.monavi.data.model.DgiReceiptStatus
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.Merchant
import app.monavi.data.model.MovementType
import app.monavi.data.model.NewDgiReceipt
import app.monavi.data.model.NewTransaction
import app.monavi.data.model.TransactionCategory
import java.math.BigDecimal
import java.time.Instant

/** Datos de prueba de "Facturas que suman" (pruebas y capturas). */
object DgiFixtures {
    /** El QR real de CufeParserTests (factura del 4 nov 2026). */
    const val QR = "https://dgi-fep.mef.gob.pa/Consultas/FacturasPorQR?chFE=FE0120000155719930-2-2022-6100022026110416079758690020316384200653&iAmb=1&digestValue=q+bMOXEF4T3AxQLH3qptmAlG5jwsF/pnrexgeK+mpPk=&jwt=eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJjaEZFIjoiRkUwMTIwMDAwMTU1NzE5OTMwLTItMjAyMi02MTAwMDIyMDI2MTEwNDE2MDc5NzU4NjkwMDIwMzE2Mzg0MjAwNjUzIiwiaUFtYiI6IjEiLCJkaWdlc3RWYWx1ZSI6InErYk1PWEVGNFQzQXhRTEgzcXB0bUFsRzVqd3NGL3BucmV4Z2VLK21wUGs9In0.5PHVyDKJtdGzC3f2kIIDRSG6eza88dGiF_nNtLmSs6I"

    /** Unos días después de la factura: cashback completo. */
    val NOW: Instant = Instant.parse("2026-11-06T15:00:00Z")
    val T0: Instant = Instant.parse("2026-11-04T16:30:00Z")

    val parsed get() = CufeParser.parse(QR).getOrNull()!!

    val accounts = listOf(
        Account("acc-1", "u1", "Banco General", AccountType.CHECKING, BigDecimal("1250.40"), "USD", T0, T0),
        Account("acc-2", "u1", "Tarjeta Visa", AccountType.CREDIT_CARD, BigDecimal("-320.00"), "USD", T0, T0),
    )

    val merchant = Merchant("m1", "155719930-2-2022", "Súper 99", category = "Supermercado", createdAt = T0, updatedAt = T0)

    fun details(withBreakdown: Boolean = true) = DgiInvoiceDetails(
        merchantName = "SUPER 99 EL DORADO",
        amount = BigDecimal("84.25"),
        authorizedAt = T0,
        paymentMethods = listOf("Tarjeta Crédito"),
        items = listOf(
            DgiInvoiceItem(0, "LECHE ENTERA 1L", 2.0, BigDecimal("3.90")),
            DgiInvoiceItem(1, "DETERGENTE 2KG", 1.0, BigDecimal("12.35")),
        ),
        suggestedCategory = TransactionCategory.fromRaw("Supermercado"),
        breakdown = if (withBreakdown) {
            listOf(
                DgiCategorySplitLine("Supermercado", TransactionCategory.fromRaw("Supermercado"), BigDecimal("60.00")),
                DgiCategorySplitLine("Vivienda", TransactionCategory.fromRaw("Vivienda"), BigDecimal("24.25")),
            )
        } else {
            emptyList()
        },
        incomeBacksPurchase = true,
    )

    fun transaction(id: String = "tx-1", amount: String = "-84.25") = FinanceTransaction(
        id = id, userId = "u1", accountId = "acc-1", amount = BigDecimal(amount), movementType = MovementType.GASTO,
        category = "Supermercado", description = "Súper", tags = emptyList(), occurredAt = T0, createdAt = T0,
    )

    fun receipt(id: String, status: DgiReceiptStatus, merchantName: String? = "Súper 99", paymentMethod: String? = "Tarjeta Crédito") = DgiReceipt(
        id = id, userId = "u1", cufe = "FE$id", iAmb = "1", tipoDoc = "01", tipoContribuyente = "2",
        ruc = "155719930-2-2022", dv = "61", sucursal = "0002", fechaFactura = "2026-11-04",
        numeroDocumento = "1607975869", puntoFacturacion = "002", tipoEmision = "01", numeroSeguridad = "638420065",
        digitoVerificador = "3", status = status, paymentMethod = paymentMethod, merchantName = merchantName,
        authorizedAt = T0, scannedAt = T0, dgiCheckCount = 0, createdAt = T0, updatedAt = T0,
    )

    fun draft(lookup: DgiLookupOutcome = DgiLookupOutcome.Confirmed(details())): ScanDraft =
        ScanDraft(parsed = parsed, merchant = merchant).applying(lookup)
}

/** DgiBackend en memoria que anota lo que se le pide. */
class FakeDgiBackend(
    var consent: Boolean = true,
    var scannedByMe: Boolean = false,
    var lookupOutcome: DgiLookupOutcome = DgiLookupOutcome.Confirmed(DgiFixtures.details()),
    var receipts: MutableList<DgiReceipt> = mutableListOf(),
    var failDelete: Boolean = false,
) : DgiBackend {
    val added = mutableListOf<NewTransaction>()
    val updated = mutableListOf<Pair<FinanceTransaction, BigDecimal>>()
    val addedReceipts = mutableListOf<NewDgiReceipt>()
    var lookups = 0

    override suspend fun fetchReceipts(userId: String) = receipts.toList()
    override suspend fun hasConsent(userId: String) = consent
    override suspend fun giveConsent(userId: String) { consent = true }
    override suspend fun isAlreadyScannedByMe(cufe: String, userId: String) = scannedByMe
    override suspend fun merchant(ruc: String) = DgiFixtures.merchant
    override suspend fun lookup(cufe: String, timeoutSeconds: Double): DgiLookupOutcome { lookups++; return lookupOutcome }
    override suspend fun duplicateCandidate(userId: String, date: Instant, amount: BigDecimal) = DgiFixtures.transaction("tx-dup")
    override suspend fun addTransaction(new: NewTransaction): FinanceTransaction {
        added += new
        return DgiFixtures.transaction("tx-new-${added.size}", new.amount.toPlainString())
    }
    override suspend fun updateTransaction(transaction: FinanceTransaction, magnitude: BigDecimal) { updated += transaction to magnitude }
    override suspend fun addReceipt(new: NewDgiReceipt): DgiReceipt {
        addedReceipts += new
        return DgiFixtures.receipt("r-new", DgiReceiptStatus.PENDIENTE).also { receipts.add(0, it) }
    }
    override suspend fun deleteReceipt(receipt: DgiReceipt) {
        if (failDelete) error("sin conexión")
        receipts.removeAll { it.id == receipt.id }
    }
    override suspend fun fetchAccounts(userId: String) = DgiFixtures.accounts
}
