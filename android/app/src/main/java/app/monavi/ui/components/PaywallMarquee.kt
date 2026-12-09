package app.monavi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import kotlin.math.roundToInt

/** Chip de un beneficio del paywall: emoji + texto corto. */
@Immutable
data class MarqueeChip(val icon: String, val text: String)

/**
 * Fila de chips que se desliza sola sin parar (Features/Paywall/PaywallMarquee.swift).
 * El contenido va duplicado y se mueve `speed` dp por segundo; `reversed` va al otro lado.
 */
@Composable
fun MarqueeRow(
    chips: List<MarqueeChip>,
    modifier: Modifier = Modifier,
    reversed: Boolean = false,
    speed: Dp = 28.dp,
) {
    val density = LocalDensity.current
    val spacing = 12.dp
    var rowWidth by remember { mutableIntStateOf(0) }
    val time by rememberFrameTime(absolute = true)
    val period = rowWidth + with(density) { spacing.roundToPx() }
    val travelled = if (period > 0) ((time * with(density) { speed.toPx() }) % period).toFloat() else 0f
    val x = if (reversed) -period + travelled else -travelled
    Box(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .clipToBounds(),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .offset { IntOffset(x.roundToInt(), 0) },
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChipRow(chips, Modifier.onSizeChanged { rowWidth = it.width })
            ChipRow(chips)
        }
    }
}

@Composable
private fun ChipRow(chips: List<MarqueeChip>, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        chips.forEach { MarqueeChipView(it) }
    }
}

@Composable
private fun MarqueeChipView(chip: MarqueeChip) {
    Row(
        Modifier
            .clip(MonAviShapes.capsule)
            .background(MonAviTheme.colors.secondarySystemBackground)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(chip.icon, style = MonAviTheme.type.body)
        Text(
            chip.text,
            style = MonAviTheme.type.subheadline.rounded().weight(FontWeight.SemiBold),
            color = MonAviTheme.colors.label,
            maxLines = 1,
            softWrap = false,
        )
    }
}
