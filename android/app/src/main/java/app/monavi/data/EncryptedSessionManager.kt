package app.monavi.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.SettingsSessionManager
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * La sesión (tokens de acceso) se guarda cifrada con una llave AES del
 * almacén seguro del teléfono (Android Keystore), como el Llavero en iOS.
 * La llave nunca sale del Keystore: copiar el archivo no sirve en otro equipo.
 *
 * La primera vez pasa la sesión que estaba guardada sin cifrar (versiones
 * anteriores) y borra la copia vieja, así nadie tiene que volver a entrar.
 */
class EncryptedSessionManager(context: Context) : SessionManager {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val legacy by lazy { runCatching { SettingsSessionManager() }.getOrNull() }

    override suspend fun saveSession(session: UserSession) = withContext(Dispatchers.IO) {
        val saved = runCatching {
            val plain = json.encodeToString(UserSession.serializer(), session).toByteArray(Charsets.UTF_8)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val sealed = cipher.iv + cipher.doFinal(plain)
            prefs.edit().putString(KEY, Base64.encodeToString(sealed, Base64.NO_WRAP)).commit()
        }.getOrDefault(false)
        if (saved) {
            runCatching { legacy?.deleteSession() }
        } else {
            // Keystore con fallas (pasa en pocos equipos): se guarda como antes para no sacar a nadie.
            legacy?.saveSession(session)
        }
        Unit
    }

    override suspend fun loadSession(): UserSession? = withContext(Dispatchers.IO) {
        val stored = prefs.getString(KEY, null)
        if (stored != null) {
            return@withContext runCatching {
                val sealed = Base64.decode(stored, Base64.NO_WRAP)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV_SIZE))
                val plain = cipher.doFinal(sealed, IV_SIZE, sealed.size - IV_SIZE)
                json.decodeFromString(UserSession.serializer(), plain.toString(Charsets.UTF_8))
            }.getOrElse {
                // Llave perdida o dato dañado: se borra y se vuelve a iniciar sesión.
                prefs.edit().remove(KEY).commit()
                null
            }
        }
        // Sesión de una versión anterior (sin cifrar): se pasa al formato cifrado.
        val old = legacy?.let { runCatching { it.loadSession() }.getOrNull() } ?: return@withContext null
        runCatching { saveSession(old) }
        old
    }

    override suspend fun deleteSession() = withContext(Dispatchers.IO) {
        prefs.edit().remove(KEY).commit()
        runCatching { legacy?.deleteSession() }
        Unit
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "monavi_session_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val PREFS = "monavi_session"
        const val KEY = "session"
    }
}
