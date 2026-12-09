package app.monavi.features.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.AppCountry
import app.monavi.core.CategoryDisplay
import app.monavi.core.L
import app.monavi.core.budgets.BudgetAdvice
import app.monavi.core.budgets.BudgetAdvisor
import app.monavi.core.i18n.tr
import app.monavi.data.Backend
import app.monavi.data.model.BudgetProgress
import app.monavi.features.settings.GlassCircleButton
import app.monavi.features.settings.IosSheet

import app.monavi.ui.components.BudgetCandyBarFormat
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.BudgetColorPalette
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.hexString
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.math.BigDecimal

// Port de MonAvi/Features/Budgets/BudgetDetailSheet.swift.

/**
 * Hoja de un presupuesto (cambiar color, límite o eliminarlo). Pública para la barra de
 * presupuestos de Hoy (grupo B): `progresses` son todos los del usuario (para el color por
 * posición y los consejos); `onChanged` avisa que se guardó o eliminó algo.
 */
@Composable
fun BudgetDetailEntry(
    progress: BudgetProgress,
    progresses: List<BudgetProgress>,
    onDismiss: () -> Unit,
    onChanged: () -> Unit = {},
) {
    val viewModel = remember { BudgetsViewModel().also { it.load(progresses) } }
    viewModel.store = rememberMonAviPrefs()
    BudgetDetailSheet(viewModel, progress, { Backend.userId }, onDismiss = {
        onDismiss()
        onChanged()
    })
}

/**
 * La hoja de un presupuesto abierta por su id (Hoy: barra de presupuestos y avisos del
 * guardián). Con `progresses` ya cargados se abre de una vez; si no está ahí, los carga.
 */
@Composable
fun BudgetDetailByIdEntry(
    budgetId: String,
    onDismiss: () -> Unit,
    progresses: List<BudgetProgress> = emptyList(),
    onChanged: () -> Unit = {},
) {
    val viewModel = remember { BudgetsViewModel().also { it.load(progresses) } }
    viewModel.store = rememberMonAviPrefs()
    var looked by remember { mutableStateOf(progresses.any { it.id == budgetId }) }
    LaunchedEffect(budgetId) {
        val userId = Backend.userId
        if (userId != null) {
            if (!looked) viewModel.refresh(userId)
            viewModel.loadPlan(userId)
        }
        looked = true
    }
    val progress = viewModel.progresses.firstOrNull { it.id == budgetId }
    if (progress != null) {
        BudgetDetailSheet(viewModel, progress, { Backend.userId }, onDismiss = {
            onDismiss()
            onChanged()
        })
    } else if (looked) {
        // Ya no existe (lo borraron en otro lado): no hay nada que mostrar.
        LaunchedEffect(Unit) { onDismiss() }
    }
}

@Composable
internal fun BudgetDetailSheet(
    viewModel: BudgetsViewModel,
    progress: BudgetProgress,
    userId: () -> String?,
    onDismiss: () -> Unit,
) {
    IosSheet(onDismissRequest = onDismiss) {
        BudgetDetailContent(viewModel, progress, userId, onDismiss)
    }
}

/** Lo que hay que mostrar al bajar otro presupuesto (pura, para pruebas). */
internal object BudgetDetailLogic {
    fun advice(viewModel: BudgetsViewModel, progress: BudgetProgress, limitText: String): BudgetAdvice? {
        val newLimit = AppCountry.parseAmount(limitText) ?: return null
        val others = viewModel.progresses.map { it.budget }
            .filter { it.id != progress.budget.id && it.userId == progress.budget.userId }
        return BudgetAdvisor.advice(progress.budget.category, progress.budget.period, progress.budget.limitAmount, newLimit, others, viewModel.plan)
    }

    fun lowerActionTitle(viewModel: BudgetsViewModel, advice: BudgetAdvice): String? {
        val id = advice.lowerBudgetId ?: return null
        val other = viewModel.progresses.firstOrNull { it.id == id }?.budget ?: return null
        val newLimit = other.limitAmount - advice.lowerBy
        if (newLimit.signum() <= 0) return null
        return L("Bajar %@ a %@", CategoryDisplay.label(other.category), appMoney(newLimit))
    }
}

