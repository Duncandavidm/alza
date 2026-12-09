package app.monavi.data.repo

import app.monavi.data.model.BrandCampaign
import app.monavi.data.model.ConsentDecision
import app.monavi.data.model.ConsentPurpose
import app.monavi.data.model.FeedbackSuggestion
import app.monavi.data.model.NewAppDiagnosticReport
import app.monavi.data.model.NewConsent
import app.monavi.data.model.NewFeedbackSuggestion
import app.monavi.data.model.ReferralRewardCents
import app.monavi.data.model.ReferralSummary
import app.monavi.data.model.UserCategory
import app.monavi.data.model.UserCategoryKind
import app.monavi.data.model.isoSeconds
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant

/** Features/Settings/FeedbackViewModel.swift: sugerencias desde Ajustes. */
object FeedbackRepository {
    private const val TABLE = "feedback_suggestions"

    suspend fun fetchAll(userId: String): List<FeedbackSuggestion> =
        db.from(TABLE).select {
            filter { eq("user_id", userId) }
            order("created_at", Order.DESCENDING)
        }.decodeList()

    suspend fun add(new: NewFeedbackSuggestion): FeedbackSuggestion =
        db.from(TABLE).insert(new) {
            select()
            single()
        }.decodeAs()

    suspend fun delete(suggestionId: String) {
        db.from(TABLE).delete { filter { eq("id", suggestionId) } }
    }
}

/**
 * Core/PushTokenService.swift: token de push de ESTE dispositivo. En iOS es
 * el token de APNs; en Android sera el de FCM (quien llama lo da). Recordar
 * "ya se subio este token para este usuario" queda en quien llama.
 */
object PushTokenRepository {
    private const val TABLE = "device_push_tokens"

    /** `environment`: "sandbox" en builds de desarrollo, "production" en las publicadas (como iOS). */
    suspend fun upsert(token: String, userId: String, environment: String, now: Instant = Instant.now()) {
        db.from(TABLE).upsert(buildJsonObject {
            put("token", token)
            put("user_id", userId)
            put("environment", environment)
            put("updated_at", isoSeconds(now))
        }) { onConflict = "token" }
    }

    /** Al cerrar sesion (ANTES de `signOut`: la RLS pide al dueño). Mejor esfuerzo. */
    suspend fun remove(token: String) {
        runCatching { db.from(TABLE).delete { filter { eq("token", token) } } }
    }
}

/** Core/DiagnosticsReporter.swift: sube un reporte de diagnostico. Mejor esfuerzo, sin reintentos. */
object DiagnosticsRepository {
    suspend fun upload(report: NewAppDiagnosticReport) {
        runCatching { db.from("app_diagnostics").insert(report) }
    }
}

/** Core/Supabase/ConsentRepository.swift: historial de consentimientos y el vigente. */
object ConsentRepository {
    const val CURRENT_TEXT_VERSION = 1

    suspend fun record(userId: String, purpose: ConsentPurpose, granted: Boolean) {
        db.from("user_consents").insert(
            NewConsent(
                userId = userId,
                purpose = purpose.raw,
                granted = granted,
                textVersion = CURRENT_TEXT_VERSION,
                source = "app",
            )
        )
    }

    suspend fun current(userId: String, purpose: ConsentPurpose): ConsentDecision? =
        db.from("current_consents").select(Columns.raw("purpose, granted, text_version, decided_at")) {
            filter {
                eq("user_id", userId)
                eq("purpose", purpose.raw)
            }
            limit(1)
        }.decodeList<ConsentDecision>().firstOrNull()
}

/** Core/Supabase/ReferralRepository.swift: "Invita y gana". */
object ReferralRepository {
    const val CODE_LENGTH = 6

    /** Premios vigentes (RPC `referral_reward_cents`); si falla, los de siempre. */
    suspend fun fetchRewardCents(): ReferralRewardCents =
        runCatching { decodeOne<ReferralRewardCents>(db.postgrest.rpc("referral_reward_cents").data) }
            .getOrNull() ?: ReferralRewardCents.DEFAULT

    suspend fun fetchSummary(): ReferralSummary =
        db.postgrest.rpc("my_referral_summary").decodeList<ReferralSummary>().firstOrNull() ?: ReferralSummary.EMPTY

    suspend fun apply(code: String) {
        db.postgrest.rpc("apply_referral_code", buildJsonObject { put("p_code", normalized(code)) })
    }

    /** Mayusculas, solo letras y numeros, maximo 6. */
    fun normalized(text: String): String =
        text.uppercase().filter { it.isLetter() || it.isDigit() }.take(CODE_LENGTH)

    fun userMessage(error: Throwable): String =
        postgrestMessage(error)?.takeIf { it.isNotEmpty() }
            ?: "No se pudo usar el código. Revisa tu conexión e inténtalo de nuevo."
}

/** Core/Supabase/UserCategoriesRepository.swift: categorias propias (la RLS filtra por usuario). */
object UserCategoriesRepository {
    private const val TABLE = "user_categories"

    suspend fun fetchAll(): List<UserCategory> =
        db.from(TABLE).select { order("name", Order.ASCENDING) }.decodeList()

    suspend fun add(name: String, emoji: String, kind: UserCategoryKind): UserCategory =
        db.from(TABLE).insert(buildJsonObject {
            put("name", name.trim())
            put("emoji", emoji)
            put("kind", kind.raw)
        }) {
            select()
            single()
        }.decodeAs()

    suspend fun update(category: UserCategory, name: String, emoji: String, kind: UserCategoryKind): UserCategory =
        db.from(TABLE).update(buildJsonObject {
            put("name", name.trim())
            put("emoji", emoji)
            put("kind", kind.raw)
        }) {
            filter { eq("id", category.id) }
            select()
            single()
        }.decodeAs()

    suspend fun delete(category: UserCategory) {
        db.from(TABLE).delete { filter { eq("id", category.id) } }
    }
}

/** Core/Supabase/BrandCampaignsRepository.swift: campañas de marca vigentes. */
object BrandCampaignsRepository {
    suspend fun fetchActive(now: Instant = Instant.now()): List<BrandCampaign> {
        val rows = db.from("brand_campaigns").select(Columns.raw(BrandCampaign.SELECT_COLUMNS)) {
            filter { eq("status", "active") }
        }.decodeList<BrandCampaign>()
        return current(rows, now)
    }

    suspend fun fetchActiveOrEmpty(): List<BrandCampaign> = runCatching { fetchActive() }.getOrDefault(emptyList())

    /** Ya empezaron y no han terminado; la que termina antes primero, sin fecha al final (por marca). */
    fun current(campaigns: List<BrandCampaign>, now: Instant): List<BrandCampaign> =
        campaigns
            .filter { c -> (c.startsAt?.let { !it.isAfter(now) } ?: true) && (c.endsAt?.let { !it.isBefore(now) } ?: true) }
            .sortedWith { lhs, rhs ->
                val l = lhs.endsAt
                val r = rhs.endsAt
                when {
                    l != null && r != null -> l.compareTo(r)
                    l != null -> -1
                    r != null -> 1
                    else -> String.CASE_INSENSITIVE_ORDER.compare(lhs.brand, rhs.brand)
                }
            }
}
