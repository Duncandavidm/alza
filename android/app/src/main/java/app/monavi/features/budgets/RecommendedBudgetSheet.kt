package app.monavi.features.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.monavi.core.AppCountry
import app.monavi.core.L
import app.monavi.core.budgets.BudgetBalancePlan
import app.monavi.core.budgets.BudgetPlanContext
import app.monavi.core.budgets.BudgetRecommender
import app.monavi.core.dividedBy
import app.monavi.core.i18n.tr
import app.monavi.core.roundedTo
import app.monavi.core.sumDecimal
import app.monavi.data.model.Budget
import app.monavi.data.model.BudgetPeriod
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.NewBudget
import app.monavi.features.settings.IosSheet

import app.monavi.ui.components.AmountField
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.monospacedDigit
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.math.BigDecimal

// Port de MonAvi/Features/Budgets/RecommendedBudgetView.swift.

/**
 * El estado de «Presupuesto recomendado» y sus cuentas (las propiedades calculadas de la
 * vista de iOS). Nada se guarda hasta «Usar este presupuesto».
 */
class RecommendedBudgetState(
    private val wholeUnit: BigDecimal = if (AppCountry.current == AppCountry.COLOMBIA) BigDecimal(10_000) else BigDecimal(5),
) {
    var isLoading by mutableStateOf(true)
    var incomeText by mutableStateOf("")
        private set
    var fixedByCategory: Map<String, BigDecimal> = emptyMap()
    var debtMinimums: BigDecimal = BigDecimal.ZERO
    var debtsWithoutMinimum = 0
    var lines by mutableStateOf<List<BudgetRecommender.Line>>(emptyList())
        private set
    var note by mutableStateOf<String?>(null)
        private set
    val amountTexts = mutableStateMapOf<String, String>()
    var included by mutableStateOf<Set<String>>(emptySet())
    var isSaving by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    var isConfirmingReplace by mutableStateOf(false)

    val income: BigDecimal get() = AppCountry.parseAmount(incomeText) ?: BigDecimal.ZERO

    /** `.onChange(of: incomeText) { recompute() }`. */
    fun updateIncome(text: String) {
        incomeText = text
        recompute()
    }

    /** `load()`: lo que trajo BudgetPlanContext. */
    fun apply(plan: BudgetPlanContext) {
        fixedByCategory = plan.fixedByCategory
        debtMinimums = plan.debtMinimums
        debtsWithoutMinimum = plan.debtsWithoutMinimum
        if (incomeText.isEmpty() && plan.income.signum() > 0) incomeText = text(plan.income.roundedTo(0))
        recompute()
        isLoading = false
    }

    fun recompute() {
        val recommendation = BudgetRecommender.recommend(income, fixedByCategory, debtMinimums, wholeUnit)
        lines = recommendation.lines
        note = recommendation.note
        amountTexts.clear()
        recommendation.lines.forEach { amountTexts[it.id] = text(it.amount) }
        // Las de $0 (no alcanza este mes) se ven, pero sin marcar.
        included = recommendation.lines.filter { it.isBudget && it.amount.signum() > 0 }.map { it.id }.toSet()
    }

    fun toggle(id: String) {
        included = if (id in included) included - id else included + id
    }

    /** Monto de una línea con lo que la persona haya cambiado. */
    fun amount(line: BudgetRecommender.Line): BigDecimal {
        if (line.id == "_savings") return (line.amount + editedSavingsGap).max(BigDecimal.ZERO)
        if (!line.isBudget) return line.amount
        return AppCountry.parseAmount(amountTexts[line.id] ?: "") ?: BigDecimal.ZERO
    }

    /** Lo que bajó (positivo) o subió (negativo) frente al recomendado. */
    val editedSavingsGap: BigDecimal
        get() {
            val recommended = lines.filter { it.isBudget }.map { it.amount }.sumDecimal()
            val current = lines.filter { it.isBudget && it.id in included }.map { amountOfBudget(it) }.sumDecimal()
            return recommended - current
        }

    private fun amountOfBudget(line: BudgetRecommender.Line): BigDecimal =
        AppCountry.parseAmount(amountTexts[line.id] ?: "") ?: BigDecimal.ZERO

    val overspends: Boolean
        get() = ((lines.firstOrNull { it.id == "_savings" }?.amount ?: BigDecimal.ZERO) + editedSavingsGap).signum() < 0

    fun total(group: BudgetRecommender.Group): BigDecimal =
        lines.filter { it.group == group && (!it.isBudget || it.id in included) }.map { amount(it) }.sumDecimal()

    fun share(group: BudgetRecommender.Group): BigDecimal =
        if (income.signum() > 0) total(group).dividedBy(income) else BigDecimal.ZERO

    val selectedLines: List<BudgetRecommender.Line>
        get() = lines.filter { it.isBudget && it.id in included && amount(it).signum() > 0 }

    val balancePlan: BudgetBalancePlan?
        get() = BudgetBalancePlan.make(
            BudgetRecommender.Recommendation(income, lines, note),
            fixedByCategory,
            debtMinimums,
            debtsWithoutMinimum,
        )

    /** Categorías con un presupuesto semanal propio (esas no se tocan). */
    fun weeklyCategories(progresses: List<BudgetProgress>, userId: String?): Set<String> =
        progresses.filter { it.budget.period == BudgetPeriod.WEEKLY && it.budget.userId == userId }.map { it.budget.category }.toSet()

    /** Presupuestos mensuales propios que ya existen, por categoría. */
    fun existingMonthly(progresses: List<BudgetProgress>, userId: String?): Map<String, Budget> =
        progresses.filter { it.budget.period == BudgetPeriod.MONTHLY && it.budget.userId == userId }
            .associate { it.budget.category to it.budget }

    fun conflicts(progresses: List<BudgetProgress>, userId: String?): List<BudgetRecommender.Line> {
        val existing = existingMonthly(progresses, userId)
        return selectedLines.filter { line -> existing[line.id]?.let { it.limitAmount.compareTo(amount(line)) != 0 } ?: false }
    }

    fun replaceMessage(progresses: List<BudgetProgress>, userId: String?): String {
        val existing = existingMonthly(progresses, userId)
        return conflicts(progresses, userId).take(3).joinToString("\n") { line ->
            val current = existing[line.id]?.limitAmount ?: BigDecimal.ZERO
            L("%@: %@ → %@", line.label, appMoney(current), appMoney(amount(line)))
        }
    }

    companion object {
        fun text(amount: BigDecimal): String = plainAmountText(amount.roundedTo(2))
    }
}

