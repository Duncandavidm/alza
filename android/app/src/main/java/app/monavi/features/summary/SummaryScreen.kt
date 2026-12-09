package app.monavi.features.summary

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowCircleDown
import androidx.compose.material.icons.filled.ArrowCircleUp
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.monavi.core.CategoryDisplay
import app.monavi.core.L
import app.monavi.core.summary.SummaryCalculator
import app.monavi.core.summary.SummaryCategoryTotal
import app.monavi.core.summary.SummaryKind
import app.monavi.core.summary.SummaryPeriod
import app.monavi.core.summary.SummarySnapshot
import app.monavi.data.Backend
import app.monavi.data.model.Account
import app.monavi.data.model.FinanceTransaction
import app.monavi.features.budgets.DialogAction
import app.monavi.features.budgets.EmptyStateView
import app.monavi.features.budgets.InlineTitleBar
import app.monavi.features.budgets.IosConfirmationDialog
import app.monavi.features.budgets.categoryColor
import app.monavi.features.settings.ComingSoonScreen
import app.monavi.features.settings.ErrorAlert
import app.monavi.features.settings.GlassTextButton
import app.monavi.features.settings.IosSheet
import app.monavi.features.settings.SheetNavBar
import app.monavi.ui.components.CategoryIcon
import app.monavi.ui.components.ScaledText
import app.monavi.ui.components.SwipeActionsRow
import app.monavi.ui.components.TransactionRowText
import app.monavi.ui.components.iosClickable
import app.monavi.ui.components.iosShadow
import app.monavi.ui.components.strokeBorder
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.monospacedDigit
import app.monavi.ui.theme.systemFont
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch

// Port de MonAvi/Features/Summary/SummaryView.swift (pestaña «Resumen»).

/**
 * Pantallas de otros grupos que abre el Resumen. Por defecto, "Próximamente".
 * - `quickAdd`: QuickAddView (grupo B). `existing` = null para anotar uno nuevo (botón +),
 *   o el movimiento a editar. Debe llamar `onDismiss` al cerrarse (el Resumen recarga).
 */
class SummaryDestinations(
    val quickAdd: @Composable (existing: FinanceTransaction?, onDismiss: () -> Unit) -> Unit = { existing, onDismiss ->
        IosSheet(onDismissRequest = onDismiss) {
            SheetNavBar(if (existing == null) "Anotar movimiento" else "Editar movimiento", leading = { GlassTextButton("Cancelar", onDismiss) })
            ComingSoonScreen("Anotar movimiento", onBack = null, icon = Icons.Filled.Add, inline = true)
        }
    },
)

/** Lo que se elige en la gráfica (estado de la vista en iOS). */
data class SummarySelection(
    val mode: SummaryChartMode = SummaryChartMode.DONUT,
    /** Selección "en vivo" mientras el dedo está sobre las barras. */
    val touchedBucketLabel: String? = null,
    /** Última barra tocada: se queda fija hasta quitarla con la "x". */
    val pinnedBucketLabel: String? = null,
    val selectedCategoryKey: String? = null,
) {
    val activeBucketLabel: String? get() = touchedBucketLabel ?: pinnedBucketLabel
}

/** Entrada pública de la pestaña Resumen. */
@Composable
fun SummaryEntry(destinations: SummaryDestinations = remember { SummaryDestinations() }) {
    SummaryScreen(destinations = destinations)
}

