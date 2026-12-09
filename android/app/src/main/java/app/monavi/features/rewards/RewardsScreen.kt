package app.monavi.features.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.monavi.core.i18n.tr
import app.monavi.core.rewards.PartnerMerchantSummary
import app.monavi.data.Backend
import app.monavi.data.model.BenefitEntry
import app.monavi.data.model.BenefitState
import app.monavi.data.model.BenefitsMath
import app.monavi.data.model.RewardItem
import app.monavi.data.model.RewardsMath
import app.monavi.features.auth.EmailVerificationSheet
import app.monavi.features.dgi.DgiScanEntry
import app.monavi.features.settings.AlertButton
import app.monavi.features.settings.GlassCircleButton
import app.monavi.features.settings.IosAlert
import app.monavi.features.settings.ReferralScreen
import app.monavi.features.settings.openUrl
import app.monavi.ui.LocalAppState
import app.monavi.ui.components.TrialLockedBanner
import app.monavi.ui.components.TrialUnlockText
import app.monavi.ui.components.iosClickable
import app.monavi.ui.components.trialLocked
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch

// Port de MonAvi/Features/Rewards/RewardsView.swift ("Dónde canjear" / "Descuentos para ti").

/** Lo que la pantalla le pide a quien la contiene (toolbar, banners, filtros, botones). */
interface RewardsActions {
    fun back() {}
    fun openMyRedemptions() {}
    fun openReferral() {}
    fun selectMode(mode: RewardsMode) {}
    fun selectCategory(category: String?) {}
    fun clearMerchantFilter() {}
    fun showMerchant(summary: PartnerMerchantSummary) {}
    fun showMerchantRewards(merchantId: String) {}
    fun showAllMerchants() {}
    fun benefitPrimary(entry: BenefitEntry) {}
    fun askToRedeem(item: RewardItem) {}
    fun directions(item: RewardItem) {}
    fun scanInvoice() {}
    fun retry() {}
    suspend fun refresh() {}
}

/**
 * "Dónde canjear" (RewardsView). [initialMode] = Descuentos abre "Descuentos para ti".
 * Abre "Mis cupones y canjes", "Invita amigos", el código del canje y el escáner de facturas.
 */
