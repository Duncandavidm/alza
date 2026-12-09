package app.monavi.features.savings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.TrackChanges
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.monavi.core.L
import app.monavi.core.RecurringAmountParser
import app.monavi.core.i18n.tr
import app.monavi.core.savings.EmergencyFund
import app.monavi.core.savings.SavingsAutomation
import app.monavi.core.savings.SavingsAutomationMath
import app.monavi.data.Backend
import app.monavi.data.model.SavingsGoal
import app.monavi.features.insights.CelebrationCenterHost
import app.monavi.features.insights.ContentUnavailable
import app.monavi.features.insights.localizedDescription
import app.monavi.features.insights.money
import app.monavi.features.insights.rememberStringPreference
import app.monavi.features.onboarding.CaptionText
import app.monavi.features.onboarding.FormSection
import app.monavi.features.settings.ErrorAlert
import app.monavi.features.settings.GlassCircleButton
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.MenuPickerRow
import app.monavi.features.settings.SegmentedControl
import app.monavi.features.settings.SettingsPage
import app.monavi.features.insights.GroupDSheetNavBar
import app.monavi.features.settings.formatAbbreviatedDate
import app.monavi.features.settings.rememberBoolPreference
import app.monavi.ui.components.AmountField
import app.monavi.ui.components.IosProgressBar
import app.monavi.ui.components.IosSwitch
import app.monavi.ui.components.ListRow
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.math.BigDecimal

// Port de MonAvi/Features/Savings/SavingsGoalsView.swift (+ ContributeToGoalView).

/** Entrada pública: "Metas de ahorro" (Ajustes, Puntos, Día, Cupones de hábitos). */
@Composable
fun SavingsGoalsEntry(onBack: () -> Unit) {
    SavingsGoalsScreen(onBack = onBack)
}

/** Lo que pinta SavingsGoalsView. */
data class SavingsGoalsUiState(
    val goals: List<SavingsGoal> = emptyList(),
    val isLoading: Boolean = false,
    val payYourselfFirst: Boolean = true,
    val roundUp: Boolean = false,
    val roundUpGoalId: String = "",
    /** null = sin sesión (no se muestra lo juntado). */
    val pendingRoundUp: BigDecimal? = null,
    /** goalId → «Escalón 2 de 4 · 1 mes de gastos». */
    val captions: Map<String, String> = emptyMap(),
    val now: java.time.Instant = java.time.Instant.now(),
)

class SavingsGoalsActions(
    val onAdd: () -> Unit = {},
    val onEdit: (SavingsGoal) -> Unit = {},
    val onContribute: (SavingsGoal) -> Unit = {},
    val onDelete: (SavingsGoal) -> Unit = {},
    val onPayYourselfFirst: (Boolean) -> Unit = {},
    val onRoundUp: (Boolean) -> Unit = {},
    val onRoundUpGoal: (String) -> Unit = {},
    val onChallenges: () -> Unit = {},
)

@Composable
fun SavingsGoalsScreen(onBack: () -> Unit, viewModel: SavingsGoalsViewModel = viewModel()) {
    val scope = rememberCoroutineScope()
    val payYourselfFirstPref = rememberBoolPreference(SavingsAutomation.PAY_YOURSELF_FIRST_KEY, true)
    val roundUpPref = rememberBoolPreference(SavingsAutomation.ROUND_UP_KEY, false)
    var roundUpGoalId by rememberStringPreference(SavingsAutomation.ROUND_UP_GOAL_KEY, "")
    var isAdding by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var contributingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var showingChallenges by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val userId = Backend.userId ?: return@LaunchedEffect
        viewModel.refresh(userId)
        viewModel.refreshAccounts(userId)
    }

    if (showingChallenges) {
        SavingsChallengesScreen(onBack = { showingChallenges = false })
        return
    }

    val userId = Backend.userId
    val state = SavingsGoalsUiState(
        goals = viewModel.goals,
        isLoading = viewModel.isLoading,
        payYourselfFirst = payYourselfFirstPref.value,
        roundUp = roundUpPref.value,
        roundUpGoalId = roundUpGoalId,
        pendingRoundUp = userId?.let { SavingsGoalsViewModel.pendingRoundUp(it) },
        captions = userId?.let { id -> viewModel.goals.mapNotNull { g -> EmergencyFund.caption(g, id)?.let { g.id to it } }.toMap() }.orEmpty(),
    )
    CelebrationCenterHost {
        SavingsGoalsContent(
            state = state,
            onBack = onBack,
            actions = SavingsGoalsActions(
                onAdd = { isAdding = true },
                onEdit = { editingGoal = it },
                onContribute = { contributingGoal = it },
                onDelete = { goal -> scope.launch { runCatching { viewModel.delete(goal) } } },
                onPayYourselfFirst = { payYourselfFirstPref.value = it },
                onRoundUp = { roundUpPref.value = it },
                onRoundUpGoal = { roundUpGoalId = it },
                onChallenges = { showingChallenges = true },
            ),
        )
    }

    if (isAdding) AddSavingsGoalSheet(viewModel, viewModel.accounts, existingGoal = null, onDismiss = { isAdding = false })
    editingGoal?.let { goal -> AddSavingsGoalSheet(viewModel, viewModel.accounts, existingGoal = goal, onDismiss = { editingGoal = null }) }
    contributingGoal?.let { goal -> ContributeToGoalSheet(viewModel, goal, onDismiss = { contributingGoal = null }) }
    ErrorAlert(viewModel.errorMessage, onDismiss = { viewModel.errorMessage = null })
}

