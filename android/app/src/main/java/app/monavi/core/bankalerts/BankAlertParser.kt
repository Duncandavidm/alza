package app.monavi.core.bankalerts

import app.monavi.core.collapsedWhitespace
import app.monavi.core.foldedLowercase
import app.monavi.core.isSwiftNumber
import app.monavi.core.swiftCapitalized
import app.monavi.core.swiftCount
import java.math.BigDecimal
import java.util.regex.Pattern

// Port de MonAvi/Core/BankAlerts/BankAlertParser.swift

/** Un movimiento leido de un aviso del banco (notificacion, SMS o correo). */
data class ParsedBankMovement(
    val amount: BigDecimal,
    val isIncome: Boolean,
    /** Comercio (si es un gasto) o quien envio el dinero (si es ingreso). */
    val counterpart: String?,
    /** Ultimos 4 digitos de la tarjeta o cuenta, si el aviso los trae. */
    val last4: String?,
)

/**
 * Lee el texto de un aviso del banco en el dispositivo. Nunca acepta codigos
 * de seguridad, transacciones rechazadas ni promociones; el monto tiene que
 * venir con su moneda; "te enviaron"/"recibiste"... es ingreso y
 * "compra"/"pagaste"... es gasto.
 *
 * Las expresiones se compilan con UNICODE_CHARACTER_CLASS para que `\b`,
 * `\s`, `\d` y `(?i)` se comporten como en NSRegularExpression (ICU).
 */
object BankAlertParser {
    /** Palabras que descartan el aviso completo. */
    val rejectWords = listOf(
        "no compartas", "no lo compartas", "no la compartas", "codigo de verificacion", "codigo de seguridad",
        "codigo de acceso", "clave dinamica", "clave temporal", "otp", "token", "contrasena",
        "rechazad", "declinad", "no fue aprobad", "no aprobad", "fallid", "no exitos",
        "gana ", "promo", "oferta", "participa", "sorteo", "descuento de", "hasta $", "cashback de hasta",
    )

    val incomeWords = listOf(
        "te enviaron", "te envio", "recibiste", "has recibido", "recibio", "te transfirio", "te transfirieron",
        "te pago", "te pagaron", "deposito", "depositaron", "acreditacion", "acreditad", "acreditamos", "abono",
        "abonaron", "transferencia recibida", "credito a tu cuenta", "credito a su cuenta", "reembolso",
        "devolucion", "ingreso de",
    )

    val expenseWords = listOf(
        "compra", "consumo", "pagaste", "pago", "debito", "debitad", "retiro", "retiraste", "cargo",
        "enviaste", "transferiste", "transferencia", "transaccion", "avance de efectivo", "gastaste", "comercio",
    )

    private const val number = """(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)"""
    private val amountPrefix = regex("""(?i)(?:b/\.?|usd|us\$|cop|col\$|\$)\s?""" + number)
    private val amountSuffix = regex("(?i)" + number + """\s?(?:usd|dolares|dólares|balboas|cop|pesos)""")
    private val otp = regex("""(codigo|clave)[^.]{0,20}(es|:)\s*\d{4,8}""")

    private const val stop = """(?=\s+(?:el|la|con|por|fecha|tarjeta|a las|hoy|del|desde|mediante|via app|\d{1,2}[/-])\b|[,.;:!\n(]|\s-\s|$)"""
    private const val name = """([A-ZÁÉÍÓÚÑ0-9][A-Za-zÁÉÍÓÚÑáéíóúñü0-9&'\-\. ]{1,40}?)"""
    private val merchantField = regex("""[Cc]omercio:?\s+""" + name + stop)
    private val merchantEn = regex("""(?:^|\s)en\s+""" + name + stop)
    private val payee = regex("""(?:[Pp]agaste|[Ee]nviaste|[Tt]ransferiste).{0,30}?\s(?:a)\s+""" + name + stop)
    private val sender = regex("""(?:^|\s)de\s+""" + name + stop)
    private val last4Patterns = listOf(
        """(?i)terminad[ao]\s+en\s+(\d{4})\b""",
        """(?i)finalizad[ao]\s+en\s+(\d{4})\b""",
        """(?i)final\s+(\d{4})\b""",
        """[•*xX]{1,6}\s?(\d{4})\b""",
        """\.{3}\s?(\d{4})\b""",
    ).map { regex(it) }

