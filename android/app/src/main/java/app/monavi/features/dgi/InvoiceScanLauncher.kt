package app.monavi.features.dgi

import androidx.compose.runtime.Composable
import app.monavi.features.settings.ComingSoonScreen

// Port de MonAvi/Features/DgiReceipts/InvoiceScanLauncher.swift (en construcción).

/**
 * "Escanear factura" desde cualquier pantalla: permiso de la DGI si aún no lo dio, luego la
 * cámara. [payload] = una factura ya leída (de un PDF compartido) abre su revisión.
 */
@Composable
fun DgiScanEntry(payload: String? = null, onFinished: () -> Unit) {
    ComingSoonScreen("Escanear factura", onBack = onFinished)
}

/** "Facturas que suman" (en construcción). */
@Composable
fun DgiReceiptsListScreen(onBack: () -> Unit) {
    ComingSoonScreen("Facturas que suman", onBack = onBack)
}
