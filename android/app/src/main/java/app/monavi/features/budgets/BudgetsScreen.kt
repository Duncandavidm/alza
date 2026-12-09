package app.monavi.features.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.monavi.core.CategoryDisplay
import app.monavi.core.i18n.tr
import app.monavi.data.Backend
import app.monavi.data.model.BudgetProgress
import app.monavi.features.recurring.RecurringEntry
import app.monavi.features.debts.DebtsEntry
import app.monavi.features.settings.ErrorAlert
import app.monavi.ui.components.IosProgressBar
import app.monavi.ui.components.SwipeActionsRow
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.BudgetColorPalette
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.monospacedDigit
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch

// Port de MonAvi/Features/Budgets/BudgetsView.swift (pestaña «Presupuestos»).

/** Clave de `@AppStorage("monavi.recommendedBudgetCardHidden")`. */
const val RECOMMENDED_CARD_HIDDEN_KEY = "monavi.recommendedBudgetCardHidden"

/**
 * Pantallas que se abren desde Presupuestos.
 * - `debts`: DebtsView (paso «deudas» del plan para equilibrarse, grupo D).
 * - `recurring`: RecurringTransactionsView (de este grupo).
 */
class BudgetsDestinations(
    val debts: @Composable (onBack: () -> Unit) -> Unit = { onBack -> DebtsEntry(onBack = onBack) },
    val recurring: @Composable (onBack: () -> Unit) -> Unit = { onBack -> RecurringEntry(onBack = onBack) },
)

/** Entrada pública de la pestaña Presupuestos. */
@Composable
fun BudgetsEntry(destinations: BudgetsDestinations = remember { BudgetsDestinations() }) {
    BudgetsScreen(destinations = destinations)
}

@Composable
fun BudgetsScreen(
    viewModel: BudgetsViewModel = remember { BudgetsViewModel() },
    destinations: BudgetsDestinations = remember { BudgetsDestinations() },
    userId: () -> String? = { Backend.userId },
) {
    val prefs = rememberMonAviPrefs()
    viewModel.store = prefs
    val scope = rememberCoroutineScope()
    var cardHidden by remember { mutableStateOf(prefs.getBoolean(RECOMMENDED_CARD_HIDDEN_KEY) == true) }
    var isAdding by remember { mutableStateOf(false) }
    var isRecommending by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<BudgetProgress?>(null) }

    fun refresh() {
        val id = userId() ?: return
        scope.launch { viewModel.refresh(id) }
    }
    LaunchedEffect(Unit) {
        val id = userId() ?: return@LaunchedEffect
        viewModel.refresh(id)
        viewModel.loadPlan(id)
    }

    BudgetsContent(
        progresses = viewModel.progresses,
        isLoading = viewModel.isLoading,
        summary = if (viewModel.plan.income.signum() > 0 && viewModel.progresses.isNotEmpty()) {
            BudgetsLogic.planSummary(viewModel.progresses, viewModel.plan, userId())
        } else {
            null
        },
        cardHidden = cardHidden,
        onHideCard = {
            cardHidden = true
            prefs.putBoolean(RECOMMENDED_CARD_HIDDEN_KEY, true)
        },
        onRecommend = { isRecommending = true },
        onAdd = { isAdding = true },
        onSelect = { selected = it },
        onDelete = { progress ->
            scope.launch { runCatching { viewModel.deleteBudget(progress.budget) } }
        },
        onRefresh = ::refresh,
    )

    if (isAdding) AddBudgetSheet(viewModel, userId, onDismiss = { isAdding = false })
    if (isRecommending) {
        RecommendedBudgetSheet(viewModel, userId, destinations, onDismiss = {
            isRecommending = false
            refresh()
        })
    }
    selected?.let { progress ->
        BudgetDetailSheet(viewModel, progress, userId, onDismiss = { selected = null })
    }
    ErrorAlert(viewModel.errorMessage, onDismiss = { viewModel.errorMessage = null })
}