@Composable
internal fun RecommendedBudgetSheet(
    viewModel: BudgetsViewModel,
    userId: () -> String?,
    destinations: BudgetsDestinations,
    onDismiss: () -> Unit,
) {
    IosSheet(onDismissRequest = onDismiss) {
        RecommendedBudgetContent(viewModel, userId, destinations, onDismiss)
    }
}

@Composable
internal fun RecommendedBudgetContent(
    viewModel: BudgetsViewModel,
    userId: () -> String?,
    destinations: BudgetsDestinations,
    onDismiss: () -> Unit,
    state: RecommendedBudgetState = remember { RecommendedBudgetState() },
    loadsRemote: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    var pushed by remember { mutableStateOf<BudgetBalancePlan.Action?>(null) }

    LaunchedEffect(Unit) {
        if (!loadsRemote) return@LaunchedEffect
        val id = userId()
        if (id == null) {
            state.isLoading = false
            return@LaunchedEffect
        }
        state.apply(viewModel.loadPlanContext(id))
    }

    suspend fun apply(replaceExisting: Boolean) {
        val id = userId() ?: return
        state.isSaving = true
        state.errorMessage = null
        val weekly = state.weeklyCategories(viewModel.progresses, id)
        val existing = state.existingMonthly(viewModel.progresses, id)
        try {
            for (line in state.selectedLines) {
                val value = state.amount(line)
                val budget = existing[line.id]
                if (budget != null) {
                    if (replaceExisting && budget.limitAmount.compareTo(value) != 0) {
                        viewModel.updateBudget(budget, value, budget.color)
                    }
                } else if (line.id !in weekly) {
                    viewModel.addBudget(NewBudget(id, line.id, BudgetPeriod.MONTHLY, value))
                }
            }
            // El ingreso que confirmó: lo usan los consejos al editar.
            BudgetPlanContext.saveIncome(state.income, id, viewModel.store)
            viewModel.plan = BudgetPlanContext(state.income, state.fixedByCategory, state.debtMinimums, state.debtsWithoutMinimum)
            onDismiss()
        } catch (e: Exception) {
            state.errorMessage = L("No se pudo guardar todo el presupuesto: %@", e.localizedMessage ?: e.toString())
        } finally {
            state.isSaving = false
        }
    }

    fun applyTapped() {
        if (state.isSaving) return
        if (state.conflicts(viewModel.progresses, userId()).isEmpty()) {
            state.isSaving = true // evita un doble toque antes de que arranque
            scope.launch { apply(replaceExisting = true) }
        } else {
            state.isConfirmingReplace = true
        }
    }

    when (pushed) {
        BudgetBalancePlan.Action.DEBTS -> {
            destinations.debts { pushed = null }
            return
        }
        BudgetBalancePlan.Action.FIXED_PAYMENTS -> {
            destinations.recurring { pushed = null }
            return
        }
        null -> Unit
    }

    val colors = MonAviTheme.colors
    Column(Modifier.fillMaxSize().background(colors.systemGroupedBackground)) {
        SheetInlineBar(tr("Presupuesto recomendado"), leading = { ToolbarTextButton(tr("Cancelar"), onDismiss) })
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 32.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(app.monavi.ui.theme.MonAviDimens.listSectionSpacing),
        ) {
            CardSection(
                header = tr("¿Cuánto te entra al mes?"),
                footer = tr("Lo calculamos con tus ingresos fijos y lo que anotaste. Cámbialo si no es correcto."),
            ) {
                FormFieldRow { AmountField(L("Ingreso del mes"), state.incomeText, state::updateIncome) }
            }

            if (state.isLoading) {
                CardSection {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IosActivityIndicator()
                        Text(tr("Armando tu presupuesto…"), style = MonAviTheme.type.body, color = colors.secondaryLabel)
                    }
                }
            } else if (state.income.signum() > 0) {
                SummarySection(state)
                state.balancePlan?.let { plan -> BalancePlanSection(plan) { pushed = it } }
                BudgetRecommender.Group.entries.forEach { group ->
                    val groupLines = state.lines.filter { it.group == group }
                    if (groupLines.isNotEmpty()) {
                        CardSection(header = group.title, footer = group.detail) {
                            groupLines.forEachIndexed { index, line ->
                                if (index > 0) ListSeparator()
                                LineRow(state, line, viewModel.progresses, userId())
                            }
                        }
                    }
                }
                CardSection(footer = tr("Se crean como presupuestos mensuales. Puedes cambiarlos cuando quieras en Presupuestos.")) {
                    val enabled = !state.isSaving && state.selectedLines.isNotEmpty()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .iosClickable(enabled = enabled, pressedAlpha = 0.5f, onClick = ::applyTapped)
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (state.isSaving) IosActivityIndicator()
                        Text(
                            tr("Usar este presupuesto"),
                            style = MonAviTheme.type.body.bold(),
                            color = if (enabled) MonAviBrand.primary else colors.tertiaryLabel,
                        )
                    }
                }
            } else {
                CardSection {
                    FormFieldRow {
                        Text(
                            tr("Escribe cuánto te entra al mes y te proponemos cuánto gastar en cada categoría."),
                            style = MonAviTheme.type.body,
                            color = colors.secondaryLabel,
                        )
                    }
                }
            }

            state.errorMessage?.let {
                CardSection { FormFieldRow { Text(it, style = MonAviTheme.type.body, color = MonAviBrand.alert) } }
            }
        }
    }

    if (state.isConfirmingReplace) {
        IosConfirmationDialog(
            title = tr("Ya tienes algunos de estos presupuestos"),
            message = state.replaceMessage(viewModel.progresses, userId()),
            actions = listOf(
                DialogAction(tr("Cambiarlos por los recomendados")) {
                    state.isConfirmingReplace = false
                    scope.launch { apply(replaceExisting = true) }
                },
                DialogAction(tr("Solo agregar los nuevos")) {
                    state.isConfirmingReplace = false
                    scope.launch { apply(replaceExisting = false) }
                },
            ),
            onDismiss = { state.isConfirmingReplace = false },
        )
    }
}

