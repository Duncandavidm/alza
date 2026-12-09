package app.monavi.features.rewards

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.monavi.core.i18n.tr
import app.monavi.core.rewards.PartnerMerchantSummary
import app.monavi.data.model.BenefitEntry
import app.monavi.data.model.BenefitState
import app.monavi.data.model.BenefitsMath
import app.monavi.data.model.BenefitsResponse
import app.monavi.data.model.DirectionsOption
import app.monavi.data.model.MerchantCategory
import app.monavi.data.model.PointsBalance
import app.monavi.data.model.RedemptionStatusRow
import app.monavi.data.model.RewardItem
import app.monavi.data.model.RewardRedemption
import app.monavi.data.model.RewardsMath
import app.monavi.data.repo.CardPointsRepository
import app.monavi.data.repo.RewardsRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Lo que las pantallas de Premios piden al servidor (RewardsRepository + CardPointsRepository). */
interface RewardsBackend {
    suspend fun fetchItems(): List<RewardItem>
    suspend fun fetchBalance(userId: String): PointsBalance
    suspend fun fetchBenefitsOrEmpty(): BenefitsResponse
    suspend fun fetchCategoriesOrEmpty(): List<MerchantCategory>
    suspend fun redeem(item: RewardItem): RewardRedemption
    suspend fun useBenefit(item: RewardItem): RewardRedemption
    suspend fun fetchMyRedemptions(userId: String): List<RewardRedemption>
    suspend fun fetchRedemptionStatus(id: String): RedemptionStatusRow?
    fun requiresEmailVerification(error: Throwable): Boolean
    fun userMessage(error: Throwable): String
}

object SupabaseRewardsBackend : RewardsBackend {
    override suspend fun fetchItems() = RewardsRepository.fetchItems()
    override suspend fun fetchBalance(userId: String) = CardPointsRepository.fetchBalance(userId)
    override suspend fun fetchBenefitsOrEmpty() = RewardsRepository.fetchBenefitsOrEmpty()
    override suspend fun fetchCategoriesOrEmpty() = RewardsRepository.fetchCategoriesOrEmpty()
    override suspend fun redeem(item: RewardItem) = RewardsRepository.redeem(item)
    override suspend fun useBenefit(item: RewardItem) = RewardsRepository.useBenefit(item)
    override suspend fun fetchMyRedemptions(userId: String) = RewardsRepository.fetchMyRedemptions(userId)
    override suspend fun fetchRedemptionStatus(id: String) = RewardsRepository.fetchRedemptionStatus(id)
    override fun requiresEmailVerification(error: Throwable) = RewardsRepository.requiresEmailVerification(error)
    override fun userMessage(error: Throwable) = RewardsRepository.userMessage(error)
}

/** `RewardsView.Mode`: "Descuentos", "Premios" (los de un comercio) o "Comercios". */
enum class RewardsMode {
    Benefits,
    Rewards,
    Merchants;

    val title: String
        get() = when (this) {
            Benefits -> tr("Descuentos")
            Rewards -> tr("Premios")
            Merchants -> tr("Comercios")
        }

    companion object {
        /** Pestañas visibles: "Premios" ya no tiene pestaña propia (se abre desde cada comercio). */
        val pickerModes = listOf(Benefits, Merchants)
    }
}

