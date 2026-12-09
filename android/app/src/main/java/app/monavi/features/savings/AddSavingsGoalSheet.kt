package app.monavi.features.savings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.unit.dp
import app.monavi.core.FinancialSnapshot
import app.monavi.core.L
import app.monavi.core.RecurringAmountParser
import app.monavi.core.dividedBy
import app.monavi.core.i18n.tr
import app.monavi.core.savings.GoalPlanner
import app.monavi.core.swiftDescription
import app.monavi.data.Backend
import app.monavi.data.model.Account
import app.monavi.data.model.NewSavingsGoal
import app.monavi.data.model.SavingsGoal
import app.monavi.data.model.SavingsGoalDateFormat
import app.monavi.features.insights.FinancialHealthLoader
import app.monavi.features.insights.localizedDescription
import app.monavi.features.insights.money
import app.monavi.features.onboarding.FormSection
import app.monavi.features.onboarding.iosMediumDate
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.MenuPickerRow
import app.monavi.features.insights.GroupDSheetNavBar
import app.monavi.ui.components.AmountField
import app.monavi.ui.components.IosTextField
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.ZoneOffset

// Port de MonAvi/Features/Savings/AddSavingsGoalView.swift.

val commonGoalEmojis = listOf("🎯", "🚗", "🏠", "✈️", "📱", "💻", "🎓", "💍", "🛋️", "📺", "🏖️", "👶")

/** El borrador del formulario y sus cuentas en vivo (puras, probadas aparte). */
data class SavingsGoalDraft(
    val emoji: String = "🎯",
    val name: String = "",
    val targetAmountText: String = "",
    val targetDate: LocalDate = LocalDate.now().plusMonths(6),
    val accountId: String? = null,
) {
    val targetAmount: BigDecimal get() = RecurringAmountParser.parse(targetAmountText) ?: BigDecimal.ZERO

    /** Misma cuenta que `SavingsGoal.monthsRemaining`, en vivo, antes de guardar. */
    fun monthsRemaining(today: LocalDate = LocalDate.now()): Int {
        if (!targetDate.isAfter(today)) return 1
        val period = Period.between(today, targetDate)
        val extraDay = if (period.days > 0) 1 else 0
        return maxOf(1, period.toTotalMonths().toInt() + extraDay)
    }

    fun monthlyContributionNeeded(alreadySaved: BigDecimal, today: LocalDate = LocalDate.now()): BigDecimal {
        val remaining = BigDecimal.ZERO.max(targetAmount - alreadySaved)
        if (remaining.signum() <= 0) return BigDecimal.ZERO
        return remaining.dividedBy(monthsRemaining(today))
    }

    /** Si la cuota no le cabe (GoalPlanner), cuánto es realista y cuándo llega. */
    fun affordabilityWarning(snapshot: FinancialSnapshot?, goals: List<SavingsGoal>, existing: SavingsGoal?, today: LocalDate = LocalDate.now()): String? {
        if (snapshot == null || snapshot.income.signum() <= 0) return null
        val remaining = BigDecimal.ZERO.max(targetAmount - (existing?.currentAmount ?: BigDecimal.ZERO))
        if (remaining.signum() <= 0) return null
        val others = goals
            .filter { !it.isAchieved && it.id != existing?.id }
            .sortedBy { it.targetDateValue }
            .map { GoalPlanner.Request(target = it.remainingAmount, preferredMonths = it.monthsRemaining()) }
        val request = GoalPlanner.Request(target = remaining, preferredMonths = monthsRemaining(today))
        val plan = GoalPlanner.plan(others + request, snapshot).lastOrNull() ?: return null
        if (plan.onTime) return null
        return GoalPlanner.text(plan)
    }

    val canSave: Boolean get() = name.isNotEmpty() && targetAmount.signum() > 0

    companion object {
        fun from(goal: SavingsGoal, zone: ZoneId = ZoneOffset.UTC) = SavingsGoalDraft(
            emoji = goal.emoji,
            name = goal.name,
            targetAmountText = goal.targetAmount.swiftDescription(),
            targetDate = goal.targetDateValue.atZone(zone).toLocalDate(),
            accountId = goal.accountId,
        )
    }
}

@Composable
internal fun AddSavingsGoalSheet(viewModel: SavingsGoalsViewModel, accounts: List<Account>, existingGoal: SavingsGoal?, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(existingGoal?.let { SavingsGoalDraft.from(it) } ?: SavingsGoalDraft()) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var snapshot by remember { mutableStateOf<FinancialSnapshot?>(null) }

    LaunchedEffect(Unit) {
        val userId = Backend.userId ?: return@LaunchedEffect
        snapshot = runCatching { FinancialHealthLoader.load(userId).snapshot }.getOrNull()
    }

    fun save() {
        val userId = Backend.userId ?: return
        val date = SavingsGoalDateFormat.string(draft.targetDate.atStartOfDay(ZoneOffset.UTC).toInstant())
        scope.launch {
            isSaving = true
            try {
                if (existingGoal != null) {
                    viewModel.update(existingGoal, draft.name, draft.emoji, draft.targetAmount, date, draft.accountId)
                } else {
                    viewModel.add(NewSavingsGoal(userId = userId, name = draft.name, emoji = draft.emoji, targetAmount = draft.targetAmount, targetDate = date, accountId = draft.accountId))
                }
                isSaving = false
                onDismiss()
            } catch (e: Exception) {
                isSaving = false
                errorMessage = e.localizedDescription()
            }
        }
    }

    IosSheet(onDismissRequest = onDismiss) {
        AddSavingsGoalContent(
            title = if (existingGoal == null) L("Nueva meta de ahorro") else L("Editar meta"),
            draft = draft,
            onChange = { draft = it },
            accounts = accounts,
            monthly = draft.monthlyContributionNeeded(existingGoal?.currentAmount ?: BigDecimal.ZERO),
            warning = draft.affordabilityWarning(snapshot, viewModel.goals, existingGoal),
            isSaving = isSaving,
            errorMessage = errorMessage,
            onCancel = onDismiss,
            onSave = ::save,
        )
    }
}

