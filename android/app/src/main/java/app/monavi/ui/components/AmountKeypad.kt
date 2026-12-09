package app.monavi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.monavi.core.i18n.tr
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight

/** Teclas del teclado de monto. */
sealed interface AmountKey {
    data class Digit(val value: Int) : AmountKey
    data object Dot : AmountKey
    data object Delete : AmountKey
}

/**
 * Reglas del teclado (AmountKeypad.swift `applying`): un solo punto, máximo 2 decimales,
 * sin ceros a la izquierda, máximo 9 enteros.
 */
object AmountKeypadRules {
    fun applying(key: AmountKey, text: String): String = when (key) {
        AmountKey.Delete -> text.dropLast(1)
        AmountKey.Dot -> when {
            text.contains('.') -> text
            text.isEmpty() -> "0."
            else -> "$text."
        }
        is AmountKey.Digit -> {
            val digit = key.value.toString()
            val dot = text.indexOf('.')
            when {
                dot >= 0 -> if (text.length - dot - 1 >= 2) text else text + digit
                text == "0" -> digit
                text.length >= 9 -> text
                else -> text + digit
            }
        }
    }
}

private val keypadRows: List<List<AmountKey>> = listOf(
    listOf(AmountKey.Digit(1), AmountKey.Digit(2), AmountKey.Digit(3)),
    listOf(AmountKey.Digit(4), AmountKey.Digit(5), AmountKey.Digit(6)),
    listOf(AmountKey.Digit(7), AmountKey.Digit(8), AmountKey.Digit(9)),
    listOf(AmountKey.Dot, AmountKey.Digit(0), AmountKey.Delete),
)

/**
 * Teclado numérico propio para el monto (Features/Dashboard/AmountKeypad.swift): siempre
 * visible, con la tecla ± para cambiar entre gasto e ingreso. Tic háptico en cada cambio.
 */
@Composable
fun AmountKeypad(
    text: String,
    onTextChange: (String) -> Unit,
    isInflow: Boolean,
    onToggleSign: () -> Unit,
    modifier: Modifier = Modifier,
    keyHeight: Dp = 44.dp,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val feedback = rememberCelebrationFeedback()
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(text) {
        if (first[0]) first[0] = false else feedback.selection()
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier
                .clip(MonAviShapes.capsule)
                .background(colors.tertiarySystemFill)
                .iosClickable(onClickLabel = if (isInflow) tr("Cambiar a gasto") else tr("Cambiar a ingreso"), onClick = onToggleSign)
                .semantics { contentDescription = if (isInflow) tr("Cambiar a gasto") else tr("Cambiar a ingreso") }
                .padding(horizontal = 16.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val style = type.subheadline.weight(FontWeight.SemiBold)
            Text("±", style = style, color = colors.label)
            Text(if (isInflow) tr("Ingreso") else tr("Gasto"), style = style, color = colors.label)
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            keypadRows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { key ->
                        val filled = key is AmountKey.Digit
                        val label = when (key) {
                            is AmountKey.Digit -> key.value.toString()
                            AmountKey.Dot -> tr("Punto decimal")
                            AmountKey.Delete -> tr("Borrar")
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .height(keyHeight)
                                .clip(MonAviShapes.md)
                                .background(if (filled) colors.secondarySystemBackground else Color.Transparent)
                                .iosClickable(pressedAlpha = 0.4f) { onTextChange(AmountKeypadRules.applying(key, text)) }
                                .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center,
                        ) {
                            val keyStyle = type.title2.weight(FontWeight.Medium)
                            when (key) {
                                is AmountKey.Digit -> Text(key.value.toString(), style = keyStyle, color = colors.label)
                                AmountKey.Dot -> Text(".", style = keyStyle, color = colors.label)
                                AmountKey.Delete -> Icon(
                                    Icons.AutoMirrored.Outlined.Backspace,
                                    contentDescription = null,
                                    tint = colors.label,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
