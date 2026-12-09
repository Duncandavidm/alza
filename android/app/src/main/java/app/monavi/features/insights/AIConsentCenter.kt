package app.monavi.features.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.monavi.core.Config
import app.monavi.core.L
import app.monavi.core.i18n.tr
import app.monavi.data.Backend
import app.monavi.data.model.ConsentPurpose
import app.monavi.data.repo.ConsentRepository
import app.monavi.features.settings.IosSheet
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.MonAviButton
import app.monavi.ui.components.MonAviButtonSize
import app.monavi.ui.components.MonAviButtonStyle
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

// Port de MonAvi/Core/AIConsentCenter.swift (no está en core/: presenta UI).

/**
 * Permiso para usar IA de terceros (Claude, de Anthropic). La primera vez que la persona usa
 * una función con IA se muestra [AIConsentSheet] encima de lo que esté abierto (un
 * [AIConsentHost] montado). La decisión se guarda en `user_consents` (propósito 'ia').
 */
object AIConsentCenter {
    private val cache = mutableMapOf<String, Boolean>()
    private val waiters = mutableListOf<CompletableDeferred<Boolean>>()
    private val pending = MutableStateFlow<String?>(null)
    private var hosts = 0

    /** userId al que se le está pidiendo permiso (lo pinta [AIConsentHost]). */
    val presentedFor: StateFlow<String?> get() = pending

    /** Mensaje cuando la persona elige "Ahora no". */
    val declinedMessage: String
        get() = L("Para usar esta función necesitas permitir el uso de IA. Puedes activarlo en Ajustes > Privacidad.")

    /** Lo llama el interruptor de Ajustes al cambiar la decisión. */
    fun setCached(granted: Boolean, userId: String) {
        cache[userId.lowercase()] = granted
    }

    /** true si ya hay permiso vigente (no pregunta nada). */
    suspend fun hasConsent(userId: String? = Backend.userId): Boolean {
        val id = userId?.lowercase() ?: return false
        cache[id]?.let { return it }
        val decision = runCatching { ConsentRepository.current(id, ConsentPurpose.IA) }.getOrNull() ?: return false
        cache[id] = decision.granted
        return decision.granted
    }

    /** true si hay permiso; si no, lo pide (si hay un [AIConsentHost] montado) y espera. */
    suspend fun requestIfNeeded(userId: String? = Backend.userId): Boolean {
        if (hasConsent(userId)) return true
        val id = userId ?: return false
        if (hosts == 0) return false
        val waiter = CompletableDeferred<Boolean>()
        waiters += waiter
        if (pending.value == null) pending.value = id
        return waiter.await()
    }

    internal suspend fun allow(userId: String): Boolean = try {
        ConsentRepository.record(userId, ConsentPurpose.IA, true)
        cache[userId.lowercase()] = true
        finish(true)
        true
    } catch (e: Exception) {
        false
    }

    internal fun decline() = finish(false)

    private fun finish(granted: Boolean) {
        pending.value = null
        val toResume = waiters.toList()
        waiters.clear()
        toResume.forEach { it.complete(granted) }
    }

    internal fun attachHost() { hosts++ }

    internal fun detachHost() {
        hosts = maxOf(0, hosts - 1)
        if (hosts == 0 && pending.value != null) finish(false)
    }

    /** Pruebas: olvida la caché. */
    fun resetForTests() {
        cache.clear()
        finish(false)
        hosts = 0
    }
}

/**
 * true debajo del host de toda la app (`MainScreen` monta [AIConsentHost] una sola vez, como
 * iOS presenta la hoja sobre lo que esté abierto): los de las pantallas no se montan otra vez.
 */
val LocalAIConsentHostMounted = staticCompositionLocalOf { false }

/**
 * Monta la hoja de permiso de IA cuando [AIConsentCenter.requestIfNeeded] la pide. No hace nada si
 * ya hay uno montado más arriba ([LocalAIConsentHostMounted]).
 */