@Composable
fun AddSavingsGoalContent(
    title: String,
    draft: SavingsGoalDraft,
    onChange: (SavingsGoalDraft) -> Unit,
    accounts: List<Account>,
    monthly: BigDecimal,
    warning: String?,
    isSaving: Boolean,
    errorMessage: String?,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Column(Modifier.fillMaxSize()) {
        GroupDSheetNavBar(
            title,
            leading = { GlassTextButton(tr("Cancelar"), onCancel) },
            trailing = { GlassTextButton(tr("Guardar"), onSave, enabled = draft.canSave && !isSaving, prominent = true) },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(MonAviDimens.listSectionSpacing),
        ) {
            FormSection(header = tr("¿Qué estás ahorrando?")) {
                row { EmojiPicker(draft.emoji) { onChange(draft.copy(emoji = it)) } }
                row { IosTextField(draft.name, { onChange(draft.copy(name = it)) }, tr("Nombre (ej. Carro nuevo)"), Modifier.fillMaxWidth()) }
            }
            FormSection(header = tr("Meta")) {
                row { AmountField(L("Monto objetivo"), draft.targetAmountText, { onChange(draft.copy(targetAmountText = it)) }, Modifier.fillMaxWidth()) }
                row { DateFieldRow(tr("Fecha límite"), draft.targetDate, minDate = today) { onChange(draft.copy(targetDate = it)) } }
            }
            FormSection(footer = tr("Si eliges una cuenta, cada aporte que registres también se anota como movimiento ahí.")) {
                row(padded = false) {
                    MenuPickerRow(
                        title = tr("Cuenta (opcional)"),
                        selected = draft.accountId,
                        options = listOf<String?>(null) + accounts.map { it.id },
                        label = { id -> accounts.firstOrNull { it.id == id }?.name ?: tr("Ninguna") },
                        onSelect = { onChange(draft.copy(accountId = it)) },
                    )
                }
            }
            if (draft.targetAmount.signum() > 0) {
                val months = draft.monthsRemaining(today)
                FormSection(header = tr("Cuota sugerida")) {
                    row {
                        Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(money(monthly), style = type.title2.bold(), color = MonAviBrand.primary)
                            Text(
                                if (months == 1) L("por mes durante 1 mes para llegar a tiempo.") else L("por mes durante %@ meses para llegar a tiempo.", "$months"),
                                style = type.caption,
                                color = colors.secondaryLabel,
                            )
                            if (warning != null) Text(warning, style = type.caption, color = colors.systemOrange)
                        }
                    }
                }
            }
            if (errorMessage != null) {
                FormSection { row { Text(errorMessage, style = type.body, color = MonAviBrand.alert) } }
            }
        }
    }
}

@Composable
private fun EmojiPicker(selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        commonGoalEmojis.forEach { option ->
            val isSelected = option == selected
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) MonAviBrand.primary.copy(alpha = 0.18f) else MonAviTheme.colors.secondarySystemGroupedBackground.let { MonAviTheme.colors.tertiarySystemFill })
                    .border(if (isSelected) 2.dp else 0.dp, if (isSelected) MonAviBrand.primary else MonAviBrand.primary.copy(alpha = 0f), CircleShape)
                    .iosClickable { onSelect(option) },
                contentAlignment = Alignment.Center,
            ) {
                Text(option, style = MonAviTheme.type.title2)
            }
        }
    }
}

/** `DatePicker(..., displayedComponents: .date)` compacto: etiqueta y la fecha en una cápsula gris. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateFieldRow(label: String, date: LocalDate, minDate: LocalDate? = null, onChange: (LocalDate) -> Unit) {
    var showsPicker by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MonAviTheme.type.body, color = MonAviTheme.colors.label, modifier = Modifier.weight(1f))
        Box(
            Modifier
                .clip(ContinuousRoundedShape(8.dp))
                .background(MonAviTheme.colors.tertiarySystemFill)
                .iosClickable { showsPicker = true }
                .padding(horizontal = 11.dp, vertical = 6.dp),
        ) {
            Text(iosMediumDate(date), style = MonAviTheme.type.body, color = MonAviTheme.colors.label)
        }
    }
    if (showsPicker) {
        val minMillis = minDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = minMillis == null || utcTimeMillis >= minMillis
            },
        )
        val pickerColors = DatePickerDefaults.colors(
            containerColor = MonAviTheme.colors.secondarySystemGroupedBackground,
            selectedDayContainerColor = MonAviBrand.primary,
            todayDateBorderColor = MonAviBrand.primary,
            todayContentColor = MonAviBrand.primary,
        )
        DatePickerDialog(
            onDismissRequest = { showsPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    showsPicker = false
                }) { Text(tr("OK"), color = MonAviBrand.primary, style = MonAviTheme.type.body.weight(FontWeight.SemiBold)) }
            },
            dismissButton = {
                TextButton(onClick = { showsPicker = false }) { Text(tr("Cancelar"), color = MonAviBrand.primary, style = MonAviTheme.type.body) }
            },
            colors = pickerColors,
        ) {
            DatePicker(state = state, colors = pickerColors, title = null, headline = null, showModeToggle = false)
        }
    }
}
