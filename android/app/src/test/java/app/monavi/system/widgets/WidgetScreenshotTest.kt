package app.monavi.system.widgets

import android.app.Activity
import android.content.Context
import android.util.TypedValue
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import app.monavi.core.AppCountry
import app.monavi.core.InMemoryKeyValueStore
import app.monavi.core.MonAviStores
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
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
 * Prueba de humo de los widgets: Glance los compone a RemoteViews (lo mismo que recibe el
 * launcher), se inflan y se guardan las capturas en android/screenshots-ui/ para revisarlas a
 * mano. Si un modificador o una vista no se pudiera traducir, falla aquí y no en el teléfono.
 */
@OptIn(ExperimentalGlanceApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "xxhdpi", application = android.app.Application::class)
class WidgetScreenshotTest {
    private lateinit var activity: Activity
    private val context: Context get() = activity
    private val originalShared = MonAviStores.shared

    @Before fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        MonAviStores.shared = InMemoryKeyValueStore()
        AppCountry.current = AppCountry.PANAMA
        WidgetSnapshotStore.from(context).clear()
    }

    @After fun tearDown() {
        WidgetSnapshotStore.from(context).clear()
        MonAviStores.shared = originalShared
    }

    private fun shot(name: String, widget: GlanceAppWidget, size: DpSize) {
        val views = runBlocking { widget.compose(context, size = size) }
        val frame = FrameLayout(context)
        val view: View = views.apply(context, frame)
        fun px(dp: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, context.resources.displayMetrics).toInt()
        frame.addView(view, FrameLayout.LayoutParams(px(size.width.value), px(size.height.value)))
        activity.setContentView(frame, FrameLayout.LayoutParams(px(size.width.value), px(size.height.value)))
        assertTrue(view.isAttachedToWindow || frame.childCount == 1)
        val dir = File(System.getProperty("roborazzi.output.dir") ?: "../screenshots-ui")
        frame.captureRoboImage(File(dir, "$name.png").path)
    }

    private fun saveDay(hide: Boolean = false) {
        val store = WidgetSnapshotStore.from(context)
        store.saveDay(DayWidget.preview.copy(updatedAt = Instant.now().toEpochMilli()))
        store.hideAmounts = hide
    }

    @Test fun day_small() {
        saveDay()
        shot("widget_01_tu_dia_chico", DayWidget(), DayWidget.SMALL)
    }

    @Test fun day_medium() {
        saveDay()
        shot("widget_02_tu_dia_mediano", DayWidget(), DayWidget.MEDIUM)
    }

    @Test fun day_large_hidden_amounts() {
        saveDay(hide = true)
        shot("widget_03_tu_dia_grande_oculto", DayWidget(), DayWidget.LARGE)
    }

    @Test fun day_large() {
        saveDay()
        shot("widget_04_tu_dia_grande", DayWidget(), DayWidget.LARGE)
    }

    @Test fun day_empty() = shot("widget_05_tu_dia_vacio", DayWidget(), DayWidget.SMALL)

    @Test fun budgets_medium() {
        WidgetSnapshotStore.from(context).saveBudgets(BudgetWidget.preview)
        shot("widget_06_presupuestos_mediano", BudgetWidget(), BudgetWidget.MEDIUM)
    }

    @Test fun budgets_small() {
        WidgetSnapshotStore.from(context).saveBudgets(BudgetWidget.preview)
        shot("widget_07_presupuestos_chico", BudgetWidget(), BudgetWidget.SMALL)
    }

    @Test fun budgets_empty() = shot("widget_08_presupuestos_vacio", BudgetWidget(), BudgetWidget.MEDIUM)

    @Test fun invoice_scan() = shot("widget_09_escanear_factura", InvoiceScanWidget(), DayWidget.SMALL)

    // Launchers con celdas chicas (el mínimo de 2×2 / 4×2 que piden los XML de los widgets).

    @Test fun day_small_compact() {
        saveDay()
        shot("widget_10_tu_dia_chico_compacto", DayWidget(), DpSize(110.dp, 110.dp))
    }

    @Test fun day_medium_compact() {
        saveDay()
        shot("widget_11_tu_dia_mediano_compacto", DayWidget(), DpSize(250.dp, 110.dp))
    }

    @Test fun budgets_medium_compact() {
        WidgetSnapshotStore.from(context).saveBudgets(BudgetWidget.preview)
        shot("widget_12_presupuestos_mediano_compacto", BudgetWidget(), DpSize(250.dp, 110.dp))
    }

    @Test fun invoice_scan_compact() = shot("widget_13_escanear_factura_compacto", InvoiceScanWidget(), DpSize(110.dp, 110.dp))

    @Test @Config(qualifiers = "night-xxhdpi") fun day_large_dark() {
        saveDay()
        shot("widget_14_tu_dia_grande_oscuro", DayWidget(), DayWidget.LARGE)
    }
}
