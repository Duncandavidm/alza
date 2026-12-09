package app.monavi.features.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.monavi.BuildConfig
import app.monavi.core.AppCountry
import app.monavi.core.MoneyFormat
import app.monavi.core.ReviewPrompter
import app.monavi.core.i18n.tr
import app.monavi.data.model.Debt
import app.monavi.features.settings.rememberSettingsPreferences
import app.monavi.ui.components.CelebrationEvent
import app.monavi.ui.components.CelebrationHost
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviShapes
import app.monavi.system.widgets.MonAviWidgets
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.weight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.math.BigDecimal
import java.math.RoundingMode

// Piezas que comparten Deudas, Ahorro, Análisis y Niveles (grupo D). Las de UIKit genéricas
// (barra, hoja, alerta, segmentado, menú) se importan de features/settings.

/**
 * `CelebrationCenter.shared` de iOS: la fiesta global (meta cumplida, escalón del fondo de
 * emergencia, reto cumplido, deuda pagada, mes en presupuesto, misión, «Te pagaste primero»).
 * Una sola para toda la app (Hoy usa la misma a través de `features/dashboard`). En iOS la
 * muestra RootView; aquí la monta una vez `MainScreen` (con `AppOverlays`), y
 * [CelebrationCenterHost] solo la dibuja si no hay un host más arriba (pantallas sueltas,
 * capturas).
 */
object CelebrationCenter {
    private val state = MutableStateFlow<CelebrationEvent?>(null)
    val event: StateFlow<CelebrationEvent?> get() = state

    fun celebrate(event: CelebrationEvent) {
        state.value = event
    }

    fun dismiss() {
        state.value = null
    }
}

/** true debajo de un host de la fiesta: los de más abajo no la dibujan otra vez. */
val LocalCelebrationHostMounted = staticCompositionLocalOf { false }

/**
 * `.celebration($center.event)`: la fiesta de [CelebrationCenter] encima de `content`. Si ya hay
 * un host más arriba (el de toda la app en `MainScreen`), solo dibuja `content`.
 */
@Composable
fun CelebrationCenterHost(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    if (LocalCelebrationHostMounted.current) {
        Box(modifier, content = content)
        return
    }
    val event by CelebrationCenter.event.collectAsState()
    CelebrationHost(event = event, onDismiss = { CelebrationCenter.dismiss() }, modifier = modifier) {
        CompositionLocalProvider(LocalCelebrationHostMounted provides true) { content() }
    }
}

/** Lo que iOS hace con APIs de Apple y en Android llega en la etapa 3. */
object GroupDHooks {
    /** `NotificationManager.scheduleCardPayments(debts)`: lo asigna `ReminderSystem.install` (system/reminders). */
    @Volatile var scheduleCardPayments: (List<Debt>) -> Unit = {}

    /** Pedir la reseña (StoreKit en iOS; Play In-App Review en la etapa 3). */
    @Volatile var requestReview: () -> Unit = {}

    /** `ReviewPrompter.happyMoment(.savingsGoal)`: cuenta el momento y, si toca, pide la reseña. */
    fun happyMoment(moment: ReviewPrompter.Moment = ReviewPrompter.Moment.SAVINGS_GOAL) {
        val ask = runCatching { ReviewPrompter.happyMoment(moment, BuildConfig.VERSION_NAME) }.getOrDefault(false)
        if (ask) {
            ReviewPrompter.markAsked(BuildConfig.VERSION_NAME)
            requestReview()
        }
    }
}

/** `WidgetCenter.shared.reloadAllTimelines()`: redibuja los widgets de Glance. */
object WidgetRefresher {
    fun refresh() = MonAviWidgets.reloadAll()
}

/** `error.localizedDescription` de iOS. */
fun Throwable.localizedDescription(): String = localizedMessage ?: message ?: toString()

/** `value.formatted(.appCurrency)`. */
fun money(value: BigDecimal): String = MoneyFormat.appCurrency(value)

/** `balance.formatted(.currency(code: account.currency))` con el formato de la app. */
fun currencyText(value: BigDecimal, code: String): String = when (code.uppercase()) {
    "USD" -> MoneyFormat.usd(value)
    "COP" -> MoneyFormat.format(value, AppCountry.COLOMBIA, 0, 0, RoundingMode.HALF_EVEN)
    else -> "${code.uppercase()} ${MoneyFormat.number(value, ',', '.', 2, 2, RoundingMode.HALF_EVEN)}"
}

/**
 * `ContentUnavailableView(title, systemImage:, description:)` dentro de una lista: icono gris
 * grande, título en negrita y descripción centrada, en una celda de la lista.
 */
@Composable
fun ContentUnavailable(title: String, icon: ImageVector, description: String?, modifier: Modifier = Modifier) {
    val colors = MonAviTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(MonAviShapes.sm)
            .background(colors.secondarySystemGroupedBackground)
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colors.secondaryLabel, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(4.dp))
        Text(title, style = MonAviTheme.type.title2.bold(), color = colors.label, textAlign = TextAlign.Center)
        if (description != null) {
            Text(description, style = MonAviTheme.type.subheadline, color = colors.secondaryLabel, textAlign = TextAlign.Center)
        }
    }
}

