package app.monavi.play

import android.app.Activity
import android.util.TypedValue
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import app.monavi.core.AppCountry
import app.monavi.core.InMemoryKeyValueStore
import app.monavi.core.MonAviStores
import app.monavi.core.i18n.AppLanguage
import app.monavi.core.i18n.L10n
import app.monavi.system.widgets.BudgetWidget
import app.monavi.system.widgets.BudgetWidgetSnapshot
import app.monavi.system.widgets.DayWidget
import app.monavi.system.widgets.DayWidgetSnapshot
import app.monavi.system.widgets.InvoiceScanWidget
import app.monavi.system.widgets.WidgetSnapshotStore
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant

/**
 * Los widgets de la pantalla de inicio para la ficha de Google Play (español e inglés), con datos
 * ficticios. Quedan en android/screenshots-play/<idioma>/widget_*.png y android/play/componer_graficos.py los pone
 * sobre un fondo de inicio.
 */
@OptIn(ExperimentalGlanceApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "xxhdpi", application = android.app.Application::class)
class PlayStoreWidgetScreenshotTest {
    private lateinit var activity: Activity
    private val originalShared = MonAviStores.shared

    @Before fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        MonAviStores.shared = InMemoryKeyValueStore()
        AppCountry.current = AppCountry.PANAMA
        WidgetSnapshotStore.from(activity).clear()
    }

    @After fun tearDown() {
        WidgetSnapshotStore.from(activity).clear()
        AppLanguage.resetForTests()
        L10n.resetForTests()
        MonAviStores.shared = originalShared
    }

    private fun shot(name: String, lang: PlayLang, widget: GlanceAppWidget, size: DpSize) {
        val views = runBlocking { widget.compose(activity, size = size) }
        val frame = FrameLayout(activity)
        val view = views.apply(activity, frame)
        fun px(dp: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, activity.resources.displayMetrics).toInt()
        frame.addView(view, FrameLayout.LayoutParams(px(size.width.value), px(size.height.value)))
        activity.setContentView(frame, FrameLayout.LayoutParams(px(size.width.value), px(size.height.value)))
        frame.captureRoboImage(File(playOutputDir(lang), "$name.png").path)
        reportMissingKeys(name, lang)
    }

    private fun t(lang: PlayLang, es: String, en: String) = if (lang == PlayLang.EN) en else es

    private fun saveData(lang: PlayLang) {
        val store = WidgetSnapshotStore.from(activity)
        store.saveDay(
            DayWidgetSnapshot(
                todaySpent = 24.50, todayCount = 3, monthSpent = 612.40, monthLeft = 487.60,
                recent = listOf(
                    DayWidgetSnapshot.Recent("1", "Café La Esquina", "☕", 4.50, false),
                    DayWidgetSnapshot.Recent("2", t(lang, "Supermercado", "Groceries"), "🛒", 18.00, false),
                    DayWidgetSnapshot.Recent("3", t(lang, "Salario", "Salary"), "💰", 1100.0, true),
                    DayWidgetSnapshot.Recent("4", t(lang, "Gimnasio", "Gym"), "🏋️", 25.00, false),
                    DayWidgetSnapshot.Recent("5", t(lang, "Gasolina", "Gas"), "🚗", 30.0, false),
                ),
                updatedAt = Instant.now().toEpochMilli(),
            ),
        )
        // Las categorías van con su llave en español: el widget las traduce al pintar.
        store.saveBudgets(
            BudgetWidgetSnapshot(
                items = listOf(
                    BudgetWidgetSnapshot.Item("Comida", "🍔", "#00A585", 180.0, 250.0, 0.72),
                    BudgetWidgetSnapshot.Item("Transporte", "🚗", "#F4A07A", 52.0, 80.0, 0.65),
                    BudgetWidgetSnapshot.Item("Supermercado", "🛒", "#9AD1C5", 135.0, 300.0, 0.45),
                ),
                updatedAt = Instant.now().toEpochMilli(),
            ),
        )
    }

    private fun widgets(lang: PlayLang) {
        installPlayLanguage(lang)
        saveData(lang)
        shot("widget_dia_grande", lang, DayWidget(), DayWidget.LARGE)
        shot("widget_presupuestos", lang, BudgetWidget(), BudgetWidget.MEDIUM)
        shot("widget_dia_chico", lang, DayWidget(), DayWidget.SMALL)
        shot("widget_escanear", lang, InvoiceScanWidget(), DayWidget.SMALL)
    }

    @Test fun widgets_es() = widgets(PlayLang.ES)
    @Test fun widgets_en() = widgets(PlayLang.EN)
}
