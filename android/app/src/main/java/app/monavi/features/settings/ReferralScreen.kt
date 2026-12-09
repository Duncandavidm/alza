package app.monavi.features.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PersonAddAlt1
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.Cashback
import app.monavi.data.model.ReferralRewardCents
import app.monavi.data.model.ReferralSummary
import app.monavi.data.repo.ReferralRepository
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.IosTextField
import app.monavi.ui.components.ListRow
import app.monavi.ui.components.MonAviButton
import app.monavi.ui.components.ScaledText
import app.monavi.ui.components.iosClickable
import app.monavi.ui.components.pressable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.monospaced
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.systemFont
import app.monavi.ui.theme.weight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.monavi.core.i18n.tr

// Port de MonAvi/Features/Settings/ReferralView.swift ("Invita amigos").

data class ReferralUiState(
    val summary: ReferralSummary? = null,
    val reward: ReferralRewardCents = ReferralRewardCents.DEFAULT,
    val loadErrorMessage: String? = null,
    val isApplying: Boolean = false,
    val codeInput: String = "",
    val didCopy: Boolean = false,
    val applyErrorMessage: String? = null,
    val didApplyCode: Boolean = false,
) {
    val canSubmitCode: Boolean get() = ReferralRepository.normalized(codeInput).length == ReferralRepository.CODE_LENGTH && !isApplying
}

class ReferralActions(
    val retry: () -> Unit = {},
    val copy: () -> Unit = {},
    val share: () -> Unit = {},
    val codeChange: (String) -> Unit = {},
    val submitCode: () -> Unit = {},
    val dismissApplyError: () -> Unit = {},
    val dismissApplied: () -> Unit = {},
)

/** `Config.appStoreURL` de iOS: en Android, la ficha de Google Play. */
internal fun referralShareMessage(reward: ReferralRewardCents, code: String): String =
    tr("Únete a MonAvi y gana %@ de cashback con mi código %@: %@", reward.refereeText, code, PlayStore.APP_URL)

@Composable
internal fun ReferralScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(ReferralUiState()) }

    suspend fun load() {
        state = state.copy(reward = ReferralRepository.fetchRewardCents())
        state = runCatching { ReferralRepository.fetchSummary() }.fold(
            onSuccess = { state.copy(summary = it, loadErrorMessage = null) },
            onFailure = {
                if (state.summary == null) {
                    state.copy(loadErrorMessage = tr("No se pudo cargar tu código. Revisa tu conexión e inténtalo de nuevo."))
                } else {
                    state
                }
            },
        )
    }
    LaunchedEffect(Unit) { load() }

    ReferralContent(
        state = state,
        onBack = onBack,
        actions = ReferralActions(
            retry = { scope.launch { load() } },
            copy = {
                val code = state.summary?.code.orEmpty()
                if (code.isNotEmpty()) {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.setPrimaryClip(ClipData.newPlainText("MonAvi", code))
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    state = state.copy(didCopy = true)
                    scope.launch {
                        delay(2_000)
                        state = state.copy(didCopy = false)
                    }
                }
            },
            share = { state.summary?.code?.let { context.shareText(referralShareMessage(state.reward, it)) } },
            codeChange = { state = state.copy(codeInput = ReferralRepository.normalized(it)) },
            submitCode = {
                val code = ReferralRepository.normalized(state.codeInput)
                if (code.length == ReferralRepository.CODE_LENGTH && !state.isApplying) {
                    scope.launch {
                        state = state.copy(isApplying = true)
                        val result = runCatching { ReferralRepository.apply(code) }
                        state = if (result.isSuccess) {
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            state.copy(
                                isApplying = false,
                                didApplyCode = true,
                                codeInput = "",
                                summary = runCatching { ReferralRepository.fetchSummary() }.getOrNull() ?: state.summary,
                            )
                        } else {
                            view.performHapticFeedback(HapticFeedbackConstants.REJECT)
                            state.copy(isApplying = false, applyErrorMessage = ReferralRepository.userMessage(result.exceptionOrNull()!!))
                        }
                    }
                }
            },
            dismissApplyError = { state = state.copy(applyErrorMessage = null) },
            dismissApplied = { state = state.copy(didApplyCode = false) },
        ),
    )
}

