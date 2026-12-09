package app.monavi.features.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.monavi.core.SpanishDates
import java.time.LocalDate
import java.time.ZoneId
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviTheme

/** `TextField` dentro de un Form (fila de lista con placeholder). */
@Composable
internal fun FormTextField(
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
    prefix: String? = null,
) {
    val colors = MonAviTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = MonAviDimens.listRowMinHeight).padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (prefix != null) Text(prefix, style = MonAviTheme.type.body, color = colors.secondaryLabel)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, style = MonAviTheme.type.body, color = colors.tertiaryLabel, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MonAviTheme.type.body.copy(color = colors.label),
                cursorBrush = SolidColor(MonAviBrand.primary),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** `LabeledContent(title) { AmountField(...) }`: título a la izquierda, campo alineado a la derecha. */
@Composable
internal fun LabeledFieldRow(
    title: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    prefix: String? = "$",
    suffix: String? = null,
    keyboardType: KeyboardType = KeyboardType.Decimal,
) {
    val colors = MonAviTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = MonAviDimens.listRowMinHeight).padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MonAviTheme.type.body, color = colors.label, modifier = Modifier.weight(1f))
        if (prefix != null) Text(prefix, style = MonAviTheme.type.body, color = colors.secondaryLabel, modifier = Modifier.padding(end = 4.dp))
        Box(Modifier.weight(0.8f), contentAlignment = Alignment.CenterEnd) {
            if (value.isEmpty()) Text(placeholder, style = MonAviTheme.type.body, color = colors.tertiaryLabel, maxLines = 1, textAlign = TextAlign.End)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MonAviTheme.type.body.copy(color = colors.label, textAlign = TextAlign.End),
                cursorBrush = SolidColor(MonAviBrand.primary),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (suffix != null) Text(suffix, style = MonAviTheme.type.body, color = colors.secondaryLabel, modifier = Modifier.padding(start = 4.dp))
    }
}

/** Barra de `.searchable` de iOS (lupa, campo y botón para borrar). */
@Composable
internal fun SearchBarField(placeholder: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = MonAviTheme.colors
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(colors.tertiarySystemFill).padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.Search, null, tint = colors.secondaryLabel, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, style = MonAviTheme.type.body, color = colors.secondaryLabel, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MonAviTheme.type.body.copy(color = colors.label),
                cursorBrush = SolidColor(MonAviBrand.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(Icons.Filled.Cancel, "Borrar", tint = colors.secondaryLabel, modifier = Modifier.size(18.dp).iosClickable { onValueChange("") })
        }
    }
}

/** Contenido de hoja desplazable. */
internal fun Modifier.formScroll(): Modifier = composed { verticalScroll(rememberScrollState()) }

/** `Picker(...).pickerStyle(.segmented)`. */
@Composable
internal fun <T> SegmentedPicker(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val colors = MonAviTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(colors.tertiarySystemFill).padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(7.dp))
                    .background(if (isSelected) colors.secondarySystemGroupedBackground else androidx.compose.ui.graphics.Color.Transparent)
                    .iosClickable(onClick = { onSelect(option) })
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label(option), style = MonAviTheme.type.footnote.copy(fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium), color = colors.label)
            }
        }
    }
}

/** `DatePicker(title, selection:, displayedComponents: .date)` en una fila: la fecha en cápsula; al tocar, calendario. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun DatePickerRow(title: String, date: LocalDate, onChange: (LocalDate) -> Unit, minDate: LocalDate? = null, maxDate: LocalDate? = null) {
    val colors = MonAviTheme.colors
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = MonAviDimens.listRowMinHeight).padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MonAviTheme.type.body, color = colors.label, modifier = Modifier.weight(1f))
        Text(
            SpanishDates.format(date.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault(), "d MMM yyyy"),
            style = MonAviTheme.type.body,
            color = colors.label,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(colors.tertiarySystemFill).iosClickable { open = true }.padding(horizontal = 11.dp, vertical = 6.dp),
        )
    }
    if (open) {
        CalendarDialog(date, onDismiss = { open = false }, onPick = { onChange(it); open = false }, minDate = minDate, maxDate = maxDate)
    }
}

/** Calendario gráfico (`.datePickerStyle(.graphical)`) en un diálogo. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarDialog(date: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit, minDate: LocalDate? = null, maxDate: LocalDate? = null, confirmTitle: String = "Listo") {
    val utc = ZoneId.of("UTC")
    val state = androidx.compose.material3.rememberDatePickerState(
        initialSelectedDateMillis = date.atStartOfDay(utc).toInstant().toEpochMilli(),
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val d = java.time.Instant.ofEpochMilli(utcTimeMillis).atZone(utc).toLocalDate()
                return (minDate == null || !d.isBefore(minDate)) && (maxDate == null || !d.isAfter(maxDate))
            }
        },
    )
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(java.time.Instant.ofEpochMilli(it).atZone(utc).toLocalDate()) } ?: onDismiss()
            }) { Text(confirmTitle, color = MonAviBrand.primary) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancelar", color = MonAviBrand.primary) } },
    ) {
        androidx.compose.material3.DatePicker(state = state, title = null, headline = null, showModeToggle = false)
    }
}
