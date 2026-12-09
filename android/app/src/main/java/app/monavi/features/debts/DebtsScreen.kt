package app.monavi.features.debts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Edit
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.monavi.core.CreditCardMath
import app.monavi.core.Dec
import app.monavi.core.FinancialSnapshot
import app.monavi.core.L
import app.monavi.core.RecurringAmountParser
import app.monavi.core.dividedBy
import app.monavi.core.i18n.tr
import app.monavi.core.swiftDescription
import app.monavi.data.Backend
import app.monavi.data.model.Debt
import app.monavi.data.model.DebtPayoffStrategy
import app.monavi.data.model.DebtStatus
import app.monavi.features.insights.CelebrationCenterHost
import app.monavi.features.insights.ContentUnavailable
import app.monavi.features.insights.TextFieldAlert
import app.monavi.features.insights.money
import app.monavi.features.insights.rememberStringPreference
import app.monavi.features.onboarding.FormSection
import app.monavi.features.settings.ErrorAlert
import app.monavi.features.settings.GlassCircleButton
import app.monavi.features.settings.SegmentedControl
import app.monavi.features.settings.SettingsPage
import app.monavi.ui.components.IosProgressBar
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.math.BigDecimal

// Port de MonAvi/Features/Debts/DebtsView.swift.

/** Claves de `@AppStorage` de Deudas (las mismas de iOS). */
object DebtsKeys {
    const val STRATEGY = DebtPayoffStrategy.STORAGE_KEY
    const val EXTRA_PAYMENT = "monavi.debtExtraPayment"
}

/** Entrada pública: "Deudas" (Ajustes, Plan recomendado de Presupuestos). */
@Composable
fun DebtsEntry(onBack: () -> Unit) {
    DebtsScreen(onBack = onBack)
}

/** Lo que pinta DebtsView. */
data class DebtsUiState(
    val debts: List<Debt> = emptyList(),
    val isLoading: Boolean = false,
    val strategy: DebtPayoffStrategy = DebtPayoffStrategy.AVALANCHE,
    val extra: BigDecimal = BigDecimal.ZERO,
    val now: java.time.Instant = java.time.Instant.now(),
) {
    val totalActiveBalance: BigDecimal
        get() = debts.filter { it.status != DebtStatus.PAID_OFF }.fold(BigDecimal.ZERO) { acc, d -> acc + d.balance }
}

class DebtsActions(
    val onAdd: () -> Unit = {},
    val onStrategyChange: (DebtPayoffStrategy) -> Unit = {},
    val onExtraChange: (BigDecimal) -> Unit = {},
    val onAddLimit: (Debt) -> Unit = {},
    val onPay: (Debt) -> Unit = {},
    val onPaymentDay: (Debt) -> Unit = {},
    val onEdit: (Debt) -> Unit = {},
    val onDelete: (Debt) -> Unit = {},
)