@Composable
fun RewardsScreen(
    onBack: (() -> Unit)?,
    initialMode: RewardsMode = RewardsMode.Merchants,
    backend: RewardsBackend = SupabaseRewardsBackend,
) {
    val appState = LocalAppState.current
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val model = remember { RewardsModel(backend, initialMode) }
    val state = model.state
    val userId = appState?.currentUserId ?: runCatching { Backend.userId }.getOrNull()
    var pushed by remember { mutableStateOf<RewardsRoute?>(null) }
    var isScanningInvoice by remember { mutableStateOf(false) }

    LaunchedEffect(appState?.isInFreeTrial) { model.setFreeTrial(appState?.isInFreeTrial == true) }
    LaunchedEffect(userId) { model.refresh(userId) }

    val actions = remember(model, userId) {
        object : RewardsActions {
            override fun back() { onBack?.invoke() }
            override fun openMyRedemptions() { pushed = RewardsRoute.MyRedemptions }
            override fun openReferral() { pushed = RewardsRoute.Referral }
            override fun selectMode(mode: RewardsMode) = model.selectMode(mode)
            override fun selectCategory(category: String?) = model.selectCategory(category)
            override fun clearMerchantFilter() = model.clearMerchantFilter()
            override fun showMerchant(summary: PartnerMerchantSummary) = model.showMerchant(summary)
            override fun showMerchantRewards(merchantId: String) = model.showMerchantRewards(merchantId)
            override fun showAllMerchants() = model.showAllMerchants()
            override fun benefitPrimary(entry: BenefitEntry) {
                if (model.primaryAction(entry)) isScanningInvoice = true
            }
            override fun askToRedeem(item: RewardItem) = model.askToRedeem(item)
            override fun directions(item: RewardItem) {
                (model.directions(item) as? DirectionsAction.Open)?.let { context.openUrl(it.url) }
            }
            override fun scanInvoice() { isScanningInvoice = true }
            override fun retry() { scope.launch { model.refresh(userId) } }
            override suspend fun refresh() = model.refresh(userId)
        }
    }

    Box(Modifier.fillMaxSize()) {
        RewardsContent(state, actions)

        if (state.isRedeeming) BusyOverlay(state.redeemingText)

        val pendingItem = state.pendingItem
        if (state.isConfirming && pendingItem != null) {
            ConfirmationDialog(
                title = state.confirmationTitle,
                actions = listOf(
                    DialogAction(state.confirmButtonTitle(pendingItem)) {
                        scope.launch { model.redeem(pendingItem, userId, onError = view::errorHaptic) }
                    },
                ),
                onDismiss = model::closeConfirmation,
            )
        }
        val pendingBenefit = state.pendingBenefit
        if (state.isConfirmingBenefit && pendingBenefit != null) {
            ConfirmationDialog(
                title = BenefitsMath.confirmationTitle(pendingBenefit),
                message = tr("Úsalo en caja antes de pagar: el código dura 15 minutos. Pide tu factura fiscal para ganar cashback también."),
                actions = listOf(
                    DialogAction(tr("Generar mi código")) {
                        scope.launch { model.useBenefit(pendingBenefit, onError = view::errorHaptic) }
                    },
                ),
                onDismiss = model::closeConfirmation,
            )
        }
        if (state.directionsChoices.isNotEmpty()) {
            ConfirmationDialog(
                title = tr("¿A qué sucursal vas?"),
                actions = state.directionsChoices.map { option ->
                    DialogAction(option.subtitle?.let { "${option.title} — $it" } ?: option.title) { context.openUrl(option.url) }
                },
                onDismiss = model::dismissBranchChooser,
            )
        }
        state.redeemErrorMessage?.let { message ->
            IosAlert(
                title = tr("No se pudo canjear"),
                message = message,
                buttons = listOf(AlertButton(tr("OK"), bold = true, onClick = model::dismissRedeemError)),
                onDismissRequest = model::dismissRedeemError,
            )
        }
        if (state.isVerifyingEmail) {
            EmailVerificationSheet(
                onDismiss = {
                    model.finishEmailVerification()?.let { (item, isBenefit) ->
                        scope.launch {
                            if (isBenefit) model.useBenefit(item, view::errorHaptic) else model.redeem(item, userId, view::errorHaptic)
                        }
                    }
                },
                onVerified = model::emailVerified,
            )
        }
        state.presentedRedemption?.let { redemption ->
            RedemptionCodeSheet(
                redemption = redemption,
                celebrate = redemption.id == state.celebrateRedemptionId,
                onDismiss = { scope.launch { model.dismissRedemption() } },
            )
        }

        PushedScreen(pushed) { route ->
            when (route) {
                RewardsRoute.MyRedemptions -> MyRedemptionsScreen(onBack = { pushed = null })
                RewardsRoute.Referral -> ReferralScreen(onBack = { pushed = null })
            }
        }
        if (isScanningInvoice) {
            DgiScanEntry(onFinished = {
                isScanningInvoice = false
                scope.launch { model.refreshBenefits() }
            })
        }
    }
}

private enum class RewardsRoute { MyRedemptions, Referral }

/** El cuerpo de RewardsView sin estado propio (lo usan la pantalla y las capturas). */
@Composable
fun RewardsContent(state: RewardsUiState, actions: RewardsActions) {
    RewardsPage(
        title = state.navigationTitle,
        onBack = actions::back,
        trailing = {
            GlassCircleButton(Icons.Filled.ConfirmationNumber, tr("Mis cupones y canjes"), onClick = actions::openMyRedemptions, tint = MonAviBrand.primary)
        },
        onRefresh = actions::refresh,
    ) {
        RewardBalancesHeader(state.balance)
        if (state.isInFreeTrial) TrialLockedBanner(TrialUnlockText.bannerDetail(null))
        ReferralBanner(actions::openReferral)
        app.monavi.features.settings.SegmentedControl(
            options = RewardsMode.pickerModes,
            selected = state.pickerSelection,
            label = { it.title },
            onSelect = actions::selectMode,
        )
        val merchantFilter = state.merchantFilter
        if (merchantFilter != null && state.mode != RewardsMode.Merchants) {
            val name = state.merchantName(merchantFilter)
            Box(Modifier.fillMaxWidth()) {
                FilterChipPill("$name  ✕", selected = true, onClick = actions::clearMerchantFilter, icon = Icons.Filled.Storefront)
            }
        } else if (state.chipCategories.size > 1) {
            CategoryChips(state, actions)
        }
        Column(Modifier.trialLocked(state.isInFreeTrial), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            RewardsBody(state, actions)
        }
    }
}

