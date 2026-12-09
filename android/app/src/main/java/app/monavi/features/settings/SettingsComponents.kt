package app.monavi.features.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.monavi.ui.components.GroupedSection
import app.monavi.ui.components.GroupedSectionScope
import app.monavi.ui.components.IosSwitch
import app.monavi.ui.components.LargeNavigationTitle
import app.monavi.ui.components.ListRow
import app.monavi.ui.components.iosClickable
import app.monavi.ui.components.iosShadow
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import app.monavi.core.i18n.tr

// Piezas de UIKit que usan las pantallas de Ajustes y no están (todavía) en ui/components.
// Se quedan aquí, privadas del módulo, para no tocar el sistema de diseño compartido.

/** Margen de inicio del texto en una fila con icono (16 + 22 + 14): ahí empieza el separador en iOS. */
internal val IconRowSeparatorInset = 52.dp

/** Separador entre filas; `icon` = la fila de arriba tiene icono (`Label`). */
@Composable
internal fun GroupedSectionScope.Sep(icon: Boolean = true) = RowSeparator(if (icon) IconRowSeparatorInset else 16.dp)

/**
 * Botón circular de la barra de navegación de iOS 26 (vidrio): atrás, "+", etc.
 */
@Composable
internal fun GlassCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MonAviTheme.colors.label,
    enabled: Boolean = true,
) {
    val colors = MonAviTheme.colors
    Box(
        modifier
            .size(44.dp)
            .iosShadow(Color.Black.copy(alpha = 0.08f), radius = 8.dp, y = 2.dp, shape = CircleShape)
            .clip(CircleShape)
            .background(colors.glassFill)
            .border(0.5.dp, colors.glassStroke, CircleShape)
            .iosClickable(enabled = enabled, onClick = onClick)
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) tint else colors.tertiaryLabel, modifier = Modifier.size(20.dp))
    }
}

/** Botón de texto en cápsula de vidrio (toolbar de una hoja en iOS 26: "Cancelar", "Guardar"). */
@Composable
internal fun GlassTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    prominent: Boolean = false,
) {
    val colors = MonAviTheme.colors
    val fill = when {
        prominent && enabled -> MonAviBrand.primary
        else -> colors.glassFill
    }
    val content = when {
        !enabled -> colors.tertiaryLabel
        prominent -> Color.White
        else -> colors.label
    }
    Box(
        modifier
            .height(44.dp)
            .widthIn(min = 44.dp)
            .iosShadow(Color.Black.copy(alpha = 0.08f), radius = 8.dp, y = 2.dp, shape = MonAviShapes.capsule)
            .clip(MonAviShapes.capsule)
            .background(fill)
            .border(0.5.dp, colors.glassStroke, MonAviShapes.capsule)
            .iosClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MonAviTheme.type.body.weight(if (prominent) FontWeight.SemiBold else FontWeight.Medium), color = content)
    }
}

/**
 * Barra de navegación: botón atrás (vidrio), título inline centrado y botones a la derecha.
 * En modo large el título inline aparece solo cuando el título grande ya se fue con el scroll
 * ([collapse] 0…1), con el fondo y la línea inferior de la barra, como `NavigationStack`.
 */
@Composable
internal fun SettingsNavBar(
    title: String,
    onBack: (() -> Unit)?,
    large: Boolean,
    trailing: @Composable RowScope.() -> Unit = {},
    collapse: Float = 1f,
) {
    val inlineAlpha = if (large) collapse else 1f
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(MonAviTheme.colors.systemGroupedBackground.copy(alpha = if (large) collapse else 1f))
                .height(navBarHeight(onBack, large))
                .padding(horizontal = MonAviDimens.screenPadding),
        ) {
            if (onBack != null) {
                GlassCircleButton(
                    Icons.AutoMirrored.Filled.ArrowBackIos,
                    contentDescription = tr("Atrás"),
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
            }
            if (inlineAlpha > 0f) {
                Text(
                    title,
                    style = MonAviTheme.type.headline,
                    color = MonAviTheme.colors.label.copy(alpha = MonAviTheme.colors.label.alpha * inlineAlpha),
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 56.dp)
                        .then(if (large) Modifier else Modifier.semantics { heading() }),
                )
            }
            Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp), content = trailing)
        }
        if (large && collapse > 0f) {
            HorizontalDivider(
                thickness = MonAviDimens.hairline,
                color = MonAviTheme.colors.separator.copy(alpha = MonAviTheme.colors.separator.alpha * collapse),
            )
        }
    }
}

