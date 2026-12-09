package app.monavi.core

import app.monavi.core.i18n.tr
import java.math.BigDecimal

// Port de MonAvi/Shared/AppRegion.swift

/**
 * País de la persona y su moneda (1.0.6). Los montos no se convierten: la
 * moneda solo cambia cómo se muestran y en qué moneda se crean las cuentas.
 */
enum class AppCountry(val raw: String) {
    PANAMA("PA"),
    COLOMBIA("CO");

    val id: String get() = raw

    val flag: String get() = if (this == PANAMA) "🇵🇦" else "🇨🇴"

    val countryName: String get() = if (this == PANAMA) tr("Panamá") else "Colombia"

    val currencyCode: String get() = if (this == PANAMA) "USD" else "COP"

    val currencyName: String
        get() = if (this == PANAMA) tr("Dólar estadounidense (USD)") else tr("Peso colombiano (COP)")

    /** "🇵🇦 Panamá". */
    val label: String get() = "$flag $countryName"

    /** Decimales que se muestran (el peso colombiano se usa sin centavos). */
    val fractionDigits: Int get() = if (this == COLOMBIA) 0 else 2

    /** Ejemplo de monto para los campos de texto. */
    val amountExample: String get() = if (this == COLOMBIA) "50000" else "52.30"

    companion object {
        private const val STORAGE_KEY = "monavi.country"
        private const val COLOMBIA_KEY = "monavi.colombiaEnabled"

        /** Almacen del App Group (iOS: group.app.monavi.shared). */
        var store: KeyValueStore
            get() = MonAviStores.shared
            set(value) { MonAviStores.shared = value }

        fun fromRaw(raw: String?): AppCountry? = entries.firstOrNull { it.raw == raw }

        /** El país de la cuenta abierta (Panamá si aún no se sabe). */
        var current: AppCountry
            get() = fromRaw(store.getString(STORAGE_KEY)) ?: PANAMA
            set(value) = store.putString(STORAGE_KEY, value.raw)

        /** Colombia se ofrece cuando el panel lo activa (get_app_flags). Apagado por defecto. */
        var colombiaEnabled: Boolean
            get() = store.getBoolean(COLOMBIA_KEY) ?: false
            set(value) = store.putBoolean(COLOMBIA_KEY, value)

        /** Países que se pueden elegir. Quien ya está en Colombia lo sigue viendo. */
        val available: List<AppCountry>
            get() = if (colombiaEnabled || current == COLOMBIA) entries.toList() else listOf(PANAMA)

        /** El país de la región del teléfono, si es uno de los disponibles. */
        fun suggested(regionCode: String?): AppCountry =
            if (colombiaEnabled && regionCode == "CO") COLOMBIA else PANAMA

        /**
         * Monto escrito → Decimal. En Colombia el punto y la coma son
         * separadores de miles ("50.000" = cincuenta mil). En Panamá,
         * "52,30" = 52.30.
         */
        fun parseAmount(text: String, country: AppCountry = current): BigDecimal? {
            if (country == COLOMBIA) {
                val digits = text.replace("$", "").replace(".", "").replace(",", "")
                    .trim { it == ' ' || it == '\t' }.replace(" ", "")
                return Dec.parse(digits)
            }
            return Dec.parse(text.replace(",", "."))
        }

        /** Al cerrar sesión: la siguiente cuenta vuelve a elegir. */
        fun reset() = store.remove(STORAGE_KEY)
    }
}
