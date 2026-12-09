package app.monavi.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.data.Backend
import app.monavi.data.model.ConsentPurpose
import app.monavi.data.repo.ConsentRepository
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.IosSwitch
import app.monavi.ui.components.ListRow
import app.monavi.ui.components.MonAviButton
import app.monavi.ui.components.MonAviButtonSize
import app.monavi.ui.components.MonAviButtonStyle
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import app.monavi.core.i18n.tr

// Port de MonAvi/Features/Settings/MarketStudyConsentView.swift: PrivacySettingsSection
// (Ajustes > Privacidad), ConsentToggleRow, MarketStudyConsentView y MarketStudyConsentPrompt.

internal object PrivacyTexts {
    val OFFERS_FOOTER: String get() = tr("Te avisaremos de ofertas de comercios y marcas, y podrás recibir regalos como cashback o productos gratis. Puedes desactivarlo cuando quieras.")
    val AI_FOOTER: String get() = tr("Las preguntas, el análisis y las notas por voz usan Claude, la IA de Anthropic. Solo se envían los datos necesarios para responder y no se usan para entrenar modelos. Si lo desactivas, no se envía nada.")
    val PRIVACY_FOOTER: String get() = tr("Usamos tus facturas verificadas solo en estudios agregados y anónimos de al menos 5 personas. Nunca tu nombre, correo ni compras individuales: los comercios y marcas ven tendencias, no personas.")
}

/** Ajustes > Privacidad: estudio de mercado, promociones y regalos, IA y la política. */
@Composable
internal fun PrivacySettingsSection(
    consents: Map<ConsentPurpose, ConsentRowState>,
    onToggle: (ConsentPurpose, Boolean) -> Unit,
    openUrl: (String) -> Unit,
) {
    SettingsSection(header = tr("Privacidad"), footer = PrivacyTexts.PRIVACY_FOOTER) {
        ConsentToggleRow(tr("Participar en el estudio de mercado anónimo"), consents[ConsentPurpose.ESTUDIO_MERCADO]) {
            onToggle(ConsentPurpose.ESTUDIO_MERCADO, it)
        }
        Sep(icon = false)
        ListRow(
            tr("Ver política de privacidad"),
            icon = Icons.Filled.PanTool,
            iconTint = MonAviTheme.colors.label,
            onClick = { openUrl(LegalLinks.privacyPolicy) },
        )
    }
    SettingsSection(footer = PrivacyTexts.OFFERS_FOOTER) {
        ConsentToggleRow(tr("Recibir promociones y regalos"), consents[ConsentPurpose.OFERTAS]) { onToggle(ConsentPurpose.OFERTAS, it) }
    }
    SettingsSection(footer = PrivacyTexts.AI_FOOTER) {
        ConsentToggleRow(tr("Usar funciones con IA"), consents[ConsentPurpose.IA]) { onToggle(ConsentPurpose.IA, it) }
    }
}

/** Un interruptor de consentimiento: deshabilitado hasta cargar o mientras guarda; error abajo. */
@Composable
private fun app.monavi.ui.components.GroupedSectionScope.ConsentToggleRow(
    title: String,
    state: ConsentRowState?,
    onChange: (Boolean) -> Unit,
) {
    val s = state ?: ConsentRowState()
    ToggleRow(title, s.granted, onChange, enabled = s.isLoaded && !s.isSaving)
    if (s.errorMessage != null) {
        Sep(icon = false)
        TextRow(s.errorMessage, color = MonAviTheme.colors.systemRed, small = true)
    }
}

/**
 * MarketStudyConsentPrompt: recuerda en el teléfono que ya se mostró el consentimiento (por
 * usuario), para no volver a mostrarlo solo aunque falle la red.
 */
object MarketStudyConsentPrompt {
    fun wasShown(prefs: SettingsPreferences, userId: String): Boolean = prefs.bool(SettingsKeys.marketStudyPrompted(userId), false)

    fun markShown(prefs: SettingsPreferences, userId: String) = prefs.putBool(SettingsKeys.marketStudyPrompted(userId), true)

    /** true solo si nunca se mostró y el servidor confirma que no hay decisión (un error de red no cuenta). */
    suspend fun shouldShow(prefs: SettingsPreferences, userId: String): Boolean {
        if (wasShown(prefs, userId)) return false
        return runCatching { ConsentRepository.current(userId, ConsentPurpose.ESTUDIO_MERCADO) }.fold(
            onSuccess = { decision ->
                if (decision != null) {
                    markShown(prefs, userId)
                    false
                } else {
                    true
                }
            },
            onFailure = { false },
        )
    }
}

/**
 * MarketStudyConsentView: consentimiento del estudio de mercado anónimo (Ley 81 de 2019). Se
 * muestra sola una vez (desde Cashback, grupo E) y se cambia en Ajustes > Privacidad. Ambos
 * botones guardan una decisión; `onDismiss` cierra (la hoja no se cierra deslizando).
 */