@Composable
fun SummaryScreen(
    viewModel: SummaryViewModel = remember { SummaryViewModel() },
    destinations: SummaryDestinations = remember { SummaryDestinations() },
    userId: () -> String? = { Backend.userId },
) {
    val scope = rememberCoroutineScope()
    var selection by remember { mutableStateOf(SummarySelection()) }
    var isAdding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<FinanceTransaction?>(null) }
    var pendingDeletion by remember { mutableStateOf<FinanceTransaction?>(null) }

    fun reload() {
        val id = userId() ?: return
        scope.launch { viewModel.refresh(id) }
    }
    LaunchedEffect(Unit) { reload() }
    // .onChange(of: snapshot / mode): se limpia la selección.
    LaunchedEffect(viewModel.snapshot) { selection = selection.copy(touchedBucketLabel = null, pinnedBucketLabel = null, selectedCategoryKey = null) }

    SummaryContent(
        snapshot = viewModel.snapshot,
        isLoading = viewModel.isLoading,
        kind = viewModel.kind,
        period = viewModel.period,
        accountId = viewModel.accountId,
        accounts = viewModel.accounts,
        canGoForward = viewModel.canGoForward,
        selection = selection,
        onSelectionChange = { selection = it },
        actions = SummaryActions(
            goBack = viewModel::goBack,
            goForward = viewModel::goForward,
            setKind = viewModel::updateKind,
            setPeriod = viewModel::updatePeriod,
            setAccount = viewModel::updateAccount,
            add = { isAdding = true },
            edit = { editing = it },
            delete = { pendingDeletion = it },
            refresh = ::reload,
        ),
    )

    if (isAdding) destinations.quickAdd(null) { isAdding = false; reload() }
    editing?.let { tx -> destinations.quickAdd(tx) { editing = null; reload() } }
    pendingDeletion?.let { tx ->
        IosConfirmationDialog(
            title = TransactionRowText.deleteTitle,
            message = TransactionRowText.deleteMessage(tx.isFromInvoice),
            actions = listOf(DialogAction("Eliminar", destructive = true) {
                pendingDeletion = null
                scope.launch { viewModel.delete(tx, userId()) }
            }),
            onDismiss = { pendingDeletion = null },
        )
    }
    ErrorAlert(viewModel.errorMessage, onDismiss = { viewModel.errorMessage = null })
}

/** Acciones de SummaryView (opcionales para pintar con datos falsos). */
class SummaryActions(
    val goBack: () -> Unit = {},
    val goForward: () -> Unit = {},
    val setKind: (SummaryKind) -> Unit = {},
    val setPeriod: (SummaryPeriod) -> Unit = {},
    val setAccount: (String?) -> Unit = {},
    val add: () -> Unit = {},
    val edit: (FinanceTransaction) -> Unit = {},
    val delete: (FinanceTransaction) -> Unit = {},
    val refresh: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryContent(
    snapshot: SummarySnapshot?,
    isLoading: Boolean,
    kind: SummaryKind,
    period: SummaryPeriod,
    accountId: String?,
    accounts: List<Account>,
    canGoForward: Boolean,
    selection: SummarySelection,
    onSelectionChange: (SummarySelection) -> Unit,
    actions: SummaryActions = SummaryActions(),
    calculator: SummaryCalculator = remember { SummaryCalculator() },
) {
    val colors = MonAviTheme.colors
    Box(Modifier.fillMaxSize().background(colors.systemGroupedBackground).statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            InlineTitleBar("Resumen")
            PullToRefreshBox(isRefreshing = false, onRefresh = actions.refresh, modifier = Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HeroCard(snapshot, kind, canGoForward, selection, onSelectionChange, actions, calculator)
                    FilterBar(kind, period, accountId, accounts, selection, onSelectionChange, actions)
                    when {
                        snapshot != null && selection.mode == SummaryChartMode.DONUT ->
                            CategoryList(snapshot, selection, onSelectionChange)
                        snapshot != null -> TransactionList(snapshot, selection.pinnedBucketLabel, actions, calculator)
                        isLoading -> Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                            app.monavi.ui.components.IosActivityIndicator()
                        }
                    }
                }
            }
        }
        AddButton(actions.add, Modifier.align(Alignment.BottomEnd))
    }
}

// MARK: - Hero (gráfica)