/** Alto de la barra: 52 dp con botón atrás; 44 dp en la raíz (transparente hasta colapsar). */
private fun navBarHeight(onBack: (() -> Unit)?, large: Boolean): Dp =
    if (onBack == null && large) 44.dp else 52.dp

/**
 * Pantalla con `List(.insetGrouped)`: fondo agrupado, barra de navegación y secciones con
 * 20 dp entre sí (las secciones con encabezado suman el suyo). En modo large el título grande
 * se desplaza con la lista y la barra muestra el título inline al colapsar.
 */
@Composable
internal fun SettingsPage(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    large: Boolean = true,
    trailing: @Composable RowScope.() -> Unit = {},
    bottomPadding: Dp = 32.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (onBack != null) BackHandler(onBack = onBack)
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    // La raíz deja 8 dp sobre el título grande; con botón atrás, la barra de 52 dp.
    val topSpace = if (onBack == null) 8.dp else 52.dp
    val barHeight = navBarHeight(onBack, large)
    // El título grande mide ~53 dp (41 sp + 4/8 dp de margen): colapsa cuando pasa bajo la barra.
    val collapseStartPx = with(density) { (topSpace + 53.dp - barHeight).toPx() }.coerceAtLeast(0f)
    val collapseRangePx = with(density) { 12.dp.toPx() }
    val collapse by remember(collapseStartPx, collapseRangePx) {
        derivedStateOf { ((scroll.value - collapseStartPx) / collapseRangePx).coerceIn(0f, 1f) }
    }
    Box(
        modifier
            .fillMaxSize()
            .background(MonAviTheme.colors.systemGroupedBackground)
            .statusBarsPadding(),
    ) {
        if (large) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(top = topSpace, bottom = bottomPadding),
            ) {
                LargeNavigationTitle(title)
                Column(
                    Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(MonAviDimens.listSectionSpacing),
                    content = content,
                )
            }
            SettingsNavBar(title, onBack, large = true, trailing = trailing, collapse = collapse)
        } else {
            Column(Modifier.fillMaxSize()) {
                SettingsNavBar(title, onBack, large = false, trailing = trailing)
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scroll)
                        .padding(top = 12.dp, bottom = bottomPadding),
                    verticalArrangement = Arrangement.spacedBy(MonAviDimens.listSectionSpacing),
                    content = content,
                )
            }
        }
    }
}

/**
 * `Section { } header: { } footer: { }` con pie personalizado (color o vista propia).
 */
@Composable
internal fun SettingsSection(
    header: String? = null,
    footer: String? = null,
    footerColor: Color? = null,
    content: @Composable GroupedSectionScope.() -> Unit,
) {
    if (footerColor == null) {
        GroupedSection(header = header, footer = footer, content = content)
    } else {
        Column {
            GroupedSection(header = header, footer = null, content = content)
            if (footer != null) {
                Text(
                    footer,
                    style = MonAviTheme.type.footnote,
                    color = footerColor,
                    modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 7.dp),
                )
            }
        }
    }
}

