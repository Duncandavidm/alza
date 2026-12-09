package app.monavi.features.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.monavi.core.SpanishDates
import app.monavi.core.i18n.AppLanguage
import app.monavi.core.i18n.tr
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.ScaledText
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

// Piezas de SwiftUI que usan las pantallas de Premios, Cashback y Facturas y que no están en
// ui/components (ContentUnavailableView, confirmationDialog, botones .bordered grandes con
// icono, .refreshable y los formatos de fecha de `Locale.monavi`).

/**
 * `Date.formatted(date:time:locale: .monavi)` como lo escribe iOS: es_US en
 * español y en_US con la app en inglés ("Dec 9, 2026 at 3:04 PM").
 */
object RewardDates {
    private val english: Boolean get() = AppLanguage.current == AppLanguage.ENGLISH

    /** `.abbreviated` sin hora: "9 dic 2026" ("Dec 9, 2026"). */
    fun abbreviated(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
        SpanishDates.format(instant, zone, if (english) "MMM d, yyyy" else "d MMM yyyy")

    /** `.abbreviated` + `.shortened`: "9 dic 2026, 3:04 p.m." ("Dec 9, 2026 at 3:04 PM"). */
    fun abbreviatedTime(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
        "${abbreviated(instant, zone)}${if (english) " at " else ", "}${time(instant, zone)}"

    /** `.long` + `.shortened`: "9 de diciembre de 2026, 3:04 p.m." ("December 9, 2026 at 3:04 PM"). */
    fun longTime(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
        if (english) {
            "${SpanishDates.format(instant, zone, "MMMM d, yyyy")} at ${time(instant, zone)}"
        } else {
            "${SpanishDates.format(instant, zone, "d 'de' MMMM 'de' yyyy")}, ${time(instant, zone)}"
        }

    /** `.shortened`: "3:04 p.m." ("3:04 PM" en inglés). */
    fun time(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
        val local = instant.atZone(zone)
        val hour12 = (local.hour % 12).let { if (it == 0) 12 else it }
        val suffix = if (english) {
            if (local.hour < 12) "AM" else "PM"
        } else {
            if (local.hour < 12) "a.m." else "p.m."
        }
        return "%d:%02d %s".format(hour12, local.minute, suffix)
    }
}

/**
 * `ContentUnavailableView(title, systemImage:, description:)`: icono grande gris, título en
 * negrita y descripción centrada; `actions` debajo (p. ej. "Reintentar").
 */
@Composable
fun UnavailableView(
    title: String,
    icon: ImageVector,
    description: String?,
    modifier: Modifier = Modifier,
    actions: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val colors = MonAviTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colors.secondaryLabel, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(4.dp))
        Text(title, style = MonAviTheme.type.title2.weight(FontWeight.Bold), color = colors.label, textAlign = TextAlign.Center)
        if (description != null) {
            Text(description, style = MonAviTheme.type.subheadline, color = colors.secondaryLabel, textAlign = TextAlign.Center)
        }
        if (actions != null) {
            Spacer(Modifier.height(8.dp))
            actions()
        }
    }
}

/** `ProgressView("Cargando…")`: rueda gris con el texto debajo. */
@Composable
fun LoadingLabel(text: String?, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IosActivityIndicator()
        if (text != null) Text(text, style = MonAviTheme.type.body, color = MonAviTheme.colors.secondaryLabel)
    }
}

/**
 * Botón `.bordered` / `.borderedProminent` con `.controlSize(.large)` y `Label(texto, icono)`:
 * cápsula de 50 dp, texto subheadline semibold que se encoge hasta 0.75 (`minimumScaleFactor`).
 */
@Composable
fun RewardActionButton(
    text: String,
    icon: ImageVector?,
    prominent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 50.dp,
    tint: Color = MonAviBrand.primary,
    textStyle: androidx.compose.ui.text.TextStyle = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold),
) {
    val colors = MonAviTheme.colors
    val background = when {
        prominent -> if (enabled) tint else colors.tertiarySystemFill
        else -> if (enabled) tint.copy(alpha = 0.15f) else colors.tertiarySystemFill
    }
    val content = when {
        !enabled -> colors.tertiaryLabel
        prominent -> Color.White
        else -> tint
    }
    Row(
        modifier
            .height(height)
            .clip(MonAviShapes.capsule)
            .background(background)
            .iosClickable(enabled = enabled, pressedAlpha = 0.7f, onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
        }
        ScaledText(
            text,
            style = textStyle,
            color = content,
            minimumScaleFactor = 0.75f,
        )
    }
}

/** Tarjeta propia de iOS: fondo `secondarySystemGroupedBackground` con esquina continua. */
@Composable
fun RewardCardSurface(
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    padding: Dp = 16.dp,
    color: Color = MonAviTheme.colors.secondarySystemGroupedBackground,
    spacing: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedShape(radius))
            .background(color)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

/** Un botón de un `confirmationDialog`. */
data class DialogAction(val title: String, val destructive: Boolean = false, val onClick: () -> Unit)

/**
 * `.confirmationDialog(title, titleVisibility: .visible) { ... } message: { ... }` de iOS: hoja de
 * acciones abajo (título y mensaje en gris, las acciones en el tint) y "Cancelar" aparte.
 */
@Composable
fun ConfirmationDialog(
    title: String?,
    actions: List<DialogAction>,
    onDismiss: () -> Unit,
    message: String? = null,
    cancelTitle: String = tr("Cancelar"),
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        ConfirmationDialogContent(title, actions, onDismiss, message, cancelTitle)
    }
}