@Composable
private fun HeroCard(
    snapshot: SummarySnapshot?,
    kind: SummaryKind,
    canGoForward: Boolean,
    selection: SummarySelection,
    onSelectionChange: (SummarySelection) -> Unit,
    actions: SummaryActions,
    calculator: SummaryCalculator,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedShape(28.dp))
            .background(MonAviBrand.headerGradient)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PeriodNavigator(snapshot?.title ?: " ", canGoForward, actions)
        val headline = SummaryLogic.headline(snapshot, selection.mode, selection.activeBucketLabel, selection.selectedCategoryKey, calculator)
        if (selection.mode == SummaryChartMode.BARS) {
            Headline(headline, kind)
            SummaryBarChart(
                buckets = snapshot?.buckets ?: emptyList(),
                average = snapshot?.averagePerBucket?.toDouble() ?: 0.0,
                activeLabel = selection.activeBucketLabel,
                onTouch = { label ->
                    // .onChange(of: touchedBucketLabel): la última barra tocada queda fija.
                    onSelectionChange(
                        selection.copy(
                            touchedBucketLabel = label,
                            pinnedBucketLabel = label ?: selection.pinnedBucketLabel,
                        ),
                    )
                },
            )
        } else {
            val categories = snapshot?.categories ?: emptyList()
            SummaryDonutChart(
                categories = categories,
                selectedKey = selection.selectedCategoryKey,
                colorFor = { categoryColor(it.key) ?: MonAviTheme_systemGray },
                onSelect = { onSelectionChange(selection.copy(selectedCategoryKey = it)) },
            ) {
                Box(
                    Modifier
                        .padding(horizontal = 64.dp)
                        .iosClickable(pressedAlpha = 1f) { onSelectionChange(selection.copy(selectedCategoryKey = null)) },
                ) { Headline(headline, kind) }
            }
        }
    }
}

/** `Color.gray` de SwiftUI. */
private val MonAviTheme_systemGray = Color(0xFF8E8E93)

@Composable
private fun PeriodNavigator(title: String, canGoForward: Boolean, actions: SummaryActions) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        NavigatorButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, L("Periodo anterior"), enabled = true, onClick = actions.goBack)
        Spacer(Modifier.weight(1f))
        ScaledText(
            title,
            style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold),
            color = MonAviBrand.onDarkSurface,
            minimumScaleFactor = 0.8f,
        )
        Spacer(Modifier.weight(1f))
        NavigatorButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, L("Periodo siguiente"), enabled = canGoForward, onClick = actions.goForward)
    }
}

@Composable
private fun NavigatorButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .alpha(if (enabled) 1f else 0.3f)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.15f))
            .iosClickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = MonAviBrand.onDarkSurface, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun Headline(content: SummaryHeadline, kind: SummaryKind) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ScaledText(
            content.label,
            style = MonAviTheme.type.caption.weight(FontWeight.Medium),
            color = MonAviBrand.onDarkSurface.copy(alpha = 0.8f),
            minimumScaleFactor = 0.8f,
            textAlign = TextAlign.Center,
        )
        ScaledText(
            SummaryLogic.money(content.amount),
            style = systemFont(38f, FontWeight.Bold, rounded = true),
            color = MonAviBrand.onDarkSurface,
            minimumScaleFactor = 0.5f,
            textAlign = TextAlign.Center,
        )
        content.delta?.let { DeltaBadge(it, content.deltaLabel, kind.increaseIsGood) }
    }
}

/** "↑ 12% frente a octubre": verde si la variación es a favor, coral si es en contra. */
@Composable
fun DeltaBadge(delta: java.math.BigDecimal, label: String, increaseIsGood: Boolean) {
    val isUp = delta.signum() >= 0
    val isGood = isUp == increaseIsGood
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (isUp) Icons.Filled.ArrowCircleUp else Icons.Filled.ArrowCircleDown,
            null,
            tint = if (isGood) MonAviBrand.accentOnDark else MonAviBrand.alertOnDark,
            modifier = Modifier.size(14.dp),
        )
        ScaledText(
            "${SummaryLogic.percent0(delta)}% $label",
            style = MonAviTheme.type.caption.weight(FontWeight.SemiBold),
            color = MonAviBrand.onDarkSurface,
            minimumScaleFactor = 0.8f,
        )
    }
}

