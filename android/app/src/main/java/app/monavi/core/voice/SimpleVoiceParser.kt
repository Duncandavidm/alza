package app.monavi.core.voice

import app.monavi.core.categories.MerchantCategoryGuesser
import app.monavi.core.foldingDiacritics
import app.monavi.core.isAsciiDigit
import app.monavi.core.isSwiftNumber
import app.monavi.core.swiftCount
import app.monavi.data.model.MovementType
import app.monavi.data.model.ParsedVoiceTransaction
import app.monavi.data.model.TransactionCategory
import java.util.Locale

// Port de MonAvi/Core/SimpleVoiceParser.swift

/**
 * Interpreta en el dispositivo las frases de voz simples ("gasté 12 dólares
 * en almuerzo") para no gastar una llamada a la IA. Conservador a proposito:
 * ante cualquier duda devuelve null y se usa la IA.
 */
object SimpleVoiceParser {
    // MARK: - Vocabulario (todo en minusculas y sin tildes)

    private val spendWords = setOf("gaste", "gastamos", "gasto", "pague", "pagamos", "compre", "compramos")

    private val incomeWords = setOf(
        "cobre", "cobramos", "recibi", "recibimos", "gane", "ganamos",
        "vendi", "vendimos", "ingreso",
    )

    /** Solo cuentan con "me" delante ("me pagaron"). */
    private val incomeWordsNeedingMe = setOf("pagaron", "pago", "depositaron")

    private val blockedWords = setOf(
        "pase", "pasamos", "pasaron", "mande", "mandaron", "envie", "enviaron", "yappy",
        "debo", "debe", "debemos", "deben", "deuda", "deudas", "fiado", "fie",
        "cuota", "cuotas", "tarjeta", "credito",
        // Nombres de tarjetas: "pagué la tarjeta 100" es un pago de tarjeta (1.1.2).
        "visa", "master", "mastercard", "amex", "clave", "minimo",
        "proveedor", "proveedores", "inversion", "inversiones",
        "retire", "retiro", "cajero", "factura", "facturas",
        "deposite", "deposito", "depositar", "vuelto", "cambio",
        "no", "nada", "cada", "mitad", "medio", "porciento", "cuanto",
        "cent", "real", "reales",
        "millon", "millones", "k",
    )

    private val blockedPrefixes = listOf(
        "transfer", "transfir", "prest", "abon", "invert", "invirt", "ahorr",
        "devol", "devuel", "reembols", "centavo", "euro", "peso", "colon",
    )

    private val currencyWords = setOf("$", "dolar", "dolares", "balboa", "balboas", "usd", "us", "palos")

    private val prepositions = setOf("en", "de", "del", "por", "para", "a", "al", "con")
    private val articles = setOf("el", "la", "los", "las", "un", "una", "unos", "unas", "mi", "mis", "lo")
    private val connectors = setOf("y", "que", "o")
    private val timeWords = setOf("hoy", "ayer", "anoche", "ahorita", "ahora", "antier", "anteayer", "recien")

    /** Conceptos comunes con su categoria; los unicos que se aceptan sin verbo. */
    private val conceptCategories: Map<String, TransactionCategory> = mapOf(
        "almuerzo" to TransactionCategory.FOOD, "desayuno" to TransactionCategory.FOOD, "cena" to TransactionCategory.FOOD,
        "comida" to TransactionCategory.FOOD, "cafe" to TransactionCategory.FOOD, "merienda" to TransactionCategory.FOOD,
        "gasolina" to TransactionCategory.TRANSPORT, "taxi" to TransactionCategory.TRANSPORT, "uber" to TransactionCategory.TRANSPORT,
        "pasaje" to TransactionCategory.TRANSPORT, "bus" to TransactionCategory.TRANSPORT, "metro" to TransactionCategory.TRANSPORT,
        "peaje" to TransactionCategory.TRANSPORT, "estacionamiento" to TransactionCategory.TRANSPORT, "parking" to TransactionCategory.TRANSPORT,
        "super" to TransactionCategory.GROCERIES, "supermercado" to TransactionCategory.GROCERIES,
        "luz" to TransactionCategory.UTILITIES, "agua" to TransactionCategory.UTILITIES, "internet" to TransactionCategory.UTILITIES,
        "electricidad" to TransactionCategory.UTILITIES,
        "farmacia" to TransactionCategory.HEALTH, "medicina" to TransactionCategory.HEALTH, "medicinas" to TransactionCategory.HEALTH,
        "alquiler" to TransactionCategory.HOUSING,
        "cine" to TransactionCategory.ENTERTAINMENT,
    )