@Composable
private fun SummarySection(state: RecommendedBudgetState) {
    val colors = MonAviTheme.colors
    CardSection(
        header = tr("Tu plan recomendado"),
        footer = tr("Reparto recomendado: máximo 60 % para lo básico, 10 % para lujos, 10 % para formación, 10 % para ahorro y 10 % para invertir. Si hoy no te alcanza, empieza con un 5 % de ahorro y súbelo poco a poco."),
    ) {
        BudgetRecommender.Group.entries.forEachIndexed { index, group ->
            if (index > 0) ListSeparator()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(group.title, style = MonAviTheme.type.body, color = colors.label, modifier = Modifier.weight(1f))
                Text(BudgetRecommender.percentText(state.share(group)), style = MonAviTheme.type.body.monospacedDigit(), color = colors.secondaryLabel)
                Text(
                    appMoney(state.total(group)),
                    style = MonAviTheme.type.body.weight(FontWeight.SemiBold).monospacedDigit(),
                    color = colors.label,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(min = 90.dp),
                )
            }
        }
        state.note?.let {
            ListSeparator()
            FormFieldRow { Text(it, style = MonAviTheme.type.footnote, color = colors.systemOrange) }
        }
        if (state.overspends) {
            ListSeparator()
            FormFieldRow {
                Text(
                    tr("Con estos montos gastas más de lo que te entra. Baja alguno para que te quede algo para ahorrar."),
                    style = MonAviTheme.type.footnote,
                    color = colors.systemOrange,
                )
            }
        }
    }
}

