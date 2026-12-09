package app.monavi.features.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.HighlightOff
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.monavi.core.MoneyFormat
import app.monavi.data.Backend
import app.monavi.data.model.IncomeDocumentKind
import app.monavi.data.model.IncomeStatus
import app.monavi.data.repo.IncomeVerificationRepository
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.IosSwitch
import app.monavi.ui.components.ListRow
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.weight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import app.monavi.core.i18n.tr

// Port de MonAvi/Features/Settings/IncomeVerificationView.swift ("Verificar ingresos").

data class IncomeVerificationUiState(
    val status: IncomeStatus? = null,
    val kind: IncomeDocumentKind = IncomeDocumentKind.TALONARIO,
    val consent: Boolean = false,
    val hasFile: Boolean = false,
    val fileIsPdf: Boolean = false,
    val isSending: Boolean = false,
    val didSend: Boolean = false,
    val errorMessage: String? = null,
)

class IncomeVerificationActions(
    val setKind: (IncomeDocumentKind) -> Unit = {},
    val pickPhoto: () -> Unit = {},
    val pickPdf: () -> Unit = {},
    val setConsent: (Boolean) -> Unit = {},
    val send: () -> Unit = {},
)

/** JPEG liviano (lado mayor 2200 px, calidad 0.8): suficiente para leer el documento. */
private fun loadPhotoJpeg(context: Context, uri: Uri): ByteArray? = runCatching {
    val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
    val maxSide = 2200f
    val scale = minOf(1f, maxSide / maxOf(bitmap.width, bitmap.height))
    val resized = if (scale < 1f) {
        Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
    } else {
        bitmap
    }
    ByteArrayOutputStream().use { out ->
        resized.compress(Bitmap.CompressFormat.JPEG, 80, out)
        out.toByteArray()
    }
}.getOrNull()

@Composable
internal fun IncomeVerificationScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(IncomeVerificationUiState()) }
    var fileData by remember { mutableStateOf<ByteArray?>(null) }

    suspend fun refresh() {
        state = state.copy(status = runCatching { IncomeVerificationRepository.status() }.getOrNull())
    }
    LaunchedEffect(Unit) { refresh() }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val data = withContext(Dispatchers.IO) { loadPhotoJpeg(context, uri) } ?: return@launch
                fileData = data
                state = state.copy(hasFile = true, fileIsPdf = false)
            }
        }
    }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val data = withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                } ?: return@launch
                if (data.size > 10 * 1024 * 1024) {
                    state = state.copy(errorMessage = tr("El PDF pesa más de 10 MB. Prueba con una foto o un PDF más liviano."))
                } else {
                    fileData = data
                    state = state.copy(hasFile = true, fileIsPdf = true)
                }
            }
        }
    }

    IncomeVerificationContent(
        state = state,
        onBack = onBack,
        actions = IncomeVerificationActions(
            setKind = { state = state.copy(kind = it) },
            pickPhoto = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            pickPdf = { pdfPicker.launch(arrayOf("application/pdf")) },
            setConsent = { state = state.copy(consent = it) },
            send = {
                val userId = Backend.userId
                val data = fileData
                if (userId != null && data != null) {
                    scope.launch {
                        state = state.copy(isSending = true, errorMessage = null)
                        val ok = runCatching { IncomeVerificationRepository.submit(userId, data, state.fileIsPdf, state.kind) }.isSuccess
                        if (ok) {
                            fileData = null
                            state = state.copy(isSending = false, didSend = true, hasFile = false)
                            refresh()
                        } else {
                            state = state.copy(isSending = false, errorMessage = tr("No se pudo enviar el documento. Revisa tu conexión e intenta de nuevo."))
                        }
                    }
                }
            },
        ),
    )
}

