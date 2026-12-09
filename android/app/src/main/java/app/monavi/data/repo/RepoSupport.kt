package app.monavi.data.repo

import app.monavi.data.Backend
import app.monavi.data.model.BigDecimalSerializer
import app.monavi.data.model.MonAviJson
import app.monavi.data.model.isoMillis
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.functions.functions
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Piezas compartidas por los repositorios (equivale a `SupabaseManager`
 * de iOS: un solo cliente para toda la app).
 */
internal val db: SupabaseClient get() = Backend.client

/** Monto en el JSON como numero (igual que `Decimal` en el `JSONEncoder` de iOS). */
internal fun JsonObjectBuilder.putMoney(key: String, value: BigDecimal?) {
    put(key, if (value == null) JsonNull else MonAviJson.encodeToJsonElement(BigDecimalSerializer, value))
}

/** Valor de filtro para una columna timestamptz cuando iOS pasa un `Date` (ISO con milisegundos). */
internal fun filterDate(instant: Instant): String = isoMillis(instant)

/** Inicio y fin (exclusivo) del dia local, como `Calendar.current.startOfDay` + 1 dia. */
internal fun localDayBounds(day: Instant, zone: ZoneId = ZoneId.systemDefault()): Pair<Instant, Instant> {
    val start = day.atZone(zone).toLocalDate().atStartOfDay(zone)
    return start.toInstant() to start.plusDays(1).toInstant()
}

internal fun localDayBounds(day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Pair<Instant, Instant> {
    val start = day.atStartOfDay(zone)
    return start.toInstant() to start.plusDays(1).toInstant()
}

/**
 * Llama una Edge Function con un cuerpo JSON y devuelve el texto de la
 * respuesta. Un 4xx/5xx lanza `RestException` (como `FunctionsError.httpError`).
 */
internal suspend fun invokeFunction(name: String, body: JsonObject): String =
    db.functions.invoke(function = name, body = body).bodyAsText()

/** Igual que `invokeFunction` pero decodifica la respuesta (Decodable de iOS). */
internal suspend inline fun <reified T> invokeFunctionDecoding(name: String, body: JsonObject): T =
    MonAviJson.decodeFromString(invokeFunction(name, body))

/**
 * Decodifica la respuesta de una RPC que devuelve una fila: tolera que
 * PostgREST la mande como objeto o como lista de uno.
 */
internal inline fun <reified T> decodeOne(data: String): T {
    val element = MonAviJson.parseToJsonElement(data)
    val target = if (element is kotlinx.serialization.json.JsonArray) element.first() else element
    return MonAviJson.decodeFromJsonElement(target)
}

/**
 * El `message` de un `PostgrestError` de iOS: el texto que manda la base
 * (p. ej. el `raise exception` de una RPC). null si no es un error de PostgREST.
 */
internal fun postgrestMessage(error: Throwable): String? {
    val rest = error as? RestException ?: return null
    // supabase-kt pone el `message` del cuerpo de PostgREST en `error`.
    val raw = rest.error
    val fromBody = runCatching {
        MonAviJson.parseToJsonElement(raw).jsonObject["message"]?.let { (it as? JsonPrimitive)?.contentOrNull }
    }.getOrNull()
    return (fromBody ?: raw).trim()
}

/** Codigo HTTP de un error de Edge Function (como `FunctionsError.httpError(code, _)`). */
internal fun functionStatusCode(error: Throwable): Int? = (error as? RestException)?.statusCode

/** Cuerpo crudo de un error de Edge Function (supabase-kt lo deja en `error`). */
internal fun functionErrorBody(error: Throwable): String? = (error as? RestException)?.error

/**
 * Core/AIErrorMessage.swift: las Edge Functions de IA responden 429 con
 * `{"error": "<mensaje en español listo para mostrar>", "code": ...}`.
 * (El equivalente en ingles de iOS 1.1.0 no se porta: la app Android
 * habla solo español por ahora.)
 */
object AIErrorMessage {
    /** El mensaje del servidor si el error es un 429 con `{"error": ...}`; null en cualquier otro caso. */
    fun userMessage(error: Throwable): String? = app.monavi.core.AIErrorMessage.userMessage(failure(error))

    /** Decodifica `{"error": "..."}`; null si el cuerpo no trae un texto util. */
    fun message(fromBody: String?): String? = app.monavi.core.AIErrorMessage.message(fromBody)

    /** `InsightsViewModel.friendlyAIError`: el error de IA en palabras normales. */
    fun friendlyAIError(error: Throwable, action: String): String =
        app.monavi.core.AIErrorMessage.friendlyAIError(failure(error), action)

    /** Clasifica el error de la Edge Function para la logica pura de core. */
    fun failure(error: Throwable): app.monavi.core.AIFailure =
        app.monavi.core.AIFailure.from(error) { e -> functionStatusCode(e)?.let { it to functionErrorBody(e) } }
}

internal fun JsonElement?.isJsonNull(): Boolean = this == null || this is JsonNull
