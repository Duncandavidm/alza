package app.monavi.features.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.monavi.core.MonAviCalendar
import app.monavi.core.MoneyFormat
import app.monavi.core.SpanishDates
import app.monavi.core.i18n.AppLanguage
import app.monavi.core.i18n.tr
import app.monavi.data.model.AccountType
import app.monavi.data.model.MovementType
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

// ---- Formatos (locale .monavi de iOS: español)

internal fun money(value: BigDecimal): String = MoneyFormat.appCurrency(value)

private val isEnglish: Boolean get() = AppLanguage.current == AppLanguage.ENGLISH

/** `.abbreviated` sin hora: "9 dic 2026" ("Dec 9, 2026" en inglés). */
internal fun abbreviatedDate(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
    SpanishDates.format(instant, zone, if (isEnglish) "MMM d, yyyy" else "d MMM yyyy")

/** `.long` sin hora: "9 de diciembre de 2026" ("December 9, 2026" en inglés). */
internal fun longDate(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
    SpanishDates.format(instant, zone, if (isEnglish) "MMMM d, yyyy" else "d 'de' MMMM 'de' yyyy")

/** `.shortened` solo hora: "3:45 p. m.". */
internal fun shortTime(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
    val time = instant.atZone(zone)
    val hour = time.hour % 12
    return "${if (hour == 0) 12 else hour}:${"%02d".format(time.minute)} ${if (isEnglish) (if (time.hour < 12) "AM" else "PM") else if (time.hour < 12) "a. m." else "p. m."}"
}

internal fun MonAviCalendar.todayStart(now: Instant = Instant.now()): Instant = startOfDay(now)

/** `tintColor` de iOS: verde si entra, rojo ladrillo si sale. */
internal val MovementType.tint: Color get() = if (isInflow) MonAviBrand.primary else MonAviBrand.alert

/** Equivalente Material del símbolo SF de cada tipo de cuenta (AccountIcon). */
internal fun accountIcon(type: AccountType): ImageVector = when (type) {
    AccountType.CHECKING -> Icons.Filled.AccountBalance
    AccountType.SAVINGS -> Icons.Filled.Payments
    AccountType.CREDIT_CARD -> Icons.Filled.CreditCard
    AccountType.INVESTMENT -> Icons.AutoMirrored.Filled.ShowChart
    AccountType.CASH -> Icons.Filled.MonetizationOn
    AccountType.LOAN -> Icons.Filled.Description
    AccountType.OTHER -> Icons.Filled.AccountBalanceWallet
}

/** Nombre con acentos de cada tipo (AccountType.displayName de iOS). */
internal val AccountType.label: String
    get() = when (this) {
        AccountType.CHECKING -> tr("Cuenta bancaria")
        AccountType.SAVINGS -> tr("Ahorro")
        AccountType.CREDIT_CARD -> tr("Tarjeta de crédito")
        AccountType.INVESTMENT -> tr("Inversión")
        AccountType.CASH -> tr("Efectivo")
        AccountType.LOAN -> tr("Préstamo")
        AccountType.OTHER -> tr("Otra")
    }

// ---- Piezas visuales compartidas

/** Tarjeta de aviso de Hoy: padding 12, radio 14, color de fondo con opacidad. */
@Composable
internal fun NoticeCard(
    background: Color,
    modifier: Modifier = Modifier,
    radius: Dp = 14.dp,
    trailingPadding: Dp = 0.dp,
    overlay: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxWidth().clip(ContinuousRoundedShape(radius)).background(background)) {
        Column(
            Modifier.fillMaxWidth().padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 12.dp + trailingPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
        if (overlay != null) Box(Modifier.align(Alignment.TopEnd), content = overlay)
    }
}

/** Emoji + título (subheadline semibold) + detalle (footnote, gris), como las filas de aviso de iOS. */
@Composable
internal fun NoticeHeader(emoji: String, title: String, message: String?, titleWeight: FontWeight = FontWeight.SemiBold, messageColor: Color? = null) {
    val colors = MonAviTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Text(emoji, style = MonAviTheme.type.body)
        Column(Modifier.weight(1f).padding(end = 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MonAviTheme.type.subheadline.weight(titleWeight), color = colors.label)
            if (message != null) Text(message, style = MonAviTheme.type.footnote, color = messageColor ?: colors.secondaryLabel)
        }
    }
}

enum class PillStyle { Prominent, Bordered, Borderless }

/** Botón con `.font(.footnote.weight(.semibold))` (prominente, bordeado o sin borde). */
@Composable
internal fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PillStyle = PillStyle.Prominent,
    tint: Color = MonAviBrand.primary,
    enabled: Boolean = true,
    textColor: Color? = null,
) {
    val colors = MonAviTheme.colors
    val bg = when (style) {
        PillStyle.Prominent -> if (enabled) tint else colors.tertiarySystemFill
        PillStyle.Bordered -> tint.copy(alpha = 0.15f)
        PillStyle.Borderless -> Color.Transparent
    }
    val fg = textColor ?: when (style) {
        PillStyle.Prominent -> if (enabled) Color.White else colors.tertiaryLabel
        else -> tint
    }
    Box(
        modifier
            .clip(MonAviShapes.capsule)
            .background(bg)
            .iosClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (style == PillStyle.Borderless) 0.dp else 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MonAviTheme.type.footnote.weight(FontWeight.SemiBold), color = fg, maxLines = 1)
    }
}

