package app.monavi.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.BreakIterator
import java.text.Normalizer
import java.util.Locale

// Equivalentes de Foundation (Swift) que usa la logica pura: L(), Decimal,
// Character.isNumber/isLetter, folding de tildes y conteo de caracteres.

/**
 * `L(_:_:)` de Shared/Localize.swift con el español como idioma de origen:
 * la llave ES el texto. Sin argumentos se devuelve tal cual (igual que
 * `NSLocalizedString`, asi que un "%%" sin argumentos se queda como "%%");
 * con argumentos se aplica `String(format:)`: `%@` / `%d` / `%n$@` se
 * reemplazan y `%%` queda en `%`.
 */
fun L(key: String, vararg args: Any?): String = swiftFormat(app.monavi.core.i18n.L10n.lookup(key), args)

/** `String(format:)` con lo que usa la lógica de iOS: `%@`, `%d`, `%i`, `%s` y `%n$@`. */
private fun swiftFormat(key: String, args: Array<out Any?>): String {
    if (args.isEmpty()) return key
    val out = StringBuilder()
    var next = 0
    var i = 0
    while (i < key.length) {
        val c = key[i]
        if (c != '%' || i + 1 >= key.length) {
            out.append(c); i++; continue
        }
        // %% -> %
        if (key[i + 1] == '%') { out.append('%'); i += 2; continue }
        // %n$@ (posicional)
        var j = i + 1
        var position: Int? = null
        while (j < key.length && key[j].isDigit()) j++
        if (j > i + 1 && j < key.length && key[j] == '$') {
            position = key.substring(i + 1, j).toInt() - 1
            j++
        } else {
            j = i + 1
        }
        val width = when {
            key.startsWith("lld", j) -> 3
            key.startsWith("ld", j) -> 2
            j < key.length && (key[j] == '@' || key[j] == 'd' || key[j] == 'i' || key[j] == 's') -> 1
            else -> 0
        }
        if (width > 0) {
            val index = position ?: next++
            out.append(args.getOrNull(index)?.toString() ?: "")
            i = j + width
            continue
        }
        out.append(c); i++
    }
    return out.toString()
}

/** Aritmetica de `Decimal` de Swift (38 cifras significativas, redondeo .plain). */
object Dec {
    val MC: MathContext = MathContext(38, RoundingMode.HALF_UP)
    val ZERO: BigDecimal = BigDecimal.ZERO
    val ONE: BigDecimal = BigDecimal.ONE

    fun of(value: Int): BigDecimal = BigDecimal(value)
    fun of(value: Long): BigDecimal = BigDecimal(value)
    fun of(text: String): BigDecimal = BigDecimal(text)

    /**
     * `Decimal(string:)`: lee el numero del INICIO del texto (como NSScanner:
     * espacios al inicio, signo, cifras, punto y exponente) e ignora lo que
     * sigue ("5k" -> 5, "1,5" -> 1). null si no empieza con un numero.
     */
    fun parse(text: String?): BigDecimal? {
        text ?: return null
        val match = SWIFT_DECIMAL.find(text.trimStart()) ?: return null
        val raw = match.value
        if (raw.isEmpty() || raw == "+" || raw == "-") return null
        return runCatching { BigDecimal(raw.removePrefix("+")) }.getOrNull()
    }

    private val SWIFT_DECIMAL = Regex("^[+-]?(\\d+(\\.\\d*)?|\\.\\d+)([eE][+-]?\\d+)?")

    /** `Decimal(value)` de un Double (como lo hace Swift: con su representacion corta). */
    fun fromDouble(value: Double): BigDecimal = BigDecimal(value.toString())
}

/**
 * Division de `Decimal` (38 cifras). OJO: no usar el operador `/` de Kotlin
 * con BigDecimal: conserva la escala del dividendo (205 / 15 = 14).
 */
fun BigDecimal.dividedBy(other: BigDecimal): BigDecimal = divide(other, Dec.MC)
fun BigDecimal.dividedBy(other: Int): BigDecimal = divide(BigDecimal(other), Dec.MC)
operator fun BigDecimal.times(other: Int): BigDecimal = multiply(BigDecimal(other))
operator fun BigDecimal.plus(other: Int): BigDecimal = add(BigDecimal(other))
operator fun BigDecimal.minus(other: Int): BigDecimal = subtract(BigDecimal(other))
operator fun BigDecimal.compareTo(other: Int): Int = compareTo(BigDecimal(other))

/** `Decimal.roundedTo(_:)` de FinancialSnapshot.swift (NSDecimalRound .plain = HALF_UP). */
fun BigDecimal.roundedTo(scale: Int): BigDecimal = setScale(scale, RoundingMode.HALF_UP)

/** NSDecimalRound con otro modo (.down, .up, .bankers). */
fun BigDecimal.rounded(scale: Int, mode: RoundingMode): BigDecimal = setScale(scale, mode)