/**
 * `.alert(title, isPresented:) { TextField; Button("Guardar"); Button("Cancelar", role: .cancel) }
 * message: { }` de iOS 26: tarjeta centrada con el campo y los dos botones en cápsula.
 */
@Composable
fun TextFieldAlert(
    title: String,
    message: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    keyboardType: KeyboardType = KeyboardType.Decimal,
) {
    Dialog(onDismissRequest = onCancel) {
        TextFieldAlertCard(title, message, placeholder, value, onValueChange, onSave, onCancel, keyboardType)
    }
}

@Composable
fun TextFieldAlertCard(
    title: String,
    message: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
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
        Spacer(Modifier.height(6.dp))
        Text(message, style = MonAviTheme.type.subheadline, color = colors.secondaryLabel, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(ContinuousRoundedShape(12.dp))
                .background(colors.tertiarySystemFill)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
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
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(tr("Cancelar") to onCancel, tr("Guardar") to onSave).forEach { (label, action) ->
                val bold = label == tr("Guardar")
                Box(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(MonAviShapes.capsule)
                        .background(if (bold) MonAviBrand.primary else colors.tertiarySystemFill)
                        .iosClickable(onClick = action),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MonAviTheme.type.body.weight(if (bold) FontWeight.SemiBold else FontWeight.Medium),
                        color = if (bold) androidx.compose.ui.graphics.Color.White else colors.label,
                    )
                }
            }
        }
    }
}

/** `@AppStorage(key) var x = default` para un String (mismas SharedPreferences "monavi"). */
@Composable
fun rememberStringPreference(key: String, default: String): MutableState<String> {
    val prefs = rememberSettingsPreferences()
    val state = remember(key) { mutableStateOf(prefs.string(key) ?: default) }
    DisposableEffect(key) {
        val stop = prefs.observe { changed -> if (changed == key) state.value = prefs.string(key) ?: default }
        onDispose(stop)
    }
    return remember(state) {
        object : MutableState<String> by state {
            override var value: String
                get() = state.value
                set(v) {
                    state.value = v
                    prefs.putString(key, v)
                }
        }
    }
}

/**
 * `LabeledContent(label) { AmountField(...).multilineTextAlignment(.trailing) }`: el título a la
 * izquierda y el campo a la derecha ("$" + texto alineado al final, o el texto + "%").
 */
@Composable
fun LabeledFieldRow(
    label: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    prefix: String? = "$",
    suffix: String? = null,
) {
    val colors = MonAviTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MonAviTheme.type.body, color = colors.label)
        Spacer(Modifier.width(12.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (prefix != null) Text(prefix, style = MonAviTheme.type.body.weight(FontWeight.SemiBold), color = colors.secondaryLabel)
            Box(Modifier.weight(1f).widthIn(min = 40.dp), contentAlignment = Alignment.CenterEnd) {
                if (value.isEmpty()) {
                    Text(placeholder, style = MonAviTheme.type.body, color = colors.tertiaryLabel, maxLines = 1, textAlign = TextAlign.End)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = MonAviTheme.type.body.copy(color = colors.label, textAlign = TextAlign.End),
                    cursorBrush = SolidColor(MonAviBrand.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (suffix != null) Text(suffix, style = MonAviTheme.type.body.weight(FontWeight.SemiBold), color = colors.secondaryLabel)
        }
    }
}

/**
 * Barra de hoja como la de iOS (`.navigationBarTitleDisplayMode(.inline)` con toolbar): el título
 * queda centrado y, si los botones son anchos ("Registrar pago"), se recorta con "…" en vez de
 * quedar debajo de ellos. Misma altura y tipografía que [app.monavi.features.settings.SheetNavBar].
 */
@Composable
internal fun GroupDSheetNavBar(
    title: String,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
) {
    Layout(
        content = {
            Box { leading() }
            Text(
                title,
                style = MonAviTheme.type.headline,
                color = MonAviTheme.colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Box { trailing() }
        },
        modifier = Modifier.fillMaxWidth().height(60.dp).padding(horizontal = MonAviDimens.screenPadding),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val lead = measurables[0].measure(loose)
        val trail = measurables[2].measure(loose)
        val gap = 8.dp.roundToPx()
        val side = maxOf(lead.width, trail.width) + gap
        val titleMax = (constraints.maxWidth - 2 * side).coerceAtLeast(0)
        val titleP = measurables[1].measure(loose.copy(maxWidth = titleMax))
        val h = constraints.maxHeight
        layout(constraints.maxWidth, h) {
            lead.place(0, (h - lead.height) / 2)
            trail.place(constraints.maxWidth - trail.width, (h - trail.height) / 2)
            titleP.place((constraints.maxWidth - titleP.width) / 2, (h - titleP.height) / 2)
        }
    }
}
