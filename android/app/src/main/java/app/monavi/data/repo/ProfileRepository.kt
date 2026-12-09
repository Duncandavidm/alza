package app.monavi.data.repo

import app.monavi.data.model.AppFlags
import app.monavi.data.model.EntitlementRow
import app.monavi.data.model.OnboardingProfileUpdate
import app.monavi.data.model.ProfileHealthBits
import app.monavi.data.model.ProfileSettingsRow
import app.monavi.data.model.ProfileStatusRow
import app.monavi.data.model.Timestamp
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant

/**
 * `profiles` y lo que cuelga de la cuenta: App/AppState.swift (estado del
 * onboarding, idioma, banderas, acceso, eliminar cuenta),
 * Settings/ProfileSettingsView.swift, Onboarding/OnboardingViewModel.swift,
 * Insights/FinancialHealthView.swift y DgiReceipts/DgiReceiptsViewModel.swift.
 */
object ProfileRepository {
    private const val TABLE = "profiles"

    /**
     * Lista en vez de `.single()`: cero filas no es un error de red, es la
     * señal de que la cuenta ya no existe (null).
     */
    suspend fun fetchStatus(userId: String): ProfileStatusRow? =
        db.from(TABLE).select(Columns.raw(ProfileStatusRow.COLUMNS)) {
            filter { eq("id", userId) }
            limit(1)
        }.decodeList<ProfileStatusRow>().firstOrNull()

    /**
     * Guarda el idioma en el perfil (0098) y en los datos del usuario de
     * Auth (las plantillas de correo lo usan). Mejor esfuerzo: no lanza.
     */
    suspend fun saveLanguagePreference(userId: String, language: String) {
        runCatching {
            db.from(TABLE).update(buildJsonObject { put("language", language) }) { filter { eq("id", userId) } }
        }
        runCatching {
            db.auth.updateUser { data = buildJsonObject { put("language", language) } }
        }
    }

    /** Banderas del panel (por ahora, Colombia). Lanza si no hay red (iOS se queda con lo ultimo). */
    suspend fun fetchAppFlags(): AppFlags = db.postgrest.rpc("get_app_flags").decodeAs()

    /** Lo que guarda el onboarding al terminar. */
    suspend fun completeOnboarding(userId: String, update: OnboardingProfileUpdate) {
        db.from(TABLE).update(update) { filter { eq("id", userId) } }
    }

    /** Ajustes > Perfil: datos personales. */
    suspend fun fetchSettings(userId: String): ProfileSettingsRow =
        db.from(TABLE).select(Columns.raw(ProfileSettingsRow.COLUMNS)) {
            filter { eq("id", userId) }
            single()
        }.decodeAs()

    /** Ajustes > Perfil: guarda con null explicito para poder borrar un dato. */
    suspend fun saveSettings(userId: String, row: ProfileSettingsRow) {
        db.from(TABLE).update(buildJsonObject {
            put("full_name", row.fullName?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: JsonNull)
            put("phone", row.phone?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: JsonNull)
            put("age", row.age?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: JsonNull)
            put("gender", row.gender?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: JsonNull)
            put("marital_status", row.maritalStatus?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: JsonNull)
            put("dependents_count", row.dependentsCount?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: JsonNull)
            put("occupation", row.occupation?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: JsonNull)
        }) { filter { eq("id", userId) } }
    }

    /** FinancialHealthView: nombre, ingreso variable y metas de corto plazo. */
    suspend fun fetchHealthBits(userId: String): ProfileHealthBits? =
        db.from(TABLE).select(Columns.raw(ProfileHealthBits.COLUMNS)) {
            filter { eq("id", userId) }
            limit(1)
        }.decodeList<ProfileHealthBits>().firstOrNull()

    @Serializable
    private data class ConsentRow(@SerialName("dgi_scan_consent_at") val dgiScanConsentAt: Timestamp? = null)

    /** DgiReceiptsViewModel: ya acepto que se consulte la DGI con sus facturas (false si falla). */
    suspend fun hasDgiScanConsent(userId: String): Boolean = runCatching {
        db.from(TABLE).select(Columns.list("dgi_scan_consent_at")) {
            filter { eq("id", userId) }
            single()
        }.decodeAs<ConsentRow>().dgiScanConsentAt != null
    }.getOrDefault(false)

    suspend fun giveDgiScanConsent(userId: String, now: Instant = Instant.now()) {
        db.from(TABLE).update(buildJsonObject { put("dgi_scan_consent_at", filterDate(now)) }) {
            filter { eq("id", userId) }
        }
    }

    /** RPC `get_entitlement_status`: el acceso efectivo (su propia suscripcion). */
    suspend fun fetchEntitlement(): EntitlementRow? =
        db.postgrest.rpc("get_entitlement_status").decodeList<EntitlementRow>().firstOrNull()

    /**
     * Elimina la cuenta (Edge Function `delete-account`, borra auth.users del
     * lado del servidor). Cerrar sesion despues lo hace `AuthRepository.signOut`.
     */
    suspend fun deleteAccount(userId: String) {
        invokeFunction("delete-account", buildJsonObject { put("userId", userId.uppercase()) })
    }
}
