package app.monavi.features.onboarding

import app.monavi.core.AppCountry
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.WavingHand
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.monavi.ui.components.EmojiParty
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.iosClickable
import app.monavi.ui.components.iosShadow
import app.monavi.ui.components.rememberCelebrationFeedback
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.IosMotion
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.bold
import app.monavi.ui.theme.monospacedDigit
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.monavi.core.i18n.tr

// El estudio financiero inicial (Features/Onboarding/OnboardingView.swift):
// 16 pasos cortos, encabezado con progreso, botón "Continuar" abajo y la
// fiesta de bienvenida al terminar.

/** Total de pasos (`totalSteps`). */
const val ONBOARDING_TOTAL_STEPS = 16

internal data class OnboardingStepInfo(val icon: ImageVector, val title: String, val subtitle: String)

internal fun onboardingStepInfo(step: Int): OnboardingStepInfo = when (step) {
    0 -> OnboardingStepInfo(Icons.Filled.WavingHand, tr("Bienvenido a MonAvi"), tr("Unas preguntas cortas y tu dinero queda organizado desde hoy."))
    1 -> OnboardingStepInfo(Icons.Filled.Person, tr("Sobre ti"), tr("Así te damos consejos para tu etapa de vida."))
    2 -> OnboardingStepInfo(Icons.Filled.AccountBalance, tr("Tus cuentas"), tr("¿Dónde tienes tu dinero hoy?"))
    3 -> OnboardingStepInfo(Icons.Filled.Work, tr("Tu ingreso fijo"), tr("Tu salario o lo que recibes siempre igual."))
    4 -> OnboardingStepInfo(Icons.AutoMirrored.Filled.TrendingUp, tr("Ingresos extra"), tr("Ventas, comisiones o trabajos por tu cuenta."))
    5 -> OnboardingStepInfo(Icons.Filled.Home, tr("Pagos del mes"), tr("Luz, agua, alquiler… te los recordamos a tiempo."))
    6 -> OnboardingStepInfo(Icons.Filled.SmartDisplay, tr("Suscripciones"), tr("Lo que se cobra solo cada mes."))
    7 -> OnboardingStepInfo(Icons.Filled.EventRepeat, tr("Otros pagos fijos"), tr("Colegio, mesada, préstamos…"))
    8 -> OnboardingStepInfo(Icons.Filled.CreditCard, tr("Tus deudas"), tr("Te decimos cuál conviene pagar primero."))
    9 -> OnboardingStepInfo(Icons.Filled.Payments, tr("Tus ahorros"), tr("Lo que ya tienes guardado o invertido."))
    10 -> OnboardingStepInfo(Icons.Filled.PieChart, tr("Al invertir"), tr("¿Cuánto riesgo te sientes cómodo tomando?"))
    11 -> OnboardingStepInfo(Icons.Filled.Flag, tr("Metas a corto plazo"), tr("Lo que quieres lograr este año."))
    12 -> OnboardingStepInfo(Icons.Filled.Terrain, tr("Metas a largo plazo"), tr("Lo que quieres lograr en 5 años o más."))
    13 -> OnboardingStepInfo(Icons.Filled.AccountBalanceWallet, tr("Presupuestos"), tr("Un límite al mes para lo que más gastas."))
    14 -> OnboardingStepInfo(Icons.Filled.Bolt, tr("Registra sin esfuerzo"), tr("MonAvi anota contigo, aun sin abrir la app."))
    else -> OnboardingStepInfo(Icons.Filled.AutoAwesome, tr("Tu foto financiera"), tr("Así empiezas. Ahora a mejorarla juntos."))
}

/**
 * El onboarding completo. Las acciones de la raíz (AppState de iOS) llegan como
 * parámetros: `offersCountryChoice`, `onApplyCountry`, `onStartFresh`
 * (`startFreshOnThisDevice`) y `onCompleted` (`markOnboardingCompleted`).
 */
