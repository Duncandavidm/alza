package app.monavi.features.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAddAlt1
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.monavi.core.i18n.tr
import app.monavi.data.Backend
import app.monavi.data.model.BrandCampaign
import app.monavi.data.model.PointsBalance
import app.monavi.data.model.RewardsMath
import app.monavi.data.repo.BrandCampaignsRepository
import app.monavi.data.repo.CardPointsRepository
import app.monavi.data.repo.RewardsRepository
import app.monavi.features.dgi.DgiReceiptsListScreen
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.MarketStudyConsentPrompt
import app.monavi.features.settings.MarketStudyConsentScreen
import app.monavi.features.settings.ReferralScreen
import app.monavi.features.settings.SettingsPage
import app.monavi.features.settings.rememberSettingsPreferences
import app.monavi.ui.LocalAppState
import app.monavi.ui.components.GroupedSection
import app.monavi.ui.components.ListRow
import app.monavi.ui.components.TrialLockedBanner
import app.monavi.ui.components.TrialUnlockText
import app.monavi.ui.components.iosClickable
import app.monavi.ui.components.trialLocked
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.monospacedDigit
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

// Port de MonAvi/Features/Points/PointsHubView.swift + PointsViewModel.swift ("Cashback y cupones").
// La sección "Conecta tus pagos con Wallet" (WalletAutomationGuideView, Atajos de iOS) no existe
// en Android.

data class PointsHubUiState(
    val balance: PointsBalance = PointsBalance.zero(""),
    val brandCampaigns: List<BrandCampaign> = emptyList(),
    /** Cupones, regalos y canjes listos para usar. */
    val activeCodesCount: Int = 0,
    val isInFreeTrial: Boolean = false,
    val errorMessage: String? = null,
)

private enum class PointsRoute { Rewards, MyRedemptions, SavingsGoals, Receipts, Referral }

/**
 * "Cashback y cupones" (PointsHubView). La primera vez sin decisión pide el consentimiento del
 * estudio de mercado anónimo (MarketStudyConsentScreen de Ajustes).
 */
@Composable
fun PointsHubScreen(onBack: (() -> Unit)?, destinations: RewardsDestinations = remember { RewardsDestinations() }) {
    val appState = LocalAppState.current
    val prefs = rememberSettingsPreferences()
    val userId = appState?.currentUserId ?: runCatching { Backend.userId }.getOrNull()
    var state by remember { mutableStateOf(PointsHubUiState()) }
    var pushed by remember { mutableStateOf<PointsRoute?>(null) }
    var showConsent by remember { mutableStateOf(false) }

    suspend fun refresh() {
        val id = userId ?: return
        coroutineScope {
            val codes = async { runCatching { RewardsRepository.fetchMyRedemptions(id) }.getOrDefault(emptyList()) }
            val balance = CardPointsRepository.fetchBalance(id)
            // TODO: ReviewPrompter.happyMoment(FIRST_CASHBACK) cuando haya reseñas en la app (etapa 3).
            val campaigns = BrandCampaignsRepository.fetchActiveOrEmpty()
            state = state.copy(balance = balance, brandCampaigns = campaigns, activeCodesCount = RewardsMath.activeCodes(codes.await()).size)
        }
    }
    LaunchedEffect(userId) { refresh() }
    LaunchedEffect(userId) {
        val id = userId ?: return@LaunchedEffect
        if (!MarketStudyConsentPrompt.shouldShow(prefs, id)) return@LaunchedEffect
        MarketStudyConsentPrompt.markShown(prefs, id)
        showConsent = true
    }

    Box(Modifier.fillMaxSize()) {
        Refreshable(onRefresh = { refresh() }) {
            PointsHubContent(
                state = state.copy(isInFreeTrial = appState?.isInFreeTrial == true),
                onBack = onBack,
                onRewards = { pushed = PointsRoute.Rewards },
                onMyRedemptions = { pushed = PointsRoute.MyRedemptions },
                onSavingsGoals = { pushed = PointsRoute.SavingsGoals },
                onReceipts = { pushed = PointsRoute.Receipts },
                onReferral = { pushed = PointsRoute.Referral },
            )
        }
        PushedScreen(pushed) { route ->
            val back = { pushed = null }
            when (route) {
                PointsRoute.Rewards -> RewardsScreen(onBack = back, initialMode = RewardsMode.Merchants)
                PointsRoute.MyRedemptions -> MyRedemptionsScreen(onBack = back)
                PointsRoute.SavingsGoals -> destinations.savingsGoals(back)
                PointsRoute.Receipts -> DgiReceiptsListScreen(onBack = back)
                PointsRoute.Referral -> ReferralScreen(onBack = back)
            }
        }
        if (showConsent) {
            IosSheet(onDismissRequest = { showConsent = false }, dismissible = false) {
                MarketStudyConsentScreen(onDecided = {}, onDismiss = { showConsent = false })
            }
        }
    }
}

