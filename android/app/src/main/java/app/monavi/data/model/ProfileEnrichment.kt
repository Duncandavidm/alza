package app.monavi.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Port de MonAvi/Core/Models/ProfileEnrichment.swift

/** Campos del panorama personal del onboarding (0011). */
@Serializable
enum class MaritalStatus(val raw: String) {
    @SerialName("soltero") SOLTERO("soltero"),
    @SerialName("casado") CASADO("casado"),
    @SerialName("union_libre") UNION_LIBRE("union_libre"),
    @SerialName("divorciado") DIVORCIADO("divorciado"),
    @SerialName("viudo") VIUDO("viudo");

    val id: String get() = raw

    val displayName: String
        get() = when (this) {
            SOLTERO -> "Soltero/a"
            CASADO -> "Casado/a"
            UNION_LIBRE -> "Union libre"
            DIVORCIADO -> "Divorciado/a"
            VIUDO -> "Viudo/a"
        }

    companion object {
        fun fromRaw(raw: String?): MaritalStatus? = entries.firstOrNull { it.raw == raw }
    }
}

@Serializable
enum class RiskTolerance(val raw: String) {
    @SerialName("bajo") BAJO("bajo"),
    @SerialName("medio") MEDIO("medio"),
    @SerialName("alto") ALTO("alto");

    val id: String get() = raw

    val displayName: String
        get() = when (this) {
            BAJO -> "Baja — prefiero seguridad"
            MEDIO -> "Media — un balance"
            ALTO -> "Alta — busco crecimiento"
        }

    companion object {
        fun fromRaw(raw: String?): RiskTolerance? = entries.firstOrNull { it.raw == raw }
    }
}

/** Genero (opcional) del perfil, columna `profiles.gender` (0031). null = no respondio. */
@Serializable
enum class ProfileGender(val raw: String) {
    @SerialName("femenino") FEMENINO("femenino"),
    @SerialName("masculino") MASCULINO("masculino"),
    @SerialName("otro") OTRO("otro"),
    @SerialName("prefiero_no_decir") PREFIERO_NO_DECIR("prefiero_no_decir");

    val id: String get() = raw

    val displayName: String
        get() = when (this) {
            FEMENINO -> "Femenino"
            MASCULINO -> "Masculino"
            OTRO -> "Otro"
            PREFIERO_NO_DECIR -> "Prefiero no decir"
        }

    companion object {
        fun fromRaw(raw: String?): ProfileGender? = entries.firstOrNull { it.raw == raw }
    }
}
