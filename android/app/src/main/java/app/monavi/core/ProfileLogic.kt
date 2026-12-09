package app.monavi.core

// Port de la logica pura de ProfileSettingsViewModel
// (MonAvi/Features/Settings/ProfileSettingsView.swift).

class ProfileAgeError : IllegalArgumentException("ProfileAgeError.invalid")
class ProfilePhoneError : IllegalArgumentException("ProfilePhoneError.invalid")

object ProfileSettingsLogic {
    /** Lo que acepta el CHECK de la base para `profiles.phone`. */
    private val PHONE_PATTERN = Regex("^\\+?[0-9 ()-]{7,20}$")

    /** Edades del selector. */
    val AGE_RANGE: IntRange = 18..99

    /** Edad escrita -> 1...120, null si quedo vacia; `failure` si no es valida. */
    fun parseAge(text: String): Result<Int?> {
        val trimmed = text.trimSwift()
        if (trimmed.isEmpty()) return Result.success(null)
        val age = trimmed.toIntOrNull()
        if (age == null || age !in 1..120) return Result.failure(ProfileAgeError())
        return Result.success(age)
    }

    /** Telefono limpio (sin espacios a los lados) o null si quedo vacio. */
    fun parsePhone(text: String): Result<String?> {
        val trimmed = text.trimSwift()
        if (trimmed.isEmpty()) return Result.success(null)
        if (!PHONE_PATTERN.containsMatchIn(trimmed)) return Result.failure(ProfilePhoneError())
        return Result.success(trimmed)
    }

    /** Texto vacio -> null (para mandar `null` y no ""). */
    fun cleanedText(text: String): String? = text.trimSwift().ifEmpty { null }

    /** Error en linea bajo el telefono, o null si esta bien (o vacio). */
    fun phoneError(phone: String): String? =
        if (parsePhone(phone).isSuccess) null
        else L("Escribe un teléfono válido: de 7 a 20 dígitos; puede llevar +, espacios, guiones o paréntesis.")
}