@Composable
fun BudgetsContent(
    progresses: List<BudgetProgress>,
    isLoading: Boolean,
    summary: BudgetsLogic.PlanSummary?,
    cardHidden: Boolean,
    onHideCard: () -> Unit = {},
    onRecommend: () -> Unit = {},
    onAdd: () -> Unit = {},
    onSelect: (BudgetProgress) -> Unit = {},
    onDelete: (BudgetProgress) -> Unit = {},
    onRefresh: () -> Unit = {},
) {
    LargeTitleListPage(
        title = tr("Presupuestos"),
        leading = { ToolbarIconButton(Icons.Filled.AutoFixHigh, tr("Presupuesto recomendado"), onRecommend) },
        trailing = { ToolbarIconButton(Icons.Filled.Add, tr("Agregar presupuesto"), onAdd) },
        onRefresh = onRefresh,
        bottomPadding = 120.dp,
    ) {
        if (!cardHidden || progresses.isEmpty()) {
            CardSection { RecommendedCard(showsClose = progresses.isNotEmpty(), onRecommend, onHideCard) }
        }
        if (summary != null) {
            CardSection(
                header = tr("Tu reparto"),
                footer = tr("Según el reparto recomendado, sobre lo que te entra al mes. Cuenta también tus pagos fijos y los mínimos de tus deudas. Lo que no presupuestas queda para ahorrar e invertir."),
            ) { PlanSummaryRows(summary, onRecommend) }
        }
        if (progresses.isEmpty() && !isLoading) {
            CardSection {
                EmptyStateView(
                    tr("Sin presupuestos todavía"),
                    Icons.Filled.BarChart,
                    tr("Ponle un límite semanal o mensual a una categoría para no pasarte."),
                )
            }
        }
        if (progresses.isNotEmpty()) {
            val base = MonAviTheme.colors.systemGroupedBackground
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MonAviDimens.screenPadding)
                    .clip(MonAviShapes.sm),
            ) {
                progresses.forEachIndexed { index, progress ->
                    key(progress.id) {
                        val tint = BudgetColorPalette.color(progress.budget.color, index)
                        SwipeActionsRow(
                            onEdit = null,
                            onDelete = { onDelete(progress) },
                            rowBackground = tint.copy(alpha = 0.14f).compositeOver(base),
                        ) {
                            Box(Modifier.iosClickable(pressedAlpha = 1f) { onSelect(progress) }) { BudgetRow(progress) }
                        }
                    }
                    if (index < progresses.lastIndex) {
                        HorizontalDivider(Modifier.padding(start = 16.dp), thickness = MonAviDimens.hairline, color = MonAviTheme.colors.separator)
                    }
                }
            }
        }
    }
}

/** Sección de `List(.insetGrouped)` con encabezado y pie (filas sueltas, sin separadores automáticos). */
@Composable
internal fun CardSection(
    header: String? = null,
    footer: String? = null,
    background: Color = MonAviTheme.colors.secondarySystemGroupedBackground,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MonAviTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = MonAviDimens.screenPadding)) {
        if (header != null) {
            Text(
                header.uppercase(),
                style = MonAviTheme.type.footnote,
                color = colors.secondaryLabel,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 7.dp),
            )
        }
        Column(Modifier.fillMaxWidth().clip(MonAviShapes.sm).background(background), content = content)
        if (footer != null) {
            Text(
                footer,
                style = MonAviTheme.type.footnote,
                color = colors.secondaryLabel,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp),
            )
        }
    }
}

/** Separador de fila de lista (inset 16). */
@Composable
internal fun ListSeparator(inset: androidx.compose.ui.unit.Dp = 16.dp) {
    HorizontalDivider(Modifier.padding(start = inset), thickness = MonAviDimens.hairline, color = MonAviTheme.colors.separator)
}