/** `Toggle(title, isOn:)` dentro de una lista. */
@Composable
internal fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    titleStyleSmall: Boolean = false,
) {
    val colors = MonAviTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MonAviDimens.listRowMinHeight)
            .padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MonAviBrand.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
        }
        Text(
            title,
            style = if (titleStyleSmall) MonAviTheme.type.footnote else MonAviTheme.type.body,
            color = if (enabled) colors.label else colors.secondaryLabel,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        IosSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/** Texto suelto dentro de una fila de lista (`Text(...)` en una `Section`). */
@Composable
internal fun TextRow(
    text: String,
    color: Color = MonAviTheme.colors.label,
    small: Boolean = false,
    caption: Boolean = false,
    subheadline: Boolean = false,
) {
    val type = MonAviTheme.type
    Text(
        text,
        style = when {
            subheadline -> type.subheadline
            caption -> type.caption
            small -> type.footnote
            else -> type.body
        },
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MonAviDimens.listRowMinHeight)
            .padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 11.dp),
    )
}

/** Botón de una fila (`Button("...")` en una lista): texto con el tint, o rojo si es destructivo. */
@Composable
internal fun ButtonRow(
    title: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    centered: Boolean = false,
    bold: Boolean = false,
    loading: Boolean = false,
) {
    val colors = MonAviTheme.colors
    val tint = when {
        !enabled -> colors.tertiaryLabel
        destructive -> colors.systemRed
        else -> MonAviBrand.primary
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MonAviDimens.listRowMinHeight)
            .iosClickable(enabled = enabled && !loading, pressedAlpha = 0.5f, onClick = onClick)
            .padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered || loading) Arrangement.Center else Arrangement.Start,
    ) {
        if (loading) {
            app.monavi.ui.components.IosActivityIndicator()
            return@Row
        }
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
        }
        Text(
            title,
            style = MonAviTheme.type.body.weight(if (bold) FontWeight.SemiBold else FontWeight.Normal),
            color = tint,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        )
    }
}

/** `LabeledContent(title, value:)`. */
@Composable
internal fun LabeledRow(title: String, value: String, valueColor: Color? = null, valueBold: Boolean = false) {
    ListRow(
        title = title,
        trailing = {
            Text(
                value,
                style = MonAviTheme.type.body.weight(if (valueBold) FontWeight.SemiBold else FontWeight.Normal),
                color = valueColor ?: MonAviTheme.colors.secondaryLabel,
                maxLines = 1,
            )
        },
    )
}

/**
 * `Stepper` de UIKit: cápsula gris con "−" y "+" separados por una línea; el lado que llegó
 * al límite se ve apagado.
 */
@Composable
internal fun IosStepper(
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MonAviTheme.colors
    val canDec = value > range.first
    val canInc = value < range.last
    Row(
        modifier
            .height(32.dp)
            .width(94.dp)
            .clip(MonAviShapes.capsule)
            .background(colors.tertiarySystemFill),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.weight(1f).fillMaxHeight().iosClickable(enabled = canDec) { onValueChange(value - 1) }
                .semantics { contentDescription = tr("Disminuir") },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Remove, null, tint = if (canDec) colors.label else colors.tertiaryLabel, modifier = Modifier.size(20.dp))
        }
        Box(Modifier.width(1.dp).height(18.dp).background(colors.separator))
        Box(
            Modifier.weight(1f).fillMaxHeight().iosClickable(enabled = canInc) { onValueChange(value + 1) }
                .semantics { contentDescription = tr("Aumentar") },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Add, null, tint = if (canInc) colors.label else colors.tertiaryLabel, modifier = Modifier.size(20.dp))
        }
    }
}

/** Fila con un `Stepper` a la derecha (`Stepper("Avisar 3 días antes", value:in:)`). */
@Composable
internal fun StepperRow(
    title: String,
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    valueText: String? = null,
) {
    ListRow(
        title = title,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (valueText != null) {
                    Text(valueText, style = MonAviTheme.type.body, color = MonAviTheme.colors.secondaryLabel)
                    Spacer(Modifier.width(10.dp))
                }
                IosStepper(value, range, onValueChange)
            }
        },
    )
}

/**
 * `Picker` con estilo menú dentro de una lista: valor gris con ⌃⌄ a la derecha; al tocar abre
 * el menú de opciones (con ✓ en la elegida).
 */