@Composable
fun IncomeVerificationContent(state: IncomeVerificationUiState, onBack: (() -> Unit)?, actions: IncomeVerificationActions) {
    val colors = MonAviTheme.colors
    val status = state.status
    val capText = MoneyFormat.appCurrency(status?.cap ?: BigDecimal(3000))
    SettingsPage(title = tr("Verificar ingresos"), onBack = onBack, large = false) {
        SettingsSection {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(tr("Verifica tus ingresos"), style = MonAviTheme.type.title3.bold(), color = colors.label)
                Text(
                    tr("Tu cashback se respalda con lo que ganas. Sin verificar, cuentan hasta %@ al mes. Si ganas más, sube un documento y, al aprobarlo, cuenta tu ingreso completo durante 6 meses.", capText),
                    style = MonAviTheme.type.subheadline,
                    color = colors.secondaryLabel,
                )
            }
        }

        if (status != null) {
            SettingsSection(header = tr("Tu estado")) {
                val verified = status.verifiedIncome
                when {
                    status.isVerified() && verified != null -> {
                        ListRow(tr("Ingreso verificado: %@ al mes", MoneyFormat.appCurrency(verified)), icon = Icons.Filled.Verified, titleColor = MonAviBrand.primary)
                        status.verifiedUntil?.let {
                            Sep(icon = false)
                            TextRow(tr("Vigente hasta %@", it), color = colors.secondaryLabel, small = true)
                        }
                    }
                    status.hasPendingRequest || state.didSend ->
                        ListRow(tr("Tu documento está en revisión. Te avisaremos."), icon = Icons.Filled.HourglassEmpty, iconTint = colors.label)
                    status.requestStatus == "rechazada" -> {
                        ListRow(tr("No pudimos verificar tu último documento."), icon = Icons.Outlined.HighlightOff, iconTint = MonAviBrand.alert, titleColor = MonAviBrand.alert)
                        status.requestNote?.let {
                            Sep(icon = false)
                            TextRow(it, color = colors.secondaryLabel, small = true)
                        }
                    }
                    else -> TextRow(tr("Ingresos anotados en los últimos 30 días: %@", MoneyFormat.appCurrency(status.income30d)))
                }
                if (status.inReview) {
                    Sep(icon = false)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = MonAviDimens.listRowMinHeight).padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Icon(Icons.Filled.Shield, null, tint = colors.label, modifier = Modifier.padding(end = 14.dp))
                        Text(
                            tr("Tu cashback está en revisión: lo nuevo queda pendiente hasta que terminemos."),
                            style = MonAviTheme.type.footnote,
                            color = colors.label,
                        )
                    }
                }
            }
        }

        if (!(status?.hasPendingRequest ?: false) && !state.didSend) {
            SettingsSection(header = tr("Documento")) {
                MenuPickerRow(
                    tr("Tipo"),
                    selected = state.kind,
                    options = IncomeDocumentKind.entries,
                    label = { it.title },
                    onSelect = actions.setKind,
                )
                Sep(icon = false)
                ButtonRow(tr("Elegir foto"), actions.pickPhoto, icon = Icons.Outlined.Image)
                Sep()
                ButtonRow(tr("Elegir PDF"), actions.pickPdf, icon = Icons.Outlined.Description)
                if (state.hasFile) {
                    Sep()
                    ListRow(
                        if (state.fileIsPdf) tr("PDF listo para enviar") else tr("Foto lista para enviar"),
                        icon = Icons.Filled.CheckCircle,
                        titleColor = MonAviBrand.primary,
                    )
                }
            }

            SettingsSection(footer = tr("Asegúrate de que se vean tu nombre y el monto. Solo el equipo de MonAvi lo ve.")) {
                ToggleRow(
                    tr("Acepto que MonAvi revise este documento solo para verificar mis ingresos. Se borra al terminar la revisión."),
                    state.consent,
                    actions.setConsent,
                    titleStyleSmall = true,
                )
                Sep(icon = false)
                val enabled = state.hasFile && state.consent && !state.isSending
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MonAviDimens.listRowMinHeight)
                        .iosClickable(enabled = enabled, pressedAlpha = 0.5f, onClick = actions.send)
                        .padding(vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.isSending) {
                        IosActivityIndicator()
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        tr("Enviar para revisión"),
                        style = MonAviTheme.type.body.weight(FontWeight.Bold),
                        color = if (enabled) MonAviBrand.primary else colors.tertiaryLabel,
                    )
                }
            }
        }

        state.errorMessage?.let {
            SettingsSection { TextRow(it, color = MonAviBrand.alert) }
        }
    }
}
