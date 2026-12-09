package app.monavi.features.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.i18n.tr
import app.monavi.core.rewards.PartnerMerchantSummary
import app.monavi.data.model.BenefitEntry
import app.monavi.data.model.BenefitState
import app.monavi.data.model.BenefitsMath
import app.monavi.data.model.RewardCurrency
import app.monavi.data.model.RewardItem
import app.monavi.data.model.RewardKind
import app.monavi.data.model.RewardsMath
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight

// Port de Features/Rewards/BenefitCard.swift (BenefitCard, BenefitsUnlockCard, AskForInvoiceTip),
// RewardItemCard.swift, PartnerMerchantRow.swift (la tarjeta) y MarketplaceOfferTile de RewardsView.

/** `Label(text, systemImage:)` en una línea: icono chico + texto. */
@Composable
internal fun IconLabel(
    text: String,
    icon: ImageVector,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    iconSize: Dp = 13.dp,
    maxLines: Int = Int.MAX_VALUE,
    iconColor: Color = color,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.padding(top = 2.dp).size(iconSize))
        Text(text, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

/** "🔥 Quedan 5" sobre la foto si el canje tiene cupo. */
@Composable
internal fun RemainingBadge(remaining: Int?, modifier: Modifier = Modifier) {
    val text = RewardsMath.remainingText(remaining) ?: return
    Row(
        modifier
            .padding(10.dp)
            .clip(MonAviShapes.capsule)
            .background(MonAviTheme.colors.systemOrange)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
        Text(text, style = MonAviTheme.type.caption.weight(FontWeight.Bold), color = Color.White)
    }
}

/** Logo + nombre del comercio (title3 rounded bold) + categoría. */
@Composable
private fun MerchantHeader(item: RewardItem, trailing: @Composable () -> Unit = {}) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        RemoteMerchantLogo(item.merchant?.logoUrl, item.merchantName, 36.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                item.merchantName,
                style = MonAviTheme.type.title3.rounded().weight(FontWeight.Bold),
                color = MonAviTheme.colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val category = item.merchant?.category
            if (!category.isNullOrEmpty()) {
                Text(category, style = MonAviTheme.type.caption, color = MonAviTheme.colors.secondaryLabel, maxLines = 1)
            }
        }
        trailing()
    }
}

/** Foto 4:3 con el badge "Quedan N" arriba a la izquierda. */
@Composable
private fun PhotoWithBadge(item: RewardItem) {
    Box {
        RemoteRewardPhoto(item.photoUrl, item.kind, Modifier.fillMaxWidth(), cornerRadius = 20.dp)
        RemainingBadge(item.remaining, Modifier.align(Alignment.TopStart))
    }
}

/**
 * Descuento de aliado "por ser de MonAvi" (BenefitCard): comercio, foto, descuento,
 * condiciones y el botón según el estado.
 */
