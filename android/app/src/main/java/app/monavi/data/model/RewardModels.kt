package app.monavi.data.model

import app.monavi.core.Cashback
import app.monavi.core.Config
import app.monavi.core.i18n.AppLanguage
import app.monavi.core.i18n.tr
import app.monavi.core.isSwiftNumber
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.net.URI
import java.net.URLEncoder
import java.text.NumberFormat
import java.time.Instant
import java.util.Currency
import java.util.Locale
import kotlin.math.max

// Port de MonAvi/Features/Rewards/RewardModels.swift

/**
 * Moneda en la que un comercio aliado canjea sus premios
 * (`partner_merchants.reward_currency`, 0036): `cashback` (centavos) o
 * `puntos` (buenos habitos). Tolerante: un valor desconocido cae en cashback.
 */
@Serializable(with = RewardCurrencySerializer::class)
enum class RewardCurrency(val raw: String) {
    CASHBACK("cashback"),
    PUNTOS("puntos");

    /** Costo o saldo en esta moneda: cashback -> "$3.50", puntos -> "150 pts". */
    fun format(amount: Int): String = when (this) {
        CASHBACK -> Cashback.format(amount)
        PUNTOS -> formatPoints(amount)
    }

    /** Badge de cada comercio. */
    val badgeText: String
        get() = when (this) {
            CASHBACK -> tr("Canje con cashback")
            PUNTOS -> tr("Canje con puntos")
        }

    /** Icono en iOS (SF Symbol). */
    val systemImage: String
        get() = when (this) {
            CASHBACK -> "dollarsign.circle.fill"
            PUNTOS -> "star.circle.fill"
        }

    companion object {
        /** "1,500 pts" (separador de miles fijo, como el cashback). */
        fun formatPoints(points: Int): String = "${NumberFormat.getIntegerInstance(Locale.US).format(points)} pts"
    }
}

object RewardCurrencySerializer :
    FallbackEnumSerializer<RewardCurrency>("RewardCurrency", RewardCurrency.entries.toTypedArray(), { it.raw }, RewardCurrency.CASHBACK)

/**
 * Que se canjea (`reward_items.reward_type`, 0065): producto, descuento en
 * % o cupon en US$. Tolerante: un valor desconocido cae en producto.
 */
@Serializable(with = RewardKindSerializer::class)
enum class RewardKind(val raw: String) {
    PRODUCTO("producto"),
    PORCENTAJE("porcentaje"),
    MONTO("monto");

    val isDiscount: Boolean get() = this != PRODUCTO

    /** Icono cuando el canje no tiene foto (SF Symbol en iOS). */
    val placeholderSymbol: String
        get() = when (this) {
            PRODUCTO -> "gift.fill"
            PORCENTAJE -> "percent"
            MONTO -> "ticket.fill"
        }
}

object RewardKindSerializer :
    FallbackEnumSerializer<RewardKind>("RewardKind", RewardKind.entries.toTypedArray(), { it.raw }, RewardKind.PRODUCTO)

/**
 * Producto canjeable de un comercio aliado (`reward_items`, 0031). Se lee
 * con el comercio embebido: clave JSON `partner_merchants`.
 */
