package app.monavi.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.CategoryDisplay
import app.monavi.data.model.TransactionCategory
import app.monavi.data.model.UserCategory
import app.monavi.data.model.UserCategoryKind
import app.monavi.data.repo.UserCategoriesRepository
import app.monavi.data.repo.postgrestMessage
import app.monavi.ui.components.CategoryIcon
import app.monavi.ui.components.IosTextField
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviTheme
import kotlinx.coroutines.launch
import java.text.BreakIterator
import java.text.Normalizer
import app.monavi.core.i18n.tr

// Port de MonAvi/Features/Settings/CategoriesView.swift (CategoriesView + UserCategoryEditorView).

/** Reglas puras de UserCategoryEditorView. */
internal object UserCategoryRules {
    const val MAX_NAME = 30

    val suggestedEmojis = listOf(
        "🍔", "🍕", "☕️", "🛒", "🚗", "⛽️", "🏠", "💡", "📱", "💊",
        "👕", "🎬", "🎮", "📚", "🐶", "🎁", "✈️", "🏋️", "💇‍♀️", "👶",
        "🍺", "🎵", "💻", "🧾", "💳", "🏦", "💰", "📈", "🛠️", "🧹",
        "🌱", "⚽️", "🎨", "🚌", "🏥", "🍼", "🧴", "🪴", "🛍️", "🏷️",
    )

    /** Primer grafema (carácter visible) del texto. */
    fun firstGrapheme(text: String): String? {
        if (text.isEmpty()) return null
        val it = BreakIterator.getCharacterInstance()
        it.setText(text)
        val end = it.next()
        return if (end == BreakIterator.DONE) text else text.substring(0, end)
    }

    /**
     * `isEmojiPresentation || (isEmoji && scalars.count > 1)` de iOS, aproximado por rangos.
     * TODO(core): core no tiene EmojiRules; reemplazar si se porta con las propiedades Unicode exactas.
     */
    fun isEmoji(grapheme: String): Boolean {
        val first = grapheme.codePointAt(0)
        val scalars = grapheme.codePointCount(0, grapheme.length)
        if (first in 0x1F000..0x1FAFF) return true
        if (first in 0x231A..0x231B || first in 0x23E9..0x23F3 || first in 0x25FD..0x25FE || first in 0x2614..0x2615 ||
            first in 0x2648..0x2653 || first == 0x267F || first == 0x2693 || first == 0x26A1 || first in 0x26AA..0x26AB ||
            first in 0x26BD..0x26BE || first in 0x26C4..0x26C5 || first == 0x26CE || first == 0x26D4 || first == 0x26EA ||
            first in 0x26F2..0x26F3 || first == 0x26F5 || first == 0x26FA || first == 0x26FD || first == 0x2705 ||
            first in 0x270A..0x270B || first == 0x2728 || first == 0x274C || first == 0x274E || first in 0x2753..0x2755 ||
            first == 0x2757 || first in 0x2795..0x2797 || first == 0x27B0 || first == 0x27BF || first in 0x2B1B..0x2B1C ||
            first == 0x2B50 || first == 0x2B55
        ) return true
        // Emoji de texto (☕, ✈, ⛽...) o teclas (#️⃣) que llegan con selector de variación o ZWJ.
        val textEmoji = first in 0x2000..0x3300 || first == '#'.code || first == '*'.code || first in '0'.code..'9'.code ||
            first == 0x00A9 || first == 0x00AE
        return textEmoji && scalars > 1
    }

    /** Igual que `compare(_, options: [.caseInsensitive, .diacriticInsensitive]) == .orderedSame`. */
    fun sameName(a: String, b: String): Boolean = fold(a) == fold(b)

    private fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

    fun duplicatesBuiltIn(name: String): Boolean = TransactionCategory.entries.any { sameName(it.raw, name) }

    fun canSave(name: String, emoji: String, isSaving: Boolean): Boolean {
        val trimmed = name.trim()
        return trimmed.isNotEmpty() && trimmed.length <= MAX_NAME && emoji.isNotEmpty() && !isSaving
    }
}

data class CategoriesUiState(
    val categories: List<UserCategory> = emptyList(),
    val errorMessage: String? = null,
)

