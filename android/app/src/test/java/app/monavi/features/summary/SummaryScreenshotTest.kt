package app.monavi.features.summary

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import app.monavi.core.summary.SummaryKind
import app.monavi.core.summary.SummaryPeriod
import app.monavi.ui.main.MainShell
import app.monavi.ui.theme.MonAviTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.TimeZone

/** Capturas del Resumen (grupo C) → android/screenshots-c/. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class SummaryScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File =
        System.getProperty("roborazzi.output.dir")?.let { File(it).parentFile?.resolve("screenshots-c") } ?: File("../screenshots-c")

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        TimeZone.setDefault(TimeZone.getTimeZone(GroupCFixtures.zone))
        compose.mainClock.autoAdvance = false
        compose.setContent { MonAviTheme(darkTheme = dark) { MainShell(selected = 1, onSelect = {}) { content() } } }
        compose.mainClock.advanceTimeBy(600)
        compose.onRoot().captureRoboImage(File(outDir, "$name.png").path)
    }

    private fun snapshot(kind: SummaryKind = SummaryKind.EXPENSES, empty: Boolean = false) =
        GroupCFixtures.calculator.snapshot(
            if (empty) emptyList() else GroupCFixtures.transactions, kind, SummaryPeriod.MONTH, 0, null,
        )

    @Composable
    private fun content(
        selection: SummarySelection,
        kind: SummaryKind = SummaryKind.EXPENSES,
        empty: Boolean = false,
    ) = SummaryContent(
        snapshot = snapshot(kind, empty),
        isLoading = false,
        kind = kind,
        period = SummaryPeriod.MONTH,
        accountId = null,
        accounts = GroupCFixtures.accounts,
        canGoForward = false,
        selection = selection,
        onSelectionChange = {},
        calculator = GroupCFixtures.calculator,
    )

    @Test fun summaryDonut() = shot("summary_donut") { content(SummarySelection()) }

    @Test fun summaryDonutSelected() = shot("summary_donut_selected") {
        content(SummarySelection(selectedCategoryKey = "Supermercado"))
    }

    @Test fun summaryBars() = shot("summary_bars") { content(SummarySelection(mode = SummaryChartMode.BARS)) }

    @Test fun summaryBarsPinned() = shot("summary_bars_pinned") {
        val label = snapshot().buckets[6].label
        content(SummarySelection(mode = SummaryChartMode.BARS, pinnedBucketLabel = label))
    }

    @Test fun summaryIncome() = shot("summary_income") { content(SummarySelection(), kind = SummaryKind.INCOME) }

    @Test fun summaryEmpty() = shot("summary_empty") { content(SummarySelection(), empty = true) }

    @Test fun summaryDark() = shot("summary_dark", dark = true) { content(SummarySelection()) }
}