@Serializable
data class RewardItem(
    val id: String,
    @SerialName("merchant_id") val merchantId: String,
    val name: String,
    /** Columna `description`. */
    @SerialName("description") val itemDescription: String? = null,
    @SerialName("photo_url") val photoUrl: String? = null,
    @SerialName("points_cost") val pointsCost: Int,
    val status: String,
    @SerialName("sort_order") val sortOrder: Int,
    /** Comercio embebido. Opcional por si algun select no lo trae. */
    @SerialName("partner_merchants") val merchant: PartnerMerchant? = null,
    /** `reward_type` (0065). null en servidores viejos: producto. */
    @SerialName("reward_type") val rewardType: RewardKind? = null,
    /** `max_redemptions` (0065): cupo total, null = sin limite. */
    @SerialName("max_redemptions") val maxRedemptions: Int? = null,
    /** `used_count` (0066): codigos que ya gastaron cupo. */
    @SerialName("used_count") val usedCount: Int? = null,
    /** `free_benefit` (0067): descuento gratis por ser de MonAvi. */
    @SerialName("free_benefit") val freeBenefit: Boolean? = null,
    /** `per_user_limit` / `per_user_period` (0067). */
    @SerialName("per_user_limit") val perUserLimit: Int? = null,
    @SerialName("per_user_period") val perUserPeriod: BenefitPeriod? = null,
    /** `unlock_valid_days` (0085): dias para usarlo despues de desbloquearlo. */
    @SerialName("unlock_valid_days") val unlockValidDays: Int? = null,
    /** `min_purchase` (0085): compra minima en US$ (null = sin minimo). */
    @SerialName("min_purchase") val minPurchase: Money? = null,
    /** `available_from` / `available_until` (0085): fechas de la promocion. */
    @SerialName("available_from") val availableFrom: Timestamp? = null,
    @SerialName("available_until") val availableUntil: Timestamp? = null,
) {
    val isFreeBenefit: Boolean get() = freeBenefit ?: false

    /** Descuento o bono que se desbloquea con cashback (no un producto). */
    val isUnlockable: Boolean get() = kind.isDiscount && !isFreeBenefit

    /** Dentro de las fechas de la promocion (sin fechas = siempre). */
    fun isInWindow(now: Instant = Instant.now()): Boolean {
        if (availableFrom != null && availableFrom.isAfter(now)) return false
        if (availableUntil != null && !availableUntil.isAfter(now)) return false
        return true
    }

    /** "En compras desde $25.00", o null si no tiene compra minima. */
    val minPurchaseText: String?
        get() {
            val min = minPurchase ?: return null
            if (min.signum() <= 0) return null
            val formatter = NumberFormat.getCurrencyInstance(AppLanguage.current.formattingLocale).apply {
                currency = Currency.getInstance("USD")
            }
            return tr("En compras desde %@", formatter.format(min))
        }

    /**
     * "¡Desbloqueaste 20% de descuento en Café La Esquina!" /
     * "¡Desbloqueaste un bono de $20.00 en Súper X!"
     */
    val unlockedTitle: String
        get() {
            val what = if (kind == RewardKind.MONTO) tr("un ") + name.take(1).lowercase() + name.drop(1) else name
            return tr("¡Desbloqueaste %@ en %@!", what, merchantName)
        }

    val merchantName: String get() = merchant?.name ?: tr("Comercio aliado")

    val kind: RewardKind get() = rewardType ?: RewardKind.PRODUCTO

    /** Se puede canjear ahora (ni pausado ni agotado). */
    val isAvailable: Boolean get() = status == "active"

    /** Cuantos quedan si el canje tiene cupo; null si no tiene limite. */
    val remaining: Int?
        get() {
            val maxRedemptions = maxRedemptions ?: return null
            return max(0, maxRedemptions - max(0, usedCount ?: 0))
        }

    /** Moneda en la que se paga: la del comercio (cashback si no viene). */
    val currency: RewardCurrency get() = merchant?.currency ?: RewardCurrency.CASHBACK

    /** "$3.50" o "150 pts". */
    val formattedCost: String get() = currency.format(pointsCost)
}

@Serializable
enum class RewardRedemptionStatus(val raw: String) {
    @SerialName("emitido") EMITIDO("emitido"),
    @SerialName("entregado") ENTREGADO("entregado"),
    @SerialName("cancelado") CANCELADO("cancelado"),
    @SerialName("vencido") VENCIDO("vencido");

    val id: String get() = raw

    /** Texto del badge en "Mis canjes". */
    val displayName: String
        get() = when (this) {
            EMITIDO -> tr("Listo para usar")
            ENTREGADO -> tr("Entregado")
            CANCELADO -> tr("Cancelado")
            VENCIDO -> tr("Vencido")
        }
}