@Composable
fun OnboardingScreen(
    userId: String?,
    offersCountryChoice: Boolean,
    onApplyCountry: (AppCountry) -> Unit,
    onStartFresh: () -> Unit,
    onCompleted: () -> Unit,
    viewModel: OnboardingViewModel = viewModel(),
    initialStep: Int = 0,
    initialCelebrating: Boolean = false,
    animateAppearance: Boolean = true,
) {
    var step by rememberSaveable { mutableStateOf(initialStep.coerceIn(0, ONBOARDING_TOTAL_STEPS - 1)) }
    var goingForward by remember { mutableStateOf(true) }
    var isCelebrating by rememberSaveable { mutableStateOf(initialCelebrating) }
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val colors = MonAviTheme.colors

    // Cuenta nueva o reiniciada desde el panel: nada de lo viejo de este teléfono.
    LaunchedEffect(Unit) { onStartFresh() }

    fun go(delta: Int) {
        val next = (step + delta).coerceIn(0, ONBOARDING_TOTAL_STEPS - 1)
        if (next == step) return
        focusManager.clearFocus()
        goingForward = delta > 0
        step = next
    }

    fun finish() {
        val id = userId ?: return
        scope.launch {
            // Primero la fiesta; al tocar "Empezar a ganar" entra a la app.
            if (viewModel.finish(id)) isCelebrating = true
        }
    }

    BackHandler(enabled = step > 0 && !isCelebrating) { go(-1) }

    Box(Modifier.fillMaxSize().background(colors.systemGroupedBackground)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0f to MonAviBrand.primary.copy(alpha = 0.14f), 0.5f to colors.systemGroupedBackground.copy(alpha = 0f))),
        )
        Column(Modifier.fillMaxSize()) {
            OnboardingHeader(step = step, onBack = { go(-1) }, animate = animateAppearance)
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = goingForward
                    (slideInHorizontally(IosMotion.snappy(0.35f)) { if (forward) it else -it } + fadeIn(IosMotion.easeInOut(0.2f)))
                        .togetherWith(slideOutHorizontally(IosMotion.snappy(0.35f)) { if (forward) -it / 3 else it / 3 } + fadeOut(IosMotion.easeInOut(0.2f)))
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "onboardingStep",
            ) { current ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 20.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    OnboardingStepContent(
                        step = current,
                        viewModel = viewModel,
                        offersCountryChoice = offersCountryChoice,
                        onApplyCountry = onApplyCountry,
                        animate = animateAppearance,
                    )
                }
            }
            OnboardingBottomBar(
                isLast = step == ONBOARDING_TOTAL_STEPS - 1,
                isSaving = viewModel.isSaving,
                onClick = { if (step == ONBOARDING_TOTAL_STEPS - 1) finish() else go(1) },
            )
        }

        AnimatedVisibility(isCelebrating, enter = fadeIn(IosMotion.easeInOut(0.35f)), exit = fadeOut(IosMotion.easeInOut(0.35f))) {
            OnboardingCelebration(name = viewModel.fullName.trim(), onStart = onCompleted, animate = animateAppearance)
        }
    }

    viewModel.errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { viewModel.errorMessage = null },
            title = { Text(tr("Algo salió mal"), style = MonAviTheme.type.headline, color = colors.label) },
            text = { Text(message, style = MonAviTheme.type.footnote, color = colors.label) },
            confirmButton = {
                TextButton(onClick = { viewModel.errorMessage = null }) {
                    Text("OK", style = MonAviTheme.type.body.weight(FontWeight.SemiBold), color = MonAviBrand.primary)
                }
            },
            containerColor = colors.secondarySystemGroupedBackground,
        )
    }
}

@Composable
private fun OnboardingHeader(step: Int, onBack: () -> Unit, animate: Boolean) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val info = onboardingStepInfo(step)
    val fraction = (step + 1).toFloat() / ONBOARDING_TOTAL_STEPS
    val progress by animateFloatAsState(fraction, if (animate) IosMotion.snappy() else IosMotion.snappy(0.01f), label = "progress")
    Column(
        Modifier
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .alpha(if (step > 0) 1f else 0f)
                    .clip(CircleShape)
                    .background(colors.secondarySystemGroupedBackground)
                    .iosClickable(enabled = step > 0, onClick = onBack)
                    .semantics { contentDescription = tr("Atrás") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.ChevronLeft, null, tint = colors.label, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(
                tr("Paso %@ de %@", (step + 1).toString(), ONBOARDING_TOTAL_STEPS.toString()),
                style = type.footnote.weight(FontWeight.SemiBold).monospacedDigit(),
                color = colors.secondaryLabel,
            )
        }

        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(MonAviBrand.primary.copy(alpha = 0.15f)),
        ) {
            Box(Modifier.width(maxWidth * progress).height(6.dp).clip(CircleShape).background(MonAviBrand.primary))
        }

        AnimatedContent(
            targetState = step,
            transitionSpec = { fadeIn(IosMotion.easeInOut(0.25f)) togetherWith fadeOut(IosMotion.easeInOut(0.25f)) },
            label = "stepTitle",
        ) { current ->
            val currentInfo = if (current == step) info else onboardingStepInfo(current)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                val tileShape = ContinuousRoundedShape(16.dp)
                Box(
                    Modifier
                        .size(54.dp)
                        .iosShadow(MonAviBrand.primary.copy(alpha = 0.25f), radius = 8.dp, y = 4.dp, shape = tileShape)
                        .clip(tileShape)
                        .background(MonAviBrand.headerGradient),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(currentInfo.icon, null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(currentInfo.title, style = type.title2.bold().rounded(), color = colors.label)
                    Text(currentInfo.subtitle, style = type.subheadline, color = colors.secondaryLabel)
                }
            }
        }
    }
}

