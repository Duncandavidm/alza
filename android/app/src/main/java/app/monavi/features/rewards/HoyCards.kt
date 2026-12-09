package app.monavi.features.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.monavi.core.Cashback
import app.monavi.core.i18n.tr
import app.monavi.data.model.PointsBalance
import app.monavi.data.model.RewardItem
import app.monavi.data.model.RewardsMath
import app.monavi.data.model.WelcomeMissionClaimResult
import app.monavi.data.model.WelcomeMissionStatus
import app.monavi.data.repo.CardPointsRepository
import app.monavi.data.repo.RewardsRepository
import app.monavi.features.settings.ErrorAlert
import app.monavi.ui.components.CelebrationEvent
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.monospacedDigit
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight

// Tarjetas de Premios que se muestran en Hoy (las coloca quien porta Hoy):
// - MonAvi/Features/Rewards/RewardsForYouCard.swift ("Premios para ti").
// - MonAvi/Features/Dashboard/WelcomeMissionCard.swift ("Misión de bienvenida").

/** Lo que muestra "Premios para ti": hasta 5 productos y los saldos con que se calcularon. */
data class FeaturedRewards(val items: List<RewardItem>, val balance: PointsBalance) {
    companion object {
        val EMPTY = FeaturedRewards(emptyList(), PointsBalance.zero(""))

        /** Liviano y tolerante: cualquier error devuelve [EMPTY] y la tarjeta no se muestra. */
        suspend fun load(userId: String, limit: Int = 5): FeaturedRewards {
            val items = runCatching { RewardsRepository.fetchItems() }.getOrNull()
            if (items.isNullOrEmpty()) return EMPTY
            val balance = CardPointsRepository.fetchBalance(userId)
            return FeaturedRewards(RewardsMath.featured(items, balance.confirmedPoints, balance.habitPoints, limit), balance)
        }
    }
}

/**
 * "Premios para ti": carrusel compacto que lleva al catálogo ([onOpenRewards] abre
 * [RewardsEntry]). Quien lo usa lo esconde cuando `items` está vacío.
 */
@Composable
fun RewardsForYouCard(items: List<RewardItem>, balance: PointsBalance, onOpenRewards: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MarketplaceHeader(tr("Premios para ti"), tr("Ver todos"), onOpenRewards)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            items.forEach { item -> RewardForYouTile(item, balance, onOpenRewards) }
        }
    }
}

