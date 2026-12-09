package app.monavi.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.data.Backend
import app.monavi.data.repo.AuthRepository
import app.monavi.data.repo.ProfileRepository
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import app.monavi.core.i18n.tr

// Port de MonAvi/Features/Settings/DeleteAccountView.swift: hay que escribir ELIMINAR para
// habilitar el botón (irreversible).

internal object DeleteAccountRules {
    // En inglés se pide "DELETE" (tr("ELIMINAR")); "ELIMINAR" se acepta siempre.
    fun isConfirmed(text: String): Boolean = text.trim().uppercase().let { it == "ELIMINAR" || it == tr("ELIMINAR").uppercase() }
}

@Composable
internal fun DeleteAccountScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var confirmation by remember { mutableStateOf("") }
    var isDeleting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    DeleteAccountContent(
        confirmationText = confirmation,
        onConfirmationChange = { confirmation = it },
        isDeleting = isDeleting,
        errorMessage = errorMessage,
        onBack = onBack,
        onDelete = {
            val userId = Backend.userId
            if (userId != null) {
                scope.launch {
                    isDeleting = true
                    // AppState.deleteAccount: Edge Function delete-account y luego cerrar sesión.
                    runCatching { ProfileRepository.deleteAccount(userId) }.fold(
                        onSuccess = { AuthRepository.signOut() },
                        onFailure = { errorMessage = tr("No se pudo eliminar la cuenta: %@", it.localizedMessage ?: it) },
                    )
                    isDeleting = false
                }
            }
        },
    )
}

@Composable
fun DeleteAccountContent(
    confirmationText: String,
    onConfirmationChange: (String) -> Unit,
    isDeleting: Boolean,
    errorMessage: String?,
    onBack: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    val colors = MonAviTheme.colors
    SettingsPage(title = tr("Eliminar cuenta"), onBack = onBack, large = false) {
        SettingsSection {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 17.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("⚠️", fontSize = 34.sp)
                Text(tr("Esto no se puede deshacer"), style = MonAviTheme.type.title3.weight(FontWeight.Bold), color = colors.label)
                Text(
                    tr("Se borran para siempre tus cuentas, movimientos, presupuestos, deudas, metas de ahorro, facturas, cashback y todo lo demás que hayas registrado en MonAvi. No hay forma de recuperarlo después."),
                    style = MonAviTheme.type.subheadline,
                    color = colors.secondaryLabel,
                )
            }
        }

        SettingsSection {
            TextRow(tr("Escribe ELIMINAR para confirmar"), subheadline = true)
            Sep(icon = false)
            FieldRow {
                androidx.compose.foundation.layout.Box {
                    if (confirmationText.isEmpty()) Text(tr("ELIMINAR"), style = MonAviTheme.type.body, color = colors.tertiaryLabel)
                    BasicTextField(
                        value = confirmationText,
                        onValueChange = onConfirmationChange,
                        singleLine = true,
                        textStyle = MonAviTheme.type.body.copy(color = colors.label),
                        cursorBrush = SolidColor(MonAviBrand.primary),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (errorMessage != null) {
            SettingsSection { TextRow(errorMessage, color = colors.systemRed) }
        }

        SettingsSection {
            ButtonRow(
                tr("Eliminar mi cuenta para siempre"),
                onDelete,
                destructive = true,
                centered = true,
                enabled = DeleteAccountRules.isConfirmed(confirmationText) && !isDeleting,
                loading = isDeleting,
            )
        }
    }
}