    // MARK: - Numeros en palabras

    private sealed class NumberWord {
        /** 1-9 ("uno"/"un" solo despues de "y"). */
        data class Unit(val value: Int) : NumberWord()
        /** 30-90, admiten "y <unidad>". */
        data class Tens(val value: Int) : NumberWord()
        /** 10-29: no admiten "y". */
        data class Complete(val value: Int) : NumberWord()
        /** 100-900. */
        data class Hundreds(val value: Int) : NumberWord()
        data object Thousand : NumberWord()
    }

    private val numberWords: Map<String, NumberWord> = buildMap {
        listOf("uno" to 1, "un" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9)
            .forEach { (word, value) -> put(word, NumberWord.Unit(value)) }
        listOf(
            "diez" to 10, "once" to 11, "doce" to 12, "trece" to 13, "catorce" to 14, "quince" to 15, "dieciseis" to 16,
            "diecisiete" to 17, "dieciocho" to 18, "diecinueve" to 19, "veinte" to 20, "veintiuno" to 21, "veintiun" to 21,
            "veintidos" to 22, "veintitres" to 23, "veinticuatro" to 24, "veinticinco" to 25, "veintiseis" to 26,
            "veintisiete" to 27, "veintiocho" to 28, "veintinueve" to 29,
        ).forEach { (word, value) -> put(word, NumberWord.Complete(value)) }
        listOf("treinta" to 30, "cuarenta" to 40, "cincuenta" to 50, "sesenta" to 60, "setenta" to 70, "ochenta" to 80, "noventa" to 90)
            .forEach { (word, value) -> put(word, NumberWord.Tens(value)) }
        listOf(
            "cien" to 100, "ciento" to 100, "doscientos" to 200, "doscientas" to 200, "trescientos" to 300, "trescientas" to 300,
            "cuatrocientos" to 400, "cuatrocientas" to 400, "quinientos" to 500, "quinientas" to 500,
            "seiscientos" to 600, "seiscientas" to 600, "setecientos" to 700, "setecientas" to 700,
            "ochocientos" to 800, "ochocientas" to 800, "novecientos" to 900, "novecientas" to 900,
        ).forEach { (word, value) -> put(word, NumberWord.Hundreds(value)) }
        put("mil", NumberWord.Thousand)
    }

    private const val MAX_TOKENS = 14
    private const val MAX_DESCRIPTION_WORDS = 6
    private const val MAX_AMOUNT = 1_000_000.0

    // MARK: - Parse

    private data class Token(val original: String, val folded: String)