@Composable
fun AIConsentHost() {
    if (LocalAIConsentHostMounted.current) return
    DisposableEffect(Unit) {
        AIConsentCenter.attachHost()
        onDispose { AIConsentCenter.detachHost() }
    }
    val userId by AIConsentCenter.presentedFor.collectAsState()
    val scope = rememberCoroutineScope()
    userId?.let { id ->
        IosSheet(onDismissRequest = {}, dismissible = false) {
            AIConsentSheet(
                onAllow = { AIConsentCenter.allow(id) },
                onDecline = { AIConsentCenter.decline() },
                launch = { block -> scope.launch { block() } },
            )
        }
    }
}

/** Pantalla de permiso de IA (una sola vez). */
@Composable
fun AIConsentSheet(
    onAllow: suspend () -> Boolean,
    onDecline: () -> Unit,
    launch: (suspend () -> Unit) -> Unit,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val uriHandler = LocalUriHandler.current
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Icon(Icons.Filled.AutoAwesome, null, tint = MonAviBrand.primary, modifier = Modifier.padding(top = 8.dp).size(44.dp))
            Text(tr("Funciones con IA"), style = type.title2.weight(FontWeight.Bold).rounded(), color = colors.label)
            Text(
                buildAnnotatedString {
                    // Las partes entre ** van en negrita (como el Markdown de iOS).
                    tr("Para responder tus preguntas, preparar tu análisis y entender tus notas por voz, MonAvi usa **Claude**, la inteligencia artificial de **Anthropic**.")
                        .split("**")
                        .forEachIndexed { index, part ->
                            if (index % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part)
                        }
                },
                style = type.body,
                color = colors.label,
            )
            ConsentItem(
                Icons.Filled.UploadFile,
                L("Qué se envía"),
                L("Solo lo necesario para responder: tu perfil (nombre, edad, ocupación y metas), tus cuentas, movimientos, presupuestos, deudas y cuentas por pagar, y lo que escribes o dices. Nunca tu correo ni tu contraseña."),
            )
            ConsentItem(Icons.Filled.Shield, L("Cómo se usa"), L("Anthropic procesa los datos para generar la respuesta y no los usa para entrenar sus modelos."))
            ConsentItem(
                Icons.Filled.PanTool,
                L("Tú decides"),
                L("Sin tu permiso no se envía nada. Lo puedes cambiar cuando quieras en Ajustes > Privacidad. El resto de la app funciona igual."),
            )
            errorMessage?.let { Text(it, style = type.footnote, color = colors.systemRed) }
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MonAviButton(
                    tr("Permitir"),
                    onClick = {
                        launch {
                            isSaving = true
                            errorMessage = null
                            val ok = onAllow()
                            isSaving = false
                            if (!ok) errorMessage = L("No se pudo guardar. Revisa tu conexión e intenta de nuevo.")
                        }
                    },
                    style = MonAviButtonStyle.Prominent,
                    size = MonAviButtonSize.Large,
                    enabled = !isSaving,
                    fillMaxWidth = true,
                )
                MonAviButton(
                    tr("Ahora no"),
                    onClick = onDecline,
                    style = MonAviButtonStyle.Bordered,
                    size = MonAviButtonSize.Large,
                    enabled = !isSaving,
                    fillMaxWidth = true,
                )
            }
            Text(
                tr("Ver política de privacidad"),
                style = type.footnote,
                color = MonAviBrand.primary,
                modifier = Modifier.align(Alignment.CenterHorizontally).iosClickable { uriHandler.openUri(Config.PRIVACY_POLICY_URL) },
            )
            Spacer(Modifier.height(8.dp))
        }
        if (isSaving) IosActivityIndicator(Modifier.align(Alignment.Center))
    }
}

@Composable
private fun ConsentItem(icon: ImageVector, title: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MonAviBrand.primary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold), color = MonAviTheme.colors.label)
            Text(text, style = MonAviTheme.type.subheadline, color = MonAviTheme.colors.secondaryLabel)
        }
    }
}