/** Atajo a "Invita amigos" (mismo ReferralView que en Mi perfil). */
@Composable
private fun ReferralBanner(onClick: () -> Unit) {
    val colors = MonAviTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedShape(16.dp))
            .background(colors.secondarySystemGroupedBackground)
            .iosClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Filled.CardGiftcard, contentDescription = null, tint = MonAviBrand.primary, modifier = Modifier.size(22.dp))
        Text(
            tr("Invita amigos y gana cashback"),
            style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold),
            color = colors.label,
            modifier = Modifier.weight(1f),
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.secondaryLabel, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun CategoryChips(state: RewardsUiState, actions: RewardsActions) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChipPill(tr("Todos"), selected = state.selectedCategory == null, onClick = { actions.selectCategory(null) })
        state.chipCategories.forEach { category ->
            FilterChipPill(
                RewardsMath.categoryTitle(category, state.categoryInfo),
                selected = state.selectedCategory == category,
                onClick = { actions.selectCategory(category) },
            )
        }
    }
}

/** `content`: descuentos, comercios, premios o el estado vacío / de error. */
@Composable
private fun ColumnScope.RewardsBody(state: RewardsUiState, actions: RewardsActions) {
    when {
        state.mode == RewardsMode.Benefits -> BenefitsBody(state, actions)
        state.mode == RewardsMode.Merchants && state.merchantSummaries.isNotEmpty() -> MerchantsList(state, actions)
        !state.hasLoaded && state.items.isEmpty() -> LoadingLabel(tr("Cargando comercios…"), Modifier.padding(top = 40.dp))
        state.errorMessage != null && state.items.isEmpty() -> UnavailableView(
            title = tr("Algo salió mal"),
            icon = Icons.Filled.WifiOff,
            description = state.errorMessage,
            modifier = Modifier.padding(top = 24.dp),
        ) {
            RewardActionButton(tr("Reintentar"), icon = null, prominent = true, onClick = actions::retry, height = 36.dp)
        }
        state.items.isEmpty() -> EmptyState(state)
        state.mode == RewardsMode.Merchants -> MerchantsList(state, actions)
        state.visibleItems.isEmpty() -> EmptyState(state)
        else -> state.visibleItems.forEach { item ->
            RewardItemCard(
                item = item,
                balance = state.spendableBalance(item),
                isRedeeming = state.isRedeeming,
                onDirections = { actions.directions(item) },
                onRedeem = { actions.askToRedeem(item) },
            )
        }
    }
}

@Composable
private fun EmptyState(state: RewardsUiState) {
    if (state.items.isEmpty()) {
        UnavailableView(
            title = tr("Pronto habrá comercios aliados"),
            icon = Icons.Outlined.CardGiftcard,
            description = tr("Pronto verás aquí los comercios aliados donde canjear tu cashback."),
            modifier = Modifier.padding(top = 24.dp),
        )
    } else {
        UnavailableView(
            title = tr("Nada en esta categoría"),
            icon = Icons.Filled.FilterList,
            description = tr("Prueba con otra categoría o toca \"Todos\"."),
            modifier = Modifier.padding(top = 24.dp),
        )
    }
}

@Composable
private fun MerchantsList(state: RewardsUiState, actions: RewardsActions) {
    state.merchantSummaries.forEach { summary ->
        val sample = summary.items.firstOrNull() ?: summary.benefits.first()
        PartnerMerchantRow(
            summary = summary,
            balance = state.spendableBalance(sample),
            onDirections = { actions.directions(sample) },
            onShowRewards = { actions.showMerchant(summary) },
        )
    }
}

@Composable
private fun BenefitsBody(state: RewardsUiState, actions: RewardsActions) {
    val response = state.benefits
    if (!state.hasLoaded && response.benefits.isEmpty()) {
        LoadingLabel(tr("Cargando descuentos…"), Modifier.padding(top = 40.dp))
        return
    }
    if (!response.unlocked && response.benefits.isNotEmpty()) {
        BenefitsUnlockCard(bestDiscount = BenefitsMath.bestPercentText(response.benefits), onScan = actions::scanInvoice)
    }
    when {
        response.benefits.isEmpty() -> UnavailableView(
            title = tr("Pronto habrá descuentos"),
            icon = Icons.Filled.Percent,
            description = tr("Aquí verás los descuentos que te dan los comercios aliados por ser de MonAvi."),
            modifier = Modifier.padding(top = 12.dp),
        )
        state.merchantFilter == null && state.selectedCategory == null -> Marketplace(state, actions)
        else -> {
            state.visibleBenefits.forEach { entry ->
                BenefitCard(
                    entry = entry,
                    state = BenefitsMath.state(entry, response.unlocked),
                    isWorking = state.isRedeeming,
                    onDirections = { actions.directions(entry.item) },
                    onPrimary = { actions.benefitPrimary(entry) },
                )
            }
            val category = state.selectedCategory
            if (state.merchantFilter == null && category != null) {
                RewardsMath.filter(state.items, category).forEach { item ->
                    RewardItemCard(
                        item = item,
                        balance = state.spendableBalance(item),
                        isRedeeming = state.isRedeeming,
                        onDirections = { actions.directions(item) },
                        onRedeem = { actions.askToRedeem(item) },
                    )
                }
            }
        }
    }
    AskForInvoiceTip()
}