    fun parse(raw: String): ParsedBankMovement? {
        val text = raw.collapsedWhitespace()
        val folded = fold(text)
        if (text.isEmpty()) return null
        if (rejectWords.any { folded.contains(it) } || firstMatch(otp, folded) != null) return null

        val amountText = firstMatch(amountPrefix, text) ?: firstMatch(amountSuffix, text) ?: return null
        val amount = parseNumber(amountText) ?: return null
        if (amount.signum() <= 0) return null

        val isIncome = incomeWords.any { folded.contains(it) }
        val isExpense = !isIncome && expenseWords.any { folded.contains(it) }
        if (!isIncome && !isExpense) return null

        var counterpart: String? = null
        if (isIncome) {
            counterpart = cleanName(firstMatch(sender, text))
        } else {
            for (pattern in listOf(merchantField, payee, merchantEn)) {
                val found = cleanName(firstMatch(pattern, text))
                if (found != null) { counterpart = found; break }
            }
        }
        val last4 = last4Patterns.firstNotNullOfOrNull { firstMatch(it, text) }
        return ParsedBankMovement(amount, isIncome, counterpart, last4)
    }

    /** "1,250.00" → 1250; "800.000" → 800000 (miles); "12,40" → 12.40. */
    fun parseNumber(raw: String): BigDecimal? {
        val lastDot = raw.lastIndexOf('.').takeIf { it >= 0 }
        val lastComma = raw.lastIndexOf(',').takeIf { it >= 0 }
        val normalized: String = if (lastDot != null && lastComma != null) {
            val decimalIndex = maxOf(lastDot, lastComma)
            val integerPart = raw.substring(0, decimalIndex).filter { it.isSwiftNumber() }
            val fraction = raw.substring(decimalIndex + 1)
            "$integerPart.$fraction"
        } else if (lastDot != null || lastComma != null) {
            val separator = if (lastDot != null) '.' else ','
            val parts = raw.split(separator)
            if (parts.size == 2 && parts[1].swiftCount() <= 2) "${parts[0]}.${parts[1]}" else parts.joinToString("")
        } else {
            raw
        }
        return try { BigDecimal(normalized) } catch (_: NumberFormatException) { null }
    }

    fun fold(text: String): String = text.foldedLowercase()

    private fun cleanName(raw: String?): String? {
        var name = raw?.split(Regex("[ \\t\\u00A0]+"))?.filter { it.isNotEmpty() }?.joinToString(" ") ?: return null
        while (name.isNotEmpty() && (name.last() == '.' || name.last() == '-' || name.last() == ' ')) name = name.dropLast(1)
        if (name.swiftCount() < 2 || name.all { it.isSwiftNumber() }) return null
        val firstWord = fold(name.split(" ").firstOrNull() ?: "")
        if (firstWord in listOf("tu", "su", "la", "el", "un", "una", "linea")) return null
        if (name == name.uppercase() && name.any { it.isLetter() }) name = name.lowercase().swiftCapitalized()
        return name.take(40)
    }

    private fun regex(pattern: String): Pattern = Pattern.compile(pattern, Pattern.UNICODE_CHARACTER_CLASS)

    /** El primer grupo capturado de la primera coincidencia. */
    private fun firstMatch(pattern: Pattern, text: String): String? {
        val matcher = pattern.matcher(text)
        if (!matcher.find()) return null
        return if (matcher.groupCount() >= 1) matcher.group(1) else matcher.group()
    }
}
