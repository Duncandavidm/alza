package app.monavi.features.auth

import app.monavi.data.repo.AuthRepository
import app.monavi.data.repo.EmailVerificationRepository

/**
 * Las llamadas de Auth que usan las pantallas de este paquete (iOS las hace
 * directo con `supabase.auth` / `MFAService`). Interfaz para poder probar los
 * view models sin red; la real delega en `data/repo`.
 */
interface AuthGateway {
    suspend fun signIn(email: String, password: String)

    /** true si signUp ya trajo la sesión ("Confirm email" apagado). */
    suspend fun signUp(email: String, password: String, language: String): Boolean
    suspend fun resetPasswordForEmail(email: String)
    suspend fun verifyRecoveryCode(email: String, code: String)
    suspend fun updatePassword(newPassword: String)
    suspend fun signOutLocal()
    suspend fun isMfaChallengeRequired(): Boolean

    /** Id del primer factor TOTP verificado (null si no hay). */
    suspend fun firstVerifiedFactorId(): String?
    suspend fun verifyMfa(factorId: String, code: String)

    fun currentEmail(): String?
    suspend fun sendEmailCode(email: String)

    /** Lanza [app.monavi.data.repo.EmailNotMarkedException] si el servidor no lo marcó. */
    suspend fun verifyEmailCode(email: String, code: String)
}

object SupabaseAuthGateway : AuthGateway {
    override suspend fun signIn(email: String, password: String) = AuthRepository.signIn(email, password)
    override suspend fun signUp(email: String, password: String, language: String) =
        AuthRepository.signUp(email, password, language)
    override suspend fun resetPasswordForEmail(email: String) = AuthRepository.resetPasswordForEmail(email)
    override suspend fun verifyRecoveryCode(email: String, code: String) = AuthRepository.verifyRecoveryCode(email, code)
    override suspend fun updatePassword(newPassword: String) = AuthRepository.updatePassword(newPassword)
    override suspend fun signOutLocal() = AuthRepository.signOutLocal()
    override suspend fun isMfaChallengeRequired() = AuthRepository.isMfaChallengeRequired()
    override suspend fun firstVerifiedFactorId(): String? = AuthRepository.listVerifiedFactors().firstOrNull()?.id
    override suspend fun verifyMfa(factorId: String, code: String) = AuthRepository.verifyMfa(factorId, code)
    override fun currentEmail(): String? = EmailVerificationRepository.currentEmail()
    override suspend fun sendEmailCode(email: String) = EmailVerificationRepository.sendCode(email)
    override suspend fun verifyEmailCode(email: String, code: String) = EmailVerificationRepository.verify(email, code)
}