@Composable
fun PointsHubContent(
    state: PointsHubUiState,
    onBack: (() -> Unit)?,
    onRewards: () -> Unit = {},
    onMyRedemptions: () -> Unit = {},
    onSavingsGoals: () -> Unit = {},
    onReceipts: () -> Unit = {},
    onReferral: () -> Unit = {},
) {
    SettingsPage(title = tr("Cashback y cupones"), onBack = onBack) {
        Box(Modifier.padding(horizontal = MonAviDimens.screenPadding)) { RewardBalancesHeader(state.balance) }
        // Prueba gratis: se ven, pero se desbloquean con el plan pagado.
        if (state.isInFreeTrial) {
            Box(Modifier.padding(horizontal = MonAviDimens.screenPadding)) { TrialLockedBanner(TrialUnlockText.bannerDetail(null)) }
        }
        GroupedSection(
            footer = if (state.activeCodesCount > 0) {
                tr("Toca Mis cupones y canjes para ver tu código y muéstralo en caja. Pide siempre tu factura fiscal.")
            } else {
                tr("Mis cupones y canjes se activa cuando ganes un cupón o canjees un premio. Te avisaremos.")
            },
        ) {
            RewardsCardRow(onRewards)
            RowSeparator(52.dp)
            MyCouponsRow(state.activeCodesCount, onMyRedemptions)
        }
        GroupedSection(
            header = tr("Gana cupones"),
            footer = tr("Ahorrar parte de tus ingresos, cumplir tus metas a tiempo y tus presupuestos te da cupones de descuento en comercios aliados."),
        ) {
            ListRow(tr("Metas de ahorro"), icon = Icons.Filled.Payments, showsChevron = true, onClick = onSavingsGoals)
        }
        GroupedSection(header = tr("Gana cashback"), footer = tr("Ganas 1% de cashback de cada factura que escaneas.")) {
            ListRow(tr("Facturas que suman"), icon = Icons.Filled.QrCodeScanner, showsChevron = true, onClick = onReceipts)
            RowSeparator(52.dp)
            ListRow(tr("Invita amigos y gana cashback"), icon = Icons.Filled.PersonAddAlt1, showsChevron = true, onClick = onReferral)
        }
        if (state.brandCampaigns.isNotEmpty()) {
            GroupedSection(header = tr("Ofertas de marcas")) {
                state.brandCampaigns.forEachIndexed { index, campaign ->
                    if (index > 0) RowSeparator()
                    BrandCampaignCard(campaign, Modifier.trialLocked(state.isInFreeTrial))
                }
            }
        }
        state.errorMessage?.let { message ->
            GroupedSection {
                Text(message, style = MonAviTheme.type.body, color = MonAviTheme.colors.systemRed, modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp))
            }
        }
    }
}

/** Entrada destacada a "Dónde canjear" (comercios, descuentos y premios). */
@Composable
private fun RewardsCardRow(onClick: () -> Unit) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .iosClickable(pressedAlpha = 0.5f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(MonAviBrand.headerGradient), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Storefront, contentDescription = null, tint = MonAviBrand.accentOnDark, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(tr("Dónde canjear"), style = type.headline.rounded().weight(FontWeight.Bold), color = colors.label)
            Text(tr("Comercios aliados con descuentos por ser de MonAvi y premios con tu cashback"), style = type.caption, color = colors.secondaryLabel)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.tertiaryLabel, modifier = Modifier.size(20.dp))
    }
}

/** Bloqueado sin cupones activos; con cupones, el número en rojo invita a entrar. */
@Composable
private fun MyCouponsRow(count: Int, onClick: () -> Unit) {
    if (count > 0) {
        ListRow(
            tr("Mis cupones y canjes"),
            icon = Icons.Filled.ConfirmationNumber,
            showsChevron = true,
            onClick = onClick,
            trailing = {
                val label = RewardsMath.giftCountText(count)
                Box(
                    Modifier
                        .heightIn(min = 24.dp)
                        .widthIn(min = 24.dp)
                        .clip(MonAviShapes.capsule)
                        .background(MonAviTheme.colors.systemRed)
                        .padding(horizontal = 8.dp)
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$count", style = MonAviTheme.type.footnote.weight(FontWeight.Bold).monospacedDigit(), color = Color.White)
                }
            },
        )
    } else {
        Box(Modifier.semantics(mergeDescendants = true) { contentDescription = tr("Mis cupones y canjes, bloqueado: aún no tienes cupones") }) {
            ListRow(
                tr("Mis cupones y canjes"),
                icon = Icons.Filled.ConfirmationNumber,
                iconTint = MonAviTheme.colors.secondaryLabel,
                titleColor = MonAviTheme.colors.secondaryLabel,
                trailing = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MonAviTheme.colors.secondaryLabel, modifier = Modifier.size(14.dp)) },
            )
        }
    }
}
