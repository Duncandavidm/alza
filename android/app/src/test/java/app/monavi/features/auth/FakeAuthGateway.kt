package app.monavi.features.auth

/** AuthGateway en memoria para las pruebas: anota las llamadas y falla a pedido. */
class FakeAuthGateway : AuthGateway {
    val calls = mutableListOf<String>()
    var signInError: Throwable? = null
    var signUpReturnsSession = true
    var resetError: Throwable? = null
    var verifyRecoveryError: Throwable? = null
    var updatePasswordError: Throwable? = null
    var mfaRequired = false
    var factorId: String? = "factor-1"
    var verifyMfaError: Throwable? = null
    var email: String? = "ana@correo.com"

    override suspend fun signIn(email: String, password: String) {
        calls += "signIn:$email"
        signInError?.let { throw it }
    }

    override suspend fun signUp(email: String, password: String, language: String): Boolean {
        calls += "signUp:$email:$language"
        return signUpReturnsSession
    }

    override suspend fun resetPasswordForEmail(email: String) {
        calls += "reset:$email"
        resetError?.let { throw it }
    }

    override suspend fun verifyRecoveryCode(email: String, code: String) {
        calls += "verifyRecovery:$email:$code"
        verifyRecoveryError?.let { throw it }
    }

    override suspend fun updatePassword(newPassword: String) {
        calls += "updatePassword"
        updatePasswordError?.let { throw it }
    }

    override suspend fun signOutLocal() {
        calls += "signOutLocal"
    }

    override suspend fun isMfaChallengeRequired(): Boolean = mfaRequired

    override suspend fun firstVerifiedFactorId(): String? = factorId

    override suspend fun verifyMfa(factorId: String, code: String) {
        calls += "verifyMfa:$factorId:$code"
        verifyMfaError?.let { throw it }
    }

    override fun currentEmail(): String? = email

    override suspend fun sendEmailCode(email: String) {
        calls += "sendEmailCode:$email"
    }

    override suspend fun verifyEmailCode(email: String, code: String) {
        calls += "verifyEmailCode:$email:$code"
    }
}
