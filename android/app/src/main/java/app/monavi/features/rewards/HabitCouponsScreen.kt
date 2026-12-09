package app.monavi.features.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.i18n.tr
import app.monavi.core.rewards.HabitCouponsMath
import app.monavi.data.model.FinancialMonth
import app.monavi.data.model.HabitCouponRule
import app.monavi.data.model.HabitCouponsResponse
import app.monavi.data.repo.RewardsRepository
import app.monavi.features.settings.SettingsPage
import app.monavi.ui.components.GroupedSection
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.IosProgressBar
import app.monavi.ui.components.ListRow
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import kotlin.math.roundToInt

// Port de MonAvi/Features/Rewards/HabitCouponsView.swift ("Cupones por hábitos").

/**
 * "Cupones por buenos hábitos": lo que se puede ganar y cómo va el mes. Abre "Mis cupones y
 * canjes" y "Metas de ahorro" (de otro grupo, en [destinations]).
 */
@Composable
fun HabitCouponsScreen(onBack: () -> Unit, destinations: RewardsDestinations = remember { RewardsDestinations() }) {
    var response by remember { mutableStateOf(HabitCouponsResponse.EMPTY) }
    var hasLoaded by remember { mutableStateOf(false) }
    var pushed by remember { mutableStateOf<String?>(null) }
    suspend fun refresh() {
        response = RewardsRepository.fetchHabitCoupons()
        hasLoaded = true
    }
    LaunchedEffect(Unit) { refresh() }
    Box(Modifier.fillMaxSize()) {
        Refreshable(onRefresh = { refresh() }) {
            HabitCouponsContent(response, hasLoaded, onBack, onMyRedemptions = { pushed = "codes" }, onSavingsGoals = { pushed = "goals" })
        }
        PushedScreen(pushed) { route ->
            if (route == "codes") MyRedemptionsScreen(onBack = { pushed = null }) else destinations.savingsGoals { pushed = null }
        }
    }
}

@Composable
fun HabitCouponsContent(
    response: HabitCouponsResponse,
    hasLoaded: Boolean,
    onBack: (() -> Unit)?,
    onMyRedemptions: () -> Unit,
    onSavingsGoals: () -> Unit,
) {
    SettingsPage(title = tr("Cupones por hábitos"), onBack = onBack) {
        response.thisMonth?.let { HealthCard(it) }
        GroupedSection(
            header = tr("Cupones que puedes ganar"),
            footer = tr("Los cupones los paga MonAvi y se entregan solos cuando cumples. Te avisamos y aparecen en Mis cupones y canjes con su código para caja."),
        ) {
            when {
                !hasLoaded -> Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) { IosActivityIndicator() }
                response.rules.isEmpty() -> Text(
                    tr("Pronto habrá cupones para ganar con tus buenos hábitos. Mientras tanto, sigue anotando tus movimientos y ahorrando."),
                    style = MonAviTheme.type.body,
                    color = MonAviTheme.colors.secondaryLabel,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                )
                else -> response.rules.forEachIndexed { index, rule ->
                    if (index > 0) RowSeparator(72.dp)
                    CouponRow(rule, response.thisMonth)
                }
            }
        }
        GroupedSection {
            ListRow(tr("Mis cupones y canjes"), icon = Icons.Filled.ConfirmationNumber, showsChevron = true, onClick = onMyRedemptions)
            RowSeparator(52.dp)
            ListRow(tr("Metas de ahorro"), icon = Icons.Filled.Payments, showsChevron = true, onClick = onSavingsGoals)
        }
    }
}

@Composable
private fun HealthCard(month: FinancialMonth) {
    val type = MonAviTheme.type
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = MonAviDimens.screenPadding)
            .clip(ContinuousRoundedShape(20.dp))
            .background(MonAviBrand.headerGradient)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(tr("Tu salud financiera este mes"), style = type.subheadline.weight(FontWeight.SemiBold), color = MonAviBrand.onDarkSurface.copy(alpha = 0.9f))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${month.score.roundToInt()}", style = type.largeTitle.rounded().copy(fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold), color = MonAviBrand.onDarkSurface, modifier = Modifier.alignByBaseline())
            Text("/ 100", style = type.headline, color = MonAviBrand.accentOnDark, modifier = Modifier.alignByBaseline())
        }
        IosProgressBar(progress = (month.score.coerceIn(0.0, 100.0) / 100.0).toFloat(), tint = MonAviBrand.accentOnDark, track = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.2f))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Metric(tr("Ahorro"), month.savingsRate?.let { "${it.roundToInt()}%" } ?: "—")
            Metric(tr("Días"), "${month.loggedDays}")
            Metric(tr("Presupuestos"), "${month.budgetsMet}/${month.budgets}")
            Metric(tr("Facturas"), "${month.receipts}")
        }
    }
}

@Composable
private fun Metric(title: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, style = MonAviTheme.type.headline, color = MonAviBrand.onDarkSurface)
        Text(title, style = MonAviTheme.type.caption2, color = MonAviBrand.accentOnDark)
    }
}

@Composable
private fun CouponRow(rule: HabitCouponRule, month: FinancialMonth?) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RemoteMerchantLogo(rule.photoUrl ?: rule.merchantLogoUrl, rule.merchant, 44.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("%@ en %@", rule.coupon, rule.merchant), style = type.body.weight(FontWeight.SemiBold), color = colors.label)
            Text(rule.reason.take(1).uppercase() + rule.reason.drop(1), style = type.subheadline, color = colors.secondaryLabel)
            Text(HabitCouponsMath.progressText(rule, month), style = type.caption.weight(FontWeight.Medium), color = MonAviBrand.primaryDark)
            HabitCouponsMath.loggedDaysHint(rule, month)?.let { Text(it, style = type.caption, color = colors.secondaryLabel) }
            HabitCouponsMath.earnedText(rule.earnedCount)?.let {
                IconLabel(it, Icons.Filled.Verified, type.caption.weight(FontWeight.SemiBold), MonAviBrand.primary)
            }
        }
    }
}