@Composable
internal fun CategoriesScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(CategoriesUiState()) }
    var editing by remember { mutableStateOf<UserCategory?>(null) }
    var isAdding by remember { mutableStateOf(false) }

    // UserCategoriesStore no está en core: se lee directo y se actualiza la caché de core.CategoryDisplay
    // (lo que hace `UserCategoriesStore.set`). TODO(core): la lista compartida con Anotar cuando se porte.
    suspend fun refresh() {
        runCatching { UserCategoriesRepository.fetchAll() }.onSuccess {
            state = state.copy(categories = it)
            CategoryDisplay.updateCache(it)
        }
    }
    LaunchedEffect(Unit) { refresh() }

    CategoriesContent(
        state = state,
        onBack = onBack,
        onAdd = { isAdding = true },
        onEdit = { editing = it },
        onDelete = { category ->
            scope.launch {
                runCatching { UserCategoriesRepository.delete(category) }.fold(
                    onSuccess = { state = state.copy(categories = state.categories.filterNot { it.id == category.id }) },
                    onFailure = { state = state.copy(errorMessage = tr("No se pudo borrar la categoría: %@", it.localizedMessage ?: it)) },
                )
            }
        },
        onDismissError = { state = state.copy(errorMessage = null) },
    )

    if (isAdding || editing != null) {
        val existing = editing
        IosSheet(onDismissRequest = { isAdding = false; editing = null }) {
            UserCategoryEditor(
                existing = existing,
                onCancel = { isAdding = false; editing = null },
                onSaved = { saved ->
                    val list = state.categories.filterNot { it.id == saved.id } + saved
                    state = state.copy(categories = list.sortedBy { it.name.lowercase() })
                    isAdding = false
                    editing = null
                },
            )
        }
    }
}

@Composable
fun CategoriesContent(
    state: CategoriesUiState,
    onBack: (() -> Unit)?,
    onAdd: () -> Unit = {},
    onEdit: (UserCategory) -> Unit = {},
    onDelete: (UserCategory) -> Unit = {},
    onDismissError: () -> Unit = {},
) {
    val colors = MonAviTheme.colors
    SettingsPage(
        title = tr("Categorías"),
        onBack = onBack,
        trailing = { GlassCircleButton(Icons.Filled.Add, tr("Nueva categoría"), onAdd, tint = MonAviBrand.primary) },
    ) {
        SettingsSection(
            header = tr("Mis categorías"),
            footer = if (state.categories.isNotEmpty()) tr("Desliza para borrar. Tus movimientos conservan el nombre de la categoría.") else null,
        ) {
            if (state.categories.isEmpty()) {
                TextRow(
                    tr("Crea categorías a tu medida, con el emoji que quieras. Aparecen al anotar un movimiento."),
                    color = colors.secondaryLabel,
                    small = true,
                )
                Sep(icon = false)
            }
            state.categories.forEach { category ->
                key(category.id) {
                    SwipeToDeleteRow(onDelete = { onDelete(category) }) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = MonAviDimens.listRowMinHeight)
                                .iosClickable(pressedAlpha = 0.5f) { onEdit(category) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CategoryIcon(category.emoji, MonAviBrand.primary, size = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(category.name, style = MonAviTheme.type.body, color = colors.label)
                                Text(category.kind.displayName, style = MonAviTheme.type.caption, color = colors.secondaryLabel)
                            }
                            Icon(Icons.Filled.Edit, null, tint = colors.tertiaryLabel, modifier = Modifier.size(15.dp))
                        }
                    }
                }
                Sep(icon = false)
            }
            ButtonRow(tr("Nueva categoría"), onAdd, icon = Icons.Filled.AddCircle)
        }

        SettingsSection(header = tr("Categorías de MonAvi")) {
            TransactionCategory.entries.forEachIndexed { index, category ->
                if (index > 0) Sep(icon = false)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = MonAviDimens.listRowMinHeight).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CategoryIcon(category.emoji, Color(category.argb), size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(category.displayName, style = MonAviTheme.type.body, color = colors.label, modifier = Modifier.weight(1f))
                    if (category == TransactionCategory.INCOME) {
                        Text(tr("Ingreso"), style = MonAviTheme.type.caption, color = colors.secondaryLabel)
                    }
                }
            }
        }
    }
    ErrorAlert(state.errorMessage, onDismissError)
}