@Composable
fun DebtsScreen(onBack: () -> Unit, viewModel: DebtsViewModel = viewModel()) {
    val scope = rememberCoroutineScope()
    var strategyRaw by rememberStringPreference(DebtsKeys.STRATEGY, DebtPayoffStrategy.AVALANCHE.raw)
    var extraRaw by rememberStringPreference(DebtsKeys.EXTRA_PAYMENT, "0")
    var showingAdd by remember { mutableStateOf(false) }
    var editingDebt by remember { mutableStateOf<Debt?>(null) }
    var limitDebt by remember { mutableStateOf<Debt?>(null) }
    var limitText by remember { mutableStateOf("") }
    var dayDebt by remember { mutableStateOf<Debt?>(null) }
    var dayText by remember { mutableStateOf("") }
    var paymentDebtId by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        val userId = Backend.userId ?: return
        scope.launch { viewModel.refresh(userId) }
    }
    LaunchedEffect(Unit) { refresh() }

    val state = DebtsUiState(
        debts = viewModel.debts,
        isLoading = viewModel.isLoading,
        strategy = DebtPayoffStrategy.fromRaw(strategyRaw) ?: DebtPayoffStrategy.AVALANCHE,
        extra = Dec.parse(extraRaw) ?: BigDecimal.ZERO,
    )
    CelebrationCenterHost {
        DebtsContent(
            state = state,
            onBack = onBack,
            actions = DebtsActions(
                onAdd = { showingAdd = true },
                onStrategyChange = { strategyRaw = it.raw },
                onExtraChange = { extraRaw = it.swiftDescription() },
                onAddLimit = {
                    limitText = ""
                    limitDebt = it
                },
                onPay = { paymentDebtId = it.id },
                onPaymentDay = {
                    dayText = it.paymentDay?.toString() ?: ""
                    dayDebt = it
                },
                onEdit = { editingDebt = it },
                onDelete = { debt -> scope.launch { viewModel.delete(debt) } },
            ),
        )
    }

    limitDebt?.let { debt ->
        TextFieldAlert(
            title = tr("Cupo total de %@", debt.creditor),
            message = tr("Con el cupo calculamos cuánto usas de tu tarjeta. Lo ideal es menos del 30%."),
            placeholder = tr("ej. 3000"),
            value = limitText,
            onValueChange = { limitText = it },
            onSave = {
                RecurringAmountParser.parse(limitText)?.let { limit -> scope.launch { viewModel.setCreditLimit(limit, debt) } }
                limitDebt = null
            },
            onCancel = { limitDebt = null },
        )
    }
    dayDebt?.let { debt ->
        TextFieldAlert(
            title = tr("¿Qué día del mes vence %@?", debt.creditor),
            message = tr("Te avisamos 3 días antes y el mismo día para registrar el pago y de qué cuenta salió."),
            placeholder = tr("ej. 15"),
            value = dayText,
            onValueChange = { dayText = it },
            onSave = {
                val day = dayText.filter { it.isDigit() }.toIntOrNull()
                if (day != null && day in 1..31) scope.launch { viewModel.setPaymentDay(day, debt) }
                dayDebt = null
            },
            onCancel = { dayDebt = null },
            keyboardType = KeyboardType.Number,
        )
    }
    if (showingAdd) AddDebtSheet(viewModel, existing = null, onDismiss = { showingAdd = false })
    editingDebt?.let { debt -> AddDebtSheet(viewModel, existing = debt, onDismiss = { editingDebt = null }) }
    paymentDebtId?.let { id ->
        QuickDebtPaymentSheet(
            preselectedDebtId = id,
            onDismiss = {
                paymentDebtId = null
                refresh()
            },
        )
    }
    ErrorAlert(viewModel.errorMessage, onDismiss = { viewModel.errorMessage = null })
}

/** DebtsView sin estado (también lo usan las capturas). */
@Composable
fun DebtsContent(state: DebtsUiState, onBack: (() -> Unit)?, actions: DebtsActions = DebtsActions()) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    SettingsPage(
        title = tr("Deudas"),
        onBack = onBack,
        trailing = { GlassCircleButton(Icons.Filled.Add, contentDescription = tr("Agregar deuda"), onClick = actions.onAdd, tint = MonAviBrand.primary) },
    ) {
        if (state.debts.isNotEmpty()) {
            FormSection {
                row {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Deuda total activa"), style = type.headline, color = colors.label, modifier = Modifier.weight(1f))
                        Text(money(state.totalActiveBalance), style = type.headline, color = colors.secondaryLabel)
                    }
                }
            }
        }
        if (state.debts.size > 1) {
            FormSection(footer = state.strategy.explanation + L(" Cambia tu fecha de libertad y el plan de qué pagar primero.")) {
                row {
                    SegmentedControl(
                        options = DebtPayoffStrategy.entries.toList(),
                        selected = state.strategy,
                        label = { it.displayName },
                        onSelect = actions.onStrategyChange,
                    )
                }
            }
        }
        DebtFreedomSection(state.debts, state.strategy, state.extra, actions.onExtraChange, state.now)

        if (state.debts.isEmpty() && !state.isLoading) {
            ContentUnavailable(
                tr("Sin deudas registradas"),
                Icons.Outlined.CreditCard,
                tr("Tarjetas de crédito, préstamos o sobregiros — regístralos para que MonAvi los tome en cuenta al aconsejarte qué pagar primero."),
            )
        }
        if (state.debts.isNotEmpty()) {
            FormSection {
                state.debts.forEach { debt ->
                    row(onDelete = { actions.onDelete(debt) }) { DebtRow(debt, actions) }
                }
            }
        }
    }
}

