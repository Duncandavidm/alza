package app.monavi.features.savings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.monavi.core.L
import app.monavi.core.RecurringAmountParser
import app.monavi.core.i18n.tr
import app.monavi.data.Backend
import app.monavi.data.model.SavingsGoal
import app.monavi.features.insights.localizedDescription
import app.monavi.features.onboarding.FormSection
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.LabeledRow
import app.monavi.features.settings.MenuPickerRow
import app.monavi.features.insights.GroupDSheetNavBar
import app.monavi.ui.components.AmountField
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviTheme
import kotlinx.coroutines.launch
import java.math.BigDecimal

// Port de MonAvi/Features/Savings/QuickSavingsContributionView.swift.

/**
 * Acceso rápido (Día, FAB) para aportar a una meta de ahorro sin ir hasta Ajustes > Metas de
 * ahorro: solo elegir la meta y el monto.
 */
@Composable
fun QuickSavingsContributionSheet(onDismiss: () -> Unit) {
    val viewModel = remember { SavingsGoalsViewModel() }
    val scope = rememberCoroutineScope()
    var selectedGoalId by remember { mutableStateOf<String?>(null) }
    var amountText by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val openGoals = viewModel.goals.filter { !it.isAchieved }

    LaunchedEffect(Unit) {
        val userId = Backend.userId ?: return@LaunchedEffect
        viewModel.refresh(userId)
        selectedGoalId = viewModel.goals.firstOrNull { !it.isAchieved }?.id
    }

    fun save() {
        val userId = Backend.userId ?: return
        val goal = openGoals.firstOrNull { it.id == selectedGoalId } ?: return
        val amount = RecurringAmountParser.parse(amountText) ?: BigDecimal.ZERO
        scope.launch {
            isSaving = true
            try {
                viewModel.contribute(goal, amount, userId)
                isSaving = false
                onDismiss()
            } catch (e: Exception) {
                isSaving = false
                errorMessage = e.localizedDescription()
            }
        }
    }

    IosSheet(onDismissRequest = onDismiss) {
        QuickSavingsContributionContent(
            openGoals = openGoals,
            isLoading = viewModel.isLoading,
            selectedGoalId = selectedGoalId,
            onSelectGoal = { selectedGoalId = it },
            amountText = amountText,
            onAmountChange = { amountText = it },
            isSaving = isSaving,
            errorMessage = errorMessage,
            onCancel = onDismiss,
            onSave = ::save,
        )
    }
}

@Composable
fun QuickSavingsContributionContent(
    openGoals: List<SavingsGoal>,
    isLoading: Boolean,
    selectedGoalId: String?,
    onSelectGoal: (String) -> Unit,
    amountText: String,
    onAmountChange: (String) -> Unit,
    isSaving: Boolean,
    errorMessage: String?,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    val amount = RecurringAmountParser.parse(amountText) ?: BigDecimal.ZERO
    Column(Modifier.fillMaxSize()) {
        GroupDSheetNavBar(
            tr("Aportar a meta"),
            leading = { GlassTextButton(tr("Cancelar"), onCancel) },
            trailing = { GlassTextButton(tr("Guardar"), onSave, enabled = amount.signum() > 0 && selectedGoalId != null && !isSaving, prominent = true) },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(MonAviDimens.listSectionSpacing),
        ) {
            FormSection {
                if (openGoals.isEmpty() && !isLoading) {
                    row {
                        Text(
                            tr("No tienes metas de ahorro pendientes. Crea una en Ajustes > Metas de ahorro."),
                            style = MonAviTheme.type.body,
                            color = MonAviTheme.colors.secondaryLabel,
                        )
                    }
                } else {
                    row(padded = false) {
                        val selected = openGoals.firstOrNull { it.id == selectedGoalId }
                        if (selected != null) {
                            MenuPickerRow(
                                title = tr("Meta"),
                                selected = selected,
                                options = openGoals,
                                label = { "${it.emoji} ${it.name}" },
                                onSelect = { onSelectGoal(it.id) },
                            )
                        } else {
                            LabeledRow(tr("Meta"), "")
                        }
                    }
                    row { AmountField(L("Monto del aporte"), amountText, onAmountChange, Modifier.fillMaxWidth()) }
                }
                if (errorMessage != null) {
                    row { Text(errorMessage, style = MonAviTheme.type.body, color = MonAviBrand.alert) }
                }
            }
        }
    }
}
