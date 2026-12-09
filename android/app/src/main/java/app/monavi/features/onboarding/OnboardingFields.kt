package app.monavi.features.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.monavi.ui.components.DayChip
import app.monavi.ui.components.GroupedSection
import app.monavi.ui.components.IosSwitch
import app.monavi.ui.components.SwipeActionsRow
import app.monavi.ui.components.iosClickable
import app.monavi.ui.components.iosShadow
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.IosMotion
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.flow.filter
import app.monavi.core.i18n.tr

// Piezas del `Form` de iOS para el onboarding: secciones agrupadas con filas
// separadas, toggles, el picker segmentado, el picker de menú, la rueda del
// día del mes y los botones "Agregar …".

private val SegmentShape = ContinuousRoundedShape(9.dp)
private val SegmentThumbShape = ContinuousRoundedShape(7.dp)

class FormRowsBuilder {
    internal class RowSpec(val onDelete: (() -> Unit)?, val padded: Boolean, val content: @Composable () -> Unit)

    internal val rows = mutableListOf<RowSpec>()

    /** Una fila del `Form`. `onDelete`: deslizar para quitar (`.onDelete`). */
    fun row(onDelete: (() -> Unit)? = null, padded: Boolean = true, content: @Composable () -> Unit) {
        rows += RowSpec(onDelete, padded, content)
    }
}

/** `Section` de un `Form` `.insetGrouped`: encabezado, filas separadas y pie. */
@Composable
fun FormSection(header: String? = null, footer: String? = null, build: FormRowsBuilder.() -> Unit) {
    val rows = FormRowsBuilder().apply(build).rows
    GroupedSection(header = header, footer = footer) {
        rows.forEachIndexed { index, spec ->
            if (index > 0) RowSeparator()
            val body: @Composable () -> Unit = {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .then(if (spec.padded) Modifier.padding(horizontal = 16.dp, vertical = 11.dp) else Modifier),
                    contentAlignment = Alignment.CenterStart,
                ) { spec.content() }
            }
            val delete = spec.onDelete
            if (delete != null) {
                SwipeActionsRow(onEdit = null, onDelete = delete, rowBackground = MonAviTheme.colors.secondarySystemGroupedBackground) { body() }
            } else {
                body()
            }
        }
    }
}

/** Texto del cuerpo de una fila. */
@Composable
fun RowText(text: String, modifier: Modifier = Modifier, color: Color = MonAviTheme.colors.label, style: TextStyle = MonAviTheme.type.body) {
    Text(text, style = style, color = color, modifier = modifier)
}

/** Texto chico gris (`.font(.caption).foregroundStyle(.secondary)`). */
@Composable
fun CaptionText(text: String, modifier: Modifier = Modifier, color: Color = MonAviTheme.colors.secondaryLabel) {
    Text(text, style = MonAviTheme.type.caption, color = color, modifier = modifier)
}

/** `Toggle` en una fila del Form. */
@Composable
fun FormToggle(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MonAviTheme.type.body, color = MonAviTheme.colors.label, modifier = Modifier.weight(1f))
        Spacer(Modifier.size(12.dp))
        IosSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Campo de texto del onboarding (con `.onboardingInput()` si `boxed`). */
@Composable
fun OnbTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
    textAlign: TextAlign = TextAlign.Start,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
) {
    val colors = MonAviTheme.colors
    val style = MonAviTheme.type.body.copy(textAlign = textAlign)
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) {
            Text(placeholder, style = style, color = colors.tertiaryLabel, modifier = Modifier.fillMaxWidth(), maxLines = if (singleLine) 1 else 4)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = minLines,
            textStyle = style.copy(color = colors.label),
            cursorBrush = SolidColor(MonAviBrand.primary),
            keyboardOptions = KeyboardOptions(capitalization = capitalization, keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** `.pickerStyle(.segmented)`: la barra gris con la pastilla blanca del elegido. */
@Composable
fun <T> SegmentedPicker(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MonAviTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .height(32.dp)
            .clip(SegmentShape)
            .background(colors.tertiarySystemFill)
            .padding(2.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .height(28.dp)
                    .then(
                        if (isSelected) {
                            Modifier
                                .iosShadow(Color.Black.copy(alpha = 0.12f), radius = 4.dp, y = 2.dp, shape = SegmentThumbShape)
                                .clip(SegmentThumbShape)
                                .background(colors.systemBackground)
                        } else {
                            Modifier
                        },
                    )
                    .iosClickable(pressedAlpha = 0.6f) { onSelect(option) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option),
                    style = MonAviTheme.type.footnote.weight(if (isSelected) FontWeight.SemiBold else FontWeight.Medium),
                    color = colors.label,
                    maxLines = 1,
                )
            }
        }
    }
}

