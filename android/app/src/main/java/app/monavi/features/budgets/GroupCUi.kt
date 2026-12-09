package app.monavi.features.budgets

import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.monavi.core.CategoryDisplay
import app.monavi.core.KeyValueStore
import app.monavi.core.MoneyFormat
import app.monavi.core.i18n.tr
import app.monavi.data.model.Bill
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.RecurringTransaction
import app.monavi.data.model.TransactionCategory
import app.monavi.system.widgets.MonAviWidgets
import app.monavi.features.settings.GlassCircleButton
import app.monavi.features.settings.GlassTextButton
import app.monavi.ui.components.LargeNavigationTitle
import app.monavi.ui.components.iosClickable
import app.monavi.ui.components.iosShadow
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.weight
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

// Piezas compartidas por las pantallas del grupo C (Resumen, Presupuestos, Recurrentes,
// Cuentas por pagar). Internas del módulo: no tocan ui/components.

// ---------------------------------------------------------------------------------------------
// Ganchos de plataforma (Apple -> Android)
// ---------------------------------------------------------------------------------------------

/**
 * `WidgetCenter.shared.reloadAllTimelines()` + `BudgetWidgetSnapshot.save()` de iOS: el widget de
 * Presupuestos (Glance, app.monavi.system.widgets).
 */
object WidgetRefresher {
    fun refresh(progresses: List<BudgetProgress>) = MonAviWidgets.publishBudgets(progresses)
}

/**
 * Lo que iOS hace con `NotificationManager` desde estas pantallas (avisos locales).
 * `ReminderSystem.install` (system/reminders) pone la implementación real; por defecto (pruebas,
 * vistas previas) no programa nada.
 */
interface GroupCReminders {
    fun scheduleRecurringReminders(items: List<RecurringTransaction>) = Unit
    fun scheduleBillReminders(bills: List<Bill>) = Unit
    fun scheduleSuggestedRecurring(suggestions: List<app.monavi.core.recurring.RecurringDetector.Suggestion>) = Unit
    fun sendSurplusAdvice(message: String) = Unit

    companion object {
        /** El que usan las pantallas; lo reemplaza `ReminderSystem.install`. */
        @Volatile var current: GroupCReminders = object : GroupCReminders {}
    }
}

// ---------------------------------------------------------------------------------------------
// UserDefaults / @AppStorage -> SharedPreferences "monavi"
// ---------------------------------------------------------------------------------------------

/**
 * `KeyValueStore` sobre las SharedPreferences `"monavi"` (las mismas claves que `UserDefaults`
 * de iOS). Lee cualquier tipo guardado como texto, para convivir con Ajustes y Seguridad.
 */
class PrefsKeyValueStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun getString(key: String): String? = prefs.all[key]?.toString()
    override fun putString(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }
    override fun getBoolean(key: String): Boolean? = when (val v = prefs.all[key]) {
        is Boolean -> v
        null -> null
        else -> v.toString() == "true"
    }
    override fun putBoolean(key: String, value: Boolean?) {
        prefs.edit().apply { if (value == null) remove(key) else putBoolean(key, value) }.apply()
    }
    override fun keys(): Set<String> = prefs.all.keys

    companion object {
        const val FILE = "monavi"
        fun of(context: Context): PrefsKeyValueStore =
            PrefsKeyValueStore(context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE))
    }
}

@Composable
internal fun rememberMonAviPrefs(): KeyValueStore {
    val context = LocalContext.current
    return remember(context) { PrefsKeyValueStore.of(context) }
}

// ---------------------------------------------------------------------------------------------
// Formatos y colores
// ---------------------------------------------------------------------------------------------

/** `value.formatted(.appCurrency)`. */
internal fun appMoney(value: BigDecimal): String = MoneyFormat.appCurrency(value)

/** `CategoryDisplay.color(for:)`: la fija con su color, una propia con el teal de marca, si no null. */
internal fun categoryColor(raw: String?): Color? {
    TransactionCategory.fromRaw(raw ?: "")?.let { return Color(it.argb) }
    return if (CategoryDisplay.isCustom(raw)) MonAviBrand.primary else null
}

/** `NSDecimalNumber(decimal:).stringValue`: "150", "37.5". */
internal fun plainAmountText(value: BigDecimal): String =
    if (value.signum() == 0) "0" else value.stripTrailingZeros().toPlainString()