// MARK: - Filtros

@Composable
private fun FilterBar(
    kind: SummaryKind,
    period: SummaryPeriod,
    accountId: String?,
    accounts: List<Account>,
    selection: SummarySelection,
    onSelectionChange: (SummarySelection) -> Unit,
    actions: SummaryActions,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModePicker(selection.mode) { mode ->
            // .onChange(of: mode): se limpia la selección.
            onSelectionChange(SummarySelection(mode = mode))
        }
        MenuChip(
            title = kind.displayName,
            options = SummaryKind.entries.map { it to it.displayName },
            selected = kind,
            onSelect = actions.setKind,
        )
        MenuChip(
            title = period.displayName,
            options = SummaryPeriod.entries.map { it to it.displayName },
            selected = period,
            onSelect = actions.setPeriod,
        )
        val accountTitle = accounts.firstOrNull { it.id == accountId }?.name ?: L("Todas las cuentas")
        MenuChip(
            title = if (accountId == null) L("Todas las cuentas") else accountTitle,
            options = listOf<Pair<String?, String>>(null to "Todas las cuentas") + accounts.map { it.id to it.name },
            selected = accountId,
            onSelect = actions.setAccount,
        )
        val pinned = selection.pinnedBucketLabel
        if (selection.mode == SummaryChartMode.BARS && pinned != null) {
            Box(
                Modifier
                    .iosClickable { onSelectionChange(selection.copy(pinnedBucketLabel = null)) }
                    .semantics { contentDescription = "Quitar filtro $pinned" },
            ) {
                FilterChip(pinned, isActive = true, showsClear = true)
            }
        }
    }
}

/** `Picker(.segmented)` de 96 pt con los íconos de torta y barras. */
@Composable
private fun ModePicker(mode: SummaryChartMode, onSelect: (SummaryChartMode) -> Unit) {
    val colors = MonAviTheme.colors
    Row(
        Modifier
            .width(96.dp)
            .height(36.dp)
            .clip(MonAviShapes.capsule)
            .background(colors.tertiarySystemFill)
            .padding(2.dp),
    ) {
        listOf(
            Triple(SummaryChartMode.DONUT, Icons.Filled.PieChart, "Torta"),
            Triple(SummaryChartMode.BARS, Icons.Filled.BarChart, "Barras"),
        ).forEach { (option, icon, label) ->
            val selected = option == mode
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(
                        if (selected) {
                            Modifier
                                .iosShadow(Color.Black.copy(alpha = 0.12f), radius = 4.dp, y = 2.dp, shape = MonAviShapes.capsule)
                                .clip(MonAviShapes.capsule)
                                .background(if (colors.isDark) colors.systemGray.copy(alpha = 0.6f) else Color.White)
                        } else {
                            Modifier
                        },
                    )
                    .iosClickable { onSelect(option) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = colors.label, modifier = Modifier.size(17.dp))
            }
        }
    }
}

/** `Menu { Picker(...) } label: { FilterChip(...) }`. */
@Composable
private fun <T> MenuChip(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val colors = MonAviTheme.colors
    Box {
        Box(Modifier.iosClickable { expanded = true }) { FilterChip(title) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label, style = MonAviTheme.type.body, color = colors.label) },
                    leadingIcon = {
                        if (value == selected) Icon(Icons.Filled.Check, null, tint = colors.label, modifier = Modifier.size(18.dp))
                        else Spacer(Modifier.size(18.dp))
                    },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}