/** «Arma tu presupuesto recomendado». */
@Composable
private fun RecommendedCard(showsClose: Boolean, onRecommend: () -> Unit, onHide: () -> Unit) {
    val colors = MonAviTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Filled.AutoFixHigh, null, tint = MonAviBrand.primary, modifier = Modifier.size(26.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("Arma tu presupuesto recomendado"), style = MonAviTheme.type.headline, color = colors.label)
            Text(tr("Según tus ingresos."), style = MonAviTheme.type.footnote, color = colors.secondaryLabel)
            CapsuleButton(
                tr("Ver mi presupuesto recomendado"),
                onClick = onRecommend,
                prominent = true,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (showsClose) {
            Box(
                Modifier
                    .iosClickable(onClick = onHide)
                    .semantics { contentDescription = tr("Ocultar") },
            ) {
                Icon(Icons.Filled.Close, null, tint = colors.secondaryLabel, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun PlanSummaryRows(summary: BudgetsLogic.PlanSummary, onRecommend: () -> Unit) {
    val colors = MonAviTheme.colors
    val orange = colors.systemOrange
    summary.rows.forEach { row ->
        Column(
            Modifier.fillMaxWidth().heightIn(min = MonAviDimens.listRowMinHeight).padding(horizontal = 16.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(row.group.title, style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = colors.label)
                Text(app.monavi.core.budgets.BudgetRecommender.capPercent(row.group), style = MonAviTheme.type.caption, color = colors.secondaryLabel)
                Spacer(Modifier.weight(1f))
                Text(
                    app.monavi.core.L("%@ de %@", appMoney(row.total), appMoney(row.cap)),
                    style = MonAviTheme.type.caption.monospacedDigit(),
                    color = if (row.isOver) orange else colors.secondaryLabel,
                )
            }
            IosProgressBar(row.ratio, tint = if (row.isOver) orange else MonAviBrand.primary)
        }
        ListSeparator()
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text("🐷", style = MonAviTheme.type.body)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(summary.savingsTitle, style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = colors.label)
            Text(summary.savingsDetail, style = MonAviTheme.type.caption, color = colors.secondaryLabel)
        }
    }
    if (summary.showsBalanceButton) {
        ListSeparator()
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = MonAviDimens.listRowMinHeight)
                .iosClickable(pressedAlpha = 0.5f, onClick = onRecommend)
                .padding(horizontal = 16.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Map, null, tint = MonAviBrand.primary, modifier = Modifier.size(20.dp))
            Text(tr("Ver mi plan para equilibrarme"), style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = MonAviBrand.primary)
        }
    }
}

@Composable
private fun BudgetRow(progress: BudgetProgress) {
    val colors = MonAviTheme.colors
    val status = statusColor(progress.status)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(CategoryDisplay.emoji(progress.budget.category) ?: "🛍️", style = MonAviTheme.type.body)
            Text(CategoryDisplay.label(progress.budget.category), style = MonAviTheme.type.headline, color = colors.label, modifier = Modifier.weight(1f))
            Text(progress.budget.period.displayName, style = MonAviTheme.type.caption, color = colors.secondaryLabel)
        }
        IosProgressBar(progress.ratio.toFloat(), tint = status)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("%1$@ de %2$@", appMoney(progress.spent), appMoney(progress.budget.limitAmount)),
                style = MonAviTheme.type.caption,
                color = colors.secondaryLabel,
                modifier = Modifier.weight(1f),
            )
            when (progress.status) {
                BudgetProgress.Status.OVER -> Text(tr("Te pasaste"), style = MonAviTheme.type.caption.bold(), color = colors.systemRed)
                BudgetProgress.Status.WARNING -> Text(tr("Cuidado"), style = MonAviTheme.type.caption.bold(), color = colors.systemOrange)
                BudgetProgress.Status.ON_TRACK -> Unit
            }
        }
    }
}

@Composable
internal fun statusColor(status: BudgetProgress.Status): Color = when (status) {
    BudgetProgress.Status.ON_TRACK -> MonAviTheme.colors.systemGreen
    BudgetProgress.Status.WARNING -> MonAviTheme.colors.systemOrange
    BudgetProgress.Status.OVER -> MonAviTheme.colors.systemRed
}
