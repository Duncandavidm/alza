package app.monavi.features.rewards

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.monavi.core.Cashback
import app.monavi.data.model.PointsBalance
import app.monavi.data.model.RewardCurrency
import app.monavi.data.model.RewardRedemption
import app.monavi.data.model.RewardRedemptionStatus
import app.monavi.data.model.RewardsMath
import app.monavi.ui.components.GiftCouponCard
import app.monavi.ui.components.RedemptionStatusBadge
import app.monavi.ui.components.RedemptionStatusUi
import app.monavi.ui.components.RewardBalancesHeader
import app.monavi.ui.components.RewardCurrencyBadge
import app.monavi.ui.components.RewardCurrencyUi
import app.monavi.ui.components.RewardPointsPill
import app.monavi.ui.components.RewardProgressBar
import java.time.Instant
import kotlin.math.max

// Los componentes de ui/components reciben textos ya formateados: aquí se arman desde los
// modelos, igual que los inicializadores de iOS (`RewardProgressBar(balance:cost:currency:)`...).

fun RewardCurrency.ui(): RewardCurrencyUi = when (this) {
    RewardCurrency.CASHBACK -> RewardCurrencyUi.Cashback
    RewardCurrency.PUNTOS -> RewardCurrencyUi.Puntos
}

fun RewardRedemptionStatus.ui(): RedemptionStatusUi = when (this) {
    RewardRedemptionStatus.EMITIDO -> RedemptionStatusUi.Emitido
    RewardRedemptionStatus.ENTREGADO -> RedemptionStatusUi.Entregado
    RewardRedemptionStatus.CANCELADO -> RedemptionStatusUi.Cancelado
    RewardRedemptionStatus.VENCIDO -> RedemptionStatusUi.Vencido
}

/** `RewardProgressBar(balance:cost:currency:compact:)`. */
@Composable
fun RewardProgressBar(balance: Int, cost: Int, currency: RewardCurrency, modifier: Modifier = Modifier, compact: Boolean = false) {
    val ratio = if (cost <= 0) 1f else (balance.toFloat() / cost.toFloat()).coerceIn(0f, 1f)
    RewardProgressBar(
        ratio = ratio,
        balanceText = currency.format(max(0, balance)),
        costText = currency.format(cost),
        missingText = RewardsMath.missingText(cost, balance, currency),
        modifier = modifier,
        compact = compact,
    )
}

/** `RewardPointsPill(points:currency:)`. */
@Composable
fun RewardPointsPill(points: Int, currency: RewardCurrency, modifier: Modifier = Modifier) =
    RewardPointsPill(currency.format(points), modifier)

/** `RewardCurrencyBadge(currency:)`. */
@Composable
fun RewardCurrencyBadge(currency: RewardCurrency, modifier: Modifier = Modifier) = RewardCurrencyBadge(currency.ui(), modifier)

/** `RedemptionStatusBadge(status: redemption.effectiveStatus(), text: redemption.statusText())`. */
@Composable
fun RedemptionStatusBadge(redemption: RewardRedemption, now: Instant = Instant.now(), modifier: Modifier = Modifier) =
    RedemptionStatusBadge(redemption.effectiveStatus(now).ui(), modifier, text = redemption.statusText(now))

/** `RewardBalancesHeader(balance:)`: el cashback confirmado y lo pendiente. */
@Composable
fun RewardBalancesHeader(balance: PointsBalance, modifier: Modifier = Modifier) = RewardBalancesHeader(
    confirmedText = Cashback.format(max(0, balance.confirmedPoints)),
    pendingText = if (balance.pendingPoints > 0) Cashback.format(balance.pendingPoints) else null,
    modifier = modifier,
)

/** `GiftCouponCard(redemption:)`. */
@Composable
fun GiftCouponCard(redemption: RewardRedemption, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val (painter, _) = rememberRemotePainter(redemption.item?.photoUrl)
    GiftCouponCard(
        itemName = redemption.itemName,
        merchantName = redemption.merchantName,
        expiresText = RewardDates.abbreviated(redemption.expiresAt),
        modifier = modifier,
        photo = painter,
        placeholderIcon = redemption.item?.kind.placeholderIcon(),
        merchantLogo = rememberMerchantLogo(redemption.displayMerchant?.logoUrl),
        giftMessage = redemption.displayGiftMessage,
        onClick = onClick,
    )
}
