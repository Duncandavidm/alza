package app.monavi.features.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.SecureFlagPolicy
import app.monavi.core.i18n.tr
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.iosClickable
import app.monavi.ui.components.pressable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.systemFont

// Piezas compartidas por las pantallas de Auth, Seguridad y Paywall: el campo
// de correo de 50 pt, el botón `.borderedProminent` de 50 pt (cápsula en
// iOS 26), los botones de texto con el tint, el campo del código de 6
// dígitos y la hoja `.sheet` con barra "Cancelar" + título inline.

/**
 * `TextField` con `.padding(.horizontal, 16).frame(height: 50)` y fondo
 * `secondarySystemBackground` de 14 (AuthView / AuthFieldStyle).
 */
@Composable
fun AuthTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Email,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    isPassword: Boolean = false,
    focusRequester: FocusRequester? = null,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Box(
        modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(MonAviShapes.card)
            .background(colors.secondarySystemBackground)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) Text(placeholder, style = type.body, color = colors.tertiaryLabel, maxLines = 1)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = type.body.copy(color = colors.label),
            cursorBrush = SolidColor(MonAviBrand.primary),
            visualTransformation = if (isPassword) PasswordVisualTransformation('•') else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = keyboardType,
                imeAction = imeAction,
            ),
            keyboardActions = KeyboardActions(onAny = { onImeAction?.invoke() }),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .semantics { contentDescription = placeholder },
        )
    }
}

/**
 * Botón `.borderedProminent` con `.frame(height:)` propio y `.pressable()`:
 * cápsula del tint con texto blanco; deshabilitado, gris del sistema. Con
 * `isLoading` el texto se oculta y aparece el `ProgressView` blanco.
 */
@Composable
fun ProminentButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    height: Dp = 50.dp,
    tint: Color = MonAviBrand.primary,
    contentColor: Color = Color.White,
    textStyle: TextStyle = MonAviTheme.type.headline.rounded(),
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = MonAviTheme.colors
    val active = enabled && !isLoading
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .pressable()
            .clip(MonAviShapes.capsule)
            .background(if (enabled) tint else colors.tertiarySystemFill)
            .iosClickable(enabled = active, pressedAlpha = 0.85f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isLoading) {
            IosActivityIndicator(color = if (enabled) contentColor else colors.tertiaryLabel)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                leading?.invoke()
                Text(text, style = textStyle, color = if (enabled) contentColor else colors.tertiaryLabel, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Botón de texto de iOS (tint de la app; gris cuando está deshabilitado). */
@Composable
fun TintTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = MonAviTheme.type.footnote,
    enabled: Boolean = true,
    color: Color = MonAviBrand.primary,
    textAlign: TextAlign? = null,
) {
    Text(
        text,
        style = style,
        color = if (enabled) color else MonAviTheme.colors.tertiaryLabel,
        textAlign = textAlign,
        modifier = modifier.iosClickable(enabled = enabled, pressedAlpha = 0.3f, onClick = onClick),
    )
}

/**
 * Campo del código de 6 dígitos: placeholder "000000", 34 pt semibold
 * monoespaciado y centrado, 64 de alto, fondo `secondarySystemBackground` de 14.
 */
@Composable
fun SixDigitCodeField(
    value: String,
    onValueChange: (String) -> Unit,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
) {
    val colors = MonAviTheme.colors
    val style = systemFont(34f, FontWeight.SemiBold, monospaced = true).copy(textAlign = TextAlign.Center)
    Box(
        modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(MonAviShapes.card)
            .background(colors.secondarySystemBackground),
        contentAlignment = Alignment.Center,
    ) {
        if (value.isEmpty()) Text("000000", style = style, color = colors.tertiaryLabel, modifier = Modifier.fillMaxWidth())
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = style.copy(color = if (enabled) colors.label else colors.secondaryLabel),
            cursorBrush = SolidColor(MonAviBrand.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .semantics { contentDescription = accessibilityLabel },
        )
    }
}

/** "Verificando…" / "Enviando código…" con el `ProgressView` chico al lado. */
@Composable
fun ProgressRow(text: String, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        IosActivityIndicator()
        Text(text, style = MonAviTheme.type.footnote, color = MonAviTheme.colors.secondaryLabel)
    }
}

/** Texto de error de las hojas (footnote, color de alerta). */
@Composable
fun AlertText(text: String?, modifier: Modifier = Modifier, textAlign: TextAlign? = null) {
    if (text != null) {
        Text(text, style = MonAviTheme.type.footnote, color = MonAviBrand.alert, textAlign = textAlign, modifier = modifier)
    }
}

/** Forma de la hoja grande de iOS (esquinas de arriba redondeadas). */
val IosSheetShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)

/**
 * Contenido de una hoja `.sheet` con `NavigationStack`: barra con
 * "Cancelar" a la izquierda (`.cancellationAction`), título inline al centro y
 * el contenido con scroll. Se usa dentro de [IosSheet] y en las capturas.
 */
@Composable
fun IosSheetScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null,
    cancelEnabled: Boolean = true,
    contentPadding: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MonAviTheme.colors
    Column(modifier.fillMaxSize().background(colors.systemBackground)) {
        Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp)) {
            if (onCancel != null) {
                TintTextButton(
                    tr("Cancelar"),
                    onClick = onCancel,
                    enabled = cancelEnabled,
                    style = MonAviTheme.type.body,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
            }
            Text(
                title,
                style = MonAviTheme.type.headline,
                color = colors.label,
                modifier = Modifier.align(Alignment.Center).semantics { heading() },
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(contentPadding),
            content = content,
        )
    }
}

/**
 * `.sheet` + `.presentationDetents([.large])`: hoja que ocupa casi toda la
 * pantalla dejando ver arriba la de atrás. `dismissEnabled = false` es
 * `.interactiveDismissDisabled()` (no se cierra deslizando ni con Atrás).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IosSheet(
    onDismissRequest: () -> Unit,
    dismissEnabled: Boolean = true,
    secure: Boolean = false,
    content: @Composable () -> Unit,
) {
    val canDismiss by rememberUpdatedState(dismissEnabled)
    val state = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || canDismiss },
    )
    ModalBottomSheet(
        onDismissRequest = { if (canDismiss) onDismissRequest() },
        sheetState = state,
        shape = IosSheetShape,
        containerColor = MonAviTheme.colors.systemBackground,
        dragHandle = null,
        properties = ModalBottomSheetProperties(
            // secure: sin capturas ni grabación de pantalla (claves y códigos).
            securePolicy = if (secure) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit,
            shouldDismissOnBackPress = dismissEnabled,
        ),
        modifier = Modifier.statusBarsPadding().padding(top = 10.dp),
    ) {
        content()
    }
}

/** Fondo para pintar la hoja en las capturas (lo de atrás atenuado + la hoja). */
@Composable
fun SheetPreviewFrame(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF555555), Color(0xFF444444))))) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(top = 54.dp)
                .clip(IosSheetShape)
                .background(MonAviTheme.colors.systemBackground),
        ) { content() }
    }
}
