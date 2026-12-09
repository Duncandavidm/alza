package app.monavi.core.dgi

import app.monavi.core.isSwiftNumber
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream
import java.net.URI

// Port de MonAvi/Core/DGI/CufeParser.swift

/** Por que no se acepto un QR/enlace de la DGI. */
enum class DgiUrlParseError {
    /** La URL no es del dominio/ruta de la DGI. */
    NOT_DGI_HOST,
    /** Faltan parametros (chFE/iAmb/digestValue/jwt) o el CUFE del link corto viene vacio. */
    MISSING_PARAMS,
    /** iAmb (o el ambiente del CUFE) no es "1": QR de pruebas. */
    NOT_PRODUCTION,
    /** El CUFE no mide exactamente 66 caracteres. */
    CUFE_WRONG_LENGTH,
    /** El CUFE no empieza con "FE". */
    CUFE_BAD_PREFIX,
    /** Algun separador/campo fijo del CUFE no calza. */
    CUFE_MALFORMED,
    /** El ambiente del CUFE no coincide con el iAmb de la URL. */
    AMBIENTE_MISMATCH,
    /** El JWT no tiene 3 partes o su payload no es JSON. */
    JWT_MALFORMED,
    /** El payload del JWT no coincide con la URL (QR alterado). */
    JWT_FIELD_MISMATCH,
}

/** `Result<T, DgiUrlParseError>` de Swift. */
sealed class DgiResult<out T> {
    data class Success<T>(val value: T) : DgiResult<T>()
    data class Failure(val error: DgiUrlParseError) : DgiResult<Nothing>()

    fun getOrNull(): T? = (this as? Success)?.value
    fun errorOrNull(): DgiUrlParseError? = (this as? Failure)?.error

    /** `try result.get()`. */
    fun get(): T = when (this) {
        is Success -> value
        is Failure -> throw IllegalStateException("DgiUrlParseError.$error")
    }
}

/** Campos que trae el CUFE en posiciones fijas. `ruc` ya sin ceros de relleno. */
data class CufeFields(
    val tipoDoc: String,
    val tipoContribuyente: String,
    val ruc: String,
    val dv: String,
    val sucursal: String,
    /** "yyyy-MM-dd" de los 8 digitos AAAAMMDD. */
    val fechaISO: String,
    val numeroDocumento: String,
    val puntoFacturacion: String,
    val tipoEmision: String,
    val ambiente: String,
    val numeroSeguridad: String,
    val digitoVerificador: String,
)

/** QR/enlace ya validado. `digestValue`/`jwt` son null en el link corto. */
data class ParsedDgiReceipt(
    val cufe: String,
    val iAmb: String,
    val digestValue: String?,
    val jwt: String?,
    val fields: CufeFields,
)

object CufeParser {
    const val DGI_HOST = "dgi-fep.mef.gob.pa"
    const val QR_PATH = "/Consultas/FacturasPorQR"
    const val CUFE_PATH_PREFIX = "/Consultas/FacturasPorCUFE/"

    private const val CUFE_LENGTH = 66

    /** Posiciones fijas del CUFE, en orden (Ficha Tecnica de la DGI). */
    private val fieldSpecs: List<Pair<String, Int>> = listOf(
        "prefix" to 2,
        "tipoDoc" to 2,
        "tipoContribuyente" to 1,
        "rucPadded" to 20,
        "dash" to 1,
        "dv" to 2,
        "sucursal" to 4,
        "fecha" to 8,
        "numeroDocumento" to 10,
        "puntoFacturacion" to 3,
        "tipoEmision" to 2,
        "ambiente" to 1,
        "numeroSeguridad" to 9,
        "digitoVerificador" to 1,
    )

    fun parse(raw: String): DgiResult<ParsedDgiReceipt> {
        val url = runCatching { URI(raw) }.getOrNull()
        if (url == null || url.scheme != "https" || url.host != DGI_HOST) return DgiResult.Failure(DgiUrlParseError.NOT_DGI_HOST)
        val path = url.path ?: ""
        if (path == QR_PATH) return parseQrForm(url)
        if (path.startsWith(CUFE_PATH_PREFIX)) return parseShortForm(path.removePrefix(CUFE_PATH_PREFIX))
        return DgiResult.Failure(DgiUrlParseError.NOT_DGI_HOST)
    }

    /**
     * Query a mano: solo %XX, NUNCA "+" -> espacio (el "+" del digestValue
     * en base64 se queda como "+").
     */
    private fun rawQueryPairs(query: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        for (pair in query.split("&").filter { it.isNotEmpty() }) {
            val eq = pair.indexOf('=')
            if (eq < 0) continue
            val key = pair.substring(0, eq)
            val value = pair.substring(eq + 1)
            result[percentDecode(key) ?: key] = percentDecode(value) ?: value
        }
        return result
    }