/** SavingsGoalsView sin estado (también lo usan las capturas). */
@Composable
fun SavingsGoalsContent(state: SavingsGoalsUiState, onBack: (() -> Unit)?, actions: SavingsGoalsActions = SavingsGoalsActions()) {
    SettingsPage(
        title = tr("Metas de ahorro"),
        onBack = onBack,
        trailing = { GlassCircleButton(Icons.Filled.Add, contentDescription = tr("Agregar meta de ahorro"), onClick = actions.onAdd, tint = MonAviBrand.primary) },
    ) {
        if (state.goals.isEmpty() && !state.isLoading) {
            ContentUnavailable(
                tr("Sin metas de ahorro"),
                Icons.Outlined.TrackChanges,
                tr("Crea una meta — un carro, un TV, un viaje — y MonAvi te dice cuánto ahorrar cada mes para llegar a tiempo."),
            )
        }
        if (state.goals.isNotEmpty()) {
            FormSection {
                state.goals.forEach { goal ->
                    row(onDelete = { actions.onDelete(goal) }) {
                        GoalRow(goal, state.captions[goal.id], state.now, onTap = { actions.onEdit(goal) }, onContribute = { actions.onContribute(goal) })
                    }
                }
            }
            AutoSavingSection(state, actions)
        }
        FormSection(footer = L("52 semanas, fin de semana sin gastos y 30 días sin delivery.")) {
            row(padded = false) {
                ListRow(title = L("Retos de ahorro"), icon = Icons.Outlined.LocalFireDepartment, showsChevron = true, onClick = actions.onChallenges)
            }
        }
    }
}

/** «Págate primero» y «Redondeo»: ahorrar sin pensarlo. */
@Composable
private fun AutoSavingSection(state: SavingsGoalsUiState, actions: SavingsGoalsActions) {
    FormSection(header = L("Ahorro automático")) {
        row {
            SubtitleToggle(
                L("Págate primero"),
                L("Cuando anotes un ingreso, te propongo apartar hasta el 10% a tu meta, según lo que te quede libre, con un toque."),
                state.payYourselfFirst,
                actions.onPayYourselfFirst,
            )
        }
        row {
            SubtitleToggle(
                L("Redondeo"),
                L("Cada gasto se redondea hacia arriba y la diferencia se junta para tu meta."),
                state.roundUp,
                actions.onRoundUp,
            )
        }
        if (state.roundUp) {
            val open = state.goals.filter { !it.isAchieved }
            val options = listOf("") + open.map { it.id }
            row(padded = false) {
                MenuPickerRow(
                    title = L("Meta del redondeo"),
                    selected = state.roundUpGoalId.takeIf { it in options } ?: "",
                    options = options,
                    label = { id -> open.firstOrNull { it.id == id }?.let { "${it.emoji} ${it.name}" } ?: L("La más próxima") },
                    onSelect = actions.onRoundUpGoal,
                )
            }
            state.pendingRoundUp?.let { pending ->
                row {
                    CaptionText(L("Llevas %@ juntado. Al llegar a %@ se aparta solo.", money(pending), money(SavingsAutomationMath.roundUpFlushAmount)))
                }
            }
        }
    }
}

