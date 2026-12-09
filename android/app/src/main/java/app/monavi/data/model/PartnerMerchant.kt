package app.monavi.data.model

import app.monavi.core.Cashback
import app.monavi.core.i18n.tr
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.RoundingMode
import java.time.Instant

// Port de MonAvi/Core/Models/PartnerMerchant.swift

/** Comercio aliado y su ficha publica (catalogo de solo lectura para la app). */
@Serializable
data class PartnerMerchant(
    val id: String,
    val name: String,
    val ruc: String,
    val status: String,
    /** Ficha publica (0031): logo, mapas, categoria y direccion. */
    @SerialName("logo_url") val logoUrl: String? = null,
    @SerialName("maps_url") val mapsUrl: String? = null,
    val category: String? = null,
    val address: String? = null,
    @SerialName("created_at") val createdAt: Timestamp,
    @SerialName("updated_at") val updatedAt: Timestamp,
    /** Moneda de canje (0036): `cashback` o `puntos`. Usa `currency`. */
    @SerialName("reward_currency") val rewardCurrency: RewardCurrency? = null,
    /** Otras sucursales (0076). null/[] = una sola ubicacion. */
    @SerialName("merchant_branches") val branches: List<MerchantBranch>? = null,
    /** Nombre de la sucursal principal (0109). null = "Principal". */
    @SerialName("main_branch_name") val mainBranchName: String? = null,
) {
    /** Moneda de canje del comercio (cashback si no viene). */
    val currency: RewardCurrency get() = rewardCurrency ?: RewardCurrency.CASHBACK

    /** Sucursales extra ordenadas como en el panel (sort_order, luego nombre). */
    val sortedBranches: List<MerchantBranch>
        get() = (branches ?: emptyList()).sortedWith(compareBy<MerchantBranch> { it.sortOrder ?: 0 }.thenBy { it.name })
}

/** Una sucursal de un comercio aliado (`merchant_branches`, 0076). */
@Serializable
data class MerchantBranch(
    val id: String,
    val name: String,
    val address: String? = null,
    @SerialName("maps_url") val mapsUrl: String? = null,
    @SerialName("sort_order") val sortOrder: Int? = null,
)

@Serializable
enum class PartnerOfferType(val raw: String) {
    @SerialName("percent") PERCENT("percent"),
    @SerialName("fixed") FIXED("fixed"),
}

@Serializable
data class PartnerMerchantOffer(
    val id: String,
    @SerialName("merchant_id") val merchantId: String,
    @SerialName("offer_type") val offerType: PartnerOfferType,
    val value: Money,
    @SerialName("min_amount") val minAmount: Money? = null,
    @SerialName("starts_at") val startsAt: Timestamp,
    @SerialName("ends_at") val endsAt: Timestamp? = null,
    @SerialName("budget_total_points") val budgetTotalPoints: Int? = null,
    @SerialName("budget_spent_points") val budgetSpentPoints: Int,
    val status: String,
) {
    /**
     * "5% de cashback" / "$0.80 de cashback por compra". En ofertas fijas
     * `value` son puntos = centavos de cashback.
     */
    val summaryText: String
        get() = when (offerType) {
            PartnerOfferType.PERCENT -> tr("%@%% de cashback", value.setScale(0, RoundingMode.HALF_EVEN).toPlainString())
            PartnerOfferType.FIXED -> tr("%@ de cashback por compra", Cashback.format(value.toInt()))
        }
}

/** Lo que ve "Ofertas cerca": el comercio con su oferta vigente (null si no tiene). */
data class PartnerOffer(val merchant: PartnerMerchant, val offer: PartnerMerchantOffer?) {
    val id: String get() = merchant.id
}

/** Oferta vigente ahora: empezo y no ha terminado. */
internal fun PartnerMerchantOffer.isCurrent(now: Instant): Boolean =
    !startsAt.isAfter(now) && (endsAt == null || !endsAt.isBefore(now))
