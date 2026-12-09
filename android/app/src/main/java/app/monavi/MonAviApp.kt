package app.monavi

import android.app.Application
import app.monavi.core.MonAviStores
import app.monavi.data.Backend
import app.monavi.data.SharedPreferencesKeyValueStore

class MonAviApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // UserDefaults de iOS para core (metas, retos, redondeo, cuenta principal...).
        val store = SharedPreferencesKeyValueStore(this)
        MonAviStores.standard = store
        // App Group de iOS (país, pedidos de escanear): en Android, el mismo archivo.
        MonAviStores.shared = store
        // Crea el cliente al arrancar para recuperar la sesión guardada.
        Backend.client
    }
}
