package app.monavi.core

// Port de MonAvi/Core/Config.swift (solo lo que no es de Apple).
// La URL y la clave publicable de Supabase viven en data/Backend.kt.
object Config {
    const val PRIVACY_POLICY_URL = "https://monavi.maday.app/privacy"
    const val PRIVACY_POLICY_URL_EN = "https://monavi.maday.app/en/privacy"
    const val TERMS_OF_USE_URL = "https://monavi.maday.app/terms"
    const val TERMS_OF_USE_URL_EN = "https://monavi.maday.app/en/terms"
    const val SUPPORT_URL = "https://monavi.maday.app/support"
    const val SUPPORT_EMAIL = "hola@maday.app"

    /** Base del QR de un canje: el cajero lo escanea y abre la validacion. */
    const val REDEEM_BASE_URL = "https://monavi.maday.app/canjear"

    /** Ficha de MonAvi en el App Store (se comparte en los resúmenes). */
    const val APP_STORE_URL = "https://apps.apple.com/app/id6830965654"
}