/** Todo lo que pinta "Dónde canjear" / "Descuentos para ti" (RewardsView + RewardsViewModel). */
data class RewardsUiState(
    val items: List<RewardItem> = emptyList(),
    val benefits: BenefitsResponse = BenefitsResponse.EMPTY,
    val categoryInfo: List<MerchantCategory> = emptyList(),
    val balance: PointsBalance = PointsBalance.zero(""),
    val hasLoaded: Boolean = false,
    val errorMessage: String? = null,
    val selectedCategory: String? = null,
    val mode: RewardsMode = RewardsMode.Merchants,
    val merchantFilter: String? = null,
    val isInFreeTrial: Boolean = false,
    val isRedeeming: Boolean = false,
    /** Producto del diálogo "¿Canjear…?" (queda puesto mientras se canjea). */
    val pendingItem: RewardItem? = null,
    val isConfirming: Boolean = false,
    /** Descuento del diálogo "¿Usar…?". */
    val pendingBenefit: RewardItem? = null,
    val isConfirmingBenefit: Boolean = false,
    val presentedRedemption: RewardRedemption? = null,
    val celebrateRedemptionId: String? = null,
    val redeemErrorMessage: String? = null,
    val isVerifyingEmail: Boolean = false,
    val directionsChoices: List<DirectionsOption> = emptyList(),
) {
    val benefitItems: List<RewardItem> get() = benefits.benefits.map { it.item }

    /** Saldo que aplica a un producto según la moneda de su comercio. */
    fun spendableBalance(item: RewardItem): Int = balance.spendable(item.currency)

    /** La pestaña marcada: los premios de un comercio se muestran bajo "Comercios". */
    val pickerSelection: RewardsMode get() = if (mode == RewardsMode.Rewards) RewardsMode.Merchants else mode

    val navigationTitle: String
        get() = when (mode) {
            RewardsMode.Benefits -> tr("Descuentos para ti")
            RewardsMode.Rewards -> tr("Canjea tus premios")
            RewardsMode.Merchants -> tr("Dónde canjear")
        }

    /** Categorías de la pestaña actual, en el orden del panel. */
    val chipCategories: List<String>
        get() {
            val names = when (mode) {
                RewardsMode.Benefits -> RewardsMath.categories(benefitItems + items)
                RewardsMode.Rewards -> RewardsMath.categories(items)
                RewardsMode.Merchants -> RewardsMath.categories(items + benefitItems)
            }
            return RewardsMath.orderedCategories(names, categoryInfo)
        }

    /** Descuentos del comercio o de la categoría elegida (o todos). */
    val visibleBenefits: List<BenefitEntry>
        get() {
            val entries = benefits.benefits
            val merchant = merchantFilter
            val category = selectedCategory
            return when {
                merchant != null -> entries.filter { it.item.merchantId.equals(merchant, ignoreCase = true) }
                category != null -> {
                    val allowed = RewardsMath.filter(entries.map { it.item }, category).map { it.id }.toSet()
                    entries.filter { it.id in allowed }
                }
                else -> entries
            }
        }

    /** Comercios con premios o descuentos, de la categoría elegida. */
    val merchantSummaries: List<PartnerMerchantSummary>
        get() {
            val all = PartnerMerchantSummary.group(items, benefitItems)
            val category = selectedCategory ?: return all
            return all.filter { it.category?.trim() == category }
        }

    val visibleItems: List<RewardItem>
        get() {
            val merchant = merchantFilter ?: return RewardsMath.filter(items, selectedCategory)
            return items.filter { it.merchantId.equals(merchant, ignoreCase = true) }
        }

    /** Nombre del comercio del filtro ("Comercio" si no se encuentra). */
    fun merchantName(merchantId: String): String =
        (items + benefitItems).firstOrNull { it.merchantId.equals(merchantId, ignoreCase = true) }?.merchantName ?: tr("Comercio")

    val confirmationTitle: String
        get() {
            val item = pendingItem ?: return tr("¿Canjear este producto?")
            if (item.isUnlockable) {
                return tr(
                    "¿Desbloquear %@ en %@ por %@ de cashback? Lo usas en caja en los próximos %@ días.",
                    item.name, item.merchantName, item.formattedCost, "${item.unlockValidDays ?: 7}",
                )
            }
            return RewardsMath.confirmationTitle(item.name, item.merchantName, item.pointsCost, item.currency)
        }

    fun confirmButtonTitle(item: RewardItem): String =
        if (item.isUnlockable) tr("Desbloquear por %@", item.formattedCost) else tr("Canjear por %@", item.formattedCost)

    val redeemingText: String get() = if (pendingItem?.isUnlockable == true) tr("Desbloqueando…") else tr("Canjeando…")
}

/** Qué hacer al tocar "Cómo llegar". */
sealed class DirectionsAction {
    data class Open(val url: String) : DirectionsAction()
    data class ChooseBranch(val options: List<DirectionsOption>) : DirectionsAction()
    data object None : DirectionsAction()
}