@Composable
fun BenefitCard(
    entry: BenefitEntry,
    state: BenefitState,
    isWorking: Boolean,
    onDirections: () -> Unit,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = entry.item
    val colors = MonAviTheme.colors
    RewardCardSurface(modifier) {
        MerchantHeader(item)
        PhotoWithBadge(item)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(item.name, style = MonAviTheme.type.title3.rounded().weight(FontWeight.ExtraBold), color = MonAviBrand.primaryDark)
            val description = item.itemDescription
            if (!description.isNullOrEmpty()) {
                Text(description, style = MonAviTheme.type.subheadline, color = colors.secondaryLabel)
            }
            IconLabel(
                tr("Por ser de MonAvi · %@", BenefitsMath.limitText(item.perUserLimit, item.perUserPeriod)),
                Icons.Filled.Verified,
                MonAviTheme.type.caption.weight(FontWeight.Medium),
                colors.secondaryLabel,
            )
        }
        val (title, icon, enabled) = when (state) {
            BenefitState.Locked -> Triple(tr("Desbloquear"), Icons.Filled.QrCodeScanner, true)
            is BenefitState.Active -> Triple(tr("Ver mi código"), Icons.Filled.QrCode2, true)
            BenefitState.Available -> Triple(tr("Usar"), Icons.Filled.Percent, true)
            is BenefitState.Cooldown, BenefitState.UsedUp -> Triple(tr("Usado"), Icons.Filled.Check, false)
        }
        val footnote = when (state) {
            BenefitState.Locked -> tr("Escanea tu primera factura fiscal para usarlo")
            is BenefitState.Active -> tr("Tienes un código listo para usar")
            BenefitState.Available -> null
            is BenefitState.Cooldown -> BenefitsMath.availableAgainText(state.until)
            BenefitState.UsedUp -> tr("Ya usaste este descuento")
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RewardActionButton(tr("Cómo llegar"), Icons.Filled.Map, prominent = false, onClick = onDirections, modifier = Modifier.weight(1f))
                RewardActionButton(title, icon, prominent = true, onClick = onPrimary, modifier = Modifier.weight(1f), enabled = enabled && !isWorking)
            }
            if (footnote != null) {
                Text(
                    footnote,
                    style = MonAviTheme.type.caption.weight(FontWeight.Medium),
                    color = colors.secondaryLabel,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Aviso arriba de los descuentos mientras no los ha desbloqueado (BenefitsUnlockCard). */
@Composable
fun BenefitsUnlockCard(bestDiscount: String?, onScan: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedShape(20.dp))
            .background(MonAviBrand.primary.copy(alpha = 0.10f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🧾", fontSize = 34.sp)
            Text(
                if (bestDiscount != null) tr("Desbloquea descuentos de %@", bestDiscount) else tr("Desbloquea tus descuentos"),
                style = MonAviTheme.type.headline.rounded().weight(FontWeight.Bold),
                color = MonAviTheme.colors.label,
            )
        }
        RewardActionButton(tr("Escanear mi factura"), Icons.Filled.QrCodeScanner, prominent = true, onClick = onScan, modifier = Modifier.fillMaxWidth())
    }
}

/** Recordatorio fijo bajo los descuentos (AskForInvoiceTip). */
@Composable
fun AskForInvoiceTip(modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedShape(16.dp))
            .background(MonAviTheme.colors.secondarySystemGroupedBackground)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Outlined.FindInPage, contentDescription = null, tint = MonAviBrand.primary, modifier = Modifier.size(24.dp))
        Text(
            tr("Pide siempre tu factura fiscal al pagar y escanéala: cada factura te da cashback para canjear premios."),
            style = MonAviTheme.type.footnote,
            color = MonAviTheme.colors.secondaryLabel,
        )
    }
}

/** Producto canjeable (RewardItemCard): comercio, foto, nombre, costo, descripción y acciones. */
@Composable
fun RewardItemCard(
    item: RewardItem,
    balance: Int,
    isRedeeming: Boolean,
    onDirections: () -> Unit,
    onRedeem: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MonAviTheme.colors
    val missing = RewardsMath.pointsMissing(item.pointsCost, balance)
    RewardCardSurface(modifier) {
        MerchantHeader(item) {
            // Solo los comercios viejos en puntos llevan etiqueta: lo normal (1.0.3) es cashback.
            if (item.currency == RewardCurrency.PUNTOS) RewardCurrencyBadge(item.currency)
        }
        PhotoWithBadge(item)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.name, style = MonAviTheme.type.headline, color = colors.label, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                RewardPointsPill(item.pointsCost, item.currency)
            }
            val description = item.itemDescription
            if (!description.isNullOrEmpty()) {
                Text(description, style = MonAviTheme.type.subheadline, color = colors.secondaryLabel)
            }
            item.minPurchaseText?.let {
                IconLabel(it, Icons.Outlined.ShoppingCart, MonAviTheme.type.caption, colors.secondaryLabel)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RewardActionButton(tr("Cómo llegar"), Icons.Filled.Map, prominent = false, onClick = onDirections, modifier = Modifier.weight(1f))
                RewardActionButton(
                    if (item.isUnlockable) tr("Desbloquear") else tr("Canjear"),
                    if (item.isUnlockable) Icons.Filled.LockOpen else Icons.Filled.CardGiftcard,
                    prominent = true,
                    onClick = onRedeem,
                    modifier = Modifier.weight(1f),
                    enabled = missing <= 0 && !isRedeeming,
                )
            }
            if (missing > 0) RewardProgressBar(balance, item.pointsCost, item.currency)
        }
    }
}