// ---------------------------------------------------------------------------------------------
// Barras de navegación y páginas
// ---------------------------------------------------------------------------------------------

/**
 * Raíz de una pestaña con `NavigationStack` + `List(.insetGrouped)` y título grande: barra de
 * 44 dp con los botones de la toolbar (izquierda y derecha), título grande que se va con el
 * scroll y título inline al colapsar. `onRefresh` = `.refreshable`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LargeTitleListPage(
    title: String,
    modifier: Modifier = Modifier,
    leading: @Composable RowScope.() -> Unit = {},
    trailing: @Composable RowScope.() -> Unit = {},
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    bottomPadding: Dp = 32.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val barHeight = 52.dp
    val collapseStartPx = with(density) { (barHeight + 53.dp - barHeight).toPx() }
    val collapseRangePx = with(density) { 12.dp.toPx() }
    val collapse by remember(collapseStartPx) {
        derivedStateOf { ((scroll.value - collapseStartPx) / collapseRangePx).coerceIn(0f, 1f) }
    }
    val body: @Composable () -> Unit = {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(top = barHeight, bottom = bottomPadding),
        ) {
            LargeNavigationTitle(title)
            Column(
                Modifier.padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(MonAviDimens.listSectionSpacing),
                content = content,
            )
        }
    }
    Box(
        modifier
            .fillMaxSize()
            .background(MonAviTheme.colors.systemGroupedBackground)
            .statusBarsPadding(),
    ) {
        if (onRefresh != null) {
            PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) { body() }
        } else {
            body()
        }
        GroupCNavBar(title, leading, trailing, collapse, barHeight)
    }
}

@Composable
private fun GroupCNavBar(
    title: String,
    leading: @Composable RowScope.() -> Unit,
    trailing: @Composable RowScope.() -> Unit,
    collapse: Float,
    height: Dp,
) {
    val colors = MonAviTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(colors.systemGroupedBackground.copy(alpha = collapse))
                .height(height)
                .padding(horizontal = MonAviDimens.screenPadding),
        ) {
            Row(Modifier.align(Alignment.CenterStart), horizontalArrangement = Arrangement.spacedBy(8.dp), content = leading)
            if (collapse > 0f) {
                Text(
                    title,
                    style = MonAviTheme.type.headline,
                    color = colors.label.copy(alpha = colors.label.alpha * collapse),
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp),
                )
            }
            Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp), content = trailing)
        }
        if (collapse > 0f) {
            HorizontalDivider(
                thickness = MonAviDimens.hairline,
                color = colors.separator.copy(alpha = colors.separator.alpha * collapse),
            )
        }
    }
}

/**
 * Raíz con título inline (`.navigationBarTitleDisplayMode(.inline)`) y `ScrollView` propio
 * (Resumen): barra de 44 dp con el título al centro.
 */
@Composable
internal fun InlineTitleBar(title: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .background(MonAviTheme.colors.systemGroupedBackground)
            .height(44.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(title, style = MonAviTheme.type.headline, color = MonAviTheme.colors.label, modifier = Modifier.semantics { heading() })
    }
}

/**
 * Cabecera de una hoja con `NavigationStack` y título grande (formularios "Nuevo ..."):
 * fila con Cancelar / Guardar y debajo el título grande.
 */
@Composable
internal fun SheetLargeHeader(
    title: String,
    leading: (@Composable BoxScope.() -> Unit)? = null,
    trailing: (@Composable BoxScope.() -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = MonAviDimens.screenPadding)) {
            leading?.let { Box(Modifier.align(Alignment.CenterStart), content = it) }
            trailing?.let { Box(Modifier.align(Alignment.CenterEnd), content = it) }
        }
        LargeNavigationTitle(title)
    }
}

/**
 * Cuerpo de una hoja con formulario (`Form`): fondo agrupado, secciones con 20 dp entre sí.
 */
@Composable
internal fun SheetForm(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize().background(MonAviTheme.colors.systemGroupedBackground)) {
        header()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 32.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(MonAviDimens.listSectionSpacing),
            content = content,
        )
    }
}