/**
 * Estado y acciones de RewardsView (con RewardsViewModel adentro). Sin Android: se prueba con
 * un [RewardsBackend] falso.
 */
class RewardsModel(
    private val backend: RewardsBackend = SupabaseRewardsBackend,
    initialMode: RewardsMode = RewardsMode.Merchants,
) {
    var state by mutableStateOf(RewardsUiState(mode = initialMode))
        private set

    /** Producto/descuento que pidió verificar el correo; se reintenta al cerrar la hoja. */
    private var itemAwaitingVerification: RewardItem? = null
    private var benefitAwaitingVerification: RewardItem? = null
    private var didVerifyEmail = false

    fun setFreeTrial(value: Boolean) { state = state.copy(isInFreeTrial = value) }

    suspend fun refresh(userId: String?) {
        userId ?: return
        coroutineScope {
            val balanceTask = async { backend.fetchBalance(userId) }
            val benefitsTask = async { backend.fetchBenefitsOrEmpty() }
            val categoriesTask = async { backend.fetchCategoriesOrEmpty() }
            state = try {
                state.copy(items = backend.fetchItems(), errorMessage = null)
            } catch (e: Exception) {
                state.copy(errorMessage = tr("No pudimos cargar los comercios aliados. Desliza hacia abajo para intentar de nuevo."))
            }
            state = state.copy(
                balance = balanceTask.await(),
                benefits = benefitsTask.await(),
                categoryInfo = categoriesTask.await(),
                hasLoaded = true,
            )
        }
    }

    suspend fun refreshBenefits() { state = state.copy(benefits = backend.fetchBenefitsOrEmpty()) }

    suspend fun refreshBalance(userId: String) { state = state.copy(balance = backend.fetchBalance(userId)) }

    /** El selector de pestañas: quita el filtro de comercio y cambia de modo. */
    fun selectMode(mode: RewardsMode) {
        state = state.copy(merchantFilter = null, mode = mode)
        clearCategoryIfMissing()
    }

    /** "Ver todos" de la vitrina. */
    fun showAllMerchants() {
        state = state.copy(mode = RewardsMode.Merchants)
        clearCategoryIfMissing()
    }

    /** Cada pestaña tiene sus propias categorías (`.onChange(of: mode)`). */
    private fun clearCategoryIfMissing() {
        val selected = state.selectedCategory ?: return
        if (selected !in state.chipCategories) state = state.copy(selectedCategory = null)
    }

    fun selectCategory(category: String?) { state = state.copy(selectedCategory = category) }

    /** "Ver premios" / "Ver descuentos" de un comercio (o tocar su logo en la vitrina). */
    fun showMerchant(summary: PartnerMerchantSummary) {
        state = state.copy(merchantFilter = summary.id, mode = if (summary.items.isEmpty()) RewardsMode.Benefits else RewardsMode.Rewards)
        clearCategoryIfMissing()
    }

    /** "Ver" de un premio que todavía no alcanza: los premios de su comercio. */
    fun showMerchantRewards(merchantId: String) {
        state = state.copy(merchantFilter = merchantId, mode = RewardsMode.Rewards)
        clearCategoryIfMissing()
    }

    /** Quitar el chip del comercio: desde "Premios" se vuelve a la lista de comercios. */
    fun clearMerchantFilter() {
        state = state.copy(merchantFilter = null, mode = if (state.mode == RewardsMode.Rewards) RewardsMode.Merchants else state.mode)
        clearCategoryIfMissing()
    }

    /** Botón principal de un descuento. Devuelve true si hay que abrir el escáner de facturas. */
    fun primaryAction(entry: BenefitEntry): Boolean {
        when (val benefitState = BenefitsMath.state(entry, state.benefits.unlocked)) {
            BenefitState.Locked -> return true
            is BenefitState.Active -> state = state.copy(presentedRedemption = benefitState.redemption)
            BenefitState.Available -> state = state.copy(pendingBenefit = entry.item, isConfirmingBenefit = true)
            is BenefitState.Cooldown, BenefitState.UsedUp -> Unit
        }
        return false
    }

    fun askToRedeem(item: RewardItem) { state = state.copy(pendingItem = item, isConfirming = true) }

    /** Se cierra el diálogo (botón o "Cancelar"); el producto queda para el texto de "Canjeando…". */
    fun closeConfirmation() { state = state.copy(isConfirming = false, isConfirmingBenefit = false) }

    fun dismissRedeemError() { state = state.copy(redeemErrorMessage = null) }

    /** Al cerrar el código: se apaga la celebración y se recargan los descuentos. */
    suspend fun dismissRedemption() {
        state = state.copy(presentedRedemption = null, celebrateRedemptionId = null)
        refreshBenefits()
    }

    fun dismissBranchChooser() { state = state.copy(directionsChoices = emptyList()) }

    /** "Cómo llegar": un comercio con sucursales pide elegir; si no, abre el mapa. */
    fun directions(item: RewardItem): DirectionsAction {
        val options = RewardsMath.directionsOptions(item.merchant)
        if (options.size > 1) {
            state = state.copy(directionsChoices = options)
            return DirectionsAction.ChooseBranch(options)
        }
        val url = options.firstOrNull()?.url ?: RewardsMath.directionsURL(item.merchantName, null, null)
        return url?.let { DirectionsAction.Open(it) } ?: DirectionsAction.None
    }

    /** Canjea (RPC redeem_reward). `onError` = vibración de error de iOS. */
    suspend fun redeem(item: RewardItem, userId: String?, onError: () -> Unit = {}) {
        if (state.isRedeeming) return
        state = state.copy(isRedeeming = true, isConfirming = false, pendingItem = item)
        try {
            val redemption = backend.redeem(item)
            state = state.copy(isRedeeming = false, pendingItem = null, celebrateRedemptionId = redemption.id, presentedRedemption = redemption)
        } catch (e: Exception) {
            if (backend.requiresEmailVerification(e)) {
                // Primer canje con el correo sin verificar: pedir el código y reintentar este canje.
                itemAwaitingVerification = item
                didVerifyEmail = false
                state = state.copy(isRedeeming = false, isVerifyingEmail = true)
            } else {
                onError()
                state = state.copy(isRedeeming = false, redeemErrorMessage = backend.userMessage(e))
            }
        }
        if (userId != null) {
            if (state.redeemErrorMessage != null || item.maxRedemptions != null) {
                // "Se agotó" o un canje con cupo: se recarga el catálogo.
                refresh(userId)
            } else {
                refreshBalance(userId)
            }
        }
    }

    /** Usa un descuento (RPC use_benefit). */
    suspend fun useBenefit(item: RewardItem, onError: () -> Unit = {}) {
        if (state.isRedeeming) return
        state = state.copy(isRedeeming = true, isConfirmingBenefit = false)
        try {
            val redemption = backend.useBenefit(item)
            state = state.copy(isRedeeming = false, pendingBenefit = null, celebrateRedemptionId = redemption.id, presentedRedemption = redemption)
        } catch (e: Exception) {
            if (backend.requiresEmailVerification(e)) {
                benefitAwaitingVerification = item
                didVerifyEmail = false
                state = state.copy(isRedeeming = false, isVerifyingEmail = true)
            } else {
                onError()
                state = state.copy(isRedeeming = false, redeemErrorMessage = backend.userMessage(e))
            }
        }
        refreshBenefits()
    }

    fun emailVerified() { didVerifyEmail = true }

    /**
     * Al cerrar EmailVerificationSheet: si se verificó, devuelve lo que hay que reintentar
     * (el canje o el descuento pendiente).
     */
    fun finishEmailVerification(): Pair<RewardItem, Boolean>? {
        val item = itemAwaitingVerification
        val benefit = benefitAwaitingVerification
        val verified = didVerifyEmail
        itemAwaitingVerification = null
        benefitAwaitingVerification = null
        didVerifyEmail = false
        state = state.copy(isVerifyingEmail = false)
        if (!verified) return null
        return when {
            item != null -> item to false
            benefit != null -> benefit to true
            else -> null
        }
    }
}