/** Texto de premios de un comercio: "2 descuentos · $3.00 · $6.00 · 1 desbloqueado 🔓". */
internal fun partnerSummaryText(summary: PartnerMerchantSummary, balance: Int): String {
    val parts = mutableListOf<String>()
    summary.benefits.firstOrNull()?.let { benefit ->
        parts += if (summary.benefits.size == 1) benefit.name else tr("%@ descuentos", summary.benefits.size)
    }
    val affordable = summary.items.count { RewardsMath.canAfford(it.pointsCost, balance) }
    if (summary.items.isNotEmpty()) {
        val costs = summary.items.map { it.pointsCost }.toSortedSet().take(3)
        var text = costs.joinToString(" · ") { summary.currency.format(it) }
        if (affordable > 0) text += if (affordable == 1) tr(" · 1 desbloqueado 🔓") else tr(" · %@ desbloqueados 🔓", affordable)
        parts += text
    }
    return parts.joinToString(" · ")
}

/** Un comercio aliado en "Dónde canjear" (PartnerMerchantRow). */
@Composable
fun PartnerMerchantRow(
    summary: PartnerMerchantSummary,
    balance: Int,
    onDirections: () -> Unit,
    onShowRewards: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MonAviTheme.colors
    val affordable = summary.items.count { RewardsMath.canAfford(it.pointsCost, balance) }
    val nextGoal = summary.items.filter { it.pointsCost > balance }.minByOrNull { it.pointsCost }
    RewardCardSurface(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            RemoteMerchantLogo(summary.merchant?.logoUrl, summary.name, 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(summary.name, style = MonAviTheme.type.headline.rounded().weight(FontWeight.Bold), color = colors.label, maxLines = 2)
                val category = summary.merchant?.category
                if (!category.isNullOrEmpty()) Text(category, style = MonAviTheme.type.caption, color = colors.secondaryLabel)
                val address = summary.merchant?.address
                if (!address.isNullOrEmpty()) {
                    IconLabel(address, Icons.Outlined.Place, MonAviTheme.type.caption, colors.secondaryLabel, maxLines = 2)
                }
                RewardsMath.branchesText(summary.merchant)?.let {
                    Text(it, style = MonAviTheme.type.caption.weight(FontWeight.SemiBold), color = MonAviBrand.primary)
                }
            }
            if (summary.currency == RewardCurrency.PUNTOS) RewardCurrencyBadge(summary.currency)
        }
        Text(
            partnerSummaryText(summary, balance),
            style = MonAviTheme.type.subheadline,
            color = if (affordable > 0) MonAviBrand.primary else colors.secondaryLabel,
        )
        if (nextGoal != null) RewardProgressBar(balance, nextGoal.pointsCost, nextGoal.currency)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RewardActionButton(tr("Cómo llegar"), Icons.Filled.Map, prominent = false, onClick = onDirections, modifier = Modifier.weight(1f))
            RewardActionButton(
                if (summary.items.isEmpty()) tr("Ver descuentos") else tr("Ver premios"),
                if (summary.items.isEmpty()) Icons.Filled.Percent else Icons.Filled.CardGiftcard,
                prominent = true,
                onClick = onShowRewards,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Progreso de una tarjeta de la vitrina (`(balance, cost, currency)`). */
data class TileProgress(val balance: Int, val cost: Int, val currency: RewardCurrency)

/**
 * Tarjeta chica de la vitrina (MarketplaceOfferTile): foto, comercio, nombre (2 líneas
 * reservadas), costo, barra de "te faltan" y botón.
 */
@Composable
fun MarketplaceOfferTile(
    photoUrl: String?,
    kind: RewardKind,
    merchantName: String,
    title: String,
    costText: String,
    buttonTitle: String,
    buttonEnabled: Boolean,
    progress: TileProgress?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Column(
        modifier
            .width(188.dp)
            .clip(ContinuousRoundedShape(18.dp))
            .background(colors.secondarySystemGroupedBackground)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        RemoteRewardPhoto(photoUrl, kind, Modifier.fillMaxWidth(), cornerRadius = 14.dp)
        Text(merchantName, style = type.caption2, color = colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // `.lineLimit(2, reservesSpace: true)`.
        Text(
            title,
            style = type.subheadline.weight(FontWeight.SemiBold),
            color = colors.label,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(costText, style = type.caption.weight(FontWeight.Bold), color = MonAviBrand.primaryDark)
        if (progress != null) RewardProgressBar(progress.balance, progress.cost, progress.currency, compact = true)
        Spacer(Modifier.height(0.dp))
        RewardActionButton(
            buttonTitle,
            icon = null,
            prominent = true,
            onClick = onClick,
            enabled = buttonEnabled,
            height = 34.dp,
            textStyle = type.caption.weight(FontWeight.Bold),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
