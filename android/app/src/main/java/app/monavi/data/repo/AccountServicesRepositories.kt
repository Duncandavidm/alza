package app.monavi.data.repo

import app.monavi.data.model.IncomeDocumentKind
import app.monavi.data.model.IncomeStatus
import app.monavi.data.model.MonAviJson
import app.monavi.data.model.parseLooseBool
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.mfa.AuthenticatorAssuranceLevel
import io.github.jan.supabase.auth.mfa.FactorType
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.OTP
import io.github.jan.supabase.auth.user.UserMfaFactor
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

/**
 * Core/StorageUploadService.swift y Core/LogoUploadService.swift: en la
 * base solo se guarda el PATH, nunca los bytes ni una URL firmada.
 */
object StorageRepository {
    suspend fun upload(bucket: String, path: String, data: ByteArray, contentType: String) {
        db.storage.from(bucket).upload(path, data) {
            upsert = true
            this.contentType = ContentType.parse(contentType)
        }
    }

    fun publicUrl(bucket: String, path: String): String? = runCatching { db.storage.from(bucket).publicUrl(path) }.getOrNull()

    suspend fun delete(bucket: String, path: String) {
        db.storage.from(bucket).delete(listOf(path))
    }

    // ---- LogoUploadService: bucket publico "business-logos", una carpeta por usuario.
    private const val LOGO_BUCKET = "business-logos"

    /** Sube el logo del negocio y devuelve el path guardado. (`uuidString` de iOS va en mayusculas.) */
    suspend fun uploadLogo(userId: String, imageData: ByteArray): String {
        val path = "${userId.uppercase()}/logo.jpg"
        upload(LOGO_BUCKET, path, imageData, "image/jpeg")
        return path
    }

    fun logoPublicUrl(path: String): String? = publicUrl(LOGO_BUCKET, path)
}

/** Core/IncomeVerification.swift: tope de ingresos y verificacion con documento (0100). */
object IncomeVerificationRepository {
    suspend fun status(): IncomeStatus = decodeOne(db.postgrest.rpc("my_income_status").data)

    /**
     * Sube el documento a `income-docs/<uid>/<uuid>.pdf|jpg` (sin
     * sobrescribir), crea la solicitud y pide la lectura automatica (si
     * esta falla, la revisa una persona: no se reporta error).
     */
    suspend fun submit(userId: String, data: ByteArray, isPdf: Boolean, kind: IncomeDocumentKind) {
        val path = "${userId.lowercase()}/${UUID.randomUUID().toString().lowercase()}.${if (isPdf) "pdf" else "jpg"}"
        db.storage.from("income-docs").upload(path, data) {
            upsert = false
            contentType = ContentType.parse(if (isPdf) "application/pdf" else "image/jpeg")
        }
        val result = db.postgrest.rpc("submit_income_verification", buildJsonObject {
            put("p_path", path)
            put("p_kind", kind.raw)
        })
        val verificationId = MonAviJson.decodeFromString<String>(result.data)
        runCatching {
            invokeFunction("read-income-document", buildJsonObject { put("verification_id", verificationId) })
        }
    }

    /** Revision de muchas cuentas en el mismo telefono (0100). Mejor esfuerzo. `deviceId` lo da quien llama. */
    suspend fun registerDevice(deviceId: String) {
        runCatching { db.postgrest.rpc("register_device", buildJsonObject { put("p_device_id", deviceId) }) }
    }
}

/** El servidor no confirmo la verificacion (EmailVerificationError.notMarked). */
class EmailNotMarkedException : Exception("notMarked")

/**
 * Features/Auth/EmailVerification.swift: verificar el correo con un codigo
 * de 6 digitos antes del primer canje.
 */
object EmailVerificationRepository {
    /** Texto con el que `redeem_reward` / `use_benefit` rechazan si falta verificar el correo. */
    const val VERIFICATION_REQUIRED_MESSAGE = "Verifica tu correo para"

    fun isVerificationRequired(message: String): Boolean = containsFolded(message, VERIFICATION_REQUIRED_MESSAGE)

    /** Booleano de una RPC escalar (`true`/`false`, a veces entre comillas o con espacios). */
    fun parseBool(data: String): Boolean? = parseLooseBool(data.trim().trim('"'))