@Composable
private fun BalancePlanSection(plan: BudgetBalancePlan, onOpen: (BudgetBalancePlan.Action) -> Unit) {
    val colors = MonAviTheme.colors
    CardSection(
        header = tr("Tu plan para equilibrarte"),
        footer = if (plan.gap.signum() > 0) {
            L(
                "Hoy te faltan %@ al mes para cubrir lo básico. Sigue los pasos en orden y no pases al siguiente sin terminar el anterior. Vuelve aquí cuando cambies algo.",
                appMoney(plan.gap.roundedTo(0)),
            )
        } else {
            L("Lo básico se lleva más del 60% de tus ingresos. Sigue los pasos en orden para llegar a un reparto sano.")
        },
    ) {
        plan.steps.forEachIndexed { index, step ->
            if (index > 0) ListSeparator()
            val action = step.action
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .then(if (action != null) Modifier.iosClickable(pressedAlpha = 0.5f) { onOpen(action) } else Modifier)
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(MonAviBrand.primary), contentAlignment = Alignment.Center) {
                    Text("${step.id}", style = MonAviTheme.type.caption.bold(), color = androidx.compose.ui.graphics.Color.White)
                }
                Text(step.emoji, style = MonAviTheme.type.body)
                Text(step.text, style = MonAviTheme.type.subheadline, color = colors.label, modifier = Modifier.weight(1f))
                if (action != null) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        null,
                        tint = colors.tertiaryLabel,
                        modifier = Modifier.size(20.dp).align(Alignment.CenterVertically),
                    )
                }
            }
        }
    }
}

@Composable
private fun LineRow(state: RecommendedBudgetState, line: BudgetRecommender.Line, progresses: List<BudgetProgress>, userId: String?) {
    val colors = MonAviTheme.colors
    val isIncluded = line.id in state.included
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (line.isBudget) {
            val label = if (isIncluded) L("Quitar del presupuesto") else L("Agregar al presupuesto")
            Box(Modifier.iosClickable(pressedAlpha = 1f) { state.toggle(line.id) }.semantics { contentDescription = label }) {
                Icon(
                    if (isIncluded) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                    null,
                    tint = if (isIncluded) MonAviBrand.primary else colors.secondaryLabel,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Text(line.emoji, style = MonAviTheme.type.body)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(line.label, style = MonAviTheme.type.body, color = colors.label)
            val caption = MonAviTheme.type.caption2
            when {
                line.id == "_debts" -> Text(tr("Lo que pagas cada mes a tus tarjetas y préstamos"), style = caption, color = colors.secondaryLabel)
                line.isFixed -> Text(tr("Según tus pagos fijos"), style = caption, color = colors.secondaryLabel)
                line.id == "_savings" || line.id == "_invest" -> Text(tr("Es una meta, no un límite"), style = caption, color = colors.secondaryLabel)
                line.amount.signum() == 0 -> Text(tr("Este mes no alcanza; márcala si puedes ponerle algo"), style = caption, color = colors.systemOrange)
            }
            if (line.isBudget && line.id in state.weeklyCategories(progresses, userId)) {
                Text(tr("Ya tienes uno semanal; no se cambia"), style = caption, color = colors.systemOrange)
            }
        }
        if (line.isBudget) {
            val style = MonAviTheme.type.body.monospacedDigit().copy(textAlign = TextAlign.End)
            Box(Modifier.width(96.dp).alpha(if (isIncluded) 1f else 0.4f), contentAlignment = Alignment.CenterEnd) {
                val text = state.amountTexts[line.id] ?: ""
                if (text.isEmpty()) Text("0", style = style, color = colors.tertiaryLabel)
                BasicTextField(
                    value = text,
                    onValueChange = { state.amountTexts[line.id] = it },
                    enabled = isIncluded,
                    singleLine = true,
                    textStyle = style.copy(color = colors.label),
                    cursorBrush = SolidColor(MonAviBrand.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            Text(appMoney(state.amount(line)), style = MonAviTheme.type.body.monospacedDigit(), color = colors.secondaryLabel)
        }
    }
}

