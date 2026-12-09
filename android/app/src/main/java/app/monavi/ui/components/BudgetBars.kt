package app.monavi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.monavi.core.i18n.tr
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import java.util.Locale

/** Semáforo de un presupuesto (`BudgetProgress.status` de iOS). */
enum class BudgetChipStatus { OnTrack, Warning, Over }

/** Datos planos de una barra de presupuesto (sin depender de la capa de datos). */
@Immutable
data class BudgetBarItem(
    val id: String,
    val emoji: String,
    val spent: Double,
    val ratio: Double,
    val status: BudgetChipStatus,
    val color: Color,
)

/**
 * La barra "candy" de presupuesto (Features/Dashboard/BudgetCandyBar.swift): pastilla vertical
 * rellena hasta donde vas, con contorno punteado del 100 % (si te pasas, se llena y cambia a
 * rojo ladrillo). Debajo: emoji, monto compacto y porcentaje.
 */
@Composable
fun BudgetCandyBar(
    item: BudgetBarItem,
    modifier: Modifier = Modifier,
    height: Dp = 130.dp,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val isOver = item.status == BudgetChipStatus.Over
    val fill = if (isOver) MonAviBrand.alert else item.color
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.width(56.dp).height(height), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier
                    .size(56.dp, height)
                    .clip(MonAviShapes.capsule)
                    .background(item.color.copy(alpha = 0.12f))
                    .strokeBorder(item.color.copy(alpha = 0.6f), 1.5.dp, MonAviShapes.capsule, dash = listOf(4.dp, 4.dp)),
            )
            val fillHeight = maxOf(10.dp, height * item.ratio.coerceAtMost(1.0).toFloat())
            Box(
                Modifier
                    .size(52.dp, fillHeight)
                    .clip(MonAviShapes.capsule)
                    .background(fill),
            )
        }
        Text(item.emoji, style = type.title3)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(BudgetCandyBarFormat.compactAmount(item.spent), style = type.caption.weight(FontWeight.SemiBold), color = colors.label)
            Text(
                "${(item.ratio * 100).toInt()}%",
                style = type.caption2,
                color = if (isOver) MonAviBrand.alert else colors.secondaryLabel,
            )
        }
    }
}

object BudgetCandyBarFormat {
    /** "$1.2k", "$834", "$1.5M" (igual que `BudgetCandyBar.compactAmount`). */
    fun compactAmount(value: Double): String = when {
        value >= 1_000_000 -> String.format(Locale.US, "$%.1fM", value / 1_000_000)
        value >= 1_000 -> String.format(Locale.US, "$%.1fk", value / 1_000)
        else -> String.format(Locale.US, "$%.0f", value)
    }
}

/** La fila horizontal de barras (`BudgetCandyBarRow`): espaciado 18, cada una se encoge al tocar. */
@Composable
fun BudgetCandyBarRow(
    items: List<BudgetBarItem>,
    onSelect: (BudgetBarItem) -> Unit,
    modifier: Modifier = Modifier,
    barHeight: Dp = 130.dp,
) {
    Row(
        modifier
            .horizontalScroll(rememberScrollState())
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        items.forEach { item ->
            BudgetCandyBar(
                item = item,
                height = barHeight,
                modifier = Modifier
                    .pressable(0.94f)
                    .iosClickable(pressedAlpha = 1f) { onSelect(item) },
            )
        }
    }
}

/**
 * Chip compacto de presupuesto (Features/Budgets/BudgetProgressChip.swift), en Hoy y en
 * Presupuestos: emoji + categoría, barra con el semáforo y "$x de $y". Borde punteado
 * cuando se acerca o se pasa del límite.
 */
@Composable
fun BudgetProgressChip(
    emoji: String,
    categoryLabel: String,
    ratio: Double,
    spentText: String,
    limitText: String,
    status: BudgetChipStatus,
    modifier: Modifier = Modifier,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    val statusColor = budgetStatusColor(status)
    Column(
        modifier
            .width(150.dp)
            .clip(MonAviShapes.md)
            .background(colors.secondarySystemBackground)
            .strokeBorder(
                statusColor.copy(alpha = if (status == BudgetChipStatus.OnTrack) 0f else 0.7f),
                1.5.dp,
                MonAviShapes.md,
                dash = listOf(5.dp, 4.dp),
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, style = type.body)
            Text(categoryLabel, style = type.caption.weight(FontWeight.Medium), color = colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IosProgressBar(progress = ratio.coerceAtMost(1.0).toFloat(), tint = statusColor)
        Text(tr("%1$@ de %2$@", spentText, limitText), style = type.caption2, color = colors.secondaryLabel)
    }
}

/** `.green` / `.orange` / `.red` de iOS según el semáforo. */
@Composable
fun budgetStatusColor(status: BudgetChipStatus): Color = when (status) {
    BudgetChipStatus.OnTrack -> MonAviTheme.colors.systemGreen
    BudgetChipStatus.Warning -> MonAviTheme.colors.systemOrange
    BudgetChipStatus.Over -> MonAviTheme.colors.systemRed
}