/** La X "Ocultar por ahora" / "Cerrar" de las tarjetas de Hoy (caption bold, gris, padding 10). */
@Composable
internal fun HideButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .iosClickable(onClick = onClick)
            .semantics { contentDescription = label }
            .padding(10.dp),
    ) {
        Icon(Icons.Filled.Close, null, tint = MonAviTheme.colors.secondaryLabel, modifier = Modifier.size(13.dp))
    }
}

/** X de 26 pt sobre círculo `tertiarySystemFill` (Tu ahorro, Crea tu primer presupuesto). */
@Composable
internal fun CircleHideButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(8.dp)
            .size(26.dp)
            .clip(CircleShape)
            .background(MonAviTheme.colors.tertiarySystemFill)
            .iosClickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Close, null, tint = MonAviTheme.colors.secondaryLabel, modifier = Modifier.size(12.dp))
    }
}

/** Botón de una alerta: `role` cancel (negrita) o destructive (rojo). */
data class DialogButton(val title: String, val cancel: Boolean = false, val destructive: Boolean = false, val onClick: () -> Unit)

/**
 * `.alert` de iOS con 1–2 botones en fila o 3+ apilados, y campo de texto opcional
 * (TextField dentro de la alerta).
 */
@Composable
internal fun DashboardAlert(
    title: String,
    message: String?,
    buttons: List<DialogButton>,
    onDismissRequest: () -> Unit,
    textField: Pair<String, (String) -> Unit>? = null,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Decimal,
) {
    Dialog(onDismissRequest = onDismissRequest) {
        AlertCard(title, message, buttons, textField, placeholder, keyboardType)
    }
}

