package app.monavi.data.model

import app.monavi.core.Cashback
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

// Port de MonAvi/Core/Models/BrandCampaign.swift

/**
 * Campaña de una marca ("Ofertas de marcas"). La RLS solo deja leer
 * campañas activas y SOLO estas columnas: el select es explicito
 * (`BrandCampaign.SELECT_COLUMNS`); un `select("*")` falla.
 */
@Serializable(with = BrandCampaignSerializer::class)
data class BrandCampaign(
    val id: String = java.util.UUID.randomUUID().toString().uppercase(),
    val brand: String,
    val name: String,
    val description: String? = null,
    val imageUrl: String? = null,
    val merchantRucs: List<String> = emptyList(),
    val bonusCurrency: RewardCurrency,
    /** Bono fijo por unidad: puntos, o centavos de cashback. */
    val bonusPerUnit: Int? = null,
    /** Bono porcentual sobre el monto: 1 = +1% (1¢ por cada $1). */
    val bonusPercent: Double? = null,
    val maxUnitsPerReceipt: Int? = null,
    val startsAt: Instant? = null,
    val endsAt: Instant? = null,
    val status: String = "active",
) {
    companion object {
        const val SELECT_COLUMNS =
            "id, brand, name, description, image_url, merchant_rucs, bonus_currency, bonus_per_unit, bonus_percent, max_units_per_receipt, starts_at, ends_at, status"
    }
}

/**
 * Decodificado tolerante (como el `init(from:)` de iOS): las fechas pueden
 * venir como timestamp o solo fecha, y `numeric` como numero o texto. Un
 * campo raro no debe tumbar toda la lista.
 */
object BrandCampaignSerializer : KSerializer<BrandCampaign> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("BrandCampaign")

    override fun deserialize(decoder: Decoder): BrandCampaign {
        val obj = (decoder as JsonDecoder).decodeJsonElement().jsonObject
        fun str(key: String): String? = (obj[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
        fun double(key: String): Double? {
            val p = obj[key] as? JsonPrimitive ?: return null
            if (p is JsonNull) return null
            return p.doubleOrNull ?: p.content.toDoubleOrNull()
        }
        fun int(key: String): Int? {
            val p = obj[key] as? JsonPrimitive ?: return null
            if (p is JsonNull) return null
            if (!p.isString) p.longOrNull?.let { return it.toInt() }
            return double(key)?.toInt()
        }
        val id = str("id") ?: throw IllegalArgumentException("BrandCampaign sin id")
        val currency = str("bonus_currency")?.let { raw ->
            RewardCurrency.entries.firstOrNull { it.raw == raw.trim().lowercase() } ?: RewardCurrency.CASHBACK
        } ?: RewardCurrency.CASHBACK
        val rucs = (obj["merchant_rucs"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content } ?: emptyList()
        return BrandCampaign(
            id = id,
            brand = str("brand") ?: "",
            name = str("name") ?: "",
            description = str("description"),
            imageUrl = str("image_url"),
            merchantRucs = rucs,
            bonusCurrency = currency,
            bonusPerUnit = int("bonus_per_unit"),
            bonusPercent = double("bonus_percent"),
            maxUnitsPerReceipt = int("max_units_per_receipt"),
            startsAt = str("starts_at")?.let { BrandCampaignText.parseDate(it) },
            endsAt = str("ends_at")?.let { BrandCampaignText.parseDate(it) },
            status = str("status") ?: "active",
        )
    }

    override fun serialize(encoder: Encoder, value: BrandCampaign) =
        throw UnsupportedOperationException("BrandCampaign solo se lee")
}

/** Textos de la tarjeta de una campaña de marca (logica pura). */
object BrandCampaignText {
    const val INSTRUCTION = "Compra, escanea tu factura y el premio llega cuando verifiquemos tu factura."

    /**
     * "+10 pts por unidad", "+25¢ por unidad", "Doble cashback",
     * "+2¢ por cada $1", "+5 pts por cada $1". null si no trae un bono valido.
     */
    fun bonusText(campaign: BrandCampaign): String? =
        bonusText(campaign.bonusCurrency, campaign.bonusPerUnit, campaign.bonusPercent)

    fun bonusText(currency: RewardCurrency, perUnit: Int?, percent: Double?): String? {
        if (perUnit != null && perUnit > 0) {
            return when (currency) {
                RewardCurrency.PUNTOS -> "+$perUnit pts por unidad"
                RewardCurrency.CASHBACK -> "+${centsText(perUnit)} por unidad"
            }
        }
        if (percent != null && percent > 0) {
            return when (currency) {
                RewardCurrency.CASHBACK ->
                    if (abs(percent - 1) < 0.0001) "Doble cashback" else "+${number(percent)}¢ por cada \$1"
                RewardCurrency.PUNTOS -> "+${number(percent)} pts por cada \$1"
            }
        }
        return null
    }

    /** "Hasta 3 unidades por factura" / "Hasta 1 unidad por factura". */
    fun unitsLimitText(maxUnits: Int?): String? {
        if (maxUnits == null || maxUnits <= 0) return null
        return if (maxUnits == 1) "Hasta 1 unidad por factura" else "Hasta $maxUnits unidades por factura"
    }

    /** "Válida hasta el 30 de noviembre". */
    fun endsText(endsAt: Instant?, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.forLanguageTag("es-PA")): String? {
        if (endsAt == null) return null
        val text = DateTimeFormatter.ofPattern("d 'de' MMMM", locale).format(endsAt.atZone(zone))
        return "Válida hasta el $text"
    }

    /** Centavos: menos de un dolar como "25¢", si no "$1.50". */
    fun centsText(cents: Int): String = if (cents < 100) "$cents¢" else Cashback.format(cents)

    /** 2 -> "2", 1.5 -> "1.5", 0.25 -> "0.25" (sin depender del locale). */
    fun number(value: Double): String {
        if (Math.rint(value) == value) return value.roundToLong().toString()
        // `String(format: "%.2f")` de C redondea el valor binario exacto.
        var text = java.math.BigDecimal(value).setScale(2, java.math.RoundingMode.HALF_EVEN).toPlainString()
        while (text.endsWith("0")) text = text.dropLast(1)
        if (text.endsWith(".")) text = text.dropLast(1)
        return text
    }

    /**
     * Timestamps de PostgREST ("2026-11-30T23:59:59+00:00", con o sin
     * fracciones) o fechas sueltas ("2026-11-30", medianoche local).
     */
    fun parseDate(text: String, zone: ZoneId = ZoneId.systemDefault()): Instant? {
        runCatching { return OffsetDateTime.parse(text).toInstant() }
        runCatching { return Instant.parse(text) }
        return runCatching { LocalDate.parse(text.take(10)).atStartOfDay(zone).toInstant() }.getOrNull()
    }
}