/** Chip de filtro (Gastos, Mensual, Todas las cuentas...). */
@Composable
fun FilterChip(title: String, isActive: Boolean = false, showsClear: Boolean = false) {
    val colors = MonAviTheme.colors
    val fg = if (isActive) MonAviBrand.primary else colors.label
    Row(
        Modifier
            .clip(MonAviShapes.capsule)
            .background(if (isActive) MonAviBrand.primary.copy(alpha = 0.15f) else colors.secondarySystemGroupedBackground)
            .strokeBorder(if (isActive) MonAviBrand.primary else Color.Transparent, 1.5.dp, MonAviShapes.capsule)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MonAviTheme.type.subheadline.weight(FontWeight.Medium), color = fg, maxLines = 1)
        Icon(
            if (showsClear) Icons.Filled.Cancel else Icons.Filled.KeyboardArrowDown,
            null,
            tint = fg.copy(alpha = if (showsClear) 1f else 0.6f),
            modifier = Modifier.size(if (showsClear) 14.dp else 16.dp),
        )
    }
}

// MARK: - Listas

@Composable
private fun CategoryList(snapshot: SummarySnapshot, selection: SummarySelection, onSelectionChange: (SummarySelection) -> Unit) {
    if (snapshot.categories.isEmpty()) {
        Column(Modifier.fillMaxWidth().clip(MonAviShapes.xxl).background(MonAviTheme.colors.secondarySystemGroupedBackground).padding(8.dp)) {
            EmptyState(snapshot)
        }
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MonAviShapes.xxl)
            .background(MonAviTheme.colors.secondarySystemGroupedBackground)
            .padding(8.dp),
    ) {
        snapshot.categories.forEach { item ->
            key(item.key) {
                Box(
                    Modifier.iosClickable(pressedAlpha = 0.7f) {
                        val key = if (selection.selectedCategoryKey == item.key) null else item.key
                        onSelectionChange(selection.copy(selectedCategoryKey = key))
                    },
                ) {
                    CategoryRow(item, snapshot, selection.selectedCategoryKey == item.key)
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(item: SummaryCategoryTotal, snapshot: SummarySnapshot, isSelected: Boolean) {
    val colors = MonAviTheme.colors
    val tint = categoryColor(item.key) ?: MonAviTheme_systemGray
    val sharePercent = snapshot.share(item)
    val share = (sharePercent.toDouble() / 100).coerceIn(0.0, 1.0).toFloat()
    val shape = ContinuousRoundedShape(14.dp)
    Row(
        Modifier
            .padding(vertical = 3.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(tint.copy(alpha = if (isSelected) 0.16f else 0.09f))
            .drawBehind {
                // Lo que esa categoría pesa en el total, un tono más intenso (mínimo 28 pt).
                val w = maxOf(28.dp.toPx(), size.width * share)
                val outline = shape.createOutline(Size(w, size.height), layoutDirection, this)
                drawOutlineCompat(outline, tint.copy(alpha = if (isSelected) 0.22f else 0.14f))
            }
            .strokeBorder(tint.copy(alpha = if (isSelected) 0.55f else 0f), 1.5.dp, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(item.emoji, tint)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                CategoryDisplay.label(item.key),
                style = MonAviTheme.type.body.weight(FontWeight.Medium),
                color = colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                "${item.count}",
                style = MonAviTheme.type.caption.weight(FontWeight.SemiBold),
                color = colors.secondaryLabel,
                modifier = Modifier
                    .clip(MonAviShapes.capsule)
                    .background(colors.tertiarySystemFill)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(SummaryLogic.money(item.total), style = MonAviTheme.type.body.weight(FontWeight.SemiBold), color = colors.label, maxLines = 1)
            Text(
                "${SummaryLogic.percent1(sharePercent)}%",
                style = MonAviTheme.type.caption2.weight(FontWeight.SemiBold).monospacedDigit(),
                color = colors.secondaryLabel,
                modifier = Modifier
                    .clip(MonAviShapes.capsule)
                    .background(tint.copy(alpha = 0.18f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawOutlineCompat(outline: androidx.compose.ui.graphics.Outline, color: Color) {
    when (outline) {
        is androidx.compose.ui.graphics.Outline.Generic -> drawPath(outline.path, color)
        is androidx.compose.ui.graphics.Outline.Rounded -> {
            val path = androidx.compose.ui.graphics.Path().apply { addRoundRect(outline.roundRect) }
            drawPath(path, color)
        }
        is androidx.compose.ui.graphics.Outline.Rectangle -> drawRect(color, outline.rect.topLeft, outline.rect.size)
    }
}

@Composable
private fun TransactionList(snapshot: SummarySnapshot, pinnedBucketLabel: String?, actions: SummaryActions, calculator: SummaryCalculator) {
    val colors = MonAviTheme.colors
    val groups = SummaryLogic.dayGroups(snapshot, pinnedBucketLabel, calculator.calendar)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (groups.isEmpty()) {
            Column(Modifier.fillMaxWidth().clip(MonAviShapes.xxl).background(colors.secondarySystemGroupedBackground)) {
                EmptyState(snapshot)
            }
        }
        groups.forEach { group ->
            key(group.day) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                        val style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold)
                        Text(calculator.dayTitle(group.day), style = style, color = colors.secondaryLabel, modifier = Modifier.weight(1f))
                        Text(SummaryLogic.money(group.total), style = style, color = colors.secondaryLabel)
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(MonAviShapes.xxl)
                            .background(colors.secondarySystemGroupedBackground)
                            .padding(vertical = 4.dp),
                    ) {
                        group.transactions.forEachIndexed { index, tx ->
                            key(tx.id) {
                                SwipeActionsRow(
                                    onEdit = { actions.edit(tx) },
                                    onDelete = { actions.delete(tx) },
                                    rowBackground = colors.secondarySystemGroupedBackground,
                                ) {
                                    Box(Modifier.iosClickable(pressedAlpha = 0.7f) { actions.edit(tx) }) {
                                        TransactionRow(tx, snapshot.kind)
                                    }
                                }
                            }
                            if (index < group.transactions.lastIndex) {
                                HorizontalDivider(
                                    Modifier.padding(start = 66.dp),
                                    thickness = app.monavi.ui.theme.MonAviDimens.hairline,
                                    color = colors.separator,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionRow(tx: FinanceTransaction, kind: SummaryKind) {
    val colors = MonAviTheme.colors
    val description = tx.description?.trim(' ', '\t') ?: ""
    val title = if (description.isEmpty()) (tx.category ?: tx.movementType.displayName) else description
    val subtitle = if (description.isEmpty()) null else tx.category
    val sign = if (kind == SummaryKind.INCOME) "+" else "−"
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(CategoryDisplay.emoji(tx.category) ?: tx.movementType.emoji, categoryColor(tx.category) ?: MonAviTheme_systemGray)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MonAviTheme.type.body.weight(FontWeight.Medium), color = colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = MonAviTheme.type.caption, color = colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(
            sign + SummaryLogic.money(tx.amount.abs()),
            style = MonAviTheme.type.body.weight(FontWeight.SemiBold),
            color = if (kind == SummaryKind.INCOME) MonAviBrand.primary else colors.label,
            maxLines = 1,
        )
    }
}

@Composable
private fun EmptyState(snapshot: SummarySnapshot) {
    EmptyStateView(
        title = if (snapshot.kind == SummaryKind.EXPENSES) L("Sin gastos en este periodo") else L("Sin ingresos en este periodo"),
        icon = Icons.Outlined.PieChart,
        description = "Toca + para anotar un movimiento.",
        modifier = Modifier.padding(vertical = 16.dp),
    )
}

// MARK: - Botón +

@Composable
private fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(end = 20.dp, bottom = 16.dp)
            .size(58.dp)
            .iosShadow(MonAviBrand.primary.copy(alpha = 0.35f), radius = 10.dp, y = 4.dp, shape = CircleShape)
            .clip(CircleShape)
            .background(MonAviBrand.primary)
            .iosClickable(onClick = onClick)
            .semantics { contentDescription = "Anotar movimiento" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(28.dp))
    }
}