@Composable
internal fun AlertCard(
    title: String,
    message: String?,
    buttons: List<DialogButton>,
    textField: Pair<String, (String) -> Unit>? = null,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Decimal,
) {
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
        if (textField != null) {
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(colors.tertiarySystemFill).padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (textField.first.isEmpty()) Text(placeholder, style = MonAviTheme.type.body, color = colors.tertiaryLabel, maxLines = 1)
                BasicTextField(
                    value = textField.first,
                    onValueChange = textField.second,
                    singleLine = true,
                    textStyle = MonAviTheme.type.body.copy(color = colors.label),
                    cursorBrush = SolidColor(MonAviBrand.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        val stacked = buttons.size > 2 || buttons.any { it.title.length > 14 }
        if (stacked) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                buttons.forEach { AlertCapsule(it, Modifier.fillMaxWidth()) }
            }
        } else {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                buttons.forEach { AlertCapsule(it, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun AlertCapsule(button: DialogButton, modifier: Modifier) {
    val colors = MonAviTheme.colors
    val prominent = false
    Box(
        modifier
            .height(48.dp)
            .clip(MonAviShapes.capsule)
            .background(if (prominent) MonAviBrand.primary else colors.tertiarySystemFill)
            .iosClickable(onClick = button.onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            button.title,
            style = MonAviTheme.type.body.weight(if (button.cancel) FontWeight.SemiBold else FontWeight.Medium),
            color = if (button.destructive) colors.systemRed else colors.label,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

/**
 * `.confirmationDialog` de iOS: hoja abajo con título, mensaje y acciones; "Cancelar"
 * va aparte.
 */
@Composable
internal fun ActionSheet(
    title: String?,
    message: String?,
    actions: List<DialogButton>,
    onDismissRequest: () -> Unit,
    cancelTitle: String = tr("Cancelar"),
) {
    val colors = MonAviTheme.colors
    Dialog(onDismissRequest = onDismissRequest, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().iosClickable(pressedAlpha = 1f, onClick = onDismissRequest), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp)
                    .iosClickable(pressedAlpha = 1f, onClick = {}),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.fillMaxWidth().clip(ContinuousRoundedShape(14.dp)).background(colors.secondarySystemGroupedBackground)) {
                    if (title != null || message != null) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (title != null) Text(title, style = MonAviTheme.type.footnote.weight(FontWeight.SemiBold), color = colors.secondaryLabel, textAlign = TextAlign.Center)
                            if (message != null) Text(message, style = MonAviTheme.type.footnote, color = colors.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
                    }
                    actions.forEachIndexed { i, action ->
                        if (i > 0) HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
                        Box(Modifier.fillMaxWidth().height(57.dp).iosClickable(onClick = action.onClick), contentAlignment = Alignment.Center) {
                            Text(action.title, style = MonAviTheme.type.title3.copy(fontSize = 20.sp), color = if (action.destructive) colors.systemRed else MonAviBrand.primary, textAlign = TextAlign.Center)
                        }
                    }
                }
                Box(
                    Modifier.fillMaxWidth().height(57.dp).clip(ContinuousRoundedShape(14.dp)).background(colors.secondarySystemGroupedBackground).iosClickable(onClick = onDismissRequest),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(cancelTitle, style = MonAviTheme.type.title3.weight(FontWeight.SemiBold), color = MonAviBrand.primary)
                }
            }
        }
    }
}

/**
 * Barra de hoja como `SheetNavBar`, pero el título se centra en el espacio que dejan los botones
 * y se corta con "…" si no cabe (lo que hace la barra de iOS con un botón de confirmar ancho).
 */
@Composable
internal fun FittedSheetNavBar(
    title: String,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
) {
    androidx.compose.ui.layout.Layout(
        content = {
            Box { leading() }
            Text(
                title,
                style = MonAviTheme.type.headline,
                color = MonAviTheme.colors.label,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Box { trailing() }
        },
        modifier = Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 16.dp),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val lead = measurables[0].measure(loose)
        val trail = measurables[2].measure(loose)
        val gap = 8.dp.roundToPx()
        val width = constraints.maxWidth
        val start = lead.width + gap
        val end = width - trail.width - gap
        val titlePlaceable = measurables[1].measure(loose.copy(maxWidth = (end - start).coerceAtLeast(0)))
        // Como UINavigationBar: centrado si cabe; si no, en el hueco entre los botones.
        val centered = (width - titlePlaceable.width) / 2
        val x = centered.coerceIn(start, (end - titlePlaceable.width).coerceAtLeast(start))
        val height = constraints.maxHeight
        layout(width, height) {
            lead.place(0, (height - lead.height) / 2)
            titlePlaceable.place(x, (height - titlePlaceable.height) / 2)
            trail.place(width - trail.width, (height - trail.height) / 2)
        }
    }
}
