package app.monavi.system.widgets

import android.content.Context
import android.content.res.XmlResourceParser
import androidx.glance.GlanceId
import androidx.glance.action.actionParametersOf
import androidx.test.core.app.ApplicationProvider
import app.monavi.MainActivity
import app.monavi.R
import app.monavi.core.MonAviCalendar
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.system.shortcuts.QuickAddTileService
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.Instant

// Prueba de humo en Robolectric: el updater escribe el snapshot que leen los widgets, el ojo,
// el mosaico de Ajustes rápidos y los atajos del icono apuntan a los enlaces monavi://.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WidgetPlatformTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val calendar = MonAviCalendar(zone = MonAviCalendar.PANAMA_ZONE, firstWeekday = 1)
    private val now = calendar.date(2026, 12, 9, 15)
    private val originalFetch = MonAviWidgets.fetchMonth
    private val originalUser = MonAviWidgets.currentUserId

    @Before fun setUp() = WidgetSnapshotStore.from(context).clear()

    @After fun tearDown() {
        MonAviWidgets.fetchMonth = originalFetch
        MonAviWidgets.currentUserId = originalUser
        WidgetSnapshotStore.from(context).clear()
    }

    private fun tx(id: String, amount: String, at: Instant = now) =
        FinanceTransaction(
            id, "u1", "a", BigDecimal(amount),
            if (amount.startsWith("-")) MovementType.GASTO else MovementType.INGRESO,
            "Comida", null, emptyList(), occurredAt = at, createdAt = at,
        )

    @Test fun refreshDayWritesTheSnapshotFromTheMonthTransactions() = runTest {
        var since: Instant? = null
        MonAviWidgets.fetchMonth = { _, from -> since = from; listOf(tx("1", "-12.50"), tx("2", "800")) }
        MonAviWidgets.currentUserId = { "u1" }

        MonAviWidgets.refreshDayNow(context, "u1", now, calendar)

        assertEquals(calendar.startOfMonth(now), since)
        val snapshot = WidgetSnapshotStore.from(context).loadDay()!!
        assertEquals(12.5, snapshot.todaySpent, 0.0)
        assertEquals(787.5, snapshot.monthLeft!!, 0.0)
        assertEquals(2, snapshot.recent.size)
    }

    @Test fun refreshDayDoesNotWriteWhenTheSessionChangedOrFetchFails() = runTest {
        MonAviWidgets.fetchMonth = { _, _ -> listOf(tx("1", "-1")) }
        MonAviWidgets.currentUserId = { null }
        MonAviWidgets.refreshDayNow(context, "u1", now, calendar)
        assertNull(WidgetSnapshotStore.from(context).loadDay())

        MonAviWidgets.currentUserId = { "u1" }
        MonAviWidgets.fetchMonth = { _, _ -> error("sin red") }
        MonAviWidgets.refreshDayNow(context, "u1", now, calendar)
        assertNull(WidgetSnapshotStore.from(context).loadDay())
    }

    @Test fun eyeButtonTogglesHiddenAmounts() = runTest {
        val id = object : GlanceId {}
        ToggleWidgetAmountsAction().onAction(context, id, actionParametersOf())
        assertTrue(WidgetSnapshotStore.from(context).hideAmounts)
        ToggleWidgetAmountsAction().onAction(context, id, actionParametersOf())
        assertFalse(WidgetSnapshotStore.from(context).hideAmounts)
    }

    @Test fun quickSettingsTileOpensQuickAdd() {
        val intent = QuickAddTileService.quickAddIntent(context)
        assertEquals("monavi://add", intent.dataString)
        assertEquals(MainActivity::class.java.name, intent.component?.className)
    }

    @Test fun launcherShortcutsOpenTheMonaviLinks() {
        val parser = context.resources.getXml(R.xml.shortcuts)
        val links = mutableListOf<String>()
        while (parser.next() != XmlResourceParser.END_DOCUMENT) {
            if (parser.eventType == XmlResourceParser.START_TAG && parser.name == "intent") {
                links += parser.getAttributeValue("http://schemas.android.com/apk/res/android", "data")
                assertEquals(MainActivity::class.java.name, parser.getAttributeValue("http://schemas.android.com/apk/res/android", "targetClass"))
            }
        }
        assertEquals(listOf("monavi://add", "monavi://voice", "monavi://scan"), links)
    }
}
