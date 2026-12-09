package app.monavi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// Port de MonAvi/Core/AIErrorMessage.swift y de
// InsightsViewModel.friendlyAIError (Features/Insights/InsightsViewModel.swift).

/**
 * Lo que fallo al llamar una Edge Function de IA, sin depender del cliente
 * HTTP: `FunctionsError.httpError(code, data)`, `URLError` (sin conexion)
 * o cualquier otro error.
 */
sealed class AIFailure {
    data class Http(val code: Int, val body: String?) : AIFailure()
    data object NoConnection : AIFailure()
    data class Other(val error: Throwable? = null) : AIFailure()

    companion object {
        /**
         * Clasifica un error. `httpStatus` saca codigo y cuerpo si es un
         * error HTTP de la Edge Function (en la capa de datos, `RestException`).
         */
        fun from(error: Throwable, httpStatus: (Throwable) -> Pair<Int, String?>? = { null }): AIFailure {
            httpStatus(error)?.let { (code, body) -> return Http(code, body) }
            var cause: Throwable? = error
            while (cause != null) {
                if (cause is java.net.UnknownHostException || cause is java.net.ConnectException ||
                    cause is java.net.SocketTimeoutException || cause is java.net.NoRouteToHostException
                ) return NoConnection
                cause = cause.cause
            }
            return Other(error)
        }
    }
}

object AIErrorMessage {
    /** El mensaje del servidor si es un 429 con `{"error": ...}`; null en cualquier otro caso. */
    fun userMessage(failure: AIFailure): String? {
        val http = failure as? AIFailure.Http ?: return null
        if (http.code != 429) return null
        return message(http.body)
    }

    /** Decodifica `{"error": "..."}`; null si el cuerpo no trae un texto util. */
    fun message(fromBody: String?): String? {
        if (fromBody.isNullOrEmpty()) return null
        val obj = runCatching { Json.parseToJsonElement(fromBody) as? JsonObject }.getOrNull() ?: return null
        val message = (obj["error"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trimSwift()
        return message?.takeIf { it.isNotEmpty() }
    }

    /**
     * El cliente nunca ve "Edge Function returned a non-2xx status code":
     * cada error de IA se explica en palabras normales.
     */
    fun friendlyAIError(failure: AIFailure, action: String): String {
        userMessage(failure)?.let { return it }
        if (failure is AIFailure.Http) {
            if (failure.code == 429) return L("Hiciste muchas consultas seguidas. Espera un momento e intenta de nuevo.")
            if (failure.code >= 500) return L("El asistente de IA no está disponible en este momento. Intenta de nuevo más tarde.")
        }
        if (failure is AIFailure.NoConnection) return L("No hay conexión a internet. Revisa tu conexión e intenta de nuevo.")
        return L("No se pudo %@. Intenta de nuevo más tarde.", action)
    }
}