/**
 * Origen de un canje (`reward_redemptions.source`, 0040): `canje` (pagado
 * con cashback o puntos), `regalo` (bono de MonAvi) o `beneficio`
 * (descuento gratis de un aliado, 0067). Tolerante: desconocido = canje.
 */
@Serializable(with = RewardRedemptionSourceSerializer::class)
enum class RewardRedemptionSource(val raw: String) {
    CANJE("canje"),
    REGALO("regalo"),
    BENEFICIO("beneficio"),
}

object RewardRedemptionSourceSerializer : FallbackEnumSerializer<RewardRedemptionSource>(
    "RewardRedemptionSource", RewardRedemptionSource.entries.toTypedArray(), { it.raw }, RewardRedemptionSource.CANJE,
)

/**
 * Un canje: el codigo de 6 caracteres que se muestra en caja. "Mis canjes"
 * lo lee con el producto y el comercio embebidos; la RPC `redeem_reward`
 * devuelve la fila sola y el repositorio le pega producto y comercio.
 */
@Serializable
data class RewardRedemption(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("reward_item_id") val rewardItemId: String,
    @SerialName("merchant_id") val merchantId: String,
    @SerialName("points_cost") val pointsCost: Int,
    val code: String,
    val status: RewardRedemptionStatus,
    @SerialName("expires_at") val expiresAt: Timestamp,
    @SerialName("delivered_at") val deliveredAt: Timestamp? = null,
    @SerialName("created_at") val createdAt: Timestamp,
    @SerialName("reward_items") val item: RewardItem? = null,
    @SerialName("partner_merchants") val merchant: PartnerMerchant? = null,
    /** Columna `currency` (0036). Opcional: cae en la moneda del comercio. */
    val currency: RewardCurrency? = null,
    /** Columna `source` (0040). Opcional: si no viene es `canje`. */
    val source: RewardRedemptionSource? = null,
    /** Mensaje de MonAvi que acompaña un regalo (`gift_message`). */
    @SerialName("gift_message") val giftMessage: String? = null,
) {
    /** true si es un producto gratis que regalo MonAvi. */
    val isGift: Boolean get() = (source ?: RewardRedemptionSource.CANJE) == RewardRedemptionSource.REGALO

    /** true si es un descuento gratis de un aliado (codigo de 15 minutos). */
    val isBenefit: Boolean get() = (source ?: RewardRedemptionSource.CANJE) == RewardRedemptionSource.BENEFICIO

    /** El mensaje del regalo sin espacios, o null si esta vacio. */
    val displayGiftMessage: String?
        get() = giftMessage?.trim()?.takeIf { it.isNotEmpty() }

    /** "Gratis" en regalos y "Descuento" en descuentos de aliados. */
    val displayCostText: String
        get() {
            if (isBenefit) return tr("Descuento")
            return if (isGift) tr("Gratis") else formattedCost
        }

    /** Descuento o cupon (se "aplica" en caja en vez de "entregarse"). */
    val isDiscount: Boolean get() = isBenefit || (item?.kind?.isDiscount ?: false)

    /** "Aplicado" en vez de "Entregado" para descuentos y cupones. */
    fun statusText(now: Instant = Instant.now()): String {
        val status = effectiveStatus(now)
        if (status == RewardRedemptionStatus.ENTREGADO && isDiscount) return tr("Aplicado")
        return status.displayName
    }

    /** Comercio a mostrar: el directo, o el que viene dentro del producto. */
    val displayMerchant: PartnerMerchant? get() = merchant ?: item?.merchant

    val merchantName: String get() = displayMerchant?.name ?: tr("Comercio aliado")

    val itemName: String get() = item?.name ?: tr("tu producto")

    /** Moneda en la que se pago este canje. */
    val displayCurrency: RewardCurrency
        get() = currency ?: displayMerchant?.currency ?: RewardCurrency.CASHBACK

    /** "$3.50" o "150 pts". */
    val formattedCost: String get() = displayCurrency.format(pointsCost)

    /**
     * El vencimiento real lo aplica un cron una vez al dia; mientras tanto,
     * un codigo "emitido" que ya paso su fecha se muestra como vencido.
     */
    fun effectiveStatus(now: Instant = Instant.now()): RewardRedemptionStatus {
        if (status == RewardRedemptionStatus.EMITIDO && expiresAt.isBefore(now)) return RewardRedemptionStatus.VENCIDO
        return status
    }

    fun isUsable(now: Instant = Instant.now()): Boolean = effectiveStatus(now) == RewardRedemptionStatus.EMITIDO
}

