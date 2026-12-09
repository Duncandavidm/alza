package app.monavi.features.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.monavi.core.AppCountry
import app.monavi.core.CategoryDisplay
import app.monavi.core.L
import app.monavi.core.budgets.BudgetAdvice
import app.monavi.core.budgets.BudgetAdvisor
import app.monavi.core.budgets.BudgetPlanContext
import app.monavi.core.budgets.BudgetRecommender
import app.monavi.core.i18n.tr
import app.monavi.core.roundedTo
import app.monavi.data.model.Budget
import app.monavi.data.Backend
import app.monavi.data.model.BudgetPeriod
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.NewBudget
import app.monavi.data.model.TransactionCategory
import app.monavi.data.model.UserCategory
import app.monavi.data.repo.UserCategoriesRepository
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.MenuPickerRow
import app.monavi.features.settings.SegmentedControl
import app.monavi.ui.components.IosTextField
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.math.BigDecimal

// Port de AddBudgetView.swift y BudgetAdviceCard.swift.

/** Consejo al crear o cambiar un presupuesto (BudgetAdviceCard). Solo sugiere. */
@Composable
internal fun BudgetAdviceCard(
    advice: BudgetAdvice,
    modifier: Modifier = Modifier,
    actionTitle: String? = null,
    isWorking: Boolean = false,
    action: (() -> Unit)? = null,
) {
    val tint = when (advice.tone) {
        BudgetAdvice.Tone.GOOD, BudgetAdvice.Tone.SAVE -> MonAviBrand.primary
        BudgetAdvice.Tone.CAUTION -> MonAviTheme.colors.systemOrange
    }
    val icon = when (advice.tone) {
        BudgetAdvice.Tone.GOOD -> Icons.Filled.Verified
        BudgetAdvice.Tone.CAUTION -> Icons.Filled.Warning
        BudgetAdvice.Tone.SAVE -> Icons.Filled.Payments
    }
    Column(
        modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedShape(12.dp))
            .background(tint.copy(alpha = 0.1f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            Text(advice.message, style = MonAviTheme.type.footnote, color = MonAviTheme.colors.label)
        }
        if (actionTitle != null && action != null) {
            CapsuleButton(actionTitle, onClick = action, tint = tint, enabled = !isWorking, loading = isWorking)
        }
    }
}

/** Opciones del Picker «Categoría»: las fijas y las propias de gasto (nombre guardado → texto). */
internal fun budgetCategoryOptions(custom: List<UserCategory>): List<Pair<String, String>> =
    TransactionCategory.entries.map { it.raw to "${it.emoji} ${it.displayName}" } +
        custom.filter { it.kind.applies(isInflow = false) }.map { it.name to "${it.emoji} ${it.name}" }

/** Estado del formulario «Nuevo presupuesto» (lo que la vista calcula). */
internal object AddBudgetLogic {
    fun advice(category: String, period: BudgetPeriod, limitText: String, others: List<Budget>, plan: BudgetPlanContext): BudgetAdvice? {
        val limit = AppCountry.parseAmount(limitText) ?: return null
        return BudgetAdvisor.advice(category, period, BigDecimal.ZERO, limit, others, plan)
    }
}

/**
 * «Nuevo presupuesto» desde fuera de la pestaña (Hoy: invitación, misión de bienvenida). Carga los
 * presupuestos y el plan para que los consejos de BudgetAdviceCard salgan igual que en la pestaña.
 */
@Composable
fun AddBudgetEntry(onDismiss: () -> Unit, progresses: List<BudgetProgress> = emptyList()) {
    val viewModel = remember { BudgetsViewModel().also { it.load(progresses) } }
    viewModel.store = rememberMonAviPrefs()
    LaunchedEffect(Unit) {
        val userId = Backend.userId ?: return@LaunchedEffect
        viewModel.refresh(userId)
        viewModel.loadPlan(userId)
    }
    AddBudgetSheet(viewModel, { Backend.userId }, onDismiss)
}

@Composable
internal fun AddBudgetSheet(
    viewModel: BudgetsViewModel,
    userId: () -> String?,
    onDismiss: () -> Unit,
) {
    IosSheet(onDismissRequest = onDismiss) {
        AddBudgetForm(viewModel, userId, onDismiss)
    }
}

