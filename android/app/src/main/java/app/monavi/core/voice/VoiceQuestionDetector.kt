package app.monavi.core.voice

import app.monavi.core.alphanumericWords
import java.math.BigDecimal

// Port de MonAvi/Core/VoiceQuestionDetector.swift

/** Distingue una pregunta dicha por voz de un movimiento para anotar. */
object VoiceQuestionDetector {
    /** Inicios tipicos de una pregunta sobre sus finanzas (sin tildes). */
    private val questionStarts = listOf(
        "cuanto", "cuanta", "cuantos", "cuantas",
        "cual", "cuales",
        "como voy", "como estoy", "como van", "como va", "como me fue", "como ando",
        "en que", "que tanto", "que porcentaje", "que categoria", "que dia", "que mes",
        "dime", "muestrame", "ensename", "quiero saber", "resumeme", "dame un resumen",
        "me alcanza", "puedo gastar", "me queda", "me quedan",
    )

    /** "¿Lo compro?" (1.1.4): pedir consejo antes de comprar, en cualquier parte de la frase. */
    private val purchaseAdvice = listOf(
        "quiero comprar", "quiero comprarme", "me quiero comprar", "quisiera comprar", "quisiera comprarme",
        "puedo comprar", "puedo comprarme", "podria comprar", "podria comprarme",
        "deberia comprar", "deberia comprarme", "me conviene comprar", "vale la pena comprar",
        "pienso comprar", "pienso comprarme", "estoy pensando en comprar", "estoy pensando comprar",
        "me alcanza para", "lo compro", "me lo compro", "la compro", "me la compro", "compro o no",
        "comprarlo o no", "comprarla o no", "me lo puedo comprar", "me la puedo comprar",
    )

    /** Inicios que tambien pueden ser un movimiento: pregunta solo si no se entiende como movimiento. */
    private val weakStarts = listOf("que", "donde", "cuando")

    /** Muletillas que pueden ir antes de la pregunta. */
    private val leadingFillers = listOf("oye", "monavi", "y", "a", "ver", "bueno", "oka", "ok", "okay", "este")

    fun isQuestion(transcript: String): Boolean {
        val trimmed = transcript.trim()
        if (trimmed.isEmpty()) return false
        // El dictado a veces ya pone los signos.
        if (trimmed.contains("?") || trimmed.contains("¿")) return true

        val words = SimpleVoiceParser.fold(trimmed).alphanumericWords().toMutableList()
        while (words.size > 1 && words.first() in leadingFillers) words.removeAt(0)
        val text = words.joinToString(" ")
        val padded = " $text "
        if (purchaseAdvice.any { padded.contains(" $it ") }) return true
        val starts = { start: String -> text == start || text.startsWith("$start ") }
        if (questionStarts.any(starts)) return true
        if (weakStarts.any(starts)) return SimpleVoiceParser.parse(trimmed) == null
        return false
    }
}

/** Lo que respondio MonAvi a una pregunta por voz. */
data class VoiceAnswer(
    val question: String,
    val answer: String,
    /** Si preguntó cuánto gastó en un periodo: el total y el desglose por categoría (1.1.4). */
    val total: BigDecimal? = null,
    val breakdown: List<CategoryTotal> = emptyList(),
) {
    data class CategoryTotal(val category: String, val amount: BigDecimal) {
        val id: String get() = category
    }
}
