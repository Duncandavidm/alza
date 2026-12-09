package app.monavi.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.i18n.tr
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.IosMotion
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.monospacedDigit
import app.monavi.ui.theme.weight

/** Campo de texto sin decoración (el `TextField` de iOS dentro de una lista o un fondo propio). */
@Composable
fun IosTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
) {
    val colors = MonAviTheme.colors
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) Text(placeholder, style = MonAviTheme.type.body, color = colors.tertiaryLabel, maxLines = 1)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = MonAviTheme.type.body.copy(color = colors.label),
            cursorBrush = SolidColor(MonAviBrand.primary),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Campo de monto con el "$" siempre visible a la izquierda (OnboardingFields.swift `AmountField`). */
@Composable
fun AmountField(
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$", style = MonAviTheme.type.body.weight(FontWeight.SemiBold), color = MonAviTheme.colors.secondaryLabel)
        IosTextField(value, onValueChange, placeholder, Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
    }
}

/** Igual pero con "%" a la derecha, para tasas (`PercentField`). */
@Composable
fun PercentField(
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IosTextField(value, onValueChange, placeholder, Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
        Text("%", style = MonAviTheme.type.body.weight(FontWeight.SemiBold), color = MonAviTheme.colors.secondaryLabel)
    }
}

/**
 * `.onboardingInput()` de iOS: fondo `tertiarySystemFill`, esquinas de 12 y borde teal al 18 %.
 */
@Composable
fun Modifier.onboardingInput(): Modifier {
    val shape = MonAviShapes.md
    return this
        .clip(shape)
        .background(MonAviTheme.colors.tertiarySystemFill)
        .border(1.dp, MonAviBrand.primary.copy(alpha = 0.18f), shape)
        .padding(horizontal = 12.dp, vertical = 10.dp)
}

/** Etiqueta chica arriba de un campo (`LabeledField`). */
@Composable
fun LabeledField(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MonAviTheme.type.caption, color = MonAviTheme.colors.secondaryLabel)
        content()
    }
}

/**
 * La cajita "Día 15" que abre y cierra la rueda del día del mes (`DayChip` de iOS).
 * La rueda en sí la pone la pantalla (en Android, un selector de números).
 */
