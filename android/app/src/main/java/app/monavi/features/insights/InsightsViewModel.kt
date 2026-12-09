package app.monavi.features.insights

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import app.monavi.core.AIFailure
import app.monavi.core.L
import app.monavi.core.i18n.AppLanguage
import app.monavi.core.trimSwift
import app.monavi.core.voice.VoiceAnswer
import app.monavi.data.model.AIInsight
import app.monavi.data.model.AIQuotaEntry
import app.monavi.data.model.AskFinancesResponse
import app.monavi.data.repo.AIErrorMessage
import app.monavi.data.repo.InsightsRepository
import java.math.BigDecimal
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// Port de MonAvi/Features/Insights/InsightsViewModel.swift (+ la pregunta por voz de
// VoiceTransactionRecognizer.answerQuestion).

interface InsightsBackend {
    suspend fun fetchInsights(userId: String): List<AIInsight>
    suspend fun dismiss(insightId: String)
    suspend fun generate(userId: String)
    suspend fun ask(userId: String, question: String): AskFinancesResponse
    suspend fun askByVoice(question: String): AskFinancesResponse
    suspend fun fetchAskQuota(): AIQuotaEntry?
    suspend fun requestConsent(): Boolean
    fun friendlyAIError(error: Throwable, action: String): String
    fun serverMessage(error: Throwable): String?
}

object SupabaseInsightsBackend : InsightsBackend {
    override suspend fun fetchInsights(userId: String) = InsightsRepository.fetchInsights(userId)
    override suspend fun dismiss(insightId: String) = InsightsRepository.dismiss(insightId)
    override suspend fun generate(userId: String) = InsightsRepository.generate(userId)
    override suspend fun ask(userId: String, question: String) = InsightsRepository.ask(userId, question)
    override suspend fun askByVoice(question: String) = InsightsRepository.askByVoice(question)
    override suspend fun fetchAskQuota() = InsightsRepository.fetchAskQuota()
    override suspend fun requestConsent() = AIConsentCenter.requestIfNeeded()
    override fun friendlyAIError(error: Throwable, action: String) =
        InsightsAIErrorText.english(error) ?: AIErrorMessage.friendlyAIError(error, action)
    override fun serverMessage(error: Throwable) = InsightsAIErrorText.english(error) ?: AIErrorMessage.userMessage(error)
}

/**
 * Core/AIErrorMessage.swift (1.1.0): el 429 de las Edge Functions de IA trae
 * `{"error": "<mensaje en español>", "code": ...}`. En inglés se muestra el
 * equivalente según `code` en vez del texto del servidor.
 */
object InsightsAIErrorText {
    /** El mensaje en inglés si la app está en inglés y el error es un 429 con texto; null si no. */
    fun english(error: Throwable): String? {
        if (AppLanguage.current != AppLanguage.ENGLISH) return null
        val http = AIErrorMessage.failure(error) as? AIFailure.Http ?: return null
        return englishMessage(http.code, http.body)
    }

    fun englishMessage(status: Int, body: String?): String? {
        if (status != 429 || AIErrorMessage.message(body) == null) return null
        val code = runCatching {
            ((Json.parseToJsonElement(body!!) as? JsonObject)?.get("code") as? JsonPrimitive)?.takeIf { it.isString }?.content
        }.getOrNull()
        return englishMessage(code)
    }

    fun englishMessage(code: String?): String = when (code) {
        "ai_consent" -> "To use this feature you need to allow AI. You can turn it on in Settings > Privacy."
        "ai_budget" -> "AI features are paused for today due to high demand. They'll be back tomorrow. You can keep logging by hand."
        "ai_quota" -> "You've reached the limit for this feature. It renews at the start of your next period."
        else -> "Too many requests. Please try again in a few minutes."
    }
}

class InsightsViewModel(private val backend: InsightsBackend = SupabaseInsightsBackend) : ViewModel() {
    var insights by mutableStateOf<List<AIInsight>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var isGenerating by mutableStateOf(false)
        private set
    var isAsking by mutableStateOf(false)
        private set
    var lastAnswer by mutableStateOf<String?>(null)
        private set

    /** Preguntas que le quedan este mes (RPC my_ai_quota); null si no se sabe. */
    var askQuota by mutableStateOf<AIQuotaEntry?>(null)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    suspend fun refresh(userId: String) {
        isLoading = true
        try {
            insights = backend.fetchInsights(userId)
        } catch (e: Exception) {
            errorMessage = L("No se pudo cargar tu análisis: %@", e.localizedDescription())
        } finally {
            isLoading = false
        }
    }

    /** Edge Function generate-insights (1 por día: si ya hay, solo recarga). */
    suspend fun generateInsights(userId: String) {
        if (!backend.requestConsent()) {
            errorMessage = AIConsentCenter.declinedMessage
            return
        }
        isGenerating = true
        try {
            backend.generate(userId)
            refresh(userId)
        } catch (e: Exception) {
            errorMessage = backend.friendlyAIError(e, L("generar tu análisis"))
        } finally {
            isGenerating = false
        }
    }

    /** "Pregunta lo que sea" (Edge Function ask-finances). No guarda nada, solo responde. */
    suspend fun ask(userId: String, question: String) {
        if (question.trim().isEmpty()) return
        if (!backend.requestConsent()) {
            errorMessage = AIConsentCenter.declinedMessage
            return
        }
        isAsking = true
        try {
            lastAnswer = backend.ask(userId, question).answer
        } catch (e: Exception) {
            errorMessage = backend.friendlyAIError(e, L("responder tu pregunta"))
        } finally {
            isAsking = false
        }
    }

    suspend fun refreshAskQuota() {
        askQuota = runCatching { backend.fetchAskQuota() }.getOrNull()
    }

    fun clearAnswer() {
        lastAnswer = null
    }

    suspend fun dismiss(insight: AIInsight) {
        insights = insights.filter { it.id != insight.id }
        runCatching { backend.dismiss(insight.id) }
    }
}

/**
 * La pregunta por voz ("¿cuánto gasté en comida?") de `VoiceTransactionRecognizer.answerQuestion`:
 * la usa la captura por voz (grupo B). Devuelve la respuesta o el mensaje para mostrar.
 */
class VoiceQuestionAnswerer(private val backend: InsightsBackend = SupabaseInsightsBackend) {
    sealed class Result {
        data class Answered(val answer: VoiceAnswer) : Result()
        data class Failed(val message: String) : Result()
    }

    suspend fun answer(question: String): Result {
        if (!backend.requestConsent()) {
            return Result.Failed(L("Para responder preguntas necesito tu permiso de IA. Puedes activarlo en Ajustes > Privacidad. Para anotar, di algo como \"gasté 12 en almuerzo\"."))
        }
        return try {
            val response = backend.askByVoice(question)
            val text = response.answer.trimSwift()
            if (text.isEmpty()) {
                Result.Failed(L("No pude responder tu pregunta. Intenta decirla de otra forma."))
            } else {
                Result.Answered(
                    VoiceAnswer(
                        question = question,
                        answer = text,
                        total = response.total?.let { BigDecimal(it.toString()) },
                        breakdown = response.breakdown.orEmpty()
                            .filter { it.amount > 0 }
                            .map { VoiceAnswer.CategoryTotal(it.category, BigDecimal(it.amount.toString())) },
                    )
                )
            }
        } catch (e: Exception) {
            Result.Failed(backend.serverMessage(e) ?: L("No pude responder tu pregunta ahora. Revisa tu conexión e intenta de nuevo."))
        }
    }
}
