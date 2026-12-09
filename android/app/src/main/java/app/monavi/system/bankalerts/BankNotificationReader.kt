package app.monavi.system.bankalerts

import app.monavi.core.bankalerts.BankAlertParser
import app.monavi.core.bankalerts.DetectedMovement
import app.monavi.core.bankalerts.ParsedBankMovement
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import java.util.regex.Pattern

/**
 * Lo que el servicio saca de una notificación (sin `android.*`): la app, el
 * título, el texto y la hora del aviso. Vive solo en memoria mientras se lee.
 */
data class BankNotification(
    val packageName: String,
    val title: String?,
    val text: String?,
    /** `EXTRA_BIG_TEXT` (el texto completo cuando la app lo trae). */
    val bigText: String? = null,
    /** `Notification.when` (o la hora en que llegó). */
    val postedAt: Instant,
) {
    /** El texto que se lee: título y cuerpo (el largo si lo hay), en una sola línea. */
    val combinedText: String
        get() = listOfNotNull(title, bigText?.takeIf { it.isNotBlank() } ?: text)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(". ")
}

/**
 * Lee una notificación de una app permitida y, si es un movimiento, arma el
 * `DetectedMovement` por confirmar. Todo en el dispositivo: el texto no se
 * guarda ni se sube (solo los datos leídos: monto, comercio, tarjeta).
 */
object BankNotificationReader {
    /** Nombre que se muestra como origen de los pagos con la billetera. */
    const val WALLET_SOURCE = "Wallet"

    /**
     * null si la app no está permitida, si la persona la apagó o si el aviso
     * no es un movimiento (códigos, promociones, rechazos, avisos sin monto…).
     */
    fun read(
        notification: BankNotification,
        prefs: BankAlertsPrefs,
        sourceLabel: String? = null,
        newId: () -> String = { UUID.randomUUID().toString() },
    ): DetectedMovement? {
        if (!prefs.isListening(notification.packageName)) return null
        val app = BankAppAllowlist.app(notification.packageName) ?: return null
        return when (app.kind) {
            BankAppKind.WALLET -> WalletNotificationParser.parse(notification.title, notification.bigText ?: notification.text)
                ?.let { payment ->
                    DetectedMovement(
                        id = newId(),
                        amount = payment.amount,
                        isIncome = payment.isRefund,
                        counterpart = payment.merchant,
                        last4 = payment.last4,
                        source = WALLET_SOURCE,
                        detectedAt = notification.postedAt,
                        possibleDuplicate = false,
                        cardName = payment.cardName,
                    )
                }
            BankAppKind.BANK -> BankAlertParser.parse(notification.combinedText)?.let { parsed ->
                movement(parsed, sourceLabel, notification.postedAt, newId())
            }
        }
    }

    /** "Probar con este aviso" y los avisos del banco: lo leído + de dónde vino. */
    fun movement(parsed: ParsedBankMovement, source: String?, at: Instant, id: String = UUID.randomUUID().toString()) =
        DetectedMovement(
            id = id,
            amount = parsed.amount,
            isIncome = parsed.isIncome,
            counterpart = parsed.counterpart,
            last4 = parsed.last4,
            source = source?.trim()?.ifEmpty { null },
            detectedAt = at,
            possibleDuplicate = false,
        )
}

/** Un pago leído de la notificación de la billetera del teléfono. */
data class WalletPayment(
    val amount: BigDecimal,
    val merchant: String?,
    /** "Visa •••• 4021" o el nombre de la tarjeta, si el aviso lo trae. */
    val cardName: String?,
    val last4: String?,
    /** Un reembolso o devolución (entra dinero). */
    val isRefund: Boolean,
)

/**
 * La notificación de pagar acercando el teléfono (equivalente a la
 * automatización "Transacción" de Wallet en iOS). Suele traer el comercio en
 * el título y el monto con la tarjeta en el texto:
 * "Café La Esquina" / "US$12.40 con Visa •••• 4021".
 * Como en BankAlertParser, el monto tiene que venir con su moneda y se ignoran
 * códigos, rechazos y promociones; además se ignoran avisos de saldo de
 * tarjetas de transporte y de tarjetas agregadas.
 */
