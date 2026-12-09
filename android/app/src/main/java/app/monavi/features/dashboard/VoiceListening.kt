package app.monavi.features.dashboard

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.monavi.core.CategoryDisplay
import app.monavi.core.i18n.tr
import app.monavi.core.voice.VoiceAnswer
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.MonAviButton
import app.monavi.ui.components.MonAviButtonSize
import app.monavi.ui.components.MonAviButtonStyle
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.monospacedDigit
import app.monavi.ui.theme.weight

/** Estado que la pantalla de escucha necesita (lo da [VoiceTransactionRecognizer]). */
data class ListeningState(
    val isRecording: Boolean,
    val isProcessing: Boolean,
    val isAnswering: Boolean,
    val liveTranscript: String,
    val errorMessage: String?,
    val answer: VoiceAnswer?,
)

internal fun VoiceTransactionRecognizer.listeningState() =
    ListeningState(isRecording, isProcessing, isAnswering, liveTranscript, errorMessage, answer)

/** VoiceListeningView.swift: micrófono que late, lo que vas diciendo y el error si no entendió. */
@Composable
internal fun VoiceListeningView(
    state: ListeningState,
    onFinish: () -> Unit,
    onRetry: () -> Unit,
    onType: () -> Unit,
    onClose: (() -> Unit)? = null,
    hint: String = tr("Di algo como «Gasté 12 dólares en el súper» o pregunta «¿Cuánto gasté en súper este mes?»."),
) {
    val shownAnswer = if (state.isRecording || state.isProcessing) null else state.answer
    if (shownAnswer != null) {
        VoiceAnswerContent(shownAnswer, onDone = onClose ?: onType, onAskAgain = onRetry, onType = onType)
        return
    }
    val colors = MonAviTheme.colors
    val hasError = state.errorMessage != null && !state.isRecording && !state.isProcessing
    val title = when {
        state.isAnswering -> tr("Buscando la respuesta…")
        state.isProcessing -> tr("Entendiendo lo que dijiste…")
        state.isRecording -> if (state.liveTranscript.isEmpty()) tr("Te escucho…") else tr("Sigue, te escucho…")
        hasError -> tr("No te entendí")
        else -> tr("Preparando el micrófono…")
    }
    Column(
        Modifier.fillMaxSize().background(colors.systemBackground).navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Spacer(Modifier.weight(1f))
        MicCircle(state.isRecording, state.isProcessing, hasError)
        Column(Modifier.padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MonAviTheme.type.title2.weight(FontWeight.Bold), color = colors.label, textAlign = TextAlign.Center)
            when {
                state.liveTranscript.isNotEmpty() -> Text("“${state.liveTranscript}”", style = MonAviTheme.type.title3, color = colors.label, textAlign = TextAlign.Center, maxLines = 4)
                hasError -> Text(state.errorMessage!!, style = MonAviTheme.type.body, color = MonAviBrand.alert, textAlign = TextAlign.Center)
                else -> Text(hint, style = MonAviTheme.type.body, color = colors.secondaryLabel, textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.weight(1f))
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (hasError) {
                MonAviButton(tr("Intentar de nuevo"), onRetry, size = MonAviButtonSize.Large, fillMaxWidth = true, leadingIcon = Icons.Filled.Mic)
            } else if (state.isRecording) {
                MonAviButton(tr("Listo"), onFinish, size = MonAviButtonSize.Large, fillMaxWidth = true, enabled = state.liveTranscript.isNotEmpty())
            }
            Text(
                tr("Prefiero escribirlo"),
                style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold),
                color = if (state.isProcessing) colors.tertiaryLabel else MonAviBrand.primary,
                modifier = Modifier.iosClickable(enabled = !state.isProcessing, onClick = onType).padding(6.dp),
            )
        }
    }
}

@Composable
internal fun MicCircle(isRecording: Boolean, isProcessing: Boolean, hasError: Boolean) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(0.92f, 1.12f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse")
    Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(180.dp).scale(if (isRecording) pulse else 0.92f).clip(CircleShape).background(MonAviBrand.primary.copy(alpha = 0.15f)))
        Box(Modifier.size(110.dp).clip(CircleShape).background(if (hasError) MonAviBrand.alert else MonAviBrand.primary))
        if (isProcessing) IosActivityIndicator(size = 36.dp, color = Color.White)
        else Icon(if (isRecording) Icons.Filled.GraphicEq else Icons.Filled.Mic, null, tint = Color.White, modifier = Modifier.size(48.dp))
    }
}