/** Botón circular de la toolbar con el estilo prominente de iOS 26 (✓ de `.confirmationAction`). */
@Composable
internal fun GlassProminentCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val colors = MonAviTheme.colors
    Box(
        Modifier
            .size(44.dp)
            .iosShadow(Color.Black.copy(alpha = 0.08f), radius = 8.dp, y = 2.dp, shape = CircleShape)
            .clip(CircleShape)
            .background(if (enabled) MonAviBrand.primary else colors.glassFill)
            .border(0.5.dp, colors.glassStroke, CircleShape)
            .iosClickable(enabled = enabled && !loading, onClick = onClick)
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            app.monavi.ui.components.IosActivityIndicator(color = Color.White)
        } else {
            Icon(icon, null, tint = if (enabled) Color.White else colors.tertiaryLabel, modifier = Modifier.size(20.dp))
        }
    }
}

/** Botón de la toolbar con ícono (vidrio) y el tint de la app. */
@Composable
internal fun ToolbarIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    GlassCircleButton(icon, contentDescription, onClick, tint = MonAviBrand.primary)
}

/** "Cancelar" / "Guardar" de la toolbar de una hoja. */
@Composable
internal fun ToolbarTextButton(text: String, onClick: () -> Unit, enabled: Boolean = true, prominent: Boolean = false) {
    GlassTextButton(text, onClick, enabled = enabled, prominent = prominent)
}

// ---------------------------------------------------------------------------------------------
// Contenido
// ---------------------------------------------------------------------------------------------

/**
 * `ContentUnavailableView(title, systemImage:, description:)`: ícono grande gris, título en
 * negrita y descripción centrada.
 */
@Composable
internal fun EmptyStateView(title: String, icon: ImageVector, description: String, modifier: Modifier = Modifier) {
    val colors = MonAviTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = colors.secondaryLabel, modifier = Modifier.size(46.dp))
        Spacer(Modifier.height(14.dp))
        Text(title, style = MonAviTheme.type.title2.bold(), color = colors.label, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(description, style = MonAviTheme.type.subheadline, color = colors.secondaryLabel, textAlign = TextAlign.Center)
    }
}

/**
 * Botón `.bordered` / `.borderedProminent` con fuente propia (`.font(.footnote.weight(.semibold))`):
 * cápsula con relleno del tint (al 15 % si es bordered).
 */
@Composable
internal fun CapsuleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MonAviBrand.primary,
    prominent: Boolean = false,
    small: Boolean = false,
    enabled: Boolean = true,
    loading: Boolean = false,
    leading: ImageVector? = null,
    textStyle: androidx.compose.ui.text.TextStyle = MonAviTheme.type.footnote.weight(FontWeight.SemiBold),
) {
    val colors = MonAviTheme.colors
    val bg = when {
        !enabled -> colors.tertiarySystemFill
        prominent -> tint
        else -> tint.copy(alpha = 0.15f)
    }
    val fg = when {
        !enabled -> colors.tertiaryLabel
        prominent -> Color.White
        else -> tint
    }
    Row(
        modifier
            .clip(MonAviShapes.capsule)
            .background(bg)
            .iosClickable(enabled = enabled && !loading, pressedAlpha = 0.7f, onClick = onClick)
            .padding(horizontal = if (small) 10.dp else 14.dp, vertical = if (small) 5.dp else 7.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) app.monavi.ui.components.IosActivityIndicator(size = 14.dp)
        if (leading != null) Icon(leading, null, tint = fg, modifier = Modifier.size(16.dp))
        Text(text, style = textStyle, color = fg)
    }
}

/** Fila de formulario con un campo de texto (`TextField` dentro de un `Form`). */
@Composable
internal fun FormFieldRow(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MonAviDimens.listRowMinHeight)
            .padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 11.dp),
        contentAlignment = Alignment.CenterStart,
    ) { content() }
}

// ---------------------------------------------------------------------------------------------
// DatePicker (compacto) y confirmationDialog
// ---------------------------------------------------------------------------------------------

/** `DatePicker("Vence", selection:, displayedComponents: .date)` compacto: la píldora gris con la fecha. */
@Composable
internal fun DateRow(title: String, dateText: String, onClick: () -> Unit) {
    val colors = MonAviTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MonAviDimens.listRowMinHeight)
            .padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MonAviTheme.type.body, color = colors.label, modifier = Modifier.weight(1f))
        Box(
            Modifier
                .clip(ContinuousRoundedShape(8.dp))
                .background(colors.tertiarySystemFill)
                .iosClickable(onClick = onClick)
                .padding(horizontal = 11.dp, vertical = 6.dp),
        ) {
            Text(dateText, style = MonAviTheme.type.body, color = colors.label)
        }
    }
}

