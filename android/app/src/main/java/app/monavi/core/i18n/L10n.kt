package app.monavi.core.i18n

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.ConcurrentHashMap

/**
 * Textos en el idioma elegido (equivalente a `String(localized:)` /
 * `Text("…")` de iOS). Igual que en iOS, la llave ES el texto en español y
 * la tabla da el inglés: `tr("Guardar")` -> "Save".
 *
 * Los valores con datos usan los marcadores de iOS (`%@` para texto,
 * `%lld` / `%d` para enteros, `%1$@` con posición):
 * `tr("+%lld de cashback", puntos)`. Así las llaves son idénticas a las del
 * catálogo de iOS y se reutilizan sus traducciones (assets/i18n/en.json,
 * generado por scripts/xcstrings_to_android.py). Lo que solo existe en
 * Android va en assets/i18n/en-android.json.
 */
object L10n {
    @Volatile private var english: Map<String, String> = emptyMap()
    private val missing = ConcurrentHashMap.newKeySet<String>()

    /** Carga las tablas de inglés (contenido de los .json de assets/i18n). */
    fun installEnglish(vararg jsonTables: String) {
        val merged = HashMap<String, String>()
        for (text in jsonTables) {
            val obj = Json.parseToJsonElement(text) as? JsonObject ?: continue
            for ((key, value) in obj) merged[key] = value.jsonPrimitive.content
        }
        english = merged
    }

    fun hasEnglish(key: String): Boolean = english.containsKey(key)

    /** Llaves pedidas en inglés que no tienen traducción (para revisar en debug). */
    val missingKeys: Set<String> get() = missing.toSet()

    fun lookup(key: String, language: AppLanguage = AppLanguage.current): String {
        if (language == AppLanguage.SPANISH) return key
        return english[key] ?: key.also { missing += it }
    }

    /**
     * Rellena `%@`, `%lld`, `%ld`, `%d` y `%n$@` / `%n$lld` con los datos, en
     * orden. `%%` es un "%" solo cuando hay datos (como en iOS); sin datos el
     * texto se deja tal cual.
     */
    fun format(template: String, args: Array<out Any?>): String {
        if (args.isEmpty()) return template
        val out = StringBuilder(template.length + 16)
        var next = 0
        var i = 0
        while (i < template.length) {
            val c = template[i]
            if (c != '%' || i + 1 >= template.length) { out.append(c); i++; continue }
            if (template[i + 1] == '%') { out.append('%'); i += 2; continue }
            var j = i + 1
            var position: Int? = null
            val digitsStart = j
            while (j < template.length && template[j].isDigit()) j++
            if (j > digitsStart && j < template.length && template[j] == '$') {
                position = template.substring(digitsStart, j).toInt() - 1
                j++
            } else {
                j = i + 1
            }
            val spec = when {
                template.startsWith("@", j) -> 1
                template.startsWith("lld", j) -> 3
                template.startsWith("ld", j) -> 2
                template.startsWith("d", j) -> 1
                else -> 0
            }
            if (spec == 0) { out.append(c); i++; continue }
            val index = position ?: next++
            out.append(args.getOrNull(index).asText())
            i = j + spec
        }
        return out.toString()
    }

    private fun Any?.asText(): String = when (this) {
        null -> ""
        is Double -> if (this % 1.0 == 0.0) toLong().toString() else toString()
        is Float -> if (this % 1f == 0f) toLong().toString() else toString()
        else -> toString()
    }

    /** Solo para pruebas. */
    fun resetForTests() { english = emptyMap(); missing.clear() }
}

/** Texto en el idioma de la app. La llave es el texto en español (como en iOS). */
fun tr(key: String, vararg args: Any?): String = L10n.format(L10n.lookup(key), args)