    fun currentEmail(): String? = db.auth.currentUserOrNull()?.email?.trim()?.takeIf { it.isNotEmpty() }

    /** Manda el codigo. No crea usuarios nuevos. */
    suspend fun sendCode(email: String) {
        db.auth.signInWith(OTP) {
            this.email = email
            createUser = false
        }
    }

    /** Verifica el codigo (renueva la sesion con amr = otp) y lo marca del lado del servidor. */
    suspend fun verify(email: String, code: String) {
        db.auth.verifyEmailOtp(type = OtpType.Email.EMAIL, email = email, token = code)
        val response = db.postgrest.rpc("mark_email_verified")
        if (parseBool(response.data) == false) throw EmailNotMarkedException()
    }

    suspend fun isVerified(userId: String): Boolean {
        val response = db.postgrest.rpc("email_is_verified", buildJsonObject { put("p_user_id", userId) })
        return parseBool(response.data) ?: false
    }
}

/**
 * Inicio de sesion y segundo paso: Features/Auth/AuthViewModel.swift,
 * PasswordResetSheet.swift, App/AppState.signOut y Core/MFAService.swift.
 * (Sign in with Apple no se porta: es solo de iOS.)
 */
object AuthRepository {
    suspend fun signIn(email: String, password: String) {
        db.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
    }

    /**
     * Crea la cuenta con el idioma en los datos del usuario (las plantillas
     * de correo lo usan). Devuelve true si ya hay sesion (sin confirmacion de correo).
     */
    suspend fun signUp(email: String, password: String, language: String = "es"): Boolean {
        db.auth.signUpWith(Email) {
            this.email = email
            this.password = password
            data = buildJsonObject { put("language", language) }
        }
        return db.auth.currentSessionOrNull() != null
    }

    /**
     * Cierra sesion en todos lados; si falla (p. ej. la cuenta ya no
     * existe), al menos en este dispositivo. Borrar el token de push va ANTES
     * (`PushTokenRepository.remove`).
     */
    suspend fun signOut() {
        runCatching { db.auth.signOut() }
        if (db.auth.currentSessionOrNull() != null) {
            runCatching { db.auth.signOut(SignOutScope.LOCAL) }
        }
    }

    suspend fun resetPasswordForEmail(email: String) {
        db.auth.resetPasswordForEmail(email)
    }

    /** Verificar el codigo de recuperacion crea la sesion. */
    suspend fun verifyRecoveryCode(email: String, code: String) {
        db.auth.verifyEmailOtp(type = OtpType.Email.RECOVERY, email = email, token = code)
    }

    suspend fun updatePassword(newPassword: String) {
        db.auth.updateUser { password = newPassword }
    }

    /** PasswordResetSheet: cerrar solo la sesion local. */
    suspend fun signOutLocal() {
        runCatching { db.auth.signOut(SignOutScope.LOCAL) }
    }

    // ---- Core/MFAService.swift

    data class EnrollResult(val factorId: String, val uri: String, val secret: String)

    suspend fun enrollTotp(): EnrollResult {
        val factor = db.auth.mfa.enroll(FactorType.TOTP) { issuer = "MonAvi" }
        return EnrollResult(factorId = factor.id, uri = factor.data.uri, secret = factor.data.secret)
    }

    suspend fun verifyMfa(factorId: String, code: String) {
        db.auth.mfa.createChallengeAndVerify(factorId = factorId, code = code)
    }

    suspend fun unenrollMfa(factorId: String) {
        db.auth.mfa.unenroll(factorId)
    }

    suspend fun listVerifiedFactors(): List<UserMfaFactor> =
        db.auth.mfa.retrieveFactorsForCurrentUser().filter { it.isVerified && it.factorType == "totp" }

    /** true si la sesion necesita (y todavia no completo) el segundo paso. */
    fun isMfaChallengeRequired(): Boolean = runCatching {
        val level = db.auth.mfa.getAuthenticatorAssuranceLevel()
        level.current != AuthenticatorAssuranceLevel.AAL2 && level.next == AuthenticatorAssuranceLevel.AAL2
    }.getOrDefault(false)
}