/** `Toggle { VStack { Text; Text.caption.secondary } }`. */
@Composable
internal fun SubtitleToggle(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MonAviTheme.type.body, color = MonAviTheme.colors.label)
            Text(subtitle, style = MonAviTheme.type.caption, color = MonAviTheme.colors.secondaryLabel)
        }
        Spacer(Modifier.width(12.dp))
        IosSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun GoalRow(goal: SavingsGoal, caption: String?, now: java.time.Instant, onTap: () -> Unit, onContribute: () -> Unit) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Column(
        Modifier.fillMaxWidth().iosClickable(pressedAlpha = 1f, onClick = onTap).padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(goal.emoji, style = type.title2)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(goal.name, style = type.body, color = colors.label)
                if (caption != null) {
                    Text(caption, style = type.caption.weight(FontWeight.SemiBold), color = MonAviBrand.primary)
                }
                Text(
                    formatAbbreviatedDate(goal.targetDateValue),
                    style = type.caption,
                    color = if (goal.isPastDue(now)) MonAviBrand.alert else colors.secondaryLabel,
                )
            }
            Icon(
                Icons.Filled.AddCircle,
                contentDescription = tr("Abonar a la meta"),
                tint = MonAviBrand.primary.copy(alpha = if (goal.isAchieved) 0.4f else 1f),
                modifier = Modifier.size(28.dp).iosClickable(enabled = !goal.isAchieved, onClick = onContribute),
            )
        }
        IosProgressBar(goal.progress.toFloat(), tint = if (goal.isAchieved) colors.systemGreen else MonAviBrand.primary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("%1$@ de %2$@", money(goal.currentAmount), money(goal.targetAmount)),
                style = type.caption,
                color = colors.secondaryLabel,
                modifier = Modifier.weight(1f),
            )
            if (goal.isAchieved) {
                Text(tr("¡Meta cumplida! 🎉"), style = type.caption.bold(), color = colors.systemGreen)
            } else {
                Text(tr("%@/mes", money(goal.monthlyContributionNeeded(now))), style = type.caption.bold(), color = MonAviBrand.primary)
            }
        }
    }
}

// MARK: - ContributeToGoalView

private enum class ContributeMode { DEPOSIT, WITHDRAW }

/** Hoja chica para registrar un aporte o un retiro: monto y listo, sin tocar nombre/fecha. */
@Composable
internal fun ContributeToGoalSheet(viewModel: SavingsGoalsViewModel, goal: SavingsGoal, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(ContributeMode.DEPOSIT) }
    var amountText by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val amount = RecurringAmountParser.parse(amountText) ?: BigDecimal.ZERO

    fun save() {
        val userId = Backend.userId ?: return
        scope.launch {
            isSaving = true
            try {
                viewModel.contribute(goal, if (mode == ContributeMode.DEPOSIT) amount else amount.negate(), userId)
                isSaving = false
                onDismiss()
            } catch (e: Exception) {
                isSaving = false
                errorMessage = e.localizedDescription()
            }
        }
    }

    IosSheet(onDismissRequest = onDismiss) {
        ContributeToGoalContent(
            goal = goal,
            withdraw = mode == ContributeMode.WITHDRAW,
            onWithdrawChange = { mode = if (it) ContributeMode.WITHDRAW else ContributeMode.DEPOSIT },
            amountText = amountText,
            onAmountChange = { amountText = it },
            canSave = amount.signum() > 0 && !isSaving,
            errorMessage = errorMessage,
            onCancel = onDismiss,
            onSave = ::save,
        )
    }
}

@Composable
fun ContributeToGoalContent(
    goal: SavingsGoal,
    withdraw: Boolean,
    onWithdrawChange: (Boolean) -> Unit,
    amountText: String,
    onAmountChange: (String) -> Unit,
    canSave: Boolean,
    errorMessage: String?,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        GroupDSheetNavBar(
            if (withdraw) L("Retirar") else L("Agregar aporte"),
            leading = { GlassTextButton(tr("Cancelar"), onCancel) },
            trailing = { GlassTextButton(tr("Guardar"), onSave, enabled = canSave, prominent = true) },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(MonAviDimens.listSectionSpacing),
        ) {
            val footer = buildList {
                if (goal.accountId != null) add(tr("Se registrará también como movimiento en la cuenta vinculada."))
                if (withdraw) add(tr("Retirar hace que los aportes de los últimos 30 días de esta meta no cuenten para tu nivel."))
            }.joinToString("\n").ifEmpty { null }
            FormSection(header = tr("%@ %@ — llevas %@", goal.emoji, goal.name, money(goal.currentAmount)), footer = footer) {
                row {
                    SegmentedControl(
                        options = listOf(false, true),
                        selected = withdraw,
                        label = { if (it) tr("Retirar") else tr("Aportar") },
                        onSelect = { if (goal.currentAmount.signum() > 0) onWithdrawChange(it) },
                    )
                }
                row { AmountField(if (withdraw) L("Monto a retirar") else L("Monto del aporte"), amountText, onAmountChange, Modifier.fillMaxWidth()) }
            }
            if (errorMessage != null) {
                FormSection { row { Text(errorMessage, style = MonAviTheme.type.body, color = MonAviBrand.alert) } }
            }
        }
    }
}
