package app.monavi.features.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowCircleUp
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.monavi.core.L
import app.monavi.core.i18n.tr
import app.monavi.data.Backend
import app.monavi.data.model.AIInsight
import app.monavi.features.onboarding.FormSection
import app.monavi.features.settings.ErrorAlert
import app.monavi.features.settings.GlassCircleButton
import app.monavi.features.settings.SettingsPage
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.ListRow
import app.monavi.ui.components.MonAviCatLoader
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import kotlinx.coroutines.launch

// Port de MonAvi/Features/Insights/InsightsView.swift: la pestaña "Análisis" con su propia pila.

/** Las pantallas que abre la pestaña (los `NavigationLink` de InsightsView). */
enum class InsightsRoute { PLAN, HEALTH, SPENDING }

/** Entrada pública: la pestaña "Análisis" (MainScreen índice 3). */
@Composable
fun InsightsEntry(modifier: Modifier = Modifier) {
    InsightsScreen(modifier)
}

@Composable
fun InsightsScreen(modifier: Modifier = Modifier, viewModel: InsightsViewModel = viewModel()) {
    var route by rememberSaveable { mutableStateOf<InsightsRoute?>(null) }
    var question by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    // Sin cliente (p. ej. en una prueba de JVM sin sesión guardada) se queda vacía en vez de caerse.
    LaunchedEffect(Unit) { runCatching { Backend.userId }.getOrNull()?.let { viewModel.refresh(it) } }

    Box(modifier.fillMaxSize()) {
        when (route) {
            InsightsRoute.PLAN -> FinancialPlanScreen(onBack = { route = null })
            InsightsRoute.HEALTH -> FinancialHealthScreen(onBack = { route = null })
            InsightsRoute.SPENDING -> SpendingInsightsScreen(onBack = { route = null })
            null -> InsightsContent(
                state = InsightsUiState(
                    insights = viewModel.insights,
                    isLoading = viewModel.isLoading,
                    isGenerating = viewModel.isGenerating,
                    isAsking = viewModel.isAsking,
                    lastAnswer = viewModel.lastAnswer,
                    question = question,
                ),
                actions = InsightsActions(
                    onOpen = { route = it },
                    onQuestionChange = { question = it },
                    onAsk = {
                        val userId = Backend.userId
                        if (userId != null) {
                            focus.clearFocus()
                            val asked = question
                            question = ""
                            scope.launch { viewModel.ask(userId, asked) }
                        }
                    },
                    onClearAnswer = viewModel::clearAnswer,
                    onGenerate = { Backend.userId?.let { id -> scope.launch { viewModel.generateInsights(id) } } },
                    onDismiss = { insight -> scope.launch { viewModel.dismiss(insight) } },
                ),
            )
        }
        AIConsentHost()
    }
    ErrorAlert(viewModel.errorMessage, onDismiss = { viewModel.errorMessage = null })
}

data class InsightsUiState(
    val insights: List<AIInsight> = emptyList(),
    val isLoading: Boolean = false,
    val isGenerating: Boolean = false,
    val isAsking: Boolean = false,
    val lastAnswer: String? = null,
    val question: String = "",
)

class InsightsActions(
    val onOpen: (InsightsRoute) -> Unit = {},
    val onQuestionChange: (String) -> Unit = {},
    val onAsk: () -> Unit = {},
    val onClearAnswer: () -> Unit = {},
    val onGenerate: () -> Unit = {},
    val onDismiss: (AIInsight) -> Unit = {},
)

/** InsightsView sin estado (también la usan las capturas). */
@Composable
fun InsightsContent(state: InsightsUiState, actions: InsightsActions = InsightsActions()) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    SettingsPage(
        title = tr("Análisis"),
        onBack = null,
        trailing = {
            if (state.isGenerating) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { IosActivityIndicator() }
            } else {
                GlassCircleButton(Icons.Filled.AutoFixHigh, contentDescription = tr("Generar"), onClick = actions.onGenerate, tint = MonAviBrand.primary)
            }
        },
    ) {
        FormSection {
            row(padded = false) { ListRow(tr("Tu plan en 7 pasos"), icon = Icons.Filled.Map, showsChevron = true, onClick = { actions.onOpen(InsightsRoute.PLAN) }) }
            row(padded = false) { ListRow(tr("Tu salud financiera"), icon = Icons.Filled.Favorite, showsChevron = true, onClick = { actions.onOpen(InsightsRoute.HEALTH) }) }
            row(padded = false) { ListRow(tr("Gastos por categoría"), icon = Icons.Filled.PieChart, showsChevron = true, onClick = { actions.onOpen(InsightsRoute.SPENDING) }) }
        }

        FormSection(header = tr("Pregunta lo que sea")) {
            row {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    QuestionField(
                        value = state.question,
                        onValueChange = actions.onQuestionChange,
                        // `.onSubmit { ask() }`: ask() no hace nada si la pregunta está vacía.
                        onSubmit = { if (state.question.trim().isNotEmpty() && !state.isAsking) actions.onAsk() },
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    if (state.isAsking) {
                        IosActivityIndicator()
                    } else {
                        val enabled = state.question.trim().isNotEmpty()
                        Icon(
                            Icons.Filled.ArrowCircleUp,
                            contentDescription = tr("Enviar pregunta"),
                            tint = if (enabled) MonAviBrand.primary else colors.tertiaryLabel,
                            modifier = Modifier.size(28.dp).iosClickable(enabled = enabled, onClick = actions.onAsk),
                        )
                    }
                }
            }
            if (state.isAsking) {
                row { MonAviCatLoader(L("Pensando tu respuesta…"), Modifier.fillMaxWidth().padding(vertical = 8.dp), size = 170.dp) }
            }
            state.lastAnswer?.let { answer ->
                row {
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(answer, style = type.subheadline, color = colors.label)
                        Text(tr("Cerrar"), style = type.caption, color = MonAviBrand.primary, modifier = Modifier.iosClickable(onClick = actions.onClearAnswer))
                    }
                }
            }
        }

        FormSection(header = tr("Análisis")) {
            if (state.isGenerating) {
                row { MonAviCatLoader(L("Analizando tus cuentas y movimientos…"), Modifier.fillMaxWidth().padding(vertical = 12.dp), size = 200.dp) }
            } else if (state.insights.isEmpty() && !state.isLoading) {
                row { Text(tr("Genera un análisis con IA de tus cuentas y movimientos."), style = type.body, color = colors.secondaryLabel) }
            }
            state.insights.forEach { insight ->
                row(onDelete = { actions.onDismiss(insight) }) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(insight.title, style = type.headline, color = colors.label)
                        Text(insight.body, style = type.subheadline, color = colors.secondaryLabel)
                    }
                }
            }
        }
    }
}

/** El `TextField` de la pregunta: como [app.monavi.ui.components.IosTextField], con la tecla "Enviar" del teclado (`.onSubmit`). */
@Composable
private fun QuestionField(value: String, onValueChange: (String) -> Unit, onSubmit: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MonAviTheme.colors
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) Text(tr("ej. ¿Cuánto gasté en comida este mes?"), style = MonAviTheme.type.body, color = colors.tertiaryLabel, maxLines = 1)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MonAviTheme.type.body.copy(color = colors.label),
            cursorBrush = SolidColor(MonAviBrand.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSubmit() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