@Composable
private fun OnboardingBottomBar(isLast: Boolean, isSaving: Boolean, onClick: () -> Unit) {
    val capsule = CircleShape
    Box(
        Modifier
            .fillMaxWidth()
            .background(MonAviTheme.colors.ultraThinMaterial)
            .navigationBarsPadding()
            .imePadding()
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 6.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .iosShadow(MonAviBrand.primary.copy(alpha = 0.3f), radius = 10.dp, y = 4.dp, shape = capsule)
                .clip(capsule)
                .background(MonAviBrand.primary)
                .iosClickable(enabled = !isSaving, onClick = onClick)
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isSaving) {
                IosActivityIndicator(color = Color.White)
            } else {
                Text(if (isLast) tr("Terminar") else tr("Continuar"), style = MonAviTheme.type.headline, color = Color.White)
                Icon(
                    if (isLast) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward,
                    null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Fiesta de bienvenida (OnboardingCelebrationView): lluvia de emojis y lo que
 * viene. "Empezar a ganar" entra a la app.
 */
@Composable
internal fun OnboardingCelebration(name: String, onStart: () -> Unit, animate: Boolean = true) {
    val type = MonAviTheme.type
    val appear = remember { Animatable(if (animate) 0f else 1f) }
    val feedback = if (animate) rememberCelebrationFeedback() else null
    LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        feedback?.playCelebration()
        delay(150)
        appear.animateTo(1f, IosMotion.spring(response = 0.6f, dampingFraction = 0.6f))
    }
    val progress = appear.value
    val visible = progress.coerceIn(0f, 1f)

    Box(Modifier.fillMaxSize().background(MonAviBrand.headerGradient)) {
        EmojiParty(Modifier.fillMaxSize())
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Spacer(Modifier.weight(1f))
            Text(
                "🎁",
                fontSize = 84.sp,
                modifier = Modifier.graphicsLayer {
                    val scale = 0.2f + 0.8f * progress
                    scaleX = scale
                    scaleY = scale
                    rotationZ = -30f * (1f - progress)
                },
            )
            Column(
                Modifier.graphicsLayer {
                    alpha = visible
                    translationY = (1f - progress) * 20.dp.toPx()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    if (name.isEmpty()) tr("¡Todo listo!") else tr("¡Todo listo, %@!", name),
                    style = type.largeTitle.weight(FontWeight.ExtraBold).rounded(),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Text(
                    tr("Estás a punto de empezar a ganar premios."),
                    style = type.title3.weight(FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.9f),
                    textAlign = TextAlign.Center,
                )
            }
            Column(
                Modifier
                    .graphicsLayer {
                        alpha = visible
                        translationY = (1f - progress) * 30.dp.toPx()
                    }
                    .fillMaxWidth()
                    .clip(ContinuousRoundedShape(22.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Perk("🧾", tr("Escanea tus facturas y gana cashback"))
                Perk("🔓", tr("Desbloquea descuentos y bonos en comercios aliados"))
                Perk("🏆", tr("Gana cupones por tus buenos hábitos"))
            }
            Spacer(Modifier.weight(1f))
            val capsule = CircleShape
            Row(
                Modifier
                    .graphicsLayer { alpha = visible }
                    .fillMaxWidth()
                    .iosShadow(Color.Black.copy(alpha = 0.2f), radius = 12.dp, y = 6.dp, shape = capsule)
                    .clip(capsule)
                    .background(Color.White)
                    .iosClickable(onClick = onStart)
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("Empezar a ganar"), style = type.headline, color = MonAviBrand.primaryDark)
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = MonAviBrand.primaryDark, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun Perk(emoji: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, fontSize = 22.sp)
        Text(text, style = MonAviTheme.type.body.weight(FontWeight.SemiBold), color = Color.White)
    }
}