/** `Picker` de menú dentro de un Form: título a la izquierda, valor con ⌃⌄ a la derecha. */
@Composable
fun <T> MenuPicker(
    title: String,
    selected: T,
    options: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MonAviTheme.type.body, color = MonAviTheme.colors.label, modifier = Modifier.weight(1f))
        Box {
            Row(
                Modifier.iosClickable { expanded = true },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(label(selected), style = MonAviTheme.type.body, color = MonAviTheme.colors.secondaryLabel, maxLines = 1)
                Icon(Icons.Filled.UnfoldMore, null, tint = MonAviTheme.colors.secondaryLabel, modifier = Modifier.size(16.dp))
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = MonAviTheme.colors.secondarySystemGroupedBackground,
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(label(option), style = MonAviTheme.type.body, color = MonAviTheme.colors.label) },
                        leadingIcon = {
                            Box(Modifier.size(18.dp)) {
                                if (option == selected) Icon(Icons.Filled.Check, null, tint = MonAviTheme.colors.label, modifier = Modifier.size(18.dp))
                            }
                        },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                    )
                }
            }
        }
    }
}

/** Fila de un `Picker` `.inline`: el elegido lleva ✓ con el tint. */
@Composable
fun InlinePickerRow(text: String, isSelected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().iosClickable(pressedAlpha = 0.5f, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MonAviTheme.type.body, color = MonAviTheme.colors.label, modifier = Modifier.weight(1f))
        if (isSelected) Icon(Icons.Filled.Check, null, tint = MonAviBrand.primary, modifier = Modifier.size(20.dp))
    }
}

/** Botón "Agregar …" con el ícono ⊕ del tint (`Label(_, systemImage: "plus.circle")`). */
@Composable
fun AddRowButton(text: String, onClick: () -> Unit, filled: Boolean = false, bold: Boolean = false, icon: ImageVector? = null) {
    Row(
        Modifier.fillMaxWidth().iosClickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon ?: if (filled) Icons.Filled.AddCircle else Icons.Outlined.AddCircleOutline, null, tint = MonAviBrand.primary, modifier = Modifier.size(22.dp))
        Text(text, style = if (bold) MonAviTheme.type.body.weight(FontWeight.SemiBold) else MonAviTheme.type.body, color = MonAviBrand.primary)
    }
}

/**
 * La rueda de iOS (`.pickerStyle(.wheel)`, 140 de alto): se desliza y se
 * detiene en una fila; la del centro va resaltada.
 */
@Composable
fun WheelPicker(items: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val itemHeight = 32.dp
    val height = 140.dp
    val state = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex.coerceIn(0, items.lastIndex))
    val fling = rememberSnapFlingBehavior(state)
    val itemPx = with(LocalDensity.current) { itemHeight.toPx() }
    val select by rememberUpdatedState(onSelect)
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.filter { !it }.collect {
            val index = state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > itemPx / 2) 1 else 0
            select(index.coerceIn(0, items.lastIndex))
        }
    }
    val centered = state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > itemPx / 2) 1 else 0
    Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(itemHeight)
                .clip(SegmentShape)
                .background(MonAviTheme.colors.tertiarySystemFill),
        )
        LazyColumn(
            state = state,
            flingBehavior = fling,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = (height - itemHeight) / 2),
            modifier = Modifier.fillMaxWidth().height(height),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            itemsIndexed(items) { index, item ->
                val distance = kotlin.math.abs(index - centered)
                Box(Modifier.fillMaxWidth().height(itemHeight), contentAlignment = Alignment.Center) {
                    Text(
                        item,
                        style = if (distance == 0) MonAviTheme.type.title3 else MonAviTheme.type.body,
                        color = if (distance == 0) MonAviTheme.colors.label else MonAviTheme.colors.tertiaryLabel.copy(alpha = if (distance == 1) 0.9f else 0.5f),
                    )
                }
            }
        }
    }
}

/**
 * Día del mes (1-31): se toca la cajita y debajo se abre la rueda
 * (DayOfMonthField). En meses más cortos, 29/30/31 cuentan como el último día.
 */
@Composable
fun DayOfMonthField(label: String, day: Int, onDayChange: (Int) -> Unit, initiallyExpanded: Boolean = false) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    Column(Modifier.fillMaxWidth().animateContentSize(IosMotion.snappy()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MonAviTheme.type.body, color = MonAviTheme.colors.label, modifier = Modifier.weight(1f))
            DayChip(text = tr("Día %@", day.toString()), isPlaceholder = false, isExpanded = expanded, onClick = { expanded = !expanded })
        }
        AnimatedVisibility(expanded, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                WheelPicker((1..31).map { tr("Día %@", it.toString()) }, day - 1, { onDayChange(it + 1) })
                if (day > 28) CaptionText(tr("Si el mes tiene menos días, contamos el último día del mes."))
            }
        }
    }
}

/** Igual, pero opcional ("" = no lo sabe): la rueda trae "No lo sé" arriba. */
@Composable
fun OptionalDayOfMonthField(label: String, text: String, onTextChange: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val day = text.filter { it.isDigit() }.toIntOrNull()?.takeIf { it in 1..31 } ?: 0
    Column(Modifier.fillMaxWidth().animateContentSize(IosMotion.snappy()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MonAviTheme.type.body, color = MonAviTheme.colors.label, modifier = Modifier.weight(1f))
            DayChip(
                text = if (day == 0) tr("Elegir") else tr("Día %@", day.toString()),
                isPlaceholder = day == 0,
                isExpanded = expanded,
                onClick = { expanded = !expanded },
            )
        }
        AnimatedVisibility(expanded, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            WheelPicker(listOf(tr("No lo sé")) + (1..31).map { tr("Día %@", it.toString()) }, day, { onTextChange(if (it == 0) "" else it.toString()) })
        }
    }
}