/** Igualdad de valor (Decimal no distingue 0.50 de 0.5). */
infix fun BigDecimal.eq(other: BigDecimal): Boolean = compareTo(other) == 0

/** `"\(decimal)"` de Swift: sin ceros de mas ("12.5", "1000", "0"). */
fun BigDecimal.swiftDescription(): String {
    if (signum() == 0) return "0"
    return stripTrailingZeros().toPlainString()
}

fun maxOf(a: BigDecimal, b: BigDecimal): BigDecimal = if (a >= b) a else b
fun minOf(a: BigDecimal, b: BigDecimal): BigDecimal = if (a <= b) a else b

fun List<BigDecimal>.sumDecimal(): BigDecimal = fold(BigDecimal.ZERO) { acc, v -> acc.add(v) }
inline fun <T> Iterable<T>.sumOfDecimal(selector: (T) -> BigDecimal): BigDecimal =
    fold(BigDecimal.ZERO) { acc, v -> acc.add(selector(v)) }

/** `Character.isNumber` de Swift (cualquier numero Unicode, no solo 0-9). */
fun Char.isSwiftNumber(): Boolean = when (Character.getType(this).toByte()) {
    Character.DECIMAL_DIGIT_NUMBER, Character.LETTER_NUMBER, Character.OTHER_NUMBER -> true
    else -> false
}

/** `Character.isLetter` de Swift. */
fun Char.isSwiftLetter(): Boolean = isLetter()

/** `Character.isASCII && isNumber`: solo 0-9. */
fun Char.isAsciiDigit(): Boolean = this in '0'..'9'

/** `String.count` de Swift (caracteres visibles / grafemas). */
fun String.swiftCount(): Int {
    if (isEmpty()) return 0
    val it = BreakIterator.getCharacterInstance(Locale.ROOT)
    it.setText(this)
    var count = 0
    while (it.next() != BreakIterator.DONE) count++
    return count
}

/** `folding(options: .diacriticInsensitive)`: sin tildes (ñ -> n, como iOS). */
fun String.foldingDiacritics(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(DIACRITICS, "")

private val DIACRITICS = Regex("\\p{M}+")

/** `folding([.caseInsensitive, .diacriticInsensitive])` + lowercased. */
fun String.foldedLowercase(): String = foldingDiacritics().lowercase(Locale.ROOT)

/**
 * `components(separatedBy: CharacterSet.alphanumerics.inverted)` sin los
 * vacios: las "palabras" de letras y numeros.
 */
fun String.alphanumericWords(): List<String> {
    val words = mutableListOf<String>()
    val current = StringBuilder()
    for (c in this) {
        if (c.isLetterOrDigit() || c.isSwiftNumber() || Character.getType(c).toByte() == Character.NON_SPACING_MARK ||
            Character.getType(c).toByte() == Character.COMBINING_SPACING_MARK
        ) {
            current.append(c)
        } else if (current.isNotEmpty()) {
            words.add(current.toString()); current.setLength(0)
        }
    }
    if (current.isNotEmpty()) words.add(current.toString())
    return words
}

/** `trimmingCharacters(in: .whitespacesAndNewlines)`. */
fun String.trimSwift(): String = trim { it.isWhitespace() || it == ' ' || it == '​' }

/** `localizedCaseInsensitiveCompare` (aprox.: sin mayusculas ni tildes). */
fun localizedCaseInsensitiveCompare(a: String, b: String): Int {
    val collator = java.text.Collator.getInstance(Locale.forLanguageTag("es"))
    collator.strength = java.text.Collator.SECONDARY
    return collator.compare(a, b)
}

/** `Double.rounded()` de Swift: a la mitad, lejos del cero (-0.5 -> -1). */
fun Double.swiftRounded(): Double = if (this < 0) -Math.floor(-this + 0.5) else Math.floor(this + 0.5)

/**
 * `String.capitalized` de Foundation: la primera letra de cada palabra en
 * mayuscula y el resto en minuscula. Cuenta como inicio de palabra lo que
 * sigue a algo que no es letra ni numero (espacio, guion, apostrofo...).
 */
fun String.swiftCapitalized(): String {
    val out = StringBuilder(length)
    var startOfWord = true
    for (c in this) {
        if (c.isLetterOrDigit()) {
            out.append(if (startOfWord) c.titlecaseChar() else c.lowercaseChar())
            startOfWord = false
        } else {
            out.append(c)
            startOfWord = true
        }
    }
    return out.toString()
}

/** `components(separatedBy: .whitespacesAndNewlines)` sin vacios, unidos con un espacio. */
fun String.collapsedWhitespace(): String = split(Regex("[\\s\\u00A0\\u2028\\u2029\\u0085]+")).filter { it.isNotEmpty() }.joinToString(" ")
