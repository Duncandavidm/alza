package app.monavi

import android.app.Application
import app.monavi.core.i18n.AppLanguage
import app.monavi.core.i18n.L10n
import app.monavi.data.Backend
import app.monavi.data.repo.TransactionsRepository
import app.monavi.features.dashboard.DashboardStores
import app.monavi.features.dashboard.SavingsAutomationCenter
import app.monavi.system.widgets.MonAviWidgets
import app.monavi.system.device.DeviceIdentity
import app.monavi.system.reminders.ReminderSystem
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

class MonAviApp : Application() {
    /** Vive lo que la app: «Págate primero» y el redondeo terminan aunque se cierre la hoja. */
    private val appScope = MainScope()

    override fun onCreate() {
        super.onCreate()
        // UserDefaults de iOS (y el App Group: país, pedidos de escanear) para core y todas las
        // pantallas: el archivo único de SharedPreferences "monavi", desde el arranque.
        DashboardStores.install(this)
        // Idioma: las tablas de inglés (assets/i18n/*.json) y lo elegido en Ajustes (o el del teléfono).
        L10n.installEnglish(*assets.list("i18n").orEmpty().filter { it.endsWith(".json") }.sorted()
            .map { name -> assets.open("i18n/$name").bufferedReader().use { it.readText() } }.toTypedArray())
        AppLanguage.restore()
        // Widgets ("Tu día", Presupuestos): la app les escribe el snapshot (DayWidgetUpdater de iOS).
        MonAviWidgets.install(this)
        // Id estable del teléfono para register_device (DeviceIdentity de iOS).
        DeviceIdentity.install(this)
        // «Págate primero» y «Redondeo» después de cada movimiento nuevo, venga de donde venga
        // (iOS lo hace en TransactionsRepository.add).
        TransactionsRepository.onAdded = { created ->
            appScope.launch { SavingsAutomationCenter.shared.didAdd(created, appScope) }
        }
        // Crea el cliente al arrancar para recuperar la sesión guardada (cifrada en el Keystore).
        Backend.install(this)
        Backend.client
        // Avisos locales (recordatorios): motor de alarmas, ganchos y reprogramar al iniciar sesión.
        // Después de `onAdded` de arriba: lo encadena, no lo reemplaza.
        ReminderSystem.install(this)
    }
}