@Composable
internal fun <T> MenuPickerRow(
    title: String,
    selected: T,
    options: List<T>,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = MonAviTheme.colors
    Box {
        ListRow(
            title = title,
            icon = icon,
            onClick = if (enabled) ({ expanded = true }) else null,
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label(selected), style = MonAviTheme.type.body, color = colors.secondaryLabel, maxLines = 1)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Filled.UnfoldMore, null, tint = colors.secondaryLabel, modifier = Modifier.size(16.dp))
                }
            },
        )
        Box(Modifier.align(Alignment.TopEnd)) {
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.heightIn(max = 420.dp),
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(label(option), style = MonAviTheme.type.body, color = colors.label) },
                        leadingIcon = {
                            if (option == selected) {
                                Icon(Icons.Filled.Check, null, tint = colors.label, modifier = Modifier.size(18.dp))
                            } else {
                                Spacer(Modifier.size(18.dp))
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

/** `Picker(.segmented)` de iOS 26: pista en cápsula y la opción elegida en una pastilla blanca. */
@Composable
internal fun <T> SegmentedControl(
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
            .height(36.dp)
            .clip(MonAviShapes.capsule)
            .background(colors.tertiarySystemFill)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(
                        if (isSelected) {
                            Modifier
                                .iosShadow(Color.Black.copy(alpha = 0.12f), radius = 4.dp, y = 2.dp, shape = MonAviShapes.capsule)
                                .clip(MonAviShapes.capsule)
                                .background(if (colors.isDark) colors.systemGray.copy(alpha = 0.6f) else Color.White)
                        } else {
                            Modifier
                        },
                    )
                    .iosClickable { onSelect(option) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option),
                    style = MonAviTheme.type.footnote.weight(if (isSelected) FontWeight.SemiBold else FontWeight.Medium),
                    color = colors.label,
                )
            }
        }
    }
}

/** Un botón de una alerta de iOS. */
internal data class AlertButton(val title: String, val bold: Boolean = false, val destructive: Boolean = false, val onClick: () -> Unit)

/**
 * `.alert(title, isPresented:) { buttons } message: { }` de iOS: tarjeta centrada de 270 dp,
 * título en negrita, mensaje chico y botones en cápsula (iOS 26).
 */
@Composable
internal fun IosAlert(
    title: String,
    message: String?,
    buttons: List<AlertButton>,
    onDismissRequest: () -> Unit,
) {
    Dialog(onDismissRequest = onDismissRequest) {
        IosAlertCard(title, message, buttons)
    }
}

@Composable
internal fun IosAlertCard(title: String, message: String?, buttons: List<AlertButton>) {
    val colors = MonAviTheme.colors
    Column(
        Modifier
            .width(300.dp)
            .clip(ContinuousRoundedShape(32.dp))
            .background(colors.secondarySystemGroupedBackground)
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MonAviTheme.type.headline, color = colors.label, textAlign = TextAlign.Center)
        if (!message.isNullOrEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(message, style = MonAviTheme.type.subheadline, color = colors.secondaryLabel, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            buttons.forEach { button ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(MonAviShapes.capsule)
                        .background(if (button.bold && !button.destructive) MonAviBrand.primary else colors.tertiarySystemFill)
                        .iosClickable(onClick = button.onClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        button.title,
                        style = MonAviTheme.type.body.weight(if (button.bold) FontWeight.SemiBold else FontWeight.Medium),
                        color = when {
                            button.destructive -> colors.systemRed
                            button.bold -> Color.White
                            else -> colors.label
                        },
                    )
                }
            }
        }
    }
}

/** Alerta de error estándar de la app: "Algo salió mal" + mensaje + OK. */
@Composable
internal fun ErrorAlert(message: String?, onDismiss: () -> Unit, title: String = tr("Algo salió mal")) {
    if (message != null) {
        IosAlert(title, message, listOf(AlertButton("OK", bold = true, onClick = onDismiss)), onDismiss)
    }
}

