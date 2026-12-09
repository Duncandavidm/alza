package app.monavi.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.isSpecified

/**
 * Texto de una línea que se encoge hasta [minimumScaleFactor] antes de cortarse:
 * equivalente de SwiftUI `.lineLimit(1).minimumScaleFactor(x)`.
 */
@Composable
fun ScaledText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    minimumScaleFactor: Float = 0.8f,
    textAlign: TextAlign? = null,
) {
    var scale by remember(text, style) { mutableFloatStateOf(1f) }
    var ready by remember(text, style) { mutableStateOf(false) }
    val scaled = if (scale == 1f) style else style.copy(
        fontSize = style.fontSize * scale,
        lineHeight = if (style.lineHeight.isSpecified) style.lineHeight * scale else style.lineHeight,
        letterSpacing = if (style.letterSpacing.isSpecified) style.letterSpacing * scale else style.letterSpacing,
    )
    Text(
        text,
        style = scaled,
        color = color,
        maxLines = 1,
        softWrap = false,
        textAlign = textAlign,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        onTextLayout = { layout ->
            if (layout.didOverflowWidth && scale > minimumScaleFactor) {
                scale = (scale - 0.04f).coerceAtLeast(minimumScaleFactor)
            } else {
                ready = true
            }
        },
    )
}
