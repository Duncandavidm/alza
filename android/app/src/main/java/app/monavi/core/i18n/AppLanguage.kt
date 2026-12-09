package app.monavi.core.i18n

import app.monavi.core.MonAviStores
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Idioma de la app (Shared/AppLanguage.swift de iOS): español o inglés. Lo
 * elige la persona en Ajustes > Idioma; si nunca eligió, sigue el idioma del
 * teléfono (inglés si el teléfono está en inglés, si no español).
 *
 * Hasta que la app llama a [restore] al arrancar, el idioma es español: así
 * la lógica pura y sus pruebas no cambian según el idioma de la computadora.
 */
enum class AppLanguage(val code: String) {
    SPANISH("es"),
    ENGLISH("en");

    /** Nombre en su propio idioma (así se reconoce aunque no entiendas el otro). */
    val nativeName: String
        get() = when (this) {
            SPANISH -> "Español"
            ENGLISH -> "English"
        }

    /** Fechas y números: es_US en español y en_US en inglés; montos siempre con "$". */
    val formattingLocale: Locale
        get() = when (this) {
            SPANISH -> Locale("es", "US")
            ENGLISH -> Locale.US
        }

    /** Reconocedores de voz a probar, en orden (speechLocales de iOS). */
    val speechLocales: List<String>
        get() = when (this) {
            SPANISH -> listOf("es-PA", "es-419", "es-MX", "es-US", "es-CO", "es-ES")
            ENGLISH -> listOf("en-US", "en-GB", "en-CA", "en-AU")
        }

    companion object {
        /** Misma llave que iOS guarda en el App Group. */
        const val STORE_KEY = "monavi.language"

        @Volatile private var chosen: AppLanguage? = null
        private val listeners = CopyOnWriteArrayList<(AppLanguage) -> Unit>()

        /** El idioma con que está corriendo la app. */
        val current: AppLanguage get() = chosen ?: SPANISH

        fun fromCode(code: String?): AppLanguage? = entries.firstOrNull { it.code == code?.lowercase()?.take(2) }

        /** Si nunca eligió: el del teléfono (inglés solo si el teléfono está en inglés). */
        fun deviceDefault(locale: Locale = Locale.getDefault()): AppLanguage =
            if (locale.language == "en") ENGLISH else SPANISH

        /** Al arrancar la app: lo guardado o, si no hay, el del teléfono. */
        fun restore(deviceLocale: Locale = Locale.getDefault()) {
            chosen = fromCode(MonAviStores.shared.getString(STORE_KEY)) ?: deviceDefault(deviceLocale)
        }

        /** Ajustes > Idioma: guarda la elección y avisa para redibujar la app completa. */
        fun choose(language: AppLanguage) {
            MonAviStores.shared.putString(STORE_KEY, language.code)
            val changed = chosen != language
            chosen = language
            if (changed) listeners.forEach { it(language) }
        }

        fun addListener(listener: (AppLanguage) -> Unit) { listeners += listener }
        fun removeListener(listener: (AppLanguage) -> Unit) { listeners -= listener }

        /** Solo para pruebas. */
        fun resetForTests() { chosen = null }
    }
}