/** VoiceAnswerContent: la respuesta a una pregunta dicha, con el desglose por categoría. */
@Composable
internal fun VoiceAnswerContent(answer: VoiceAnswer, onDone: () -> Unit, onAskAgain: () -> Unit, onType: () -> Unit) {
    val colors = MonAviTheme.colors
    val big = answer.breakdown.isEmpty()
    Column(Modifier.fillMaxSize().background(colors.systemBackground).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.padding(top = if (big) 60.dp else 24.dp).size(if (big) 110.dp else 72.dp).clip(CircleShape).background(MonAviBrand.primary), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(if (big) 48.dp else 32.dp))
            }
            Column(Modifier.padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("“${answer.question}”", style = MonAviTheme.type.subheadline, color = colors.secondaryLabel, textAlign = TextAlign.Center, maxLines = 3)
                Text(answer.answer, style = MonAviTheme.type.title3.weight(FontWeight.SemiBold), color = colors.label, textAlign = TextAlign.Center)
            }
            if (!big) {
                Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(ContinuousRoundedShape(16.dp)).background(colors.secondarySystemBackground)) {
                    answer.breakdown.forEach { item ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(CategoryDisplay.emoji(item.category) ?: "🏷️", style = MonAviTheme.type.subheadline)
                            Text(CategoryDisplay.label(item.category), style = MonAviTheme.type.subheadline, color = colors.label, maxLines = 1, modifier = Modifier.weight(1f))
                            Text(money(item.amount), style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold).monospacedDigit(), color = colors.label)
                        }
                        HorizontalDivider(Modifier.padding(start = 14.dp), thickness = 0.5.dp, color = colors.separator)
                    }
                    answer.total?.let { total ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Text(tr("Total"), style = MonAviTheme.type.subheadline.weight(FontWeight.Bold), color = colors.label, modifier = Modifier.weight(1f))
                            Text(money(total), style = MonAviTheme.type.subheadline.weight(FontWeight.Bold).monospacedDigit(), color = colors.label)
                        }
                    }
                }
            }
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MonAviButton(tr("Listo"), onDone, size = MonAviButtonSize.Large, fillMaxWidth = true)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AnswerActionButton(tr("Preguntar otra cosa"), Icons.Filled.Mic, onAskAgain, Modifier.weight(1f))
                AnswerActionButton(tr("Anotar"), Icons.Filled.EditNote, onType, Modifier.weight(1f))
            }
        }
    }
}

/**
 * Botón `.bordered` de 44 pt de la respuesta. El texto va en una sola línea y se achica si no
 * cabe, como el `Label` de iOS en media pantalla.
 */
@androidx.compose.runtime.Composable
private fun AnswerActionButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier) {
    val type = MonAviTheme.type
    val base = type.subheadline.weight(androidx.compose.ui.text.font.FontWeight.SemiBold)
    var fontScale by androidx.compose.runtime.remember(text) { androidx.compose.runtime.mutableFloatStateOf(1f) }
    Row(
        modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(MonAviBrand.primary.copy(alpha = 0.15f))
            .iosClickable(pressedAlpha = 0.7f, onClick = onClick)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = MonAviBrand.primary)
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = base.copy(fontSize = base.fontSize * fontScale),
            color = MonAviBrand.primary,
            maxLines = 1,
            softWrap = false,
            onTextLayout = { if (it.didOverflowWidth && fontScale > 0.7f) fontScale -= 0.05f },
        )
    }
}

/** Un reconocedor por pantalla, con el motor de Android (SpeechRecognizer). */
@androidx.compose.runtime.Composable
internal fun rememberVoiceRecognizer(backend: DashboardBackend, engine: SpeechEngine? = null): VoiceTransactionRecognizer {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val userId = currentUserId()
    val latestUserId = androidx.compose.runtime.rememberUpdatedState(userId)
    val recognizer = androidx.compose.runtime.remember {
        VoiceTransactionRecognizer(engine ?: AndroidSpeechEngine(context.applicationContext), backend, { latestUserId.value }, scope)
    }
    androidx.compose.runtime.DisposableEffect(recognizer) { onDispose { recognizer.cancel() } }
    return recognizer
}

/**
 * Pide el permiso de micrófono (en iOS lo pide el sistema la primera vez que se graba).
 * Devuelve la acción que lo pide y luego llama a [onResult].
 */
@androidx.compose.runtime.Composable
internal fun rememberMicPermission(onResult: (Boolean) -> Unit): () -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    val latest = androidx.compose.runtime.rememberUpdatedState(onResult)
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted -> latest.value(granted) }
    return {
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) latest.value(true) else runCatching { launcher.launch(android.Manifest.permission.RECORD_AUDIO) }.onFailure { latest.value(false) }
    }
}