    fun parse(transcript: String): ParsedVoiceTransaction? {
        val trimmed = transcript.trim()
        if (trimmed.isEmpty() || trimmed.contains("?") || trimmed.contains("¿") || trimmed.contains("%")) return null

        val tokens = tokenize(trimmed)
        if (tokens.isEmpty() || tokens.size > MAX_TOKENS) return null
        if (tokens.any { isBlocked(it.folded) }) return null

        // 1) Exactamente un monto (cifras o palabras).
        val removed = BooleanArray(tokens.size)
        val amounts = mutableListOf<Double>()
        var index = 0
        while (index < tokens.size) {
            val folded = tokens[index].folded
            if (folded.any { it.isSwiftNumber() }) {
                val value = parseNumeric(folded) ?: return null
                // "5 mil", "20 cinco": cifras pegadas a palabras numericas -> duda.
                if (index + 1 < tokens.size && numberWords[tokens[index + 1].folded] != null) return null
                amounts.add(value)
                removed[index] = true
                index += 1
            } else if (startsNumberRun(folded)) {
                val run = parseNumberRun(tokens.map { it.folded }, index) ?: return null
                amounts.add(run.first)
                for (offset in 0 until run.second) removed[index + offset] = true
                index += run.second
            } else {
                index += 1
            }
        }
        if (amounts.size != 1) return null
        val amount = amounts[0]
        if (amount <= 0 || amount >= MAX_AMOUNT) return null

        // 2) Tipo de movimiento por el verbo.
        var hasSpend = false
        var hasIncome = false
        for ((i, token) in tokens.withIndex()) {
            if (removed[i]) continue
            val folded = token.folded
            val previous = if (i > 0) tokens[i - 1].folded else ""
            when {
                folded in spendWords -> { hasSpend = true; removed[i] = true }
                folded in incomeWords -> { hasIncome = true; removed[i] = true }
                folded in incomeWordsNeedingMe -> {
                    if (previous != "me") return null
                    hasIncome = true
                    removed[i] = true
                }
            }
        }
        if (hasSpend && hasIncome) return null

        // Pronombre "me", moneda y tiempo no son parte del concepto.
        for ((i, token) in tokens.withIndex()) {
            if (removed[i]) continue
            val folded = token.folded
            val next = if (i + 1 < tokens.size) tokens[i + 1].folded else ""
            if (folded == "me" || folded in currencyWords || folded in timeWords) {
                removed[i] = true
            } else if (folded == "esta" && next in listOf("manana", "tarde", "noche")) {
                removed[i] = true
                removed[i + 1] = true
            }
        }

        // 3) Concepto: un solo tramo de palabras entre lo quitado.
        val segments = mutableListOf<List<Token>>()
        var current = mutableListOf<Token>()
        for ((i, token) in tokens.withIndex()) {
            if (removed[i]) {
                if (current.isNotEmpty()) segments.add(current)
                current = mutableListOf()
            } else {
                current.add(token)
            }
        }
        if (current.isNotEmpty()) segments.add(current)

        val concepts = segments.map { stripFillers(it) }.filter { it.isNotEmpty() }
        if (concepts.size > 1) return null
        val concept = concepts.firstOrNull() ?: emptyList()
        if (concept.size > MAX_DESCRIPTION_WORDS) return null

        val movementType = when {
            hasIncome -> MovementType.INGRESO
            hasSpend -> MovementType.GASTO
            else -> {
                // Sin verbo: solo "<concepto conocido> <monto>".
                if (concept.size != 1 || conceptCategories[concept[0].folded] == null) return null
                MovementType.GASTO
            }
        }

        val description = if (concept.isEmpty()) {
            // Un ingreso sin concepto igual es claro. Un gasto sin concepto no.
            if (movementType != MovementType.INGRESO) return null
            "Ingreso"
        } else {
            capitalizedFirst(concept.joinToString(" ") { it.original })
        }

        val category = when {
            movementType == MovementType.INGRESO -> TransactionCategory.INCOME.raw
            else -> concept.firstNotNullOfOrNull { conceptCategories[it.folded] }?.raw
                ?: MerchantCategoryGuesser.category(description)?.raw
        }

        return ParsedVoiceTransaction(
            amount = amount,
            description = description,
            movementType = movementType,
            category = category,
        ).normalizedForQuickAdd()
    }

    // MARK: - Helpers

    private const val EDGE_PUNCTUATION = ".,;:!¡\"'()«»“”‘’…-"

    private fun tokenize(text: String): List<Token> =
        text.replace("$", " $ ")
            .split(Regex("[\\s\\u0085\\u2028\\u2029]+"))
            .map { it.trim { c -> EDGE_PUNCTUATION.indexOf(c) >= 0 } }
            .filter { it.isNotEmpty() }
            .map { Token(it, fold(it)) }

    /** Minusculas y sin tildes. */
    fun fold(text: String): String = text.lowercase(Locale.ROOT).foldingDiacritics()

    private fun isBlocked(folded: String): Boolean =
        folded in blockedWords || blockedPrefixes.any { folded.startsWith(it) }

    /** Quita preposiciones, articulos y conectores sueltos al inicio y al final de un tramo. */
    private fun stripFillers(segment: List<Token>): List<Token> {
        fun isFiller(token: Token) = token.folded in prepositions || token.folded in articles || token.folded in connectors
        return segment.dropWhile { isFiller(it) }.dropLastWhile { isFiller(it) }
    }

    private fun capitalizedFirst(text: String): String {
        if (text.isEmpty()) return text
        val first = text.codePointAt(0)
        val length = Character.charCount(first)
        return String(Character.toChars(first)).uppercase(Locale.ROOT) + text.substring(length)
    }

