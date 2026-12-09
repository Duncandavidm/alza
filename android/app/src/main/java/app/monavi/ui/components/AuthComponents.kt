package app.monavi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.monavi.core.i18n.tr
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme

/**
 * La curva del header de auth (Features/Auth/AuthHeaderShape.swift): un "swoosh" diagonal.
 * Úsese con `Modifier.background(MonAviBrand.headerGradient, AuthHeaderShape)`.
 */
val AuthHeaderShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    moveTo(0f, 0f)
    lineTo(w, 0f)
    lineTo(w, h * 0.58f)
    cubicTo(w * 0.62f, h * 1.22f, w * 0.30f, h * 0.48f, 0f, h * 0.82f)
    close()
}

/**
 * Campo de contraseña con ojito para verla u ocultarla (RevealablePasswordField.swift):
 * 50 dp de alto, fondo `secondarySystemBackground`, esquinas de 14.
 */
@Composable
fun RevealablePasswordField(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Done,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    var revealed by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(MonAviShapes.card)
            .background(colors.secondarySystemBackground)
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(title, style = type.body, color = colors.tertiaryLabel, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = type.body.copy(color = colors.label),
                cursorBrush = SolidColor(MonAviBrand.primary),
                visualTransformation = if (revealed) VisualTransformation.None else PasswordVisualTransformation('•'),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password,
                    imeAction = imeAction,
                ),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = title },
            )
        }
        val label = if (revealed) tr("Ocultar contraseña") else tr("Mostrar contraseña")
        Box(
            Modifier
                .size(32.dp)
                .iosClickable(onClickLabel = label) { revealed = !revealed }
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                contentDescription = null,
                tint = colors.secondaryLabel,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
