package app.monavi.data.model

import app.monavi.core.SpanishDates
import app.monavi.core.i18n.AppLanguage
import app.monavi.core.i18n.tr
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.max

// Port de MonAvi/Features/Rewards/BenefitModels.swift

/**
 * Cada cuanto se renueva un descuento de aliado (`per_user_period`, 0067).
 * Tolerante: un valor desconocido cae en `semana` (el de por defecto).
 */
@Serializable(with = BenefitPeriodSerializer::class)
enum class BenefitPeriod(val raw: String) {
    DIA("dia"),
    SEMANA("semana"),
    MES("mes"),
    SIEMPRE("siempre");

    /** "por semana", "por día", "por mes", "en total". */
    val label: String
        get() = when (this) {
            DIA -> tr("por día")
            SEMANA -> tr("por semana")
            MES -> tr("por mes")
            SIEMPRE -> tr("en total")
        }
}

object BenefitPeriodSerializer :
    FallbackEnumSerializer<BenefitPeriod>("BenefitPeriod", BenefitPeriod.entries.toTypedArray(), { it.raw }, BenefitPeriod.SEMANA)

/**
 * Un descuento de aliado tal como lo devuelve `my_benefits()` (0067): el
 * producto con su comercio, usos del periodo, cuando vuelve a estar
 * disponible y el codigo vigente (al que se le pega el producto).
 */
@Serializable(with = BenefitEntrySerializer::class)
data class BenefitEntry(
    val item: RewardItem,
    val usesInPeriod: Int = 0,
    val availableAgainAt: Instant? = null,
    val usedUp: Boolean = false,
    val activeRedemption: RewardRedemption? = null,
) {
    val id: String get() = item.id
}

object BenefitEntrySerializer : KSerializer<BenefitEntry> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("BenefitEntry")

    override fun deserialize(decoder: Decoder): BenefitEntry {
        val json = (decoder as JsonDecoder).json
        val obj = decoder.decodeJsonElement().jsonObject
        val item = json.decodeFromJsonElement(RewardItem.serializer(), obj["item"] ?: JsonNull)
        val redemption = obj["active_redemption"]
            ?.takeIf { it is JsonObject }
            ?.let { runCatching { json.decodeFromJsonElement(RewardRedemption.serializer(), it) }.getOrNull() }
            ?.copy(item = item, merchant = item.merchant)
        return BenefitEntry(
            item = item,
            usesInPeriod = (obj["uses_in_period"] as? JsonPrimitive)?.intOrNull ?: 0,
            availableAgainAt = (obj["available_again_at"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let(::parseInstantOrNull),
            usedUp = (obj["used_up"] as? JsonPrimitive)?.booleanOrNull ?: false,
            activeRedemption = redemption,
        )
    }

    override fun serialize(encoder: Encoder, value: BenefitEntry) =
        throw UnsupportedOperationException("BenefitEntry solo se lee")
}

/** Respuesta de `my_benefits()`. `unlocked` es false hasta la primera factura fiscal. */
@Serializable(with = BenefitsResponseSerializer::class)
data class BenefitsResponse(val unlocked: Boolean, val benefits: List<BenefitEntry>) {
    companion object {
        val EMPTY = BenefitsResponse(unlocked = false, benefits = emptyList())
    }
}

object BenefitsResponseSerializer : KSerializer<BenefitsResponse> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("BenefitsResponse")

    override fun deserialize(decoder: Decoder): BenefitsResponse {
        val json = (decoder as JsonDecoder).json
        val obj = decoder.decodeJsonElement() as? JsonObject ?: return BenefitsResponse.EMPTY
        val benefits: List<BenefitEntry> = (obj["benefits"] as? JsonArray)?.let { array: JsonElement ->
            runCatching { json.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(BenefitEntrySerializer), array) }
                .getOrNull()
        } ?: emptyList()
        return BenefitsResponse(
            unlocked = (obj["unlocked"] as? JsonPrimitive)?.booleanOrNull ?: false,
            benefits = benefits,
        )
    }

    override fun serialize(encoder: Encoder, value: BenefitsResponse) =
        throw UnsupportedOperationException("BenefitsResponse solo se lee")
}

/** Que puede hacer la persona con un descuento ahora mismo. */
sealed class BenefitState {
    /** Aun no escanea su primera factura. */
    data object Locked : BenefitState()
    /** Ya genero un codigo que sigue vigente. */
    data class Active(val redemption: RewardRedemption) : BenefitState()
    /** Lo puede usar. */
    data object Available : BenefitState()
    /** Ya lo uso en este periodo; vuelve a estar disponible en esa fecha. */
    data class Cooldown(val until: Instant) : BenefitState()
    /** Era de una sola vez y ya lo uso. */
    data object UsedUp : BenefitState()
}

/** Logica pura de los descuentos. */
object BenefitsMath {
    /** Vigencia del codigo de un descuento (lo fija `use_benefit`). */
    val CODE_LIFETIME: Duration = Duration.ofMinutes(15)

    fun state(entry: BenefitEntry, unlocked: Boolean, now: Instant = Instant.now()): BenefitState {
        if (!unlocked) return BenefitState.Locked
        val redemption = entry.activeRedemption
        if (redemption != null && redemption.isUsable(now)) return BenefitState.Active(redemption)
        if (entry.usedUp) return BenefitState.UsedUp
        val again = entry.availableAgainAt
        if (again != null && again.isAfter(now)) return BenefitState.Cooldown(again)
        return BenefitState.Available
    }

    /** "1 vez por semana", "2 veces por mes", "1 vez en total". */
    fun limitText(limit: Int?, period: BenefitPeriod?): String {
        val times = max(1, limit ?: 1)
        val label = (period ?: BenefitPeriod.SEMANA).label
        return if (times == 1) tr("%lld vez %@", times, label) else tr("%lld veces %@", times, label)
    }

    /** "Disponible de nuevo el lun 23 nov". */
    fun availableAgainText(date: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
        val pattern = if (AppLanguage.current == AppLanguage.ENGLISH) "EEE, MMM d" else "EEE d MMM"
        val day = SpanishDates.format(date, zone, pattern)
        return tr("Disponible de nuevo el %@", day)
    }

    /** Cuenta regresiva del codigo: "14:32", o null si ya vencio. */
    fun countdownText(expiresAt: Instant, now: Instant = Instant.now()): String? {
        val remaining = Math.floorDiv(Duration.between(now, expiresAt).toMillis(), 1000L).toInt()
        if (remaining <= 0) return null
        return String.format(Locale.US, "%d:%02d", remaining / 60, remaining % 60)
    }

    /** El descuento mas alto en % ("hasta 20%"), o null si no hay descuentos en %. */
    fun bestPercentText(entries: List<BenefitEntry>): String? {
        val percents = entries.mapNotNull { entry ->
            if (entry.item.kind != RewardKind.PORCENTAJE) null else RewardsMath.leadingNumber(entry.item.name)
        }
        val best = percents.maxOrNull() ?: return null
        if (best <= 0) return null
        return tr("hasta %lld%%", best)
    }

    /** Titulo del dialogo antes de generar el codigo. */
    fun confirmationTitle(item: RewardItem): String = tr("¿Usar %@ en %@ ahora?", item.name, item.merchantName)
}

/** Categoria de comercio del panel (`merchant_categories`, 0068): nombre, emoji y orden. */
@Serializable
data class MerchantCategory(
    val name: String,
    val emoji: String? = null,
    @SerialName("sort_order") val sortOrder: Int,
)