    /** `removingPercentEncoding`: null si hay un escape invalido. */
    internal fun percentDecode(text: String): String? {
        if (!text.contains('%')) return text
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '%') {
                if (i + 2 >= text.length) return null
                val byte = text.substring(i + 1, i + 3).toIntOrNull(16) ?: return null
                out.write(byte)
                i += 3
            } else {
                out.write(c.toString().toByteArray(Charsets.UTF_8))
                i++
            }
        }
        val bytes = out.toByteArray()
        val decoded = String(bytes, Charsets.UTF_8)
        // Bytes que no forman UTF-8 valido: iOS devuelve nil.
        if (!decoded.toByteArray(Charsets.UTF_8).contentEquals(bytes)) return null
        return decoded
    }

    private fun parseQrForm(url: URI): DgiResult<ParsedDgiReceipt> {
        val query = url.rawQuery ?: return DgiResult.Failure(DgiUrlParseError.MISSING_PARAMS)
        val params = rawQueryPairs(query)
        val cufe = params["chFE"]?.takeIf { it.isNotEmpty() }
        val iAmb = params["iAmb"]?.takeIf { it.isNotEmpty() }
        val digestValue = params["digestValue"]?.takeIf { it.isNotEmpty() }
        val jwt = params["jwt"]?.takeIf { it.isNotEmpty() }
        if (cufe == null || iAmb == null || digestValue == null || jwt == null) {
            return DgiResult.Failure(DgiUrlParseError.MISSING_PARAMS)
        }
        if (iAmb != "1") return DgiResult.Failure(DgiUrlParseError.NOT_PRODUCTION)

        val fields = when (val result = parseCufeFields(cufe)) {
            is DgiResult.Success -> result.value
            is DgiResult.Failure -> return result
        }
        if (fields.ambiente != iAmb) return DgiResult.Failure(DgiUrlParseError.AMBIENTE_MISMATCH)

        val payload = decodeJwtPayload(jwt) ?: return DgiResult.Failure(DgiUrlParseError.JWT_MALFORMED)
        fun string(key: String): String? = (payload[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (string("chFE") != cufe || string("iAmb") != iAmb || string("digestValue") != digestValue) {
            return DgiResult.Failure(DgiUrlParseError.JWT_FIELD_MISMATCH)
        }
        return DgiResult.Success(ParsedDgiReceipt(cufe, iAmb, digestValue, jwt, fields))
    }

    private fun parseShortForm(cufe: String): DgiResult<ParsedDgiReceipt> {
        if (cufe.isEmpty()) return DgiResult.Failure(DgiUrlParseError.MISSING_PARAMS)
        val fields = when (val result = parseCufeFields(cufe)) {
            is DgiResult.Success -> result.value
            is DgiResult.Failure -> return result
        }
        if (fields.ambiente != "1") return DgiResult.Failure(DgiUrlParseError.NOT_PRODUCTION)
        return DgiResult.Success(ParsedDgiReceipt(cufe, fields.ambiente, null, null, fields))
    }

    fun parseCufeFields(cufe: String): DgiResult<CufeFields> {
        if (cufe.length != CUFE_LENGTH) return DgiResult.Failure(DgiUrlParseError.CUFE_WRONG_LENGTH)
        if (!cufe.startsWith("FE")) return DgiResult.Failure(DgiUrlParseError.CUFE_BAD_PREFIX)

        val values = mutableMapOf<String, String>()
        var index = 0
        for ((name, length) in fieldSpecs) {
            val end = index + length
            if (end > cufe.length) return DgiResult.Failure(DgiUrlParseError.CUFE_MALFORMED)
            values[name] = cufe.substring(index, end)
            index = end
        }
        if (values["dash"] != "-") return DgiResult.Failure(DgiUrlParseError.CUFE_MALFORMED)
        val ambiente = values["ambiente"]
        if (ambiente == null || ambiente.length != 1 || !ambiente.all { it.isSwiftNumber() }) {
            return DgiResult.Failure(DgiUrlParseError.CUFE_MALFORMED)
        }
        val ruc = (values["rucPadded"] ?: "").dropWhile { it == '0' }
        val fecha = values["fecha"] ?: ""
        if (fecha.length != 8 || !fecha.all { it.isSwiftNumber() }) return DgiResult.Failure(DgiUrlParseError.CUFE_MALFORMED)
        val fechaISO = "${fecha.take(4)}-${fecha.substring(4, 6)}-${fecha.takeLast(2)}"
        return DgiResult.Success(
            CufeFields(
                tipoDoc = values["tipoDoc"] ?: "",
                tipoContribuyente = values["tipoContribuyente"] ?: "",
                ruc = ruc,
                dv = values["dv"] ?: "",
                sucursal = values["sucursal"] ?: "",
                fechaISO = fechaISO,
                numeroDocumento = values["numeroDocumento"] ?: "",
                puntoFacturacion = values["puntoFacturacion"] ?: "",
                tipoEmision = values["tipoEmision"] ?: "",
                ambiente = ambiente,
                numeroSeguridad = values["numeroSeguridad"] ?: "",
                digitoVerificador = values["digitoVerificador"] ?: "",
            ),
        )
    }

    /** Payload del JWT (sin verificar firma); solo para comparar con la URL. */
    private fun decodeJwtPayload(jwt: String): JsonObject? {
        val parts = jwt.split(".")
        if (parts.size != 3) return null
        val data = base64UrlDecode(parts[1]) ?: return null
        return runCatching { Json.parseToJsonElement(String(data, Charsets.UTF_8)) as? JsonObject }.getOrNull()
    }

    private fun base64UrlDecode(segment: String): ByteArray? {
        var base64 = segment.replace("-", "+").replace("_", "/")
        val remainder = base64.length % 4
        if (remainder > 0) base64 += "=".repeat(4 - remainder)
        return runCatching { java.util.Base64.getDecoder().decode(base64) }.getOrNull()
    }
}
