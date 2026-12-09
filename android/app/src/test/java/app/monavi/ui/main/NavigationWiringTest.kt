package app.monavi.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Los destinos que conectan los grupos abren las pantallas reales, no el marcador «Próximamente».
 * Las pantallas reales necesitan Supabase (no se pueden pintar en Robolectric), así que se revisa
 * el código: los objetos `*Destinations` y el resto de la app ya no usan `ComingSoonScreen`, salvo
 * Ajustes > Movimientos del banco (alertas del banco, etapa 3).
 */
class NavigationWiringTest {

    private val sources = File("src/main/java/app/monavi")

    private fun file(path: String) = File(sources, path).also { assertTrue("No existe $it", it.exists()) }

    /** El texto de `class Name(` hasta su `)` de cierre en la primera columna. */
    private fun classBody(path: String, name: String): String {
        val text = file(path).readText()
        val start = text.indexOf("class $name(")
        assertTrue("No se encontró $name en $path", start >= 0)
        val end = text.indexOf("\n)", start)
        return text.substring(start, end)
    }

    private val destinationClasses = mapOf(
        "DashboardDestinations" to "features/dashboard/DashboardDestinations.kt",
        "SettingsDestinations" to "features/settings/SettingsScreen.kt",
        "SummaryDestinations" to "features/summary/SummaryScreen.kt",
        "BudgetsDestinations" to "features/budgets/BudgetsScreen.kt",
        "RewardsDestinations" to "features/rewards/RewardsEntries.kt",
        "DgiDestinations" to "features/dgi/DgiScreens.kt",
    )

    @Test
    fun destinationsDefaultToRealScreens() {
        val placeholders = destinationClasses.flatMap { (name, path) ->
            classBody(path, name).lines()
                .filter { "ComingSoonScreen(" in it || "SheetPlaceholder(" in it }
                .map { "$name: ${it.trim().substringBefore(":").removePrefix("val ")}" }
        }
        assertEquals(listOf("SettingsDestinations: bankAlerts"), placeholders)
    }

    @Test
    fun noOtherComingSoonScreensInTheApp() {
        val uses = sources.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { f -> f.readLines().filter { "ComingSoonScreen(" in it && "fun ComingSoonScreen" !in it }.map { f.name } }
            .toList()
        // La única que queda es Movimientos del banco en Ajustes.
        assertEquals(listOf("SettingsScreen.kt"), uses)
    }

    @Test
    fun appWideHostsAreMountedOnceInMainScreen() {
        val main = file("ui/main/MainScreen.kt").readText()
        assertEquals(1, Regex("""\bAppOverlays \{""").findAll(main).count())
        assertEquals(1, Regex("""\bAIConsentHost\(\)""").findAll(main).count())
        assertTrue("MainScreen debe marcar el permiso de IA como montado", "LocalAIConsentHostMounted provides true" in main)
    }
}