/**
 * Lo que abre el `DatePicker` compacto al tocarlo: el calendario de Material 3 con los colores
 * de la app. Devuelve la fecha elegida (día local) a la hora actual, como el `Date` de iOS.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IosDatePickerDialog(initial: Instant, onDismiss: () -> Unit, onConfirm: (Instant) -> Unit, zone: ZoneId = ZoneId.systemDefault()) {
    val localDay = initial.atZone(zone).toLocalDate()
    val state = rememberDatePickerState(initialSelectedDateMillis = localDay.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    val colors = MonAviTheme.colors
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .clip(ContinuousRoundedShape(28.dp))
                .background(colors.secondarySystemGroupedBackground)
                .padding(bottom = 16.dp),
        ) {
            DatePicker(
                state = state,
                title = null,
                headline = null,
                showModeToggle = false,
                colors = DatePickerDefaults.colors(
                    containerColor = colors.secondarySystemGroupedBackground,
                    selectedDayContainerColor = MonAviBrand.primary,
                    todayDateBorderColor = MonAviBrand.primary,
                    todayContentColor = MonAviBrand.primary,
                ),
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassTextButton(tr("Cancelar"), onDismiss, Modifier.weight(1f))
                GlassTextButton(tr("OK"), {
                    val millis = state.selectedDateMillis
                    if (millis == null) {
                        onDismiss()
                    } else {
                        val day = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        val now = java.time.LocalTime.now(zone)
                        onConfirm(day.atTime(now).atZone(zone).toInstant())
                    }
                }, Modifier.weight(1f), prominent = true)
            }
        }
    }
}

/** Un botón de un `confirmationDialog`. */
internal data class DialogAction(val title: String, val destructive: Boolean = false, val onClick: () -> Unit)

/**
 * `.confirmationDialog(title, titleVisibility: .visible) { ... } message: { ... }` en iPhone:
 * hoja de acciones abajo, con título y mensaje grises, los botones y "Cancelar" aparte.
 */
@Composable
internal fun IosConfirmationDialog(
    title: String,
    message: String?,
    actions: List<DialogAction>,
    onDismiss: () -> Unit,
    cancelTitle: String = tr("Cancelar"),
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        IosConfirmationCard(title, message, actions, onDismiss, cancelTitle)
    }
}

@Composable
internal fun IosConfirmationCard(
    title: String,
    message: String?,
    actions: List<DialogAction>,
    onDismiss: () -> Unit,
    cancelTitle: String = tr("Cancelar"),
) {
    val colors = MonAviTheme.colors
    Box(Modifier.fillMaxSize().iosClickable(pressedAlpha = 1f, onClick = onDismiss), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .clip(ContinuousRoundedShape(34.dp))
                .background(colors.secondarySystemGroupedBackground)
                .iosClickable(pressedAlpha = 1f) {}
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MonAviTheme.type.footnote.weight(FontWeight.SemiBold), color = colors.secondaryLabel, textAlign = TextAlign.Center)
            if (!message.isNullOrEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(message, style = MonAviTheme.type.footnote, color = colors.secondaryLabel, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(14.dp))
            actions.forEach { action ->
                DialogButton(action.title, if (action.destructive) colors.systemRed else MonAviBrand.primary, FontWeight.Normal) {
                    action.onClick()
                }
                Spacer(Modifier.height(8.dp))
            }
            DialogButton(cancelTitle, MonAviBrand.primary, FontWeight.SemiBold, onDismiss)
        }
    }
}

@Composable
private fun DialogButton(title: String, color: Color, weight: FontWeight, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(MonAviShapes.capsule)
            .background(MonAviTheme.colors.tertiarySystemFill)
            .iosClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(title, style = MonAviTheme.type.body.copy(fontWeight = weight, fontSize = 17.sp), color = color)
    }
}

/** Hoy en UTC a medianoche -> LocalDate (para pruebas). */
internal fun Instant.localDay(zone: ZoneId = ZoneId.systemDefault()): LocalDate = atZone(zone).toLocalDate()

/**
 * Barra de una hoja con título inline (`.navigationBarTitleDisplayMode(.inline)`): el título
 * centrado, en una línea y con "…" si no cabe entre los botones (como iOS).
 */
@Composable
internal fun SheetInlineBar(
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
            softWrap = false,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 100.dp).semantics { heading() },
        )
        trailing?.let { Box(Modifier.align(Alignment.CenterEnd), content = it) }
    }
}
