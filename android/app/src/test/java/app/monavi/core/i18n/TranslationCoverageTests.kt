package app.monavi.core.i18n

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Cada `tr("…")` con texto fijo en el código debe tener su inglés en
 * assets/i18n/en.json (de iOS) o en-android.json (solo Android), y cada
 * traducción debe tener los mismos datos (%@, %lld) que su llave.
 */
class TranslationCoverageTests {
    private val assets = File("src/main/assets/i18n")
    private fun table(name: String): Map<String, String> =
        Json.parseToJsonElement(File(assets, name).readText()).jsonObject.mapValues { it.value.jsonPrimitive.content }

    private val english by lazy {
        assets.listFiles { f -> f.extension == "json" }!!.sortedBy { it.name }.fold(emptyMap<String, String>()) { acc, f -> acc + table(f.name) }
    }

    /** Llaves literales de tr("…") (con escapes de Kotlin resueltos). */
    private fun literalKeys(): Map<String, String> {
        val call = Regex("""\b(?:tr|L)\(\s*"((?:[^"\\$]|\\.|\$(?![{a-zA-Z_]))*)"""")
        val found = HashMap<String, String>()
        File("src/main/java").walkTopDown().filter { it.extension == "kt" }.forEach { file ->
            for (m in call.findAll(file.readText())) {
                val key = m.groupValues[1]
                    .replace("\\n", "\n").replace("\\t", "\t").replace("\\\"", "\"")
                    .replace("\\$", "$").replace("\\\\", "\\")
                found.putIfAbsent(key, file.name)
            }
        }
        return found
    }

    @Test fun everyLiteralKeyHasEnglish() {
        val missing = literalKeys().filterKeys { it !in english }
        assertTrue(
            "Sin inglés (agrégalos a assets/i18n/en-android.json):\n" +
                missing.entries.sortedBy { it.value }.joinToString("\n") { "${it.value}: ${it.key}" },
            missing.isEmpty(),
        )
    }

    @Test fun placeholdersMatch() {
        val spec = Regex("""%(\d+\$)?(@|lld|ld|d)""")
        fun count(s: String) = spec.findAll(s).count()
        val bad = english.filter { (k, v) -> count(k) != count(v) }
        assertTrue("Datos distintos entre llave y traducción:\n" + bad.keys.joinToString("\n"), bad.isEmpty())
    }
}
