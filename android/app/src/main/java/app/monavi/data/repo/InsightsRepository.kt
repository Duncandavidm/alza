package app.monavi.data.repo

import app.monavi.data.model.AIInsight
import app.monavi.data.model.AIQuotaEntry
import app.monavi.data.model.AskFinancesResponse
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Features/Insights/InsightsViewModel.swift y la parte de preguntas de
 * Core/VoiceTransactionRecognizer.swift. Pedir el permiso de IA
 * (`AIConsentCenter`) antes de llamar queda para quien llama.
 */
object InsightsRepository {

    /** Consejos sin descartar, el mas nuevo primero. */
    suspend fun fetchInsights(userId: String): List<AIInsight> =
        db.from("ai_insights").select {
            filter {
                eq("user_id", userId)
                eq("dismissed", false)
            }
            order("created_at", Order.DESCENDING)
        }.decodeList()

    suspend fun dismiss(insightId: String) {
        db.from("ai_insights").update(buildJsonObject { put("dismissed", true) }) { filter { eq("id", insightId) } }
    }

    /** Edge Function `generate-insights`. */
    suspend fun generate(userId: String) {
        invokeFunction("generate-insights", buildJsonObject { put("userId", userId.uppercase()) })
    }

    /** Edge Function `ask-finances` desde Consejos. */
    suspend fun ask(userId: String, question: String): AskFinancesResponse =
        invokeFunctionDecoding("ask-finances", buildJsonObject {
            put("userId", userId.uppercase())
            put("question", question)
        })

    /** Edge Function `ask-finances` desde la voz (maximo 500 caracteres, `source: "voz"`). */
    suspend fun askByVoice(question: String): AskFinancesResponse =
        invokeFunctionDecoding("ask-finances", buildJsonObject {
            put("question", question.take(500))
            put("source", "voz")
        })

    /** Cuantas preguntas de ask-finances le quedan (RPC `my_ai_quota`); null si falla. */
    suspend fun fetchAskQuota(): AIQuotaEntry? = runCatching {
        db.postgrest.rpc("my_ai_quota").decodeAs<Map<String, AIQuotaEntry>>()["ask-finances"]
    }.getOrNull()
}
