package app.monavi.features.rewards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.monavi.core.i18n.tr
import app.monavi.data.Backend
import app.monavi.data.model.RewardRedemption
import app.monavi.data.model.RewardRedemptionStatus
import app.monavi.data.model.RewardsMath
import app.monavi.features.settings.SettingsPage
import app.monavi.ui.LocalAppState
import app.monavi.ui.components.GiftBadge
import app.monavi.ui.components.GroupedSection
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import java.time.Instant

// Port de MonAvi/Features/Rewards/MyRedemptionsView.swift ("Mis cupones y canjes").

data class MyRedemptionsUiState(
    val redemptions: List<RewardRedemption> = emptyList(),
    val hasLoaded: Boolean = false,
    val errorMessage: String? = null,
)

/** Textos de cada fila (`detailText`). */
object MyRedemptionsText {
    fun detail(redemption: RewardRedemption, now: Instant = Instant.now()): String {
        val created = RewardDates.abbreviated(redemption.createdAt)
        if (redemption.isUsable(now)) {
            return tr("Código %@ · vence el %@", redemption.code, RewardDates.abbreviated(redemption.expiresAt))
        }
        val deliveredAt = redemption.deliveredAt
        if (redemption.status == RewardRedemptionStatus.ENTREGADO && deliveredAt != null) {
            val date = RewardDates.abbreviated(deliveredAt)
            return if (redemption.isDiscount) tr("Aplicado el %@", date) else tr("Entregado el %@", date)
        }
        if (redemption.isGift) return tr("Recibido el %@", created)
        return tr("Canjeado el %@", created)
    }
}

/** "Mis cupones y canjes": historial; tocar un código vigente lo vuelve a abrir. */
@Composable
fun MyRedemptionsScreen(onBack: () -> Unit, backend: RewardsBackend = SupabaseRewardsBackend) {
    val appState = LocalAppState.current
    val userId = appState?.currentUserId ?: runCatching { Backend.userId }.getOrNull()
    var state by remember { mutableStateOf(MyRedemptionsUiState()) }
    var presented by remember { mutableStateOf<RewardRedemption?>(null) }

    suspend fun refresh() {
        userId ?: return
        state = try {
            state.copy(redemptions = backend.fetchMyRedemptions(userId), errorMessage = null, hasLoaded = true)
        } catch (e: Exception) {
            state.copy(errorMessage = tr("No pudimos cargar tus canjes. Desliza hacia abajo para intentar de nuevo."), hasLoaded = true)
        }
    }
    LaunchedEffect(userId) { refresh() }

    Box(Modifier.fillMaxSize()) {
        Refreshable(onRefresh = { refresh() }) {
            MyRedemptionsContent(state, onBack, onOpen = { presented = it })
        }
        presented?.let { redemption ->
            RedemptionCodeSheet(redemption, celebrate = false, onDismiss = { presented = null }, backend = backend)
        }
    }
}

@Composable
fun MyRedemptionsContent(
    state: MyRedemptionsUiState,
    onBack: (() -> Unit)?,
    onOpen: (RewardRedemption) -> Unit,
    now: Instant = Instant.now(),
) {
    SettingsPage(title = tr("Mis cupones y canjes"), onBack = onBack) {
        val redemptions = state.redemptions
        when {
            !state.hasLoaded && redemptions.isEmpty() -> Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
                IosActivityIndicator()
            }
            state.errorMessage != null && redemptions.isEmpty() -> GroupedSection {
                Text(
                    state.errorMessage,
                    style = MonAviTheme.type.body,
                    color = MonAviBrand.alert,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                )
            }
            redemptions.isEmpty() -> UnavailableView(
                title = tr("Todavía no has canjeado nada"),
                icon = Icons.Outlined.ConfirmationNumber,
                description = tr("Cuando canjees tu cashback, uses un descuento o ganes un cupón, tus códigos aparecen aquí."),
                modifier = Modifier.padding(top = 24.dp),
            )
            else -> {
                val gifts = RewardsMath.activeGifts(redemptions, now)
                if (gifts.isNotEmpty()) GiftsSection(gifts, onOpen)
                GroupedSection(
                    header = if (gifts.isNotEmpty()) tr("Historial") else null,
                    footer = tr("Los códigos vencen a los 7 días. Si no lo usas a tiempo, te devolvemos tu cashback."),
                ) {
                    redemptions.forEachIndexed { index, redemption ->
                        if (index > 0) RowSeparator(72.dp)
                        RedemptionRow(redemption, now, onClick = if (redemption.isUsable(now)) ({ onOpen(redemption) }) else null)
                    }
                }
            }
        }
    }
}

/** "Tus cupones": regalos vigentes en forma de cupón, sin fondo de sección. */
@Composable
private fun GiftsSection(gifts: List<RewardRedemption>, onOpen: (RewardRedemption) -> Unit) {
    val colors = MonAviTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = MonAviDimens.screenPadding)) {
        Text(
            tr("Tus cupones").uppercase(),
            style = MonAviTheme.type.footnote,
            color = colors.secondaryLabel,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 7.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            gifts.forEach { gift -> GiftCouponCard(gift, onClick = { onOpen(gift) }) }
        }
        Text(
            tr("Cupones y regalos de MonAvi: no te cuestan nada. Toca uno para ver su código y muéstralo en caja."),
            style = MonAviTheme.type.footnote,
            color = colors.secondaryLabel,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp),
        )
    }
}

@Composable
private fun RedemptionRow(redemption: RewardRedemption, now: Instant, onClick: (() -> Unit)?) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.iosClickable(pressedAlpha = 0.5f, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RemoteMerchantLogo(redemption.displayMerchant?.logoUrl, redemption.merchantName, 40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (redemption.isGift) GiftBadge()
            Text(redemption.item?.name ?: tr("Producto canjeado"), style = type.body.weight(FontWeight.SemiBold), color = colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(redemption.merchantName, style = type.caption, color = colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val message = redemption.displayGiftMessage
            if (redemption.isGift && message != null) {
                Text(message, style = type.caption, color = colors.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(MyRedemptionsText.detail(redemption, now), style = type.caption, color = colors.secondaryLabel)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            RedemptionStatusBadge(redemption, now)
            Text(redemption.displayCostText, style = type.caption.weight(FontWeight.SemiBold), color = colors.secondaryLabel)
        }
    }
}
