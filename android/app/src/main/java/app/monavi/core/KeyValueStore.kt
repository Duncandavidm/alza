package app.monavi.core

import java.util.concurrent.ConcurrentHashMap

/**
 * Lo que en iOS es `UserDefaults` (estandar o del App Group). La logica
 * pura lo recibe inyectado; la app Android le pasa uno respaldado por
 * SharedPreferences/DataStore y las pruebas usan [InMemoryKeyValueStore].
 */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
    fun getBoolean(key: String): Boolean? = getString(key)?.let { it == "true" }
    fun putBoolean(key: String, value: Boolean?) = putString(key, value?.toString())
    fun getDouble(key: String): Double? = getString(key)?.toDoubleOrNull()
    fun putDouble(key: String, value: Double?) = putString(key, value?.toString())
    fun remove(key: String) = putString(key, null)
    fun keys(): Set<String>
}

class InMemoryKeyValueStore : KeyValueStore {
    private val values = ConcurrentHashMap<String, String>()
    override fun getString(key: String): String? = values[key]
    override fun putString(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
    override fun keys(): Set<String> = values.keys.toSet()
}

/** Donde vive el estado compartido (App Group de iOS). La app lo reemplaza al arrancar. */
object MonAviStores {
    @Volatile var shared: KeyValueStore = InMemoryKeyValueStore()
    @Volatile var standard: KeyValueStore = InMemoryKeyValueStore()
}
