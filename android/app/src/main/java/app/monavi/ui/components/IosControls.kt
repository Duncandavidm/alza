package app.monavi.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.monavi.core.i18n.tr
import app.monavi.ui.theme.IosMotion
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.weight
import kotlin.math.cos
import kotlin.math.sin

/**
 * `ProgressView()` circular de iOS: las 8 rayitas que giran a saltos (no el anillo de Material).
 * `size` 20 dp = tamaño normal; 16 dp ≈ `.controlSize(.small)`.
 */
@Composable
fun IosActivityIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    color: Color = MonAviTheme.colors.secondaryLabel,
) {
    val transition = rememberInfiniteTransition(label = "spinner")
    val step by transition.animateFloat(
        initialValue = 0f,
        targetValue = 8f,
        animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing)),
        label = "spinnerStep",
    )
    val head = step.toInt() % 8
    Canvas(modifier.size(size).semantics { contentDescription = tr("Cargando") }) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val outer = this.size.minDimension / 2f
        val inner = outer * 0.48f
        val stroke = this.size.minDimension * 0.095f
        for (i in 0 until 8) {
            val angle = Math.toRadians((i * 45.0) - 90.0)
            val age = (head - i + 8) % 8
            val alpha = 1f - age * (0.85f / 8f)
            drawLine(
                color = color.copy(alpha = color.alpha * alpha),
                start = Offset(center.x + inner * cos(angle).toFloat(), center.y + inner * sin(angle).toFloat()),
                end = Offset(center.x + (outer - stroke / 2) * cos(angle).toFloat(), center.y + (outer - stroke / 2) * sin(angle).toFloat()),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** `ProgressView(value:)` lineal de iOS: pastilla de 4 dp, pista gris y relleno con el tint. */
@Composable
fun IosProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    tint: Color = MonAviBrand.primary,
    track: Color = MonAviTheme.colors.systemFill,
    height: Dp = 4.dp,
) {
    val value = progress.coerceIn(0f, 1f)
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = this.size.height / 2f
        drawRoundRect(track, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
        if (value > 0f) {
            drawRoundRect(
                tint,
                size = this.size.copy(width = maxOf(this.size.height, this.size.width * value)),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
            )
        }
    }
}

/**
 * `Toggle` de iOS: 51x31 con perilla blanca. Usa el tint de la app (la TabView de iOS
 * aplica `.tint(MonAviBrand.primary)` a todas las pestañas).
 */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MonAviBrand.primary,
) {
    val colors = MonAviTheme.colors
    val position by animateFloatAsState(if (checked) 1f else 0f, IosMotion.spring(0.35f, 0.8f), label = "switch")
    val track by animateColorAsState(if (checked) tint else colors.secondarySystemFill, label = "track")
    Box(
        modifier
            .size(51.dp, 31.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
            .clip(MonAviShapes.capsule)
            .background(track)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = onCheckedChange,
            ),
    ) {
        Box(
            Modifier
                .offset(x = 2.dp + 20.dp * position, y = 2.dp)
                .size(27.dp)
                .iosShadow(Color.Black.copy(alpha = 0.15f), radius = 4.dp, y = 2.dp, shape = CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}

enum class MonAviButtonStyle {
    /** `.borderedProminent`: relleno del tint, texto blanco. */
    Prominent,

    /** `.bordered`: relleno del tint al 15 %, texto del tint. */
    Bordered,

    /** Botón de texto (borderless). */
    Borderless,
}

enum class MonAviButtonSize { Small, Regular, Large }

/**
 * Botón de iOS (`.borderedProminent` / `.bordered` / borderless) con su `.controlSize`.
 * Con el SDK de iOS 26 (Xcode 26.6) estos botones son cápsulas.
 */
@Composable
fun MonAviButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: MonAviButtonStyle = MonAviButtonStyle.Prominent,
    size: MonAviButtonSize = MonAviButtonSize.Regular,
    tint: Color = MonAviBrand.primary,
    enabled: Boolean = true,
    fillMaxWidth: Boolean = false,
    leadingIcon: ImageVector? = null,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val textStyle: TextStyle = when (size) {
        MonAviButtonSize.Small -> type.subheadline.weight(FontWeight.SemiBold)
        MonAviButtonSize.Regular -> type.body.weight(FontWeight.SemiBold)
        MonAviButtonSize.Large -> type.body.weight(FontWeight.SemiBold)
    }
    val padding = when (size) {
        MonAviButtonSize.Small -> PaddingValues(horizontal = 10.dp, vertical = 5.dp)
        MonAviButtonSize.Regular -> PaddingValues(horizontal = 14.dp, vertical = 8.dp)
        MonAviButtonSize.Large -> PaddingValues(horizontal = 20.dp, vertical = 14.dp)
    }
    val background = when (style) {
        MonAviButtonStyle.Prominent -> if (enabled) tint else colors.tertiarySystemFill
        MonAviButtonStyle.Bordered -> if (enabled) tint.copy(alpha = 0.15f) else colors.tertiarySystemFill
        MonAviButtonStyle.Borderless -> Color.Transparent
    }
    val content = when (style) {
        MonAviButtonStyle.Prominent -> if (enabled) Color.White else colors.tertiaryLabel
        else -> if (enabled) tint else colors.tertiaryLabel
    }
    Row(
        modifier
            .then(if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
            .clip(MonAviShapes.capsule)
            .background(background)
            .iosClickable(enabled = enabled, pressedAlpha = 0.7f, onClick = onClick)
            .padding(padding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = textStyle, color = content, textAlign = TextAlign.Center)
    }
}

/**
 * Título grande de `NavigationStack` (`.navigationTitle("Hoy")`, modo large): 34 pt bold,
 * alineado a la izquierda con el margen de 16 dp. `trailing` = botones de la barra.
 */
@Composable
fun LargeNavigationTitle(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = MonAviDimens.screenPadding, end = MonAviDimens.screenPadding, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            title,
            style = MonAviTheme.type.largeTitle.bold(),
            color = MonAviTheme.colors.label,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        trailing()
    }
}

/** Título "inline" de la barra de navegación (`.navigationBarTitleDisplayMode(.inline)`): 17 pt semibold, centrado. */
@Composable
fun InlineNavigationTitle(title: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) {
        Text(title, style = MonAviTheme.type.headline, color = MonAviTheme.colors.label, modifier = Modifier.semantics { heading() })
    }
}

/**
 * Sección de `List` con estilo `.insetGrouped`: encabezado en mayúsculas (footnote, gris),
 * tarjeta con las filas separadas por líneas finas y pie opcional.
 */
@Composable
fun GroupedSection(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    content: @Composable GroupedSectionScope.() -> Unit,
) {
    val colors = MonAviTheme.colors
    Column(modifier.fillMaxWidth().padding(horizontal = MonAviDimens.screenPadding)) {
        if (header != null) {
            Text(
                header.uppercase(),
                style = MonAviTheme.type.footnote,
                color = colors.secondaryLabel,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 7.dp),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(MonAviShapes.sm)
                .background(colors.secondarySystemGroupedBackground),
        ) {
            GroupedSectionScope(this).content()
        }
        if (footer != null) {
            Text(
                footer,
                style = MonAviTheme.type.footnote,
                color = colors.secondaryLabel,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp),
            )
        }
    }
}