@Composable
internal fun BudgetDetailContent(
    viewModel: BudgetsViewModel,
    progress: BudgetProgress,
    userId: () -> String?,
    onDismiss: () -> Unit,
    initialAverage: BigDecimal? = null,
    loadsRemote: Boolean = true,
) {
    val colors = MonAviTheme.colors
    val scope = rememberCoroutineScope()
    val fallbackIndex = viewModel.progresses.indexOfFirst { it.id == progress.id }.coerceAtLeast(0)
    var selectedColor by remember { mutableStateOf(BudgetColorPalette.color(progress.budget.color, fallbackIndex)) }
    var limitText by remember { mutableStateOf(plainAmountText(progress.budget.limitAmount)) }
    var averageMonthly by remember { mutableStateOf(initialAverage) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isAdjusting by remember { mutableStateOf(false) }
    var adjustedMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (!loadsRemote) return@LaunchedEffect
        val id = userId() ?: return@LaunchedEffect
        launch { averageMonthly = runCatching { viewModel.averageMonthlySpent(progress.budget, id) }.getOrNull() }
        launch { runCatching { viewModel.loadPlan(id) } }
    }

    val advice = BudgetDetailLogic.advice(viewModel, progress, limitText)
    val label = CategoryDisplay.label(progress.budget.category)

    fun save() {
        val limit = AppCountry.parseAmount(limitText)
        if (limit == null || limit.signum() <= 0) {
            errorMessage = L("Pon un límite válido.")
            return
        }
        scope.launch {
            isSaving = true
            try {
                viewModel.updateBudget(progress.budget, limit, selectedColor.hexString())
                onDismiss()
            } catch (e: Exception) {
                errorMessage = L("No se pudo guardar: %@", e.localizedMessage ?: e.toString())
            } finally {
                isSaving = false
            }
        }
    }

    fun delete() {
        scope.launch {
            isSaving = true
            try {
                viewModel.deleteBudget(progress.budget)
                onDismiss()
            } catch (e: Exception) {
                errorMessage = L("No se pudo eliminar: %@", e.localizedMessage ?: e.toString())
            } finally {
                isSaving = false
            }
        }
    }

    fun lowerOther(advice: BudgetAdvice) {
        val id = advice.lowerBudgetId ?: return
        val other = viewModel.progresses.firstOrNull { it.id == id }?.budget ?: return
        val newLimit = (other.limitAmount - advice.lowerBy).max(BigDecimal.ZERO)
        if (newLimit.signum() <= 0) {
            adjustedMessage = null
            errorMessage = L("No se puede bajar %@ a cero: mejor elimina ese presupuesto o pon un monto más bajo aquí.", CategoryDisplay.label(other.category))
            return
        }
        scope.launch {
            isAdjusting = true
            try {
                viewModel.updateBudget(other, newLimit, other.color)
                errorMessage = null
                adjustedMessage = L("Listo: %@ quedó en %@.", CategoryDisplay.label(other.category), appMoney(newLimit))
            } catch (e: Exception) {
                errorMessage = L("No se pudo guardar: %@", e.localizedMessage ?: e.toString())
            } finally {
                isAdjusting = false
            }
        }
    }

    Column(Modifier.fillMaxSize().background(colors.systemGroupedBackground)) {
        SheetInlineBar(
            label,
            leading = { GlassCircleButton(Icons.Filled.Close, tr("Cerrar"), onDismiss) },
            trailing = {
                GlassProminentCircleButton(
                    Icons.Filled.Check,
                    tr("Guardar"),
                    ::save,
                    enabled = limitText.isNotEmpty() && !isSaving,
                    loading = isSaving,
                )
            },
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(84.dp).clip(CircleShape).background(selectedColor.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    Text(CategoryDisplay.emoji(progress.budget.category) ?: "🛍️", fontSize = 44.sp)
                }
                Text(label, style = MonAviTheme.type.title3.rounded().weight(FontWeight.Bold), color = colors.label)
                val avg = averageMonthly
                if (avg != null) {
                    Text(tr("prom. %@ / mes", BudgetCandyBarFormat.compactAmount(avg.toDouble())), style = MonAviTheme.type.caption, color = colors.secondaryLabel)
                } else {
                    IosActivityIndicator(size = 16.dp)
                }
            }

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Color del presupuesto"), style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = colors.label)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val ringColor = colors.label
                    BudgetColorPalette.swatches.forEach { swatch ->
                        val isSelected = selectedColor == swatch
                        Box(
                            Modifier
                                .size(30.dp)
                                .drawBehind {
                                    if (isSelected) {
                                        drawCircle(ringColor, radius = size.minDimension / 2 + 4.dp.toPx(), style = Stroke(2.dp.toPx()))
                                    }
                                }
                                .clip(CircleShape)
                                .background(swatch)
                                .iosClickable { selectedColor = swatch }
                                .semantics { contentDescription = swatch.hexString() },
                        )
                    }
                }
            }

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Límite %@", progress.budget.period.displayName.lowercase()), style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = colors.label)
                LargeAmountField(L("Límite"), limitText) { limitText = it }
            }

            if (advice != null) {
                BudgetAdviceCard(
                    advice,
                    actionTitle = BudgetDetailLogic.lowerActionTitle(viewModel, advice),
                    isWorking = isAdjusting,
                    action = if (advice.lowerBudgetId == null) null else ({ lowerOther(advice) }),
                )
            }
            adjustedMessage?.let {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CheckCircle, null, tint = MonAviBrand.primary, modifier = Modifier.size(16.dp))
                    Text(it, style = MonAviTheme.type.footnote, color = MonAviBrand.primary)
                }
            }
            errorMessage?.let { Text(it, style = MonAviTheme.type.footnote, color = MonAviBrand.alert) }

            Spacer(Modifier.height(24.dp))

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(MonAviShapes.capsule)
                    .background(MonAviBrand.alert.copy(alpha = 0.15f))
                    .iosClickable(enabled = !isSaving, onClick = ::delete),
                contentAlignment = Alignment.Center,
            ) {
                Text(tr("Eliminar presupuesto"), style = MonAviTheme.type.headline.rounded(), color = MonAviBrand.alert)
            }
        }
    }
}

/** `AmountField(...).font(.title2)`: "$" gris y el monto grande. */
@Composable
internal fun LargeAmountField(placeholder: String, value: String, onValueChange: (String) -> Unit) {
    val colors = MonAviTheme.colors
    val style = MonAviTheme.type.title2
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$", style = style.weight(FontWeight.SemiBold), color = colors.secondaryLabel)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, style = style, color = colors.tertiaryLabel)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = style.copy(color = colors.label),
                cursorBrush = SolidColor(MonAviBrand.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

