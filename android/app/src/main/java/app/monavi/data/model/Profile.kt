package app.monavi.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Filas de `profiles` que lee iOS en distintos lugares (cada pantalla pide
// solo sus columnas). Fuentes: App/AppState.swift, Settings/ProfileSettingsView.swift,
// Insights/FinancialHealthView.swift, DgiReceipts/DgiReceiptsViewModel.swift,
// Onboarding/OnboardingViewModel.swift.

/** AppState.refreshOnboardingStatus: `onboarding_completed_at, country, language, primary_account_id`. */
@Serializable
data class ProfileStatusRow(
    @SerialName("onboarding_completed_at") val onboardingCompletedAt: Timestamp? = null,
    val country: String? = null,
    val language: String? = null,
    @SerialName("primary_account_id") val primaryAccountId: String? = null,
) {
    companion object {
        const val COLUMNS = "onboarding_completed_at, country, language, primary_account_id"
    }
}

/** ProfileSettingsView: datos personales que se editan en Ajustes > Perfil. */
@Serializable
data class ProfileSettingsRow(
    @SerialName("full_name") val fullName: String? = null,
    val phone: String? = null,
    val age: Int? = null,
    val gender: String? = null,
    @SerialName("marital_status") val maritalStatus: String? = null,
    @SerialName("dependents_count") val dependentsCount: Int? = null,
    val occupation: String? = null,
) {
    companion object {
        const val COLUMNS = "full_name, phone, age, gender, marital_status, dependents_count, occupation"
    }
}

/** FinancialHealthLoader: `full_name, has_variable_income, short_term_goals`. */
@Serializable
data class ProfileHealthBits(
    @SerialName("full_name") val fullName: String? = null,
    @SerialName("has_variable_income") val hasVariableIncome: Boolean? = null,
    @SerialName("short_term_goals") val shortTermGoals: List<String>? = null,
) {
    companion object {
        const val COLUMNS = "full_name, has_variable_income, short_term_goals"
    }
}

/**
 * Lo que guarda el onboarding al terminar (OnboardingViewModel). Los
 * opcionales en null NO viajan (Encodable sintetizado de iOS).
 */
@Serializable
data class OnboardingProfileUpdate(
    @SerialName("full_name") val fullName: String?,
    val country: String,
    @SerialName("has_variable_income") val hasVariableIncome: Boolean,
    @SerialName("variable_income_notes") val variableIncomeNotes: String?,
    val age: Int?,
    @SerialName("marital_status") val maritalStatus: String?,
    val gender: String?,
    @SerialName("dependents_count") val dependentsCount: Int?,
    val occupation: String?,
    @SerialName("risk_tolerance") val riskTolerance: String?,
    @SerialName("short_term_goals") val shortTermGoals: List<String>?,
    @SerialName("long_term_goals") val longTermGoals: List<String>?,
    /** `ISO8601DateFormatter().string(from: Date())` (sin fraccion). */
    @SerialName("onboarding_completed_at") val onboardingCompletedAt: String,
)

/** RPC `get_app_flags`: banderas del panel (por ahora, Colombia). */
@Serializable
data class AppFlags(@SerialName("colombia_enabled") val colombiaEnabled: Boolean? = null)
