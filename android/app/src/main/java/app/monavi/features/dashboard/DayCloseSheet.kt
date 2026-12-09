package app.monavi.features.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.i18n.tr
import app.monavi.features.settings.IosSheet
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import java.math.BigDecimal

/** DayCloseSummaryView.swift: "Tu día" al cerrar el día (o "Tu día de ayer" al abrir). */
@Composable
internal fun DayCloseSummarySheet(summary: DayCloseSummary, onDismiss: () -> Unit) {
    IosSheet(onDismissRequest = onDismiss) {
        DayCloseSummaryContent(summary, onDismiss)
    }
}

@Composable
internal fun DayCloseSummaryContent(summary: DayCloseSummary, onDone: () -> Unit) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val net = summary.income - summary.expense
    Column(Modifier.fillMaxWidth().fillMaxHeight().navigationBarsPadding().padding(bottom = 20.dp)) {
        // Título grande de la barra de navegación.
        Text(
            if (summary.headline == null) tr("Tu día") else tr("Tu día de ayer"),
            style = type.largeTitle.weight(FontWeight.Bold),
            color = colors.label,
            modifier = Modifier.padding(start = 16.dp, top = 56.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        ) {
            summary.headline?.let { headline ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(headline, style = type.headline, color = colors.label, textAlign = TextAlign.Center)
                    summary.dayLabel?.let { Text(it, style = type.subheadline, color = colors.secondaryLabel, textAlign = TextAlign.Center) }
                }
            }
            Text(summary.mood.emoji, fontSize = 64.sp)
            Column(Modifier.padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(summary.mood.title, style = type.largeTitle.weight(FontWeight.Bold), color = colors.label, textAlign = TextAlign.Center)
                Text(summary.mood.message, style = type.subheadline, color = colors.secondaryLabel, textAlign = TextAlign.Center)
            }
            Column(
                Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .background(colors.secondarySystemBackground, RoundedCornerShape(16.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SummaryRow(tr("Vendiste / cobraste"), summary.income, colors.systemGreen)
                SummaryRow(tr("Gastaste"), summary.expense.negate(), colors.systemRed)
                HorizontalDivider(color = colors.separator)
                SummaryRow(tr("Te quedo en el bolsillo"), net, if (net.signum() >= 0) colors.systemGreen else colors.systemRed, emphasized = true)
            }
        }
        Box(
            Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .height(50.dp)
                .background(MonAviBrand.primary, RoundedCornerShape(25.dp))
                .clickable(onClick = onDone),
            contentAlignment = Alignment.Center,
        ) {
            Text(tr("Listo"), style = type.headline, color = Color.White)
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: BigDecimal, color: Color, emphasized: Boolean = false) {
    val type = MonAviTheme.type
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = if (emphasized) type.headline else type.subheadline, color = MonAviTheme.colors.label)
        Spacer(Modifier.weight(1f))
        Text(
            money(value),
            style = if (emphasized) type.title3.weight(FontWeight.Bold) else type.subheadline.weight(FontWeight.Medium),
            color = color,
        )
    }
}