/** Logica pura del catalogo (sin red, sin UI). */
object RewardsMath {
    /** Cuanto le falta para poder canjear (0 si ya le alcanza). */
    fun pointsMissing(cost: Int, balance: Int): Int = max(0, cost - max(0, balance))

    fun canAfford(cost: Int, balance: Int): Boolean = pointsMissing(cost, balance) == 0

    /** Saldo que aplica a un producto: cashback (centavos) o puntos. */
    fun balance(currency: RewardCurrency, cashbackCents: Int, habitPoints: Int): Int = when (currency) {
        RewardCurrency.CASHBACK -> cashbackCents
        RewardCurrency.PUNTOS -> habitPoints
    }

    fun pointsMissing(item: RewardItem, cashbackCents: Int, habitPoints: Int): Int =
        pointsMissing(item.pointsCost, balance(item.currency, cashbackCents, habitPoints))

    fun canAfford(item: RewardItem, cashbackCents: Int, habitPoints: Int): Boolean =
        pointsMissing(item, cashbackCents, habitPoints) == 0

    // Textos

    /** "Tienes $6.50 de cashback". */
    fun balanceText(cents: Int): String = tr("Tienes %@ de cashback", Cashback.format(max(0, cents)))

    /** "Tienes 150 pts". */
    fun pointsBalanceText(points: Int): String = tr("Tienes %@", RewardCurrency.formatPoints(max(0, points)))

    /** "Te faltan $1.20" / "Te faltan 30 pts"; null si ya le alcanza. */
    fun missingText(cost: Int, balance: Int, currency: RewardCurrency = RewardCurrency.CASHBACK): String? {
        val missing = pointsMissing(cost, balance)
        if (missing <= 0) return null
        return tr("Te faltan %@", currency.format(missing))
    }

    /** "¿Canjear Capuchino en Café X por $3.50 de cashback?" / "... por 150 pts?". */
    fun confirmationTitle(itemName: String, merchantName: String, cost: Int, currency: RewardCurrency = RewardCurrency.CASHBACK): String =
        when (currency) {
            RewardCurrency.CASHBACK -> tr("¿Canjear %@ en %@ por %@ de cashback?", itemName, merchantName, Cashback.format(cost))
            RewardCurrency.PUNTOS -> tr("¿Canjear %@ en %@ por %@?", itemName, merchantName, RewardCurrency.formatPoints(cost))
        }

    /**
     * Premios destacados para "Hoy": primero los que ya le alcanzan (del
     * mas caro al mas barato), luego los mas cerca de alcanzarse.
     */
    fun featured(items: List<RewardItem>, cashbackCents: Int, habitPoints: Int, limit: Int = 5): List<RewardItem> {
        val affordable = items.filter { canAfford(it, cashbackCents, habitPoints) }.sortedByDescending { it.pointsCost }
        val pending = items.filter { !canAfford(it, cashbackCents, habitPoints) }
            .sortedBy { missingRatio(it, cashbackCents, habitPoints) }
        return (affordable + pending).take(max(0, limit))
    }

    private fun missingRatio(item: RewardItem, cashbackCents: Int, habitPoints: Int): Double {
        val missing = pointsMissing(item, cashbackCents, habitPoints)
        if (item.pointsCost <= 0) return 0.0
        return missing.toDouble() / item.pointsCost.toDouble()
    }

