package app.monavi.core

import app.monavi.core.dgi.InvoiceScanRequest
import java.net.URI
import java.time.Duration
import java.time.Instant
import java.util.UUID

// Port de la logica de MonAvi/Core/NotificationRouter.swift (sin
// ObservableObject: la UI de Android observa el estado como quiera).

/** Abrir "Pagar tarjeta / deuda" con esa deuda elegida. */
data class CardPaymentRequest(val debtId: String?, val id: String = UUID.randomUUID().toString())

/** "Pasar a otra cuenta" desde el aviso de ahorro disponible. */
data class AccountTransferRequest(val sourceAccountId: String?, val id: String = UUID.randomUUID().toString())

enum class NotificationDestination(val raw: String) {
    POINTS("points"),
    REWARDS("rewards"),
    REDEMPTIONS("redemptions");

    val id: String get() = raw

    companion object {
        fun fromRaw(raw: String?): NotificationDestination? = entries.firstOrNull { it.raw == raw }
    }
}

/**
 * Guarda el destino de la ultima notificacion tocada hasta que la pantalla
 * principal lo muestre. Las push traen `"screen": "points" | "rewards" |
 * "redemptions" | "home" | ...` en el payload.
 */
class NotificationRouter(
    private val clock: () -> Instant = { Instant.now() },
    private val onScanRequest: () -> Unit = { InvoiceScanRequest.request() },
) {
    var destination: NotificationDestination? = null
    var voiceCaptureRequestedAt: Instant? = null
        private set
    var isVoiceCapturePresented: Boolean = false
    var cardPayment: CardPaymentRequest? = null
    var accountTransfer: AccountTransferRequest? = null
    var sharedInvoicePayload: String? = null
    var sharedInvoiceError: String? = null
    var detectedMovementToReview: String? = null
    var quickAddRequestedAt: Instant? = null
    var receiptScanTransactionId: String? = null

    /** monavi://voice, monavi://add, monavi://scan. Los archivos compartidos los lee la UI. */
    fun handleOpenURL(url: String) {
        val uri = runCatching { URI(url) }.getOrNull() ?: return
        if (uri.scheme?.lowercase() == "monavi") {
            when (uri.host?.lowercase()) {
                "voice" -> { destination = null; requestVoiceCapture(); return }
                "add" -> { destination = null; quickAddRequestedAt = clock(); return }
                // monavi://detected?id=<uuid>: la notificación «Pago detectado» de Android (bankalerts).
                "detected" -> {
                    val id = uri.rawQuery?.split("&")?.firstNotNullOfOrNull { part ->
                        part.split("=", limit = 2).takeIf { it.size == 2 && it[0] == "id" }?.get(1)
                    }
                    open("detected", mapOf("detectedId" to id))
                    return
                }
            }
        }
        if (InvoiceScanRequest.isScanURL(url)) onScanRequest()
    }

    /** Resultado de leer una factura compartida (enlace de su QR, o null si no traia). */
    fun receiveSharedInvoice(payload: String?) {
        if (payload != null) {
            sharedInvoicePayload = payload
        } else {
            sharedInvoiceError = L("No encontramos el código QR de una factura en ese archivo. Abre la factura y escanea su QR con la cámara.")
        }
    }

    fun open(screen: String?, userInfo: Map<String, Any?> = emptyMap()) {
        screen ?: return
        val normalized = screen.trimSwift().lowercase()
        fun uuid(key: String): String? = (userInfo[key] as? String)?.let { runCatching { UUID.fromString(it).toString() }.getOrNull() }
        when (normalized) {
            "account_transfer" -> { destination = null; accountTransfer = AccountTransferRequest(uuid("accountId")); return }
            "card_payment" -> { destination = null; cardPayment = CardPaymentRequest(uuid("debtId")); return }
            "scan" -> { destination = null; onScanRequest(); return }
            "scan_expense" -> {
                destination = null
                val id = uuid("transactionId")
                if (id != null) receiptScanTransactionId = id else onScanRequest()
                return
            }
            "detected" -> { destination = null; detectedMovementToReview = uuid("detectedId"); return }
            "home" -> { destination = null; return }
        }
        val destination = NotificationDestination.fromRaw(normalized) ?: return
        this.destination = destination
    }

    fun requestVoiceCapture() {
        voiceCaptureRequestedAt = clock()
    }

    /** true (y limpia el pedido) si hay un pedido vigente por mostrar. */
    fun consumeVoiceCaptureRequest(): Boolean {
        val requestedAt = voiceCaptureRequestedAt ?: return false
        voiceCaptureRequestedAt = null
        return Duration.between(requestedAt, clock()).seconds <= VOICE_CAPTURE_REQUEST_TTL_SECONDS
    }

    companion object {
        /** Cuanto vale un pedido de "registrar con voz" que todavia no se pudo mostrar. */
        const val VOICE_CAPTURE_REQUEST_TTL_SECONDS = 90L
    }
}