@Composable
private fun DebtRow(debt: Debt, actions: DebtsActions) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(debt.creditor, style = type.headline, color = colors.label, modifier = Modifier.weight(1f))
            Text(money(debt.balance), style = type.headline, color = colors.label)
        }
        val limit = debt.creditLimit
        if (limit != null && limit.signum() > 0) {
            CreditUseRow(debt.balance.dividedBy(limit).toDouble(), debt.balance, limit)
        } else if (debt.status != DebtStatus.PAID_OFF) {
            InlineButton(tr("¿Es tarjeta? Agrega su cupo"), Icons.Outlined.AddCircleOutline) { actions.onAddLimit(debt) }
        }
        val details = buildList {
            val rate = debt.interestRateMonthly
            if (rate != null && rate.signum() > 0) add(tr("Interés: %@", CreditCardMath.rateText(rate)))
            debt.minimumPayment?.let { add(tr("Mínimo: %@", money(it))) }
            debt.statementDay?.let { add(L("Corta el día %@", "$it")) }
        }
        if (details.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                details.forEach { Text(it, style = type.caption, color = colors.secondaryLabel) }
            }
        }
        if (debt.status != DebtStatus.PAID_OFF && debt.balance.signum() > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                InlineButton(tr("Registrar pago"), Icons.Outlined.ArrowCircleDown) { actions.onPay(debt) }
                InlineButton(debt.paymentDay?.let { L("Vence el día %@", "$it") } ?: L("Poner día de pago"), Icons.Outlined.CalendarToday) {
                    actions.onPaymentDay(debt)
                }
                InlineButton(tr("Editar"), Icons.Outlined.Edit) { actions.onEdit(debt) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (debt.isOverdue) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, null, tint = colors.systemRed, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("En mora"), style = type.caption.weight(FontWeight.SemiBold), color = colors.systemRed)
                }
            }
            Text(debt.status.displayName, style = type.caption.weight(FontWeight.Medium), color = colors.secondaryLabel)
        }
    }
}

/** `Button { Label(..., systemImage:) }.font(.caption.weight(.semibold)).buttonStyle(.borderless)`. */
@Composable
internal fun InlineButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    Row(Modifier.iosClickable(pressedAlpha = 0.5f, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MonAviBrand.primary, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MonAviTheme.type.caption.weight(FontWeight.SemiBold), color = MonAviBrand.primary, maxLines = 1)
    }
}

/** `CreditUseRow` (Shared/FinancialSnapshotView.swift): cuánto del cupo se usa (verde hasta 30%). */
@Composable
internal fun CreditUseRow(utilization: Double, balance: BigDecimal, limit: BigDecimal) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val tint = when {
        utilization > 0.7 -> colors.systemRed
        utilization > 0.3 -> colors.systemOrange
        else -> MonAviBrand.primary
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("Usas el %@ de tu cupo", FinancialSnapshot.percent(utilization)),
                style = type.subheadline.weight(FontWeight.SemiBold),
                color = colors.label,
                modifier = Modifier.weight(1f),
            )
            Text(tr("%1$@ de %2$@", FinancialSnapshot.money(balance), FinancialSnapshot.money(limit)), style = type.footnote, color = colors.secondaryLabel)
        }
        IosProgressBar(minOf(utilization, 1.0).toFloat(), tint = tint)
        Text(
            if (utilization > 0.3) L("Lo ideal es usar menos del 30%: cuida tu historial de crédito.") else L("Bien: estás por debajo del 30% recomendado."),
            style = type.caption,
            color = colors.secondaryLabel,
        )
    }
}
