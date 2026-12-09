package app.monavi.features.levels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.monavi.core.L
import app.monavi.core.levels.HabitBadge
import app.monavi.core.levels.HabitEngine
import app.monavi.data.Backend
import app.monavi.data.model.SavingsGoal
import app.monavi.features.insights.ContentUnavailable
import app.monavi.features.insights.money
import app.monavi.features.savings.SavingsGoalsScreen
import app.monavi.features.settings.SettingsPage
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.IosProgressBar
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.monospacedDigit
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.systemFont
import app.monavi.ui.theme.weight
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// Port de MonAvi/Features/Levels/LevelsView.swift ("Nivel e insignias").

/** Entrada pública: "Nivel e insignias". En iOS 1.1.5 ninguna pantalla la abre, pero existe. */
@Composable
fun LevelsEntry(onBack: () -> Unit) {
    LevelsScreen(onBack)
}

@Composable
fun LevelsScreen(onBack: (() -> Unit)?, viewModel: LevelsViewModel = viewModel()) {
    var showingGoals by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { Backend.userId?.let { viewModel.refresh(it) } }
    if (showingGoals) {
        SavingsGoalsScreen(onBack = { showingGoals = false })
        return
    }
    LevelsContent(
        progress = viewModel.progress,
        goalsById = viewModel.goalsById,
        isLoading = viewModel.isLoading,
        errorMessage = viewModel.errorMessage,
        onBack = onBack,
        onOpenGoals = { showingGoals = true },
    )
}

/** LevelsView sin estado (también la usan las capturas). */
@Composable
fun LevelsContent(
    progress: HabitEngine.Progress?,
    goalsById: Map<String, SavingsGoal>,
    isLoading: Boolean,
    errorMessage: String?,
    onBack: (() -> Unit)?,
    onOpenGoals: () -> Unit = {},
) {
    SettingsPage(title = "Nivel e insignias", onBack = onBack, large = false) {
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when {
                progress != null -> {
                    LevelCard(progress)
                    Disclaimer()
                    BadgesSection(progress)
                    SourcesSection(progress)
                    SavingsSection(progress, goalsById, onOpenGoals)
                    RulesSection()
                }
                isLoading -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { IosActivityIndicator() }
                errorMessage != null -> ContentUnavailable("No se pudo cargar", Icons.Filled.Warning, errorMessage)
            }
        }
    }
}

@Composable
private fun LevelCard(progress: HabitEngine.Progress) {
    val level = progress.level
    val type = MonAviTheme.type
    val onDark = MonAviBrand.onDarkSurface
    Column(
        Modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedShape(28.dp))
            .background(MonAviBrand.headerGradient)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(level.emoji, fontSize = 56.sp)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Nivel ${level.number}", style = type.subheadline.weight(FontWeight.SemiBold), color = onDark.copy(alpha = 0.8f))
            Text(level.name, style = systemFont(30f, FontWeight.Bold).rounded(), color = onDark)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            IosProgressBar(level.progress(progress.totalXP).toFloat(), tint = MonAviBrand.accentOnDark, track = onDark.copy(alpha = 0.25f))
            Row {
                val captionStyle = type.caption.weight(FontWeight.Medium)
                Text("${progress.totalXP} puntos ganados", style = captionStyle, color = onDark.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
                val next = level.nextLevelXP
                Text(
                    if (next != null) "Faltan ${maxOf(0, next - progress.totalXP)} puntos para el nivel ${level.number + 1}" else "¡Nivel máximo!",
                    style = captionStyle,
                    color = onDark.copy(alpha = 0.85f),
                    textAlign = TextAlign.End,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Stat("${progress.currentStreak}", if (progress.currentStreak == 1) L("día seguido 🔥") else L("días seguidos 🔥"))
            Box(Modifier.width(0.5.dp).height(32.dp).background(onDark.copy(alpha = 0.3f)))
            Stat("${progress.earnedBadges.size}/${progress.badges.size}", "insignias")
            Box(Modifier.width(0.5.dp).height(32.dp).background(onDark.copy(alpha = 0.3f)))
            Stat("${progress.xpThisMonth}/${HabitEngine.Rules.monthlyXPCap}", L("puntos este mes"))
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Stat(value: String, label: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, style = MonAviTheme.type.headline.monospacedDigit(), color = MonAviBrand.onDarkSurface)
        Text(label, style = MonAviTheme.type.caption2, color = MonAviBrand.onDarkSurface.copy(alpha = 0.8f), maxLines = 1)
    }
}

@Composable
private fun Disclaimer() {
    Row(
        Modifier.fillMaxWidth().clip(ContinuousRoundedShape(20.dp)).background(MonAviTheme.colors.secondarySystemGroupedBackground).padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Filled.Info, null, tint = MonAviBrand.primary, modifier = Modifier.size(16.dp).padding(top = 1.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            "Tus puntos se ganan con buenos hábitos y se canjean en los comercios aliados que aceptan puntos. El cashback viene de tus facturas.",
            style = MonAviTheme.type.footnote,
            color = MonAviTheme.colors.secondaryLabel,
        )
    }
}

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(ContinuousRoundedShape(20.dp)).background(MonAviTheme.colors.secondarySystemGroupedBackground).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = MonAviTheme.type.headline, color = MonAviTheme.colors.label)
        content()
    }
}

