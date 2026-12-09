package app.monavi.features.dgi

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