    /** "12", "45.50", "45,50", "1,000", "1.000", "1,250.75". Cualquier otra forma -> null. */
    fun parseNumeric(token: String): Double? {
        if (token.isEmpty() || !token.all { it.isAsciiDigit() || it == '.' || it == ',' }) return null
        val groups = mutableListOf<String>()
        val separators = mutableListOf<Char>()
        var current = StringBuilder()
        for (char in token) {
            if (char == '.' || char == ',') {
                groups.add(current.toString())
                separators.add(char)
                current = StringBuilder()
            } else {
                current.append(char)
            }
        }
        groups.add(current.toString())
        if (!groups.all { it.isNotEmpty() }) return null

        if (separators.isEmpty()) {
            if (token.swiftCount() > 7) return null
            return token.toDoubleOrNull()
        }

        val first = groups.first()
        val last = groups.last()
        val middle = groups.drop(1).dropLast(1)

        if (separators.size == 1) {
            if (last.length == 3 && first.length in 1..3) return (first + last).toDoubleOrNull() // miles
            if (last.length in 1..2 && first.length <= 7) return "$first.$last".toDoubleOrNull() // decimales
            return null
        }

        if (first.length !in 1..3 || !middle.all { it.length == 3 }) return null
        val thousandSeparator = separators[0]
        if (!separators.dropLast(1).all { it == thousandSeparator }) return null

        if (separators.last() == thousandSeparator) {
            if (last.length != 3) return null // 1,000,000
            return groups.joinToString("").toDoubleOrNull()
        }
        if (last.length !in 1..2) return null // 1,250.75
        return (groups.dropLast(1).joinToString("") + "." + last).toDoubleOrNull()
    }

    private fun startsNumberRun(folded: String): Boolean {
        val word = numberWords[folded] ?: return false
        return word != NumberWord.Unit(1) // "un cliente", "una pizza"
    }

    /** Lee un numero en palabras desde `start`. Devuelve (valor, palabras usadas) o null si la forma no es valida. */
    private fun parseNumberRun(words: List<String>, start: Int): Pair<Double, Int>? {
        // 4 = inicio de grupo, 3 = centenas, 2 = decenas, 1 = unidades.
        var total = 0
        var group = 0
        var lastSlot = 4
        var previousWasTens = false
        var previousWord = ""
        var index = start

        while (index < words.size) {
            val word = words[index]
            if (word == "y") {
                val next = if (index + 1 < words.size) words[index + 1] else ""
                if (numberWords[next] !is NumberWord.Unit) break
                if (!previousWasTens) return null
                previousWord = word
                index += 1
                continue
            }
            val numberWord = numberWords[word] ?: break

            when (numberWord) {
                is NumberWord.Unit -> {
                    if (numberWord.value == 1 && previousWord != "y") return null
                    if (lastSlot == 2 && previousWord != "y") return null // "treinta cinco"
                    if (lastSlot <= 1) return null
                    group += numberWord.value
                    lastSlot = 1
                    previousWasTens = false
                }
                is NumberWord.Tens -> {
                    if (lastSlot <= 2) return null
                    group += numberWord.value
                    lastSlot = 2
                    previousWasTens = true
                }
                is NumberWord.Complete -> {
                    if (lastSlot <= 2) return null
                    group += numberWord.value
                    lastSlot = 2
                    previousWasTens = false
                }
                is NumberWord.Hundreds -> {
                    if (lastSlot <= 3) return null
                    val next = if (index + 1 < words.size) words[index + 1] else ""
                    val nextIsNumber = numberWords[next] != null
                    if (word == "cien" && nextIsNumber && next != "mil") return null // "cien" va solo o antes de "mil"
                    if (word == "ciento" && (!nextIsNumber || next == "mil")) return null // "ciento" siempre lleva algo despues
                    group += numberWord.value
                    lastSlot = 3
                    previousWasTens = false
                }
                NumberWord.Thousand -> {
                    if (total != 0) return null
                    total = (if (group == 0) 1 else group) * 1000
                    group = 0
                    lastSlot = 4
                    previousWasTens = false
                }
            }
            previousWord = word
            index += 1
        }

        val length = index - start
        if (length <= 0) return null
        val value = total + group
        if (value <= 0) return null
        return value.toDouble() to length
    }
}