/** `LazyVGrid(columns: [GridItem(.adaptive(minimum: 100), spacing: 12)])`. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BadgesSection(progress: HabitEngine.Progress) {
    Card(L("Insignias")) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = 3) {
            progress.badges.forEach { BadgeCell(it, Modifier.weight(1f)) }
            repeat((3 - progress.badges.size % 3) % 3) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private val GrayscalePaint = Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }

@Composable
private fun BadgeCell(badge: HabitBadge, modifier: Modifier) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Column(
        modifier
            .heightIn(min = 150.dp)
            .clip(ContinuousRoundedShape(16.dp))
            .background(colors.tertiarySystemGroupedBackground)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(if (badge.isEarned) MonAviBrand.primary.copy(alpha = 0.15f) else colors.tertiarySystemFill)
                .border(2.dp, if (badge.isEarned) MonAviBrand.primary else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                badge.emoji,
                fontSize = 34.sp,
                modifier = if (badge.isEarned) Modifier else Modifier.drawWithContent {
                    drawIntoCanvas { canvas ->
                        canvas.saveLayer(Rect(0f, 0f, size.width, size.height), GrayscalePaint)
                        drawContent()
                        canvas.restore()
                    }
                }.alpha(0.4f),
            )
        }
        Text(badge.title, style = type.caption.weight(FontWeight.SemiBold), color = colors.label, textAlign = TextAlign.Center, maxLines = 2)
        if (badge.isEarned) {
            Text("¡Ganada!", style = type.caption2.weight(FontWeight.SemiBold), color = MonAviBrand.primary)
        } else {
            IosProgressBar(badge.progress.toFloat())
            Text("${minOf(badge.current, badge.target)}/${badge.target}", style = type.caption2.monospacedDigit(), color = colors.secondaryLabel)
        }
    }
}

@Composable
private fun SourcesSection(progress: HabitEngine.Progress) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Card(L("Cómo ganas puntos")) {
        Column {
            val sources = HabitEngine.XPSource.entries
            sources.forEach { source ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) { Text(source.emoji, style = type.title3) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(source.title, style = type.subheadline.weight(FontWeight.SemiBold), color = colors.label)
                        Text(source.rule, style = type.caption, color = colors.secondaryLabel)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("${progress.xpBySource[source] ?: 0} pts", style = type.subheadline.weight(FontWeight.SemiBold).monospacedDigit(), color = MonAviBrand.primary)
                }
                if (source != sources.last()) Box(Modifier.fillMaxWidth().height(0.5.dp).background(colors.separator))
            }
            Text(
                "Desglose estimado con tus datos en este teléfono. Tu saldo y tu nivel los calcula MonAvi una vez al día.",
                style = type.caption2,
                color = colors.secondaryLabel,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

private val MaturesFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("es-US"))

/** "Madura el 9 dic" (`.dateTime.day().month(.abbreviated)` con `.monavi`). */
internal fun maturesText(date: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
    L("Madura el %@", MaturesFormatter.format(date.atZone(zone)).replace(".", ""))

@Composable
private fun SavingsSection(progress: HabitEngine.Progress, goalsById: Map<String, SavingsGoal>, onOpenGoals: () -> Unit) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Card(L("Tus aportes de ahorro")) {
        Column {
            if (progress.contributionReviews.isEmpty()) {
                Text(
                    "Todavía no tienes aportes. Crea una meta y aparta algo cada semana: cada aporte que se quede 30 días sin retirarse te da puntos.",
                    style = type.footnote,
                    color = colors.secondaryLabel,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            } else {
                val shown = progress.contributionReviews.take(10)
                shown.forEach { review ->
                    ContributionRow(review, goalsById[review.contribution.goalId])
                    if (review.id != shown.last().id) Box(Modifier.fillMaxWidth().height(0.5.dp).background(colors.separator))
                }
            }
            Row(Modifier.padding(top = 10.dp).iosClickable(onClick = onOpenGoals), verticalAlignment = Alignment.CenterVertically) {
                Text("Ir a mis metas de ahorro", style = type.subheadline.weight(FontWeight.SemiBold), color = MonAviBrand.primary)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Filled.ChevronRight, null, tint = MonAviBrand.primary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun ContributionRow(review: HabitEngine.ContributionReview, goal: SavingsGoal?) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val (text, icon, color) = when (val status = review.status) {
        HabitEngine.ContributionStatus.Matured -> Triple(L("Maduró: cuenta para tu nivel"), Icons.Filled.Verified, MonAviBrand.primary)
        is HabitEngine.ContributionStatus.Maturing -> Triple(maturesText(status.on), Icons.Filled.HourglassEmpty, colors.secondaryLabel)
        HabitEngine.ContributionStatus.Broken -> Triple(L("No cuenta: retiraste antes de 30 días"), Icons.Filled.Cancel, MonAviBrand.alert)
        HabitEngine.ContributionStatus.Unbacked -> Triple(L("No cuenta: no cuadra con tus ingresos y gastos de ese mes"), Icons.Filled.Error, MonAviBrand.alert)
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(goal?.emoji ?: "🎯", style = type.title3)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(goal?.name ?: L("Meta eliminada"), style = type.subheadline.weight(FontWeight.Medium), color = colors.label, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusIcon(icon, color)
                Text(text, style = type.caption, color = color)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(money(review.contribution.amount), style = type.subheadline.weight(FontWeight.SemiBold), color = colors.label)
    }
}

@Composable
private fun StatusIcon(icon: ImageVector, tint: Color) {
    Icon(icon, null, tint = tint, modifier = Modifier.size(12.dp))
    Spacer(Modifier.width(4.dp))
}

@Composable
private fun RulesSection() {
    Card(L("Para que tu ahorro cuente")) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RuleRow(L("Se premia la constancia, no el monto: apartar $5 cada semana vale lo mismo que apartar $500."))
            RuleRow(L("Lo que ahorras en un mes tiene que caber en lo que registraste ese mes (ingresos menos gastos). Anota tus ingresos."))
            RuleRow(L("Un aporte cuenta cuando pasan 30 días sin retirar dinero de esa meta."))
            RuleRow(L("Los días anotados se cuentan el día que anotas, no la fecha que le pones al movimiento."))
            RuleRow(L("Puedes ganar hasta %@ puntos por mes.", "${HabitEngine.Rules.monthlyXPCap}"))
        }
    }
}

@Composable
private fun RuleRow(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(Icons.Filled.CheckCircle, null, tint = MonAviBrand.primary, modifier = Modifier.size(14.dp).padding(top = 1.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MonAviTheme.type.footnote, color = MonAviTheme.colors.secondaryLabel)
    }
}
