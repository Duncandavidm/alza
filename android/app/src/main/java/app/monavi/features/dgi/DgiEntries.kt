package app.monavi.features.dgi

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.monavi.data.model.FinanceTransaction

// Puntos de entrada públicos de "Facturas que suman" para el resto de la app.

/** "Facturas que suman" (lista, resumen del mes y compras). */
@Composable
fun DgiReceiptsEntry(onBack: () -> Unit, destinations: DgiDestinations = remember { DgiDestinations() }) {
    DgiReceiptsListScreen(onBack = onBack, destinations = destinations)
}

/** Resumen del mes de facturas (con la tarjeta para compartir). */
@Composable
fun InvoiceMonthSummaryEntry(onBack: () -> Unit) = InvoiceMonthSummaryScreen(onBack)

/** «Tus compras: dónde sale más barato». */
@Composable
fun PurchasesEntry(onBack: () -> Unit) = PurchasesScreen(onBack)

/**
 * «¿Te dieron factura?» después de anotar un gasto: la factura escaneada se une a [transaction]
 * y la hoja se cierra al guardar.
 */
@Composable
fun DgiLinkInvoiceEntry(transaction: FinanceTransaction, onFinished: () -> Unit, destinations: DgiDestinations = remember { DgiDestinations() }) {
    DgiScanEntry(linkTo = transaction, onFinished = onFinished, destinations = destinations)
}

/**
 * DgiConsentView suelta (Hoy la muestra antes del primer escaneo y luego abre el escáner).
 * [onAccepted] al aceptar (sigue el escáner); [onDismiss] solo si se cierra sin aceptar.
 */
@Composable
fun DgiConsentEntry(onAccepted: () -> Unit, onDismiss: () -> Unit, backend: DgiBackend = SupabaseDgiBackend) {
    val model = remember { DgiReceiptsModel(backend) }
    var accepted by remember { mutableStateOf(false) }
    DgiConsentSheet(
        model = model,
        onAccepted = { accepted = true; onAccepted() },
        onDismiss = { if (!accepted) onDismiss() },
    )
}