class GroupedSectionScope internal constructor(private val column: ColumnScope) : ColumnScope by column {
    /** Separador entre filas (con sangría a la izquierda, como iOS). */
    @Composable
    fun RowSeparator(inset: Dp = 16.dp) {
        HorizontalDivider(
            modifier = Modifier.padding(start = inset),
            thickness = MonAviDimens.hairline,
            color = MonAviTheme.colors.separator,
        )
    }
}

/**
 * Fila de lista de iOS: icono con el tint (como `Label(_, systemImage:)`), texto, valor a la
 * derecha y chevron si navega (`NavigationLink`).
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = MonAviBrand.primary,
    subtitle: String? = null,
    value: String? = null,
    showsChevron: Boolean = false,
    titleColor: Color = MonAviTheme.colors.label,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = MonAviDimens.listRowMinHeight)
            .then(if (onClick != null) Modifier.iosClickable(pressedAlpha = 0.5f, onClick = onClick) else Modifier)
            .padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = type.body, color = titleColor)
            if (subtitle != null) Text(subtitle, style = type.footnote, color = colors.secondaryLabel)
        }
        if (value != null) {
            Text(value, style = type.body, color = colors.secondaryLabel, modifier = Modifier.padding(start = 8.dp))
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
        if (showsChevron) {
            Spacer(Modifier.width(6.dp))
            CompositionLocalProvider(LocalContentColor provides colors.tertiaryLabel) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.tertiaryLabel,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
