package app.monavi.ui.main

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import app.monavi.core.NotificationRouter
import app.monavi.core.dgi.InvoiceScanRequest

/**
 * `NotificationRouter.shared` de iOS para lo que llega de fuera: los enlaces monavi:// y la factura
 * compartida ("Compartir → MonAvi"). `MainActivity` lo llena; `MainScreen` lo atiende en cuanto
 * aparece (si todavía no inició sesión, el pedido espera aquí, como en iOS).
 *
 * El estado vive en [router] (core); [revision] cambia con cada pedido para que Compose lo note.
 */
object AppLinks {
    val router = NotificationRouter()

    var revision by mutableIntStateOf(0)
        private set

    /** monavi://scan (widget, enlaces), monavi://add y monavi://voice (iOS: `handleOpenURL`). */
    fun openUrl(url: String) {
        router.handleOpenURL(url)
        revision++
    }

    /**
     * Se tocó un aviso local con destino (`userInfo["screen"]`): "card_payment", "account_transfer",
     * "scan_expense", "points"... (`NotificationRouter.shared.open(screen:userInfo:)` de iOS).
     */
    fun openNotification(screen: String?, userInfo: Map<String, Any?> = emptyMap()) {
        router.open(screen, userInfo)
        revision++
    }

    /** Lo leído de un PDF o una foto compartidos: el enlace de su QR, o null si no traía. */
    fun receiveSharedInvoice(payload: String?) {
        router.receiveSharedInvoice(payload)
        revision++
    }

    /** "Escanear con la cámara" del aviso de factura no encontrada. */
    fun requestScan() {
        InvoiceScanRequest.request()
        revision++
    }

    fun clearSharedInvoiceError() {
        router.sharedInvoiceError = null
        revision++
    }
}