@Composable
fun MarketStudyConsentScreen(onDecided: (Boolean) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var wantsOffers by remember { mutableStateOf(false) }

    fun decide(granted: Boolean) {
        val userId = Backend.userId ?: return onDismiss()
        scope.launch {
            isSaving = true
            val ok = runCatching {
                ConsentRepository.record(userId, ConsentPurpose.ESTUDIO_MERCADO, granted)
                ConsentRepository.record(userId, ConsentPurpose.OFERTAS, wantsOffers)
            }.isSuccess
            isSaving = false
            if (ok) {
                onDecided(granted)
                onDismiss()
            } else {
                errorMessage = tr("No se pudo guardar tu decisión. Revisa tu conexión e intenta de nuevo.")
            }
        }
    }

    MarketStudyConsentContent(
        wantsOffers = wantsOffers,
        onWantsOffersChange = { wantsOffers = it },
        isSaving = isSaving,
        errorMessage = errorMessage,
        onAccept = { decide(true) },
        onDecline = { decide(false) },
        onClose = onDismiss,
        onPrivacyPolicy = { context.openUrl(LegalLinks.privacyPolicy) },
    )
}

@Composable
internal fun MarketStudyConsentContent(
    wantsOffers: Boolean,
    onWantsOffersChange: (Boolean) -> Unit,
    isSaving: Boolean,
    errorMessage: String?,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onClose: () -> Unit,
    onPrivacyPolicy: () -> Unit,
) {
    val colors = MonAviTheme.colors
    Box(Modifier.fillMaxSize().background(colors.systemBackground).statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            // Solo si falló el guardado aparece "Cerrar" (para no dejar a nadie atrapado sin red).
            SheetNavBar(
                tr("Estudio de mercado"),
                leading = if (errorMessage != null) ({ GlassTextButton(tr("Cerrar"), onClose) }) else null,
            )
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Text("🛒", fontSize = 56.sp)
                Text(tr("Tus compras, anónimas"), style = MonAviTheme.type.title2.rounded().bold(), color = colors.label)
                ConsentItem(
                    Icons.Filled.FindInPage,
                    tr("Qué usamos"),
                    tr("Tus facturas verificadas: comercio, productos, monto, medio de pago, fecha y hora. También tu edad y género, si nos los diste."),
                )
                ConsentItem(
                    Icons.Filled.Groups,
                    tr("Cómo lo usamos"),
                    tr("Solo en estudios agregados y anónimos de al menos 5 personas. Nunca tu nombre, tu correo ni tus compras individuales. Los comercios y marcas ven tendencias, no personas."),
                )
                ConsentItem(Icons.Filled.CardGiftcard, tr("Qué ganas"), tr("Ayudas a que haya más premios y campañas de marcas en MonAvi."))
                ConsentItem(Icons.AutoMirrored.Filled.Undo, tr("Tú decides"), tr("Puedes cambiar de opinión cuando quieras en Ajustes > Privacidad."))

                Column(
                    Modifier.fillMaxWidth().clip(MonAviShapes.lg).background(colors.secondarySystemBackground).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CardGiftcard, null, tint = MonAviBrand.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            tr("Recibir promociones y regalos"),
                            style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold),
                            color = colors.label,
                            modifier = Modifier.weight(1f),
                        )
                        IosSwitch(wantsOffers, onWantsOffersChange)
                    }
                    Text(PrivacyTexts.OFFERS_FOOTER, style = MonAviTheme.type.footnote, color = colors.secondaryLabel)
                }

                if (errorMessage != null) {
                    Text(errorMessage, style = MonAviTheme.type.footnote, color = colors.systemRed)
                }

                Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MonAviButton(tr("Acepto participar"), onAccept, size = MonAviButtonSize.Large, fillMaxWidth = true, enabled = !isSaving)
                    MonAviButton(
                        tr("Ahora no"),
                        onDecline,
                        style = MonAviButtonStyle.Bordered,
                        size = MonAviButtonSize.Large,
                        fillMaxWidth = true,
                        enabled = !isSaving,
                    )
                }
                Text(
                    tr("Ver política de privacidad"),
                    style = MonAviTheme.type.footnote,
                    color = MonAviBrand.primary,
                    modifier = Modifier.align(Alignment.CenterHorizontally).iosClickable(onClick = onPrivacyPolicy),
                )
            }
        }
        if (isSaving) IosActivityIndicator(Modifier.align(Alignment.Center))
    }
}

@Composable
private fun ConsentItem(icon: ImageVector, title: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MonAviBrand.primary, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = MonAviTheme.colors.label)
            Text(text, style = MonAviTheme.type.subheadline, color = MonAviTheme.colors.secondaryLabel)
        }
    }
}