@Composable
private fun RewardForYouTile(item: RewardItem, balance: PointsBalance, onClick: () -> Unit) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    val available = balance.spendable(item.currency)
    Column(
        Modifier
            .width(160.dp)
            .clip(ContinuousRoundedShape(16.dp))
            .background(colors.secondarySystemBackground)
            .iosClickable(pressedAlpha = 0.7f, onClick = onClick)
            .padding(10.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            RemoteRewardPhoto(item.photoUrl, item.kind, Modifier.width(140.dp), cornerRadius = 12.dp)
            RemainingBadge(item.remaining, Modifier.padding(6.dp))
        }
        Text(item.name, style = type.subheadline.weight(FontWeight.SemiBold), color = colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(item.merchantName, style = type.caption, color = colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        RewardPointsPill(item.pointsCost, item.currency)
        RewardProgressBar(available, item.pointsCost, item.currency, compact = true)
    }
}

/** Estado y acciones de la misión de bienvenida (WelcomeMissionViewModel). */
class WelcomeMissionModel(
    private val fetch: suspend () -> WelcomeMissionStatus? = { RewardsRepository.fetchWelcomeMission() },
    private val claimCall: suspend () -> WelcomeMissionClaimResult = { RewardsRepository.claimWelcomeMission() },
) {
    var status by mutableStateOf<WelcomeMissionStatus?>(null)
        private set
    var isClaiming by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    suspend fun refresh() { status = fetch() }

    /** El servidor revisa las 3 tareas y entrega el premio una sola vez. Devuelve la celebración. */
    suspend fun claim(): CelebrationEvent? {
        isClaiming = true
        try {
            val result = claimCall()
            if (!result.ok) {
                errorMessage = result.error ?: tr("No se pudo entregar tu premio. Intenta de nuevo.")
                refresh()
                return null
            }
            val reward = result.reward
            val merchant = result.merchant
            val message = if (result.kind == "cupon" && reward != null && merchant != null) {
                tr("Te ganaste %@ en %@. Lo tienes en «Mis canjes».", reward, merchant)
            } else {
                tr("Te ganaste %@ de cashback. ¡Sigue así!", Cashback.format(result.cashbackCents ?: 0))
            }
            // TODO: ReviewPrompter.happyMoment(WELCOME_MISSION) cuando haya reseñas en la app (etapa 3).
            refresh()
            return CelebrationEvent(emoji = "🎁", title = tr("¡Misión cumplida!"), message = message)
        } catch (e: Exception) {
            errorMessage = tr("No se pudo entregar tu premio. Intenta de nuevo.")
            return null
        } finally {
            isClaiming = false
        }
    }

    companion object {
        fun rewardText(status: WelcomeMissionStatus): String =
            status.reward?.let { tr("Premio: %@", it) } ?: tr("Premio: %@ de cashback", Cashback.format(status.cashbackCents))
    }
}

/**
 * Tarjeta de Hoy: 3 tareas para empezar con un premio. [onClaim] reclama (con
 * [WelcomeMissionModel.claim]) y muestra la celebración que devuelve; la X llama a [onHide].
 */
@Composable
fun WelcomeMissionCard(
    status: WelcomeMissionStatus,
    isClaiming: Boolean,
    onAddExpense: () -> Unit,
    onScanInvoice: () -> Unit,
    onAddBudget: () -> Unit,
    onHide: () -> Unit,
    onClaim: () -> Unit,
    modifier: Modifier = Modifier,
    errorMessage: String? = null,
    onDismissError: () -> Unit = {},
) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    val shape = ContinuousRoundedShape(18.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MonAviBrand.primary.copy(alpha = 0.08f))
            .border(1.dp, MonAviBrand.primary.copy(alpha = 0.25f), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🎯", style = type.headline)
            Text(tr("Misión de bienvenida"), style = type.headline.rounded().weight(FontWeight.Bold), color = colors.label, modifier = Modifier.weight(1f))
            Text(tr("%@ de 3", status.doneCount), style = type.subheadline.weight(FontWeight.SemiBold).monospacedDigit(), color = MonAviBrand.primaryDark)
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(colors.systemBackground.copy(alpha = 0.7f))
                    .iosClickable(onClick = onHide)
                    .semantics { contentDescription = tr("Ocultar misión de bienvenida") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = colors.secondaryLabel, modifier = Modifier.size(13.dp))
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(6.dp).clip(MonAviShapes.capsule).background(MonAviBrand.primary.copy(alpha = 0.15f))) {
            Box(Modifier.fillMaxHeight().width(maxWidth * (status.doneCount / 3f)).clip(MonAviShapes.capsule).background(MonAviBrand.primary))
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TaskRow(status.expenses >= 3, tr("Anota 3 gastos (%@/3)", minOf(status.expenses, 3)), Icons.Filled.EditNote, onAddExpense)
            TaskRow(status.invoice, tr("Escanea tu primera factura"), Icons.Filled.QrCodeScanner, onScanInvoice)
            TaskRow(status.budget, tr("Crea un presupuesto"), Icons.Outlined.AccountBalanceWallet, onAddBudget)
        }
        if (status.isComplete) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(MonAviShapes.capsule)
                    .background(MonAviBrand.primary)
                    .iosClickable(enabled = !isClaiming, onClick = onClaim)
                    .padding(vertical = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isClaiming) {
                    IosActivityIndicator(color = Color.White)
                } else {
                    Text("🎁", style = type.headline)
                    Text(tr("Reclamar mi premio"), style = type.headline, color = Color.White)
                }
            }
        } else {
            IconLabel(WelcomeMissionModel.rewardText(status), Icons.Filled.CardGiftcard, type.footnote.weight(FontWeight.SemiBold), colors.secondaryLabel)
        }
    }
    ErrorAlert(errorMessage, onDismissError)
}

@Composable
private fun TaskRow(done: Boolean, title: String, icon: ImageVector, onClick: () -> Unit) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    Row(
        Modifier.fillMaxWidth().iosClickable(enabled = !done, pressedAlpha = 0.5f, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
            Icon(if (done) Icons.Filled.CheckCircle else icon, contentDescription = null, tint = if (done) MonAviBrand.primary else colors.secondaryLabel, modifier = Modifier.size(20.dp))
        }
        Text(
            title,
            style = type.subheadline.weight(FontWeight.Medium).copy(textDecoration = if (done) TextDecoration.LineThrough else null),
            color = if (done) colors.secondaryLabel else colors.label,
            modifier = Modifier.weight(1f),
        )
        if (!done) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.tertiaryLabel, modifier = Modifier.size(16.dp))
    }
}