/**
 * `.onDelete` de una `List`: deslizar a la izquierda muestra "Eliminar" en rojo y borra. El rojo
 * solo se pinta mientras se desliza (si no, asoma por las esquinas redondeadas de la sección).
 * También la usa "Facturas que suman" (features/dgi).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeToDeleteRow(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        if (value == SwipeToDismissBoxValue.EndToStart) onDelete()
        false
    })
    val colors = MonAviTheme.colors
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            if (state.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                Box(Modifier.fillMaxSize().background(colors.systemRed).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterEnd) {
                    Text(tr("Eliminar"), style = MonAviTheme.type.body.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                }
            }
        },
    ) {
        Box(Modifier.background(colors.secondarySystemGroupedBackground)) { content() }
    }
}

/** UserCategoryEditorView: hoja para crear o editar una categoría propia (nombre, tipo y emoji). */
@Composable
internal fun UserCategoryEditor(existing: UserCategory?, onCancel: () -> Unit, onSaved: (UserCategory) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var kind by remember { mutableStateOf(existing?.kind ?: UserCategoryKind.GASTO) }
    var emoji by remember { mutableStateOf(existing?.emoji ?: "🏷️") }
    var customEmoji by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun save() {
        val trimmed = name.trim()
        if (!UserCategoryRules.canSave(name, emoji, isSaving)) return
        if (UserCategoryRules.duplicatesBuiltIn(trimmed)) {
            errorMessage = tr("Ya existe una categoría de MonAvi con ese nombre.")
            return
        }
        scope.launch {
            isSaving = true
            val result = runCatching {
                if (existing != null) {
                    UserCategoriesRepository.update(existing, trimmed, emoji, kind)
                } else {
                    UserCategoriesRepository.add(trimmed, emoji, kind)
                }
            }
            isSaving = false
            result.fold(
                onSuccess = onSaved,
                onFailure = { error ->
                    val text = (postgrestMessage(error) ?: "") + " " + error.toString()
                    errorMessage = if (text.contains("23505") || text.contains("duplicate", ignoreCase = true)) {
                        tr("Ya tienes una categoría con ese nombre.")
                    } else {
                        tr("No se pudo guardar: %@", error.localizedMessage ?: error)
                    }
                },
            )
        }
    }

    UserCategoryEditorContent(
        isNew = existing == null,
        name = name,
        onNameChange = { name = it.take(UserCategoryRules.MAX_NAME) },
        kind = kind,
        onKindChange = { kind = it },
        emoji = emoji,
        onEmojiPick = {
            emoji = it
            customEmoji = ""
        },
        customEmoji = customEmoji,
        onCustomEmojiChange = { text ->
            val first = UserCategoryRules.firstGrapheme(text)
            if (first == null) {
                customEmoji = ""
            } else if (UserCategoryRules.isEmoji(first)) {
                emoji = first
                customEmoji = first
            } else {
                customEmoji = ""
            }
        },
        canSave = UserCategoryRules.canSave(name, emoji, isSaving),
        errorMessage = errorMessage,
        onCancel = onCancel,
        onSave = ::save,
    )
}

@Composable
internal fun UserCategoryEditorContent(
    isNew: Boolean,
    name: String,
    onNameChange: (String) -> Unit,
    kind: UserCategoryKind,
    onKindChange: (UserCategoryKind) -> Unit,
    emoji: String,
    onEmojiPick: (String) -> Unit,
    customEmoji: String,
    onCustomEmojiChange: (String) -> Unit,
    canSave: Boolean,
    errorMessage: String?,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    val colors = MonAviTheme.colors
    Column(Modifier.fillMaxSize().background(colors.systemGroupedBackground)) {
        SheetNavBar(
            if (isNew) tr("Nueva categoría") else tr("Editar categoría"),
            leading = { GlassTextButton(tr("Cancelar"), onCancel) },
            trailing = { GlassTextButton(tr("Guardar"), onSave, enabled = canSave, prominent = true) },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(MonAviDimens.listSectionSpacing),
        ) {
            SettingsSection(footer = "${name.trim().length}/${UserCategoryRules.MAX_NAME}") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(52.dp).background(MonAviBrand.primary.copy(alpha = 0.16f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Text(emoji, fontSize = 34.sp) }
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (name.isEmpty()) Text(tr("Nombre, ej. Gimnasio"), style = MonAviTheme.type.title3, color = colors.tertiaryLabel)
                        androidx.compose.foundation.text.BasicTextField(
                            value = name,
                            onValueChange = onNameChange,
                            singleLine = true,
                            textStyle = MonAviTheme.type.title3.copy(color = colors.label),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(MonAviBrand.primary),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            SettingsSection(header = tr("Tipo")) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    SegmentedControl(UserCategoryKind.entries, kind, { it.displayName }, onKindChange)
                }
            }

            SettingsSection(header = tr("Emoji")) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    UserCategoryRules.suggestedEmojis.chunked(8).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { option ->
                                val selected = option == emoji
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .heightIn(min = 40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) MonAviBrand.primary.copy(alpha = 0.22f) else Color.Transparent)
                                        .border(2.dp, if (selected) MonAviBrand.primary else Color.Transparent, RoundedCornerShape(10.dp))
                                        .iosClickable { onEmojiPick(option) },
                                    contentAlignment = Alignment.Center,
                                ) { Text(option, fontSize = 26.sp) }
                            }
                        }
                    }
                }
                Sep(icon = false)
                FieldRow { IosTextField(customEmoji, onCustomEmojiChange, tr("O escribe cualquier emoji")) }
            }

            if (errorMessage != null) {
                SettingsSection { TextRow(errorMessage, color = colors.systemRed, small = true) }
            }
        }
    }
}