@Composable
internal fun AddBudgetForm(
    viewModel: BudgetsViewModel,
    userId: () -> String?,
    onDismiss: () -> Unit,
    initialCategory: String = TransactionCategory.FOOD.raw,
    initialPeriod: BudgetPeriod = BudgetPeriod.MONTHLY,
    initialLimit: String = "",
    loadsRemote: Boolean = true,
    initialCustom: List<UserCategory> = emptyList(),
) {
    val colors = MonAviTheme.colors
    val scope = rememberCoroutineScope()
    var category by remember { mutableStateOf(initialCategory) }
    var period by remember { mutableStateOf(initialPeriod) }
    var limitText by remember { mutableStateOf(initialLimit) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var custom by remember { mutableStateOf(initialCustom) }

    LaunchedEffect(Unit) {
        if (!loadsRemote) return@LaunchedEffect
        runCatching { UserCategoriesRepository.fetchAll() }.onSuccess {
            custom = it
            CategoryDisplay.updateCache(it)
        }
        userId()?.let { runCatching { viewModel.loadPlan(it) } }
    }

    val existing = viewModel.progresses.map { it.budget }.filter { it.userId == userId() }
    val group = BudgetRecommender.group(category)
    val recommended = BudgetsLogic.recommended(category, period, viewModel.plan, existing)
    val advice = AddBudgetLogic.advice(category, period, limitText, existing, viewModel.plan)

    fun save() {
        val id = userId() ?: return
        val limit = AppCountry.parseAmount(limitText) ?: return
        scope.launch {
            isSaving = true
            try {
                viewModel.addBudget(NewBudget(id, category, period, limit))
                onDismiss()
            } catch (e: Exception) {
                errorMessage = L("Ya existe un presupuesto %@ para esta categoría, o algo salió mal.", period.displayName.lowercase())
            } finally {
                isSaving = false
            }
        }
    }

    SheetForm(
        header = {
            SheetLargeHeader(
                tr("Nuevo presupuesto"),
                leading = { ToolbarTextButton(tr("Cancelar"), onDismiss) },
                trailing = { ToolbarTextButton(tr("Guardar"), ::save, enabled = limitText.isNotEmpty() && !isSaving, prominent = true) },
            )
        },
    ) {
        val options = budgetCategoryOptions(custom)
        CardSection(footer = tr("¿No está la que necesitas? Crea categorías propias en Ajustes > Categorías.")) {
            MenuPickerRow(
                title = tr("Categoría"),
                selected = category,
                options = options.map { it.first },
                label = { raw -> options.firstOrNull { it.first == raw }?.second ?: raw },
                onSelect = { category = it },
            )
        }
        CardSection {
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SegmentedControl(BudgetPeriod.entries, period, { it.displayName }, { period = it })
            }
            ListSeparator()
            FormFieldRow {
                IosTextField(limitText, { limitText = it }, tr("Límite"), keyboardType = KeyboardType.Decimal)
            }
        }
        if (group != null) {
            CardSection(footer = tr("Es una sugerencia: pon el monto que quieras.")) {
                FormFieldRow {
                    Text(
                        L("Entra en «%@»: lo recomendado para ese grupo es el %@ de tus ingresos.", group.title, BudgetRecommender.capPercent(group)),
                        style = MonAviTheme.type.footnote,
                        color = colors.secondaryLabel,
                    )
                }
                if (recommended != null) {
                    ListSeparator()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            L("Te recomendamos %@", appMoney(recommended)),
                            style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold),
                            color = colors.label,
                            modifier = Modifier.weight(1f),
                        )
                        CapsuleButton(L("Usar"), onClick = { limitText = plainAmountText(recommended.roundedTo(2)) }, textStyle = MonAviTheme.type.subheadline)
                    }
                } else if (viewModel.plan.income.signum() > 0) {
                    ListSeparator()
                    FormFieldRow {
                        Text(
                            L("«%@» ya tiene todo su presupuesto repartido. Si agregas esta categoría, baja otra del mismo grupo.", group.title),
                            style = MonAviTheme.type.footnote,
                            color = colors.systemOrange,
                        )
                    }
                }
                if (advice != null) {
                    ListSeparator()
                    BudgetAdviceCard(advice, Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
        errorMessage?.let {
            CardSection { FormFieldRow { Text(it, style = MonAviTheme.type.body, color = colors.systemRed) } }
        }
    }
}

