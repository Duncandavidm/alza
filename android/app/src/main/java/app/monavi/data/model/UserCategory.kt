package app.monavi.data.model

import app.monavi.core.i18n.tr
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Port de los tipos de MonAvi/Core/Supabase/UserCategoriesRepository.swift

/** Para que movimientos se ofrece una categoria propia. */
@Serializable
enum class UserCategoryKind(val raw: String) {
    @SerialName("gasto") GASTO("gasto"),
    @SerialName("ingreso") INGRESO("ingreso"),
    @SerialName("ambos") AMBOS("ambos");

    val id: String get() = raw

    val displayName: String
        get() = when (this) {
            GASTO -> tr("Gasto")
            INGRESO -> tr("Ingreso")
            AMBOS -> tr("Ambos")
        }

    /** Si se ofrece al anotar una entrada (true) o una salida (false). */
    fun applies(isInflow: Boolean): Boolean = when (this) {
        AMBOS -> true
        INGRESO -> isInflow
        GASTO -> !isInflow
    }
}

/**
 * Categoria creada por el usuario (`user_categories`). Los movimientos
 * guardan solo el nombre. Emoji en null -> "🏷️"; un `kind` desconocido -> gasto.
 */
@Serializable
data class UserCategory(
    val id: String,
    @SerialName("user_id") val userId: String? = null,
    val name: String,
    val emoji: String = "🏷️",
    val kind: UserCategoryKind = UserCategoryKind.GASTO,
    @SerialName("created_at") val createdAt: Timestamp? = null,
)

/** `user_id` lo pone la base (default auth.uid()). */
@Serializable
data class UserCategoryFields(val name: String, val emoji: String, val kind: String)