@Composable
fun ConfirmationDialogContent(
    title: String?,
    actions: List<DialogAction>,
    onDismiss: () -> Unit,
    message: String? = null,
    cancelTitle: String = tr("Cancelar"),
) {
    val colors = MonAviTheme.colors
    val shape = ContinuousRoundedShape(14.dp)
    Box(
        Modifier
            .fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.fillMaxWidth().clip(shape).background(colors.secondarySystemGroupedBackground)) {
                if (title != null || message != null) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (title != null) {
                            Text(title, style = MonAviTheme.type.footnote.weight(FontWeight.SemiBold), color = colors.secondaryLabel, textAlign = TextAlign.Center)
                        }
                        if (message != null) {
                            Text(message, style = MonAviTheme.type.footnote, color = colors.secondaryLabel, textAlign = TextAlign.Center)
                        }
                    }
                    HorizontalDivider(thickness = MonAviDimens.hairline, color = colors.separator)
                }
                actions.forEachIndexed { index, action ->
                    if (index > 0) HorizontalDivider(thickness = MonAviDimens.hairline, color = colors.separator)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .iosClickable(pressedAlpha = 0.5f) {
                                onDismiss()
                                action.onClick()
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            action.title,
                            style = MonAviTheme.type.title3,
                            color = if (action.destructive) colors.systemRed else MonAviBrand.primary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(shape)
                    .background(colors.secondarySystemGroupedBackground)
                    .iosClickable(pressedAlpha = 0.5f, onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text(cancelTitle, style = MonAviTheme.type.title3.weight(FontWeight.SemiBold), color = MonAviBrand.primary)
            }
        }
    }
}

/**
 * `.refreshable { }` de iOS: deslizar hacia abajo recarga. Usa el indicador de Material
 * (Android no tiene la rueda elástica de iOS).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Refreshable(onRefresh: suspend () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                try { onRefresh() } finally { refreshing = false }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        content()
    }
}

/** Encabezado de fila de la vitrina ("Comercios" · "Ver todos"). */
@Composable
fun MarketplaceHeader(title: String, actionTitle: String?, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MonAviTheme.type.headline.rounded().weight(FontWeight.Bold), color = MonAviTheme.colors.label, modifier = Modifier.weight(1f))
        if (actionTitle != null) {
            Text(
                actionTitle,
                style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold),
                color = MonAviBrand.primary,
                modifier = Modifier.iosClickable(pressedAlpha = 0.5f, onClick = onAction),
            )
        }
    }
}

/**
 * Pantalla empujada con título inline (`.navigationBarTitleDisplayMode(.inline)`) y un
 * `ScrollView { LazyVStack(spacing:) }` con 16 dp a los lados, sobre el fondo agrupado.
 */
@Composable
fun RewardsPage(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    trailing: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    onRefresh: (suspend () -> Unit)? = null,
    spacing: Dp = 20.dp,
    horizontalPadding: Dp = 16.dp,
    scroll: androidx.compose.foundation.ScrollState = androidx.compose.foundation.rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (onBack != null) androidx.activity.compose.BackHandler(onBack = onBack)
    Column(
        modifier
            .fillMaxSize()
            .background(MonAviTheme.colors.systemGroupedBackground)
            .statusBarsPadding(),
    ) {
        app.monavi.features.settings.SettingsNavBar(title, onBack, large = false, trailing = trailing)
        val body: @Composable () -> Unit = {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(horizontal = horizontalPadding, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(spacing),
                content = content,
            )
        }
        if (onRefresh != null) Refreshable(onRefresh, body) else body()
    }
}

/**
 * Pantallas empujadas encima de la actual (NavigationLink): la de abajo sigue compuesta, así
 * conserva su estado y su scroll al volver.
 */
@Composable
fun <T : Any> PushedScreen(route: T?, content: @Composable (T) -> Unit) {
    androidx.compose.animation.AnimatedContent(
        targetState = route,
        transitionSpec = {
            val spec = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(350)
            if (targetState != null) {
                androidx.compose.animation.slideInHorizontally(spec) { it } togetherWith androidx.compose.animation.ExitTransition.None
            } else {
                androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.slideOutHorizontally(spec) { it }
            }
        },
        label = "pushed",
    ) { current ->
        if (current != null) {
            Box(Modifier.fillMaxSize().background(MonAviTheme.colors.systemGroupedBackground)) { content(current) }
        }
    }
}

/** `UINotificationFeedbackGenerator().notificationOccurred(.error)`. */
fun android.view.View.errorHaptic() {
    val constant = if (android.os.Build.VERSION.SDK_INT >= 30) android.view.HapticFeedbackConstants.REJECT else android.view.HapticFeedbackConstants.LONG_PRESS
    performHapticFeedback(constant)
}

/** Capa de "Canjeando…" (`redeemingOverlay`): fondo oscuro y la rueda con texto en material. */
@Composable
fun BusyOverlay(text: String) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.15f))
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .clip(ContinuousRoundedShape(16.dp))
                .background(MonAviTheme.colors.secondarySystemGroupedBackground.copy(alpha = 0.96f))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IosActivityIndicator()
            Text(text, style = MonAviTheme.type.body, color = MonAviTheme.colors.secondaryLabel)
        }
    }
}

/** Chip de categoría / filtro en cápsula (`categoryChip`). */
@Composable
fun FilterChipPill(title: String, selected: Boolean, onClick: () -> Unit, icon: ImageVector? = null) {
    val colors = MonAviTheme.colors
    Row(
        Modifier
            .clip(MonAviShapes.capsule)
            .background(if (selected) MonAviBrand.primary else colors.secondarySystemGroupedBackground)
            .iosClickable(pressedAlpha = 0.7f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val content = if (selected) Color.White else colors.label
        if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
        Text(title, style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = content, maxLines = 1)
    }
}
