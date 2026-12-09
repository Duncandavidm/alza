package app.monavi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme

/**
 * Tarjeta de las pantallas de iOS: `RoundedRectangle(cornerRadius: 20, style: .continuous)
 * .fill(Color(.secondarySystemGroupedBackground))` sobre el fondo `systemGroupedBackground`.
 */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    shape: Shape = MonAviShapes.xxl,
    color: Color = MonAviTheme.colors.secondarySystemGroupedBackground,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(color)
            .padding(padding),
        content = content,
    )
}

/** Fondo de tarjeta como modificador (`.background(cardBackground)`). */
fun Modifier.monaviCard(color: Color, shape: Shape = MonAviShapes.xxl): Modifier = clip(shape).background(color)

/**
 * Emoji de la categoría en un círculo con su color (Features/Summary/CategoryIcon.swift):
 * relleno al 16 % y borde de 2 dp. El emoji mide el 48 % del círculo.
 */
@Composable
fun CategoryIcon(emoji: String, color: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier
            .size(size)
            .background(color.copy(alpha = 0.16f), CircleShape)
            .strokeBorder(color, 2.dp, CircleShape)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, fontSize = (size.value * 0.48f).sp)
    }
}

/** Encabezado chico de sección (texto gris `footnote`), para pantallas con ScrollView. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(top = 4.dp, bottom = 6.dp),
        color = MonAviTheme.colors.secondaryLabel,
        style = MonAviTheme.type.subheadline,
    )
}