@Composable
fun DayChip(
    text: String,
    isPlaceholder: Boolean,
    isExpanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = if (isPlaceholder) MonAviTheme.colors.secondaryLabel else MonAviBrand.primaryDark
    Row(
        modifier
            .clip(MonAviShapes.capsule)
            .background(MonAviBrand.primary.copy(alpha = if (isExpanded) 0.18f else 0.1f))
            .iosClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MonAviTheme.type.body.weight(FontWeight.SemiBold).monospacedDigit(), color = color)
        Icon(
            if (isExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.UnfoldMore,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
    }
}

/** Un tipo de movimiento para el selector (emoji, nombre y color propio). */
@Immutable
data class MovementTypeOption(
    val id: String,
    val emoji: String,
    val displayName: String,
    val tint: Color,
)

/**
 * Selector de tipo de movimiento (Features/Dashboard/MovementTypePicker.swift):
 * - `compact` con hasta 3 tipos: control segmentado de ancho completo;
 * - `compact` con más: fila deslizable de cápsulas;
 * - si no: cuadrícula de tarjetas (mínimo 104 dp por columna).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovementTypePicker(
    types: List<MovementTypeOption>,
    selectedId: String,
    onSelect: (MovementTypeOption) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    when {
        compact && types.size <= 3 -> Row(
            modifier
                .fillMaxWidth()
                .clip(MonAviShapes.capsule)
                .background(colors.secondarySystemBackground)
                .padding(4.dp)
                .animateContentSize(IosMotion.snappy(0.25f)),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            types.forEach { option ->
                val isSelected = option.id == selectedId
                Row(
                    Modifier
                        .weight(1f)
                        .then(
                            if (isSelected) {
                                Modifier
                                    .iosShadow(Color.Black.copy(alpha = 0.08f), radius = 4.dp, y = 2.dp, shape = MonAviShapes.capsule)
                                    .clip(MonAviShapes.capsule)
                                    .background(colors.systemBackground)
                                    .strokeBorder(option.tint.copy(alpha = 0.6f), 1.5.dp, MonAviShapes.capsule)
                            } else {
                                Modifier.clip(MonAviShapes.capsule)
                            },
                        )
                        .iosClickable(role = Role.Tab) { onSelect(option) }
                        .semantics { selected = isSelected }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(option.emoji, fontSize = 17.sp)
                    ScaledText(
                        option.displayName,
                        style = type.subheadline.weight(if (isSelected) FontWeight.SemiBold else FontWeight.Medium),
                        color = if (isSelected) option.tint else colors.label,
                        minimumScaleFactor = 0.8f,
                    )
                }
            }
        }

        compact -> Row(
            modifier.horizontalScroll(rememberScrollState()).padding(1.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            types.forEach { option ->
                val isSelected = option.id == selectedId
                Row(
                    Modifier
                        .clip(MonAviShapes.capsule)
                        .background(if (isSelected) option.tint.copy(alpha = 0.18f) else colors.secondarySystemBackground)
                        .strokeBorder(if (isSelected) option.tint else Color.Transparent, 1.5.dp, MonAviShapes.capsule)
                        .iosClickable(role = Role.Tab) { onSelect(option) }
                        .semantics { selected = isSelected }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(option.emoji, fontSize = 16.sp)
                    Text(
                        option.displayName,
                        style = type.footnote.weight(if (isSelected) FontWeight.SemiBold else FontWeight.Medium),
                        color = if (isSelected) option.tint else colors.label,
                        maxLines = 1,
                    )
                }
            }
        }

        // LazyVGrid(columns: [GridItem(.adaptive(minimum: 104), spacing: 10)]): columnas
        // fijas de igual ancho; la última fila no se estira.
        else -> BoxWithConstraints(modifier.fillMaxWidth()) {
            val spacing = 10.dp
            val columns = ((maxWidth + spacing) / (104.dp + spacing)).toInt().coerceAtLeast(1)
            Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
                types.chunked(columns).forEach { rowTypes ->
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                        rowTypes.forEach { option ->
                            val isSelected = option.id == selectedId
                            val shape = ContinuousRoundedShape(12.dp)
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clip(shape)
                                    .background(if (isSelected) option.tint.copy(alpha = 0.18f) else colors.secondarySystemBackground)
                                    .strokeBorder(if (isSelected) option.tint else Color.Transparent, 1.5.dp, shape)
                                    .iosClickable(role = Role.Tab) { onSelect(option) }
                                    .semantics { selected = isSelected }
                                    .padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(option.emoji, fontSize = 26.sp)
                                ScaledText(option.displayName, style = type.caption2, color = colors.label, minimumScaleFactor = 0.8f)
                            }
                        }
                        repeat(columns - rowTypes.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** "Se desbloquean con tu plan Pro" (TrialUnlockViews.swift `TrialLockedBanner`). */
@Composable
fun TrialLockedBanner(detail: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MonAviShapes.lg)
            .background(MonAviBrand.primary.copy(alpha = 0.08f))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.size(32.dp).background(MonAviBrand.primary.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = MonAviBrand.primary, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(tr("Se desbloquean con tu plan Pro"), style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = MonAviTheme.colors.label)
            Text(detail, style = MonAviTheme.type.footnote, color = MonAviTheme.colors.secondaryLabel)
        }
    }
}

/** Textos del banner, iguales a iOS (`TrialUnlockText.bannerDetail`). */
object TrialUnlockText {
    /** @param endDayText p. ej. "12 de enero" (`.day().month(.wide)`), o null si no se sabe. */
    fun bannerDetail(endDayText: String?): String = if (endDayText != null) {
        tr("Durante la prueba gratis puedes verlos. El %@ empieza tu plan y se activan solos.", endDayText)
    } else {
        tr("Durante la prueba gratis puedes verlos. Cuando empiece tu plan se activan solos.")
    }
}

/**
 * `.trialLocked(locked)`: en gris (`.grayscale(1)`), a media opacidad y sin poder tocarse
 * durante la prueba gratis.
 */
fun Modifier.trialLocked(locked: Boolean): Modifier = if (!locked) this else this
    .drawWithCache {
        val paint = Paint().apply {
            colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
            alpha = 0.5f
        }
        onDrawWithContent {
            drawIntoCanvas { canvas ->
                canvas.saveLayer(Rect(Offset.Zero, size), paint)
                drawContent()
                canvas.restore()
            }
        }
    }
    .semantics { stateDescription = tr("Se desbloquea con tu plan Pro") }
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
    }