@Composable
fun ReferralContent(state: ReferralUiState, onBack: (() -> Unit)?, actions: ReferralActions) {
    val summary = state.summary
    val colors = MonAviTheme.colors
    when {
        summary != null -> SettingsPage(title = tr("Invita amigos"), onBack = onBack, large = false) {
            CodeSection(summary, state, actions)
            SettingsSection(header = tr("Tus invitaciones")) {
                LabeledRow(tr("Invitados"), summary.invited.toString())
                Sep(icon = false)
                LabeledRow(tr("Premiados"), summary.rewarded.toString())
                Sep(icon = false)
                LabeledRow(tr("Pendientes"), summary.pending.toString())
                Sep(icon = false)
                LabeledRow(tr("Cashback ganado"), Cashback.format(summary.pointsEarned), valueColor = MonAviBrand.primaryDark, valueBold = true)
            }
            SettingsSection(
                header = tr("Cómo funciona"),
                footer = tr("El cashback llega cuando tu amigo registra su primera factura y se confirma. Se premian hasta 10 invitaciones cada 30 días."),
            ) {
                RuleRow(Icons.Filled.IosShare, tr("Comparte tu código con tus amigos."))
                Sep()
                RuleRow(Icons.Filled.PersonAddAlt1, tr("Tu amigo lo usa al unirse y gana %@ de cashback.", state.reward.refereeText))
                Sep()
                RuleRow(Icons.Filled.MonetizationOn, tr("Tú ganas %@ de cashback por cada amigo.", state.reward.referrerText))
            }
            InvitedBySection(summary, state, actions)
        }
        state.loadErrorMessage != null -> SettingsPage(title = tr("Invita amigos"), onBack = onBack, large = false) {
            // ContentUnavailableView
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 120.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.WifiOff, null, tint = colors.secondaryLabel, modifier = Modifier.size(48.dp))
                Spacer(Modifier.size(4.dp))
                Text(tr("Algo salió mal"), style = MonAviTheme.type.title2.weight(FontWeight.Bold), color = colors.label)
                Text(state.loadErrorMessage, style = MonAviTheme.type.subheadline, color = colors.secondaryLabel, textAlign = TextAlign.Center)
                Spacer(Modifier.size(8.dp))
                MonAviButton(tr("Reintentar"), actions.retry)
            }
        }
        else -> SettingsPage(title = tr("Invita amigos"), onBack = onBack, large = false) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 240.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IosActivityIndicator()
                Text(tr("Cargando tu código…"), style = MonAviTheme.type.body, color = colors.secondaryLabel)
            }
        }
    }

    state.applyErrorMessage?.let {
        IosAlert(tr("No se pudo usar el código"), it, listOf(AlertButton("OK", bold = true, onClick = actions.dismissApplyError)), actions.dismissApplyError)
    }
    if (state.didApplyCode) {
        IosAlert(
            tr("¡Listo!"),
            tr("Ganarás %@ de cashback cuando registres tu primera factura y se confirme.", state.reward.refereeText),
            listOf(AlertButton("OK", bold = true, onClick = actions.dismissApplied)),
            actions.dismissApplied,
        )
    }
}

/** La tarjeta de tu código: fondo con el degradado de marca, sin márgenes internos de lista. */
@Composable
private fun CodeSection(summary: ReferralSummary, state: ReferralUiState, actions: ReferralActions) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = MonAviDimens.screenPadding)
            .clip(MonAviShapes.sm)
            .background(MonAviBrand.headerGradient)
            .padding(vertical = 20.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(Icons.Filled.CardGiftcard, null, tint = MonAviBrand.accentOnDark, modifier = Modifier.size(38.dp))
        Text(
            tr("Invita amigos y gana %@ de cashback", state.reward.referrerText),
            style = MonAviTheme.type.title3.rounded().weight(FontWeight.Bold),
            color = MonAviBrand.onDarkSurface,
            textAlign = TextAlign.Center,
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("Tu código"), style = MonAviTheme.type.caption.weight(FontWeight.SemiBold), color = MonAviBrand.onDarkSurface.copy(alpha = 0.75f))
            ScaledText(
                summary.code,
                style = systemFont(40f, FontWeight.ExtraBold, monospaced = true).copy(letterSpacing = 6.sp),
                color = MonAviBrand.onDarkSurface,
                minimumScaleFactor = 0.6f,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val enabled = summary.code.isNotEmpty()
            CapsuleAction(
                text = if (state.didCopy) tr("Copiado") else tr("Copiar"),
                icon = if (state.didCopy) Icons.Filled.Check else Icons.Filled.ContentCopy,
                fill = Color.White.copy(alpha = 0.18f),
                content = MonAviBrand.onDarkSurface,
                enabled = enabled,
                onClick = actions.copy,
                modifier = Modifier.weight(1f),
            )
            CapsuleAction(
                text = tr("Compartir"),
                icon = Icons.Filled.IosShare,
                fill = MonAviBrand.primary,
                content = Color.White,
                enabled = enabled,
                onClick = actions.share,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CapsuleAction(
    text: String,
    icon: ImageVector,
    fill: Color,
    content: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .pressable()
            .clip(MonAviShapes.capsule)
            .background(fill)
            .iosClickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = content, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MonAviTheme.type.subheadline.rounded().weight(FontWeight.SemiBold), color = content)
    }
}

@Composable
private fun RuleRow(icon: ImageVector, text: String) {
    ListRow(text, icon = icon)
}

@Composable
private fun InvitedBySection(summary: ReferralSummary, state: ReferralUiState, actions: ReferralActions) {
    val applied = summary.appliedCode
    if (!applied.isNullOrEmpty()) {
        SettingsSection(header = tr("¿Te invitó alguien?")) {
            ListRow(tr("Usaste el código %@", applied), icon = Icons.Filled.Verified)
        }
    } else if (summary.canApplyCode) {
        SettingsSection(
            header = tr("¿Te invitó alguien?"),
            footer = tr("Escribe el código de quien te invitó y gana %@ de cashback. Solo puedes usar un código, en tus primeros 7 días.", state.reward.refereeText),
        ) {
            FieldRow {
                Box {
                    if (state.codeInput.isEmpty()) {
                        Text(tr("Código de 6 caracteres"), style = MonAviTheme.type.body.monospaced(), color = MonAviTheme.colors.tertiaryLabel)
                    }
                    androidx.compose.foundation.text.BasicTextField(
                        value = state.codeInput,
                        onValueChange = actions.codeChange,
                        singleLine = true,
                        textStyle = MonAviTheme.type.body.monospaced().copy(color = MonAviTheme.colors.label),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(MonAviBrand.primary),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Ascii,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { actions.submitCode() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Sep(icon = false)
            ButtonRow(tr("Usar código"), actions.submitCode, enabled = state.canSubmitCode, centered = true, bold = true, loading = state.isApplying)
        }
    }
}