/** Vitrina (Descuentos > Todos): fila de comercios y una fila por categoría. */
@Composable
private fun Marketplace(state: RewardsUiState, actions: RewardsActions) {
    val stores = PartnerMerchantSummary.group(state.items, state.benefitItems)
    if (stores.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MarketplaceHeader(tr("Comercios"), tr("Ver todos"), actions::showAllMerchants)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                stores.forEach { store ->
                    Column(
                        Modifier.width(78.dp).iosClickable(pressedAlpha = 0.7f) { actions.showMerchant(store) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        RemoteMerchantLogo(store.merchant?.logoUrl, store.name, 62.dp)
                        Text(
                            store.name,
                            style = MonAviTheme.type.caption.weight(FontWeight.SemiBold),
                            color = MonAviTheme.colors.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    val unlocked = state.benefits.unlocked
    val allItems = state.benefitItems + state.items
    val categories = RewardsMath.orderedCategories(RewardsMath.categories(allItems), state.categoryInfo)
    categories.forEach { category ->
        MarketplaceRow(
            title = RewardsMath.categoryTitle(category, state.categoryInfo),
            entries = state.benefits.benefits.filter { RewardsMath.filter(listOf(it.item), category).size == 1 },
            items = RewardsMath.filter(state.items, category),
            unlocked = unlocked,
            state = state,
            actions = actions,
            seeAll = { actions.selectCategory(category) },
        )
    }
    val known = categories.toSet()
    val uncategorized: (RewardItem) -> Boolean = { item -> (item.merchant?.category?.trim() ?: "") !in known }
    MarketplaceRow(
        title = tr("Más beneficios"),
        entries = state.benefits.benefits.filter { uncategorized(it.item) },
        items = state.items.filter(uncategorized),
        unlocked = unlocked,
        state = state,
        actions = actions,
        seeAll = null,
    )
}

@Composable
private fun MarketplaceRow(
    title: String,
    entries: List<BenefitEntry>,
    items: List<RewardItem>,
    unlocked: Boolean,
    state: RewardsUiState,
    actions: RewardsActions,
    seeAll: (() -> Unit)?,
) {
    if (entries.isEmpty() && items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MarketplaceHeader(title, if (seeAll == null) null else tr("Ver todo"), seeAll ?: {})
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            entries.forEach { entry -> BenefitTile(entry, unlocked, state, actions) }
            items.forEach { item -> CashbackTile(item, state, actions) }
        }
    }
}

/** Descuento o bono gratis por ser de MonAvi. */
@Composable
private fun BenefitTile(entry: BenefitEntry, unlocked: Boolean, state: RewardsUiState, actions: RewardsActions) {
    val (title, enabled) = when (BenefitsMath.state(entry, unlocked)) {
        BenefitState.Locked -> tr("Desbloquear") to true
        BenefitState.Available -> tr("Usar") to true
        is BenefitState.Active -> tr("Ver código") to true
        is BenefitState.Cooldown -> tr("Disponible pronto") to false
        BenefitState.UsedUp -> tr("Ya lo usaste") to false
    }
    MarketplaceOfferTile(
        photoUrl = entry.item.photoUrl,
        kind = entry.item.kind,
        merchantName = entry.item.merchantName,
        title = entry.item.name,
        costText = tr("Gratis"),
        buttonTitle = title,
        buttonEnabled = enabled && !state.isRedeeming,
        progress = null,
        onClick = { actions.benefitPrimary(entry) },
    )
}

/** Descuento, bono o producto que se desbloquea con cashback. */
@Composable
private fun CashbackTile(item: RewardItem, state: RewardsUiState, actions: RewardsActions) {
    val balance = state.spendableBalance(item)
    val affordable = RewardsMath.canAfford(item.pointsCost, balance)
    MarketplaceOfferTile(
        photoUrl = item.photoUrl,
        kind = item.kind,
        merchantName = item.merchantName,
        title = item.name,
        costText = item.formattedCost,
        buttonTitle = if (affordable) (if (item.isUnlockable) tr("Desbloquear") else tr("Canjear")) else tr("Ver"),
        buttonEnabled = !state.isRedeeming,
        progress = if (affordable) null else TileProgress(balance, item.pointsCost, item.currency),
        onClick = { if (affordable) actions.askToRedeem(item) else actions.showMerchantRewards(item.merchantId) },
    )
}
