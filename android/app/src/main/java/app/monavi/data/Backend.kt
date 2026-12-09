package app.monavi.data

import app.monavi.data.model.MonAviJson
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.github.jan.supabase.storage.Storage
import kotlinx.serialization.json.Json

/**
 * Mismo proyecto de Supabase que la app de iPhone (clave publicable).
 * Las lecturas y escrituras viven en `data/repo/` (un repositorio por dominio).
 */
object Backend {
    const val URL = "https://jfhevxztsvnlsuwkwtmd.supabase.co"
    private const val PUBLISHABLE_KEY = "sb_publishable_Sc7czB2BxbUwbUyKCXvmRg_y32J1KQi"

    val json: Json = MonAviJson

    val client: SupabaseClient by lazy {
        createSupabaseClient(URL, PUBLISHABLE_KEY) {
            defaultSerializer = KotlinXSerializer(json)
            install(Auth)
            install(Postgrest)
            install(Functions)
            install(Storage)
        }
    }

    val userId: String? get() = client.auth.currentUserOrNull()?.id
    fun requireUser(): String = userId ?: error("Sin sesión")
}