    /** Regalos que todavia se pueden usar, del que vence primero al ultimo. */
    fun activeGifts(redemptions: List<RewardRedemption>, now: Instant = Instant.now()): List<RewardRedemption> =
        redemptions.filter { it.isGift && it.isUsable(now) }.sortedBy { it.expiresAt }

    /** Cupones, regalos y canjes listos para caja (sin los descuentos de 15 minutos). */
    fun activeCodes(redemptions: List<RewardRedemption>, now: Instant = Instant.now()): List<RewardRedemption> =
        redemptions.filter { !it.isBenefit && it.isUsable(now) }

    /** "Tienes 1 cupón" / "Tienes 3 cupones". */
    fun giftCountText(count: Int): String = if (count == 1) tr("Tienes 1 cupón") else tr("Tienes %@ cupones", count.toString())

    /** Lo que codifica el QR del canje: `https://monavi.maday.app/canjear?code=<CODIGO>`. */
    fun redeemURL(code: String, baseURL: String = Config.REDEEM_BASE_URL): String =
        "$baseURL?code=${queryEncode(code)}"

    /** Solo lo que se puede canjear ahora (no depende de que la RLS esconda pausados). */
    fun available(items: List<RewardItem>, now: Instant = Instant.now()): List<RewardItem> =
        items.filter { it.isAvailable && it.isInWindow(now) }

    /** "Quedan 5" / "¡Queda 1!"; null si no tiene limite o ya no queda. */
    fun remainingText(remaining: Int?): String? {
        if (remaining == null || remaining <= 0) return null
        return if (remaining == 1) tr("¡Queda 1!") else tr("Quedan %@", remaining.toString())
    }

    /**
     * Completa el producto de los canjes que llegaron sin el con los de
     * `my_redemption_items`. No pisa los que ya venian.
     */
    fun fillingMissingItems(redemptions: List<RewardRedemption>, items: List<RewardItem>): List<RewardRedemption> {
        val byId = LinkedHashMap<String, RewardItem>()
        for (item in items) byId.putIfAbsent(item.id, item)
        return redemptions.map { redemption ->
            val item = byId[redemption.rewardItemId]
            if (redemption.item != null || item == null) {
                redemption
            } else {
                redemption.copy(item = item, merchant = redemption.merchant ?: item.merchant)
            }
        }
    }

    /** Orden del catalogo: comercio, luego `sort_order`, luego nombre. */
    fun sorted(items: List<RewardItem>): List<RewardItem> {
        val locale = Locale.getDefault()
        return items.sortedWith(
            compareBy<RewardItem> { it.merchantName.lowercase(locale) }
                .thenBy { it.sortOrder }
                .thenBy { it.name.lowercase(locale) },
        )
    }

    /** Categorias distintas (sin vacias), en orden alfabetico, para los chips. */
    fun categories(items: List<RewardItem>): List<String> {
        val seen = LinkedHashSet<String>()
        for (item in items) {
            val category = item.merchant?.category?.trim() ?: continue
            if (category.isNotEmpty()) seen.add(category)
        }
        val locale = Locale.getDefault()
        return seen.sortedBy { it.lowercase(locale) }
    }

    fun filter(items: List<RewardItem>, category: String?): List<RewardItem> {
        if (category == null) return items
        return items.filter { it.merchant?.category?.trim() == category }
    }

    /** URL valida (http/https) a partir de un texto opcional del panel. */
    fun webURL(string: String?): String? {
        val trimmed = string?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val scheme = runCatching { URI(trimmed).scheme?.lowercase() }.getOrNull() ?: return null
        return if (scheme == "http" || scheme == "https") trimmed else null
    }

