package app.monavi.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import app.monavi.data.Backend
import app.monavi.data.model.FeedbackSuggestion
import app.monavi.data.model.NewFeedbackSuggestion
import app.monavi.data.repo.FeedbackRepository
import app.monavi.ui.components.IosTextField
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviTheme
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// Port de MonAvi/Features/Settings/FeedbackView.swift + FeedbackViewModel.swift ("Sugerencias").

/** `Date.FormatStyle(date: .abbreviated, time: .shortened, locale: .monavi)`. TODO(core): formateador de fechas de core. */
internal fun formatDateTimeShort(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
    val locale = Locale.forLanguageTag("es-US")
    val date = DateTimeFormatter.ofPattern("d MMM yyyy", locale).format(instant.atZone(zone)).replace(".", "")
    return "$date, ${DateTimeFormatter.ofPattern("h:mm a", locale).format(instant.atZone(zone))}"
        .replace(" ", " ").replace(" ", " ")
}

data class FeedbackUiState(
    val draft: String = "",
    val isSending: Boolean = false,
    val suggestions: List<FeedbackSuggestion> = emptyList(),
    val errorMessage: String? = null,
)

@Composable
internal fun FeedbackScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var state by remember { mutableStateOf(FeedbackUiState()) }

    suspend fun refresh() {
        val userId = Backend.userId ?: return
        state = runCatching { FeedbackRepository.fetchAll(userId) }.fold(
            onSuccess = { state.copy(suggestions = it) },
            onFailure = { state.copy(errorMessage = "No se pudieron cargar tus sugerencias: ${it.localizedMessage ?: it}") },
        )
    }
    LaunchedEffect(Unit) { refresh() }

    FeedbackContent(
        state = state,
        onBack = onBack,
        onDraftChange = { state = state.copy(draft = it) },
        onSend = {
            val userId = Backend.userId
            val message = state.draft.trim()
            if (userId != null && message.isNotEmpty()) {
                scope.launch {
                    state = state.copy(isSending = true)
                    state = runCatching { FeedbackRepository.add(NewFeedbackSuggestion(userId, message)) }.fold(
                        onSuccess = {
                            focus.clearFocus()
                            state.copy(isSending = false, draft = "", suggestions = listOf(it) + state.suggestions)
                        },
                        onFailure = { state.copy(isSending = false, errorMessage = it.localizedMessage ?: it.toString()) },
                    )
                }
            }
        },
        onDelete = { suggestion ->
            scope.launch {
                if (runCatching { FeedbackRepository.delete(suggestion.id) }.isSuccess) {
                    state = state.copy(suggestions = state.suggestions.filterNot { it.id == suggestion.id })
                }
            }
        },
        onDismissError = { state = state.copy(errorMessage = null) },
    )
}

@Composable
fun FeedbackContent(
    state: FeedbackUiState,
    onBack: (() -> Unit)?,
    onDraftChange: (String) -> Unit = {},
    onSend: () -> Unit = {},
    onDelete: (FeedbackSuggestion) -> Unit = {},
    onDismissError: () -> Unit = {},
) {
    val colors = MonAviTheme.colors
    SettingsPage(title = "Sugerencias", onBack = onBack) {
        SettingsSection(footer = "Leemos cada sugerencia — nos ayuda a decidir qué construir después.") {
            FieldRow {
                IosTextField(
                    state.draft,
                    onDraftChange,
                    "¿Qué te gustaría ver en MonAvi?",
                    modifier = Modifier.heightIn(min = 66.dp),
                    singleLine = false,
                )
            }
            Sep(icon = false)
            ButtonRow(
                "Enviar sugerencia",
                onSend,
                enabled = state.draft.trim().isNotEmpty() && !state.isSending,
                loading = state.isSending,
            )
        }

        if (state.suggestions.isNotEmpty()) {
            SettingsSection(header = "Tus sugerencias enviadas") {
                state.suggestions.forEachIndexed { index, suggestion ->
                    if (index > 0) Sep(icon = false)
                    key(suggestion.id) {
                        SwipeToDeleteRow(onDelete = { onDelete(suggestion) }) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = MonAviDimens.listRowMinHeight)
                                    .padding(horizontal = 16.dp, vertical = 11.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(suggestion.message, style = MonAviTheme.type.body, color = colors.label)
                                Text(formatDateTimeShort(suggestion.createdAt), style = MonAviTheme.type.caption, color = colors.secondaryLabel)
                            }
                        }
                    }
                }
            }
        }
    }
    ErrorAlert(state.errorMessage, onDismissError)
}
