package app.monavi.features.rewards

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Payments
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.monavi.data.model.BrandCampaign
import app.monavi.data.model.RewardRedemption
import app.monavi.features.settings.ComingSoonScreen

// Puntos de entrada públicos de Premios / Cashback (grupo E) para las demás pantallas.

/**
 * Pantallas de otros grupos que abren las de Premios. Por defecto "Próximamente"; el integrador
 * conecta las reales al unir las ramas.
 */
class RewardsDestinations(
    /** SavingsGoalsView ("Metas de ahorro"). */
    val savingsGoals: @Composable (onBack: () -> Unit) -> Unit = { ComingSoonScreen("Metas de ahorro", it, Icons.Filled.Payments) },
)

/** "Dónde canjear" (RewardsView, pestaña Comercios). */
@Composable
fun RewardsEntry(onBack: () -> Unit) = RewardsScreen(onBack = onBack, initialMode = RewardsMode.Merchants)

/** "Descuentos para ti" (RewardsView(initialMode: .benefits)). */
@Composable
fun BenefitsEntry(onBack: () -> Unit) = RewardsScreen(onBack = onBack, initialMode = RewardsMode.Benefits)

/** "Cashback y cupones" (PointsHubView). */
@Composable
fun CashbackEntry(onBack: () -> Unit, destinations: RewardsDestinations = remember { RewardsDestinations() }) =
    PointsHubScreen(onBack = onBack, destinations = destinations)

/** Alias de [CashbackEntry]: en iOS la carpeta se llama Points (el hub de puntos/cashback). */
@Composable
fun PointsEntry(onBack: () -> Unit, destinations: RewardsDestinations = remember { RewardsDestinations() }) =
    CashbackEntry(onBack, destinations)

/** "Mis cupones y canjes" (MyRedemptionsView). */
@Composable
fun MyRedemptionsEntry(onBack: () -> Unit) = MyRedemptionsScreen(onBack = onBack)

/** "Cupones por hábitos" (HabitCouponsView). */
@Composable
fun HabitCouponsEntry(onBack: () -> Unit, destinations: RewardsDestinations = remember { RewardsDestinations() }) =
    HabitCouponsScreen(onBack = onBack, destinations = destinations)

/** "Ofertas de marcas" (BrandCampaignsView), desde la fila de Hoy. */
@Composable
fun BrandCampaignsEntry(campaigns: List<BrandCampaign>, onBack: () -> Unit) = BrandCampaignsScreen(campaigns, onBack)

/** "Tu canje" como hoja (RedemptionCodeView), p. ej. desde una notificación de regalo. */
@Composable
fun RedemptionCodeEntry(redemption: RewardRedemption, onDismiss: () -> Unit, celebrate: Boolean = false) =
    RedemptionCodeSheet(redemption, celebrate, onDismiss)
