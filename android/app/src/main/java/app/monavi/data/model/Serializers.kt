package app.monavi.data.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * JSON de toda la capa de datos. Equivale al decoder de supabase-swift:
 * - `ignoreUnknownKeys`: columnas nuevas no rompen nada.
 * - `explicitNulls = false`: un opcional en null NO viaja (igual que el
 *   `encodeIfPresent` del Encodable sintetizado de Swift). Donde iOS manda
 *   `null` a proposito, los repositorios arman el JSON a mano con JsonNull.
 * - `coerceInputValues`: un null o un valor de enum desconocido cae en el
 *   valor por defecto de la propiedad (los `?? 0` / `?? .monthly` de iOS).
 */
val MonAviJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    coerceInputValues = true
}

/** numeric de Postgres <-> BigDecimal sin perder centavos (acepta numero o texto). */
object BigDecimalSerializer : KSerializer<BigDecimal> {
    override val descriptor = PrimitiveSerialDescriptor("BigDecimal", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): BigDecimal =
        if (decoder is JsonDecoder) {
            val element = decoder.decodeJsonElement()
            BigDecimal((element as JsonPrimitive).content.trim())
        } else {
            BigDecimal(decoder.decodeString())
        }

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: BigDecimal) {
        if (encoder is JsonEncoder) {
            encoder.encodeJsonElement(JsonUnquotedLiteral(value.toPlainString()))
        } else {
            encoder.encodeString(value.toPlainString())
        }
    }
}

/**
 * Fechas como las decodifica supabase-swift: timestamps ISO 8601 con o sin
 * fraccion y con "Z" o "+00:00"; las columnas `date` ("yyyy-MM-dd") quedan
 * a la medianoche UTC. Al escribir: ISO 8601 con milisegundos en UTC.
 */
object InstantSerializer : KSerializer<Instant> {
    override val descriptor = PrimitiveSerialDescriptor("Instant", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): Instant = parseInstant(decoder.decodeString())
    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(isoMillis(value))
}

private val millisFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

/** "2026-11-27T14:03:01.123Z" (lo que manda el encoder de supabase-swift). */
fun isoMillis(instant: Instant): String = millisFormatter.format(instant)

/** "2026-11-27T14:03:01Z" (lo que da `ISO8601DateFormatter().string(from:)` en iOS). */
fun isoSeconds(instant: Instant): String = instant.truncatedTo(ChronoUnit.SECONDS).toString()

/** Postgres devuelve "2026-11-27T14:03:01.123+00:00" (a veces sin fraccion) o "2026-11-27". */
fun parseInstant(text: String): Instant {
    val trimmed = text.trim()
    runCatching { return Instant.parse(trimmed) }
    runCatching { return OffsetDateTime.parse(trimmed).toInstant() }
    runCatching { return OffsetDateTime.parse(trimmed.replace(' ', 'T')).toInstant() }
    return LocalDate.parse(trimmed.take(10)).atStartOfDay(ZoneOffset.UTC).toInstant()
}

fun parseInstantOrNull(text: String?): Instant? = text?.let { runCatching { parseInstant(it) }.getOrNull() }

typealias Money = @Serializable(with = BigDecimalSerializer::class) BigDecimal
typealias Timestamp = @Serializable(with = InstantSerializer::class) Instant

/** Instant opcional tolerante: cualquier cosa que no se entienda queda en null (los `try?` de iOS). */
object LenientInstantSerializer : KSerializer<Instant?> {
    @OptIn(ExperimentalSerializationApi::class)
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LenientInstant", PrimitiveKind.STRING).nullable

    override fun deserialize(decoder: Decoder): Instant? {
        val element = (decoder as? JsonDecoder)?.decodeJsonElement() ?: return parseInstantOrNull(decoder.decodeString())
        if (element is JsonNull || element !is JsonPrimitive || !element.isString) return null
        return parseInstantOrNull(element.content)
    }

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: Instant?) {
        if (value == null) encoder.encodeNull() else encoder.encodeString(isoMillis(value))
    }
}

/** Double opcional que puede llegar como numero o como texto ("1.5"); lo demas, null. */
object LenientDoubleSerializer : KSerializer<Double?> {
    @OptIn(ExperimentalSerializationApi::class)
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LenientDouble", PrimitiveKind.DOUBLE).nullable

    override fun deserialize(decoder: Decoder): Double? {
        val element = (decoder as? JsonDecoder)?.decodeJsonElement() ?: return decoder.decodeDouble()
        if (element !is JsonPrimitive || element is JsonNull) return null
        return element.doubleOrNull ?: element.content.trim().toDoubleOrNull()
    }

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: Double?) {
        if (value == null) encoder.encodeNull() else encoder.encodeDouble(value)
    }
}

/** Int opcional que puede llegar como entero, decimal (se trunca) o texto. */
object LenientIntSerializer : KSerializer<Int?> {
    @OptIn(ExperimentalSerializationApi::class)
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LenientInt", PrimitiveKind.INT).nullable

    override fun deserialize(decoder: Decoder): Int? {
        val element = (decoder as? JsonDecoder)?.decodeJsonElement() ?: return decoder.decodeInt()
        if (element !is JsonPrimitive || element is JsonNull) return null
        element.longOrNull?.let { return it.toInt() }
        val double = element.doubleOrNull ?: element.content.trim().toDoubleOrNull() ?: return null
        return double.toInt()
    }

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: Int?) {
        if (value == null) encoder.encodeNull() else encoder.encodeInt(value)
    }
}

/** Bool que llega como true/false o "t"/"f" (respuestas de RPC escalares). */
fun parseLooseBool(raw: String?): Boolean? {
    val text = raw?.trim()?.trim('"')?.lowercase() ?: return null
    return when (text) {
        "true", "t" -> true
        "false", "f" -> false
        else -> null
    }
}

internal fun JsonPrimitive.booleanOrNullLoose(): Boolean? = booleanOrNull ?: parseLooseBool(content)

/**
 * Enum tolerante (como los `init(from:)` de RewardCurrency, RewardKind...):
 * el texto se limpia (espacios, mayusculas) y un valor desconocido cae en
 * `fallback` en vez de romper toda la lista.
 */
abstract class FallbackEnumSerializer<E : Enum<E>>(
    serialName: String,
    private val values: Array<E>,
    private val raw: (E) -> String,
    private val fallback: E,
) : KSerializer<E> {
    override val descriptor = PrimitiveSerialDescriptor(serialName, PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): E {
        val text = if (decoder is JsonDecoder) {
            (decoder.decodeJsonElement() as? JsonPrimitive)?.takeIf { it.isString }?.content ?: ""
        } else {
            runCatching { decoder.decodeString() }.getOrDefault("")
        }
        val cleaned = text.trim().lowercase()
        return values.firstOrNull { raw(it) == cleaned } ?: fallback
    }

    override fun serialize(encoder: Encoder, value: E) = encoder.encodeString(raw(value))
}