/**
 * `.sheet { NavigationStack { ... } }` de iOS: hoja a pantalla casi completa con la barra
 * propia de la hoja (Cancelar / título / Guardar).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IosSheet(
    onDismissRequest: () -> Unit,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { dismissible || it != androidx.compose.material3.SheetValue.Hidden })
    ModalBottomSheet(
        onDismissRequest = { if (dismissible) onDismissRequest() },
        sheetState = state,
        containerColor = MonAviTheme.colors.systemGroupedBackground,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp),
        dragHandle = null,
        contentWindowInsets = { androidx.compose.foundation.layout.WindowInsets(0) },
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.94f).navigationBarsPadding(), content = content)
    }
}

/** Barra de una hoja: botón a la izquierda, título inline al centro, botón a la derecha. */
@Composable
internal fun SheetNavBar(
    title: String,
    leading: (@Composable BoxScope.() -> Unit)? = null,
    trailing: (@Composable BoxScope.() -> Unit)? = null,
) {
    Box(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = MonAviDimens.screenPadding)) {
        leading?.let { Box(Modifier.align(Alignment.CenterStart), content = it) }
        Text(
            title,
            style = MonAviTheme.type.headline,
            color = MonAviTheme.colors.label,
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp).semantics { heading() },
        )
        trailing?.let { Box(Modifier.align(Alignment.CenterEnd), content = it) }
    }
}

/**
 * Pantalla "Próximamente" para destinos que todavía no existen en Android (otras carpetas de
 * iOS que porta otro grupo, o funciones que llegan en la etapa 3).
 */
@Composable
fun ComingSoonScreen(title: String, onBack: (() -> Unit)?, icon: ImageVector = Icons.Filled.Add, inline: Boolean = false) {
    SettingsPage(title = title, onBack = onBack, large = !inline) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = MonAviDimens.screenPadding)
                .clip(MonAviShapes.xxl)
                .background(MonAviTheme.colors.secondarySystemGroupedBackground)
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(64.dp).background(MonAviBrand.primary.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MonAviBrand.primary, modifier = Modifier.size(32.dp))
            }
            Text(
                tr("Próximamente"),
                style = MonAviTheme.type.title3.rounded().weight(FontWeight.Bold),
                color = MonAviTheme.colors.label,
            )
        }
    }
}

/** Línea divisoria fina (para separar bloques dentro de una tarjeta propia). */
@Composable
internal fun Hairline(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier, thickness = MonAviDimens.hairline, color = MonAviTheme.colors.separator)
}

/**
 * Lo que abre el `DatePicker(displayedComponents: .hourAndMinute)` compacto al tocarlo: en Android,
 * el selector de hora del sistema (Material 3) con los colores de la app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DailyLogTimePickerDialog(minutes: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val state = androidx.compose.material3.rememberTimePickerState(
        initialHour = minutes / 60,
        initialMinute = minutes % 60,
        is24Hour = false,
    )
    val colors = MonAviTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .clip(ContinuousRoundedShape(28.dp))
                .background(colors.secondarySystemGroupedBackground)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(tr("Hora del recordatorio"), style = MonAviTheme.type.headline, color = colors.label)
            Spacer(Modifier.height(16.dp))
            androidx.compose.material3.TimePicker(
                state = state,
                colors = androidx.compose.material3.TimePickerDefaults.colors(
                    clockDialSelectedContentColor = Color.White,
                    selectorColor = MonAviBrand.primary,
                    timeSelectorSelectedContainerColor = MonAviBrand.primary.copy(alpha = 0.18f),
                    timeSelectorSelectedContentColor = MonAviBrand.primaryDark,
                    periodSelectorSelectedContainerColor = MonAviBrand.primary.copy(alpha = 0.18f),
                    periodSelectorSelectedContentColor = MonAviBrand.primaryDark,
                ),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassTextButton(tr("Cancelar"), onDismiss, Modifier.weight(1f))
                GlassTextButton("OK", { onConfirm(state.hour * 60 + state.minute) }, Modifier.weight(1f), prominent = true)
            }
        }
    }
}