    /**
     * "Como llegar": el enlace de mapas del comercio o, si no hay, una
     * busqueda en Apple Maps por nombre + direccion (igual que iOS).
     */
    fun directionsURL(name: String, address: String?, mapsUrl: String?): String? {
        webURL(mapsUrl)?.let { return it }
        var query = name.trim()
        val cleanAddress = address?.trim()
        if (!cleanAddress.isNullOrEmpty()) query += if (query.isEmpty()) cleanAddress else ", $cleanAddress"
        if (query.isEmpty()) return null
        return "http://maps.apple.com/?q=${queryEncode(query)}"
    }

    fun directionsURL(merchant: PartnerMerchant?): String? {
        merchant ?: return null
        return directionsURL(merchant.name, merchant.address, merchant.mapsUrl)
    }

    /** "Como llegar" a cada local: la direccion principal y luego cada sucursal. */
    fun directionsOptions(merchant: PartnerMerchant?): List<DirectionsOption> {
        merchant ?: return emptyList()
        val options = mutableListOf<DirectionsOption>()
        val branches = merchant.sortedBranches
        directionsURL(merchant)?.let { url ->
            options.add(
                DirectionsOption(
                    id = "principal",
                    title = if (branches.isEmpty()) merchant.name else "${merchant.name} · ${merchant.mainBranchName ?: tr("Principal")}",
                    subtitle = merchant.address,
                    url = url,
                ),
            )
        }
        for (branch in branches) {
            val url = directionsURL("${merchant.name} ${branch.name}", branch.address, branch.mapsUrl) ?: continue
            options.add(DirectionsOption(id = branch.id, title = "${merchant.name} · ${branch.name}", subtitle = branch.address, url = url))
        }
        return options
    }

    /** "y 2 sucursales más" (null si no tiene sucursales). */
    fun branchesText(merchant: PartnerMerchant?): String? {
        val count = merchant?.sortedBranches?.size ?: 0
        if (count <= 0) return null
        return if (count == 1) tr("y 1 sucursal más") else tr("y %@ sucursales más", count.toString())
    }

    // De BenefitModels.swift (extension RewardsMath)

    /** "Mis canjes" sin los codigos de descuento que vencieron sin usarse. */
    fun historyRows(rows: List<RewardRedemption>, now: Instant = Instant.now()): List<RewardRedemption> =
        rows.filter { !(it.isBenefit && it.effectiveStatus(now) == RewardRedemptionStatus.VENCIDO) }

    /** "20% de descuento" -> 20. null si el texto no empieza con un numero. */
    fun leadingNumber(text: String): Int? {
        // Swift: prefijo de `isNumber` y luego `Int(...)`, que solo acepta ASCII.
        val digits = text.trim { it == ' ' || it == '\t' || Character.getType(it) == Character.SPACE_SEPARATOR.toInt() }
            .takeWhile { it.isSwiftNumber() }
        if (digits.isEmpty() || !digits.all { it in '0'..'9' }) return null
        return digits.toIntOrNull()
    }

    /** Categorias como en el panel (sort_order); las que no estan, al final en orden alfabetico. */
    fun orderedCategories(names: List<String>, info: List<MerchantCategory>): List<String> {
        val order = LinkedHashMap<String, Int>()
        for (category in info) order.putIfAbsent(category.name, category.sortOrder)
        val locale = Locale.getDefault()
        return names.sortedWith(compareBy<String> { order[it] ?: Int.MAX_VALUE }.thenBy { it.lowercase(locale) })
    }

    /** "🍽️ Restaurantes y cafeterías" (o solo el nombre si no tiene emoji). */
    fun categoryTitle(name: String, info: List<MerchantCategory>): String {
        val emoji = info.firstOrNull { it.name == name }?.emoji?.trim()
        if (emoji.isNullOrEmpty()) return name
        return "$emoji $name"
    }

    private fun queryEncode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}

/** Un local al que se puede pedir "Como llegar". */
data class DirectionsOption(val id: String, val title: String, val subtitle: String?, val url: String)

/** Para que `BigDecimal` se compare igual que Decimal (0.50 == 0.5). */
internal fun BigDecimal.sameValue(other: BigDecimal): Boolean = compareTo(other) == 0
