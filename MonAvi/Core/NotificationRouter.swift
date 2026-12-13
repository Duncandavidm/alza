import Foundation

/// A que pantalla lleva tocar una notificacion. Las push del servidor
/// traen `"screen": "points"` (ver verify-dgi-receipt) o
/// `"screen": "rewards"` (aviso diario de premios desbloqueados) en el
/// payload; llega como `userInfo["screen"]`. Tambien `"redemptions"`
/// (regalos y codigos en "Mis canjes") y `"home"` (solo abre la app en
/// Hoy, sin hoja encima).
/// Abrir "Pagar tarjeta / deuda" con esa deuda elegida.
struct CardPaymentRequest: Identifiable, Equatable {
    let id = UUID()
    let debtId: UUID?
}

enum NotificationDestination: String, Identifiable {
    case points
    case rewards
    case redemptions

    var id: String { rawValue }
}

/// Guarda el destino de la ultima notificacion tocada hasta que la
/// pantalla principal (DashboardTabView) lo muestre. Si la app estaba
/// cerrada o el usuario aun no inicia sesion, el destino espera aqui y se
/// abre en cuanto aparece la pantalla principal.
@MainActor
final class NotificationRouter: ObservableObject {
    static let shared = NotificationRouter()

    @Published var destination: NotificationDestination?

    /// Pedido pendiente de abrir "Registrar con voz" (ver
    /// `requestVoiceCapture()`). Igual que `destination`, espera aqui si la
    /// app estaba cerrada hasta que aparece la pantalla principal.
    @Published private(set) var voiceCaptureRequestedAt: Date?

    /// true mientras la pantalla de captura por voz esta abierta. Hoy
    /// (DayJournalView) lo observa para recargar el dia al cerrarla.
    @Published var isVoiceCapturePresented = false

    /// "Pagar tarjeta" pedido desde el aviso del dia de pago.
    @Published var cardPayment: CardPaymentRequest?
    /// "Pasar a otra cuenta" desde el aviso de ahorro disponible.
    @Published var accountTransfer: AccountTransferRequest?
    /// Factura que llego por "Compartir → MonAvi" (PDF o imagen), ya leida:
    /// el enlace de su QR. DashboardTabView la abre en la revision.
    @Published var sharedInvoicePayload: String?
    /// El archivo compartido no traia el QR de una factura.
    @Published var sharedInvoiceError: String?
    /// "Movimiento detectado" tocado: Hoy abre su revision.
    @Published var detectedMovementToReview: UUID?
    /// "+ Agregar" del widget "Tu día": Hoy abre "Anotar movimiento".
    @Published var quickAddRequestedAt: Date?
    /// Gasto dicho por voz cuya factura se quiere escanear (1.1.2): Hoy abre
    /// la cámara, unida a ese gasto, al cerrarse "Registrar con voz".
    @Published var invoiceForExpense: FinanceTransaction?
    /// «Escanea la factura de este pago» (1.1.5): Hoy abre la cámara unida
    /// a ese gasto de Wallet.
    @Published var receiptScanTransactionId: UUID?
    /// «Gasto anotado ✓» de Wallet tocado: Hoy pregunta «¿Te dieron
    /// factura?» para ese gasto.
    @Published var walletInvoiceOfferId: UUID?

    /// monavi://scan (widget) o un archivo abierto con MonAvi.
    func handleOpenURL(_ url: URL) {
        if url.scheme?.lowercased() == "monavi" {
            switch url.host?.lowercased() {
            case "voice":
                destination = nil
                requestVoiceCapture()
                return
            case "add":
                destination = nil
                quickAddRequestedAt = Date()
                return
            default:
                break
            }
        }
        if InvoiceScanRequest.isScanURL(url) {
            InvoiceScanRequest.request()
            return
        }
        guard url.isFileURL else { return }
        Task.detached(priority: .userInitiated) {
            let payload = InvoiceFileReader.payload(from: url)
            // La copia que iOS deja en Documents/Inbox ya no hace falta.
            if url.path.contains("/Inbox/") { try? FileManager.default.removeItem(at: url) }
            await self.receiveSharedInvoice(payload)
        }
    }

    private func receiveSharedInvoice(_ payload: String?) {
        if let payload {
            sharedInvoicePayload = payload
        } else {
            sharedInvoiceError = L("No encontramos el código QR de una factura en ese archivo. Abre la factura y escanea su QR con la cámara.")
        }
    }

    func open(screen: String?, userInfo: [AnyHashable: Any] = [:]) {
        guard let screen else { return }
        let normalized = screen.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if normalized == "account_transfer" {
            destination = nil
            let id = (userInfo["accountId"] as? String).flatMap(UUID.init(uuidString:))
            accountTransfer = AccountTransferRequest(sourceAccountId: id)
            return
        }
        if normalized == "card_payment" {
            destination = nil
            let id = (userInfo["debtId"] as? String).flatMap(UUID.init(uuidString:))
            cardPayment = CardPaymentRequest(debtId: id)
            return
        }
        if normalized == "scan" {
            // Aviso de reactivacion: abre la camara para escanear.
            destination = nil
            InvoiceScanRequest.request()
            return
        }
        if normalized == "scan_expense" {
            destination = nil
            if let id = (userInfo["transactionId"] as? String).flatMap(UUID.init(uuidString:)) {
                receiptScanTransactionId = id
            } else {
                InvoiceScanRequest.request()
            }
            return
        }
        if normalized == "wallet_expense" {
            destination = nil
            walletInvoiceOfferId = (userInfo["transactionId"] as? String).flatMap(UUID.init(uuidString:))
            return
        }
        if normalized == "detected" {
            // "Movimiento detectado" (aviso del banco): abrir su revision.
            destination = nil
            detectedMovementToReview = (userInfo["detectedId"] as? String).flatMap(UUID.init(uuidString:))
            return
        }
        if normalized == "home" {
            // La app abre en Hoy: basta con cerrar la hoja que hubiera.
            destination = nil
            return
        }
        guard let destination = NotificationDestination(rawValue: normalized) else { return }
        self.destination = destination
    }
}

extension NotificationRouter {
    /// Cuanto tiempo vale un pedido de "registrar con voz" (Atajo, Siri o
    /// Tocar atrás) que todavia no se pudo mostrar. Si en ese rato la
    /// pantalla principal no aparece (ej. el usuario quedo en el paywall o
    /// en el segundo paso de verificacion), se descarta: no queremos que el
    /// microfono se abra solo minutos despues.
    static let voiceCaptureRequestTTL: TimeInterval = 90

    /// Lo llama `RecordByVoiceIntent` (y "Probar ahora" en la guia):
    /// DashboardTabView abre la pantalla de captura por voz en cuanto
    /// aparece, o de una vez si ya estaba en pantalla.
    func requestVoiceCapture() {
        voiceCaptureRequestedAt = Date()
    }

    /// true (y limpia el pedido) si hay un pedido vigente por mostrar.
    func consumeVoiceCaptureRequest() -> Bool {
        guard let requestedAt = voiceCaptureRequestedAt else { return false }
        voiceCaptureRequestedAt = nil
        return Date().timeIntervalSince(requestedAt) <= Self.voiceCaptureRequestTTL
    }
}