object WalletNotificationParser {
    private const val number = """(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)"""
    private val amountPrefix = regex("""(?i)(?:us\$|usd|cop|col\$|b/\.?|\$)\s?""" + number)
    private val amountSuffix = regex("(?i)" + number + """\s?(?:us\$|usd|cop|\$|dólares|dolares|pesos)""")
    private val card = regex("""(?i)(?:^|\s)(?:con|with|·|-)\s+(.*?(?:[•*xX.]{2,}\s?\d{4}|tarjeta.*|card.*))\s*$""")
    private val last4 = regex("""[•*xX.]{2,}\s?(\d{4})\b""")
    private val merchantAt = regex("""(?:^|\s)(?:en|at)\s+([^\d•*][^•*]{1,40}?)(?=\s+(?:con|with)\b|[,.;·]|$)""")

    /** Además de los de BankAlertParser: no son pagos. */
    private val extraRejectWords = listOf(
        "saldo bajo", "saldo de tu tarjeta", "low balance", "recarga tu", "agregada", "se agrego", "lista para usar",
        "ready to use", "added to", "verifica", "verify", "declined", "failed", "not approved",
    )

    fun parse(title: String?, text: String?): WalletPayment? {
        val body = (text ?: "").collapse()
        val head = (title ?: "").collapse()
        val all = listOf(head, body).filter { it.isNotEmpty() }.joinToString(". ")
        if (all.isEmpty()) return null
        val folded = BankAlertParser.fold(all)
        if (BankAlertParser.rejectWords.any { folded.contains(it) } || extraRejectWords.any { folded.contains(it) }) return null

        // El monto: primero en el texto; si no, en el título.
        val amountText = firstMatch(amountPrefix, body) ?: firstMatch(amountSuffix, body)
            ?: firstMatch(amountPrefix, head) ?: firstMatch(amountSuffix, head) ?: return null
        val amount = BankAlertParser.parseNumber(amountText) ?: return null
        if (amount.signum() <= 0) return null

        val isRefund = listOf("reembolso", "devolucion", "refund", "reintegro").any { folded.contains(it) }
        val cardName = firstMatch(card, body)?.trim()?.trimEnd('.', ' ')?.takeIf { it.length in 2..40 }
        val last4 = firstMatch(last4, body)
        return WalletPayment(amount, merchant(head, body), cardName, last4, isRefund)
    }

    /** El título, si no es el monto ni el nombre de la billetera; si no, "en X" del texto. */
    private fun merchant(title: String, body: String): String? {
        val foldedTitle = BankAlertParser.fold(title)
        val titleIsName = title.isNotEmpty() && firstMatch(amountPrefix, title) == null && firstMatch(amountSuffix, title) == null &&
            foldedTitle !in setOf("wallet", "google wallet", "samsung wallet", "pago", "pago realizado", "payment", "compra")
        val raw = if (titleIsName) title else firstMatch(merchantAt, body) ?: return null
        var name = raw.trim().trimEnd('.', '-', ' ')
        if (name.length < 2 || name.all { it.isDigit() }) return null
        if (name == name.uppercase() && name.any { it.isLetter() }) {
            name = name.lowercase().split(" ").joinToString(" ") { word -> word.replaceFirstChar { it.titlecase() } }
        }
        return name.take(40)
    }

    private fun String.collapse() = split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")

    private fun regex(pattern: String): Pattern = Pattern.compile(pattern, Pattern.UNICODE_CHARACTER_CLASS)

    private fun firstMatch(pattern: Pattern, text: String): String? {
        val matcher = pattern.matcher(text)
        if (!matcher.find()) return null
        return if (matcher.groupCount() >= 1) matcher.group(1) else matcher.group()
    }
}
