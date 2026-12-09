package app.monavi.features.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.monavi.core.i18n.tr
import app.monavi.data.model.BrandCampaign
import app.monavi.data.model.BrandCampaignText
import app.monavi.data.repo.BrandCampaignsRepository
import app.monavi.features.settings.SettingsPage
import app.monavi.ui.components.GroupedSection
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight

// Port de MonAvi/Features/Points/BrandCampaignViews.swift.

/** Tarjeta de una campaña de marca: marca, descripción, bono, tope, vigencia y cómo se gana. */
@Composable
fun BrandCampaignCard(campaign: BrandCampaign, modifier: Modifier = Modifier) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 17.dp).semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            val imageUrl = campaign.imageUrl
            if (!imageUrl.isNullOrBlank()) {
                // Suele ser el logo de la marca: completo, sin recortar.
                val (painter, _) = rememberRemotePainter(imageUrl)
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(ContinuousRoundedShape(12.dp))
                        .background(if (painter == null) colors.tertiarySystemFill else Color.White)
                        .border(1.dp, MonAviBrand.border, ContinuousRoundedShape(12.dp))
                        .padding(5.dp),
                ) {
                    if (painter != null) {
                        androidx.compose.foundation.Image(painter, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(campaign.brand, style = type.headline.rounded().weight(FontWeight.Bold), color = colors.label)
                if (campaign.name.isNotEmpty() && campaign.name != campaign.brand) {
                    Text(campaign.name, style = type.subheadline.weight(FontWeight.SemiBold), color = colors.label)
                }
                val description = campaign.description
                if (!description.isNullOrEmpty()) {
                    Text(description, style = type.subheadline, color = colors.secondaryLabel)
                }
            }
        }
        BrandCampaignText.bonusText(campaign)?.let { bonus ->
            Text(
                bonus,
                style = type.subheadline.weight(FontWeight.Bold),
                color = MonAviBrand.primary,
                modifier = Modifier
                    .clip(MonAviShapes.capsule)
                    .background(MonAviBrand.primary.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        BrandCampaignText.unitsLimitText(campaign.maxUnitsPerReceipt)?.let {
            IconLabel(it, Icons.Filled.Numbers, type.caption, colors.secondaryLabel)
        }
        BrandCampaignText.endsText(campaign.endsAt)?.let {
            IconLabel(it, Icons.Filled.CalendarMonth, type.caption, colors.secondaryLabel)
        }
        Text(BrandCampaignText.INSTRUCTION, style = type.caption, color = colors.secondaryLabel)
    }
}

/** "Ofertas de marcas": todas las campañas (desde la fila compacta de Hoy). */
@Composable
fun BrandCampaignsScreen(initial: List<BrandCampaign>, onBack: () -> Unit) {
    var campaigns by remember { mutableStateOf(initial) }
    Refreshable(onRefresh = {
        val fresh = BrandCampaignsRepository.fetchActiveOrEmpty()
        if (fresh.isNotEmpty()) campaigns = fresh
    }) {
        BrandCampaignsContent(campaigns, onBack)
    }
}

@Composable
fun BrandCampaignsContent(campaigns: List<BrandCampaign>, onBack: (() -> Unit)?) {
    SettingsPage(title = tr("Ofertas de marcas"), onBack = onBack) {
        GroupedSection {
            campaigns.forEachIndexed { index, campaign ->
                if (index > 0) RowSeparator()
                BrandCampaignCard(campaign)
            }
        }
    }
}

/**
 * Fila compacta de Hoy (BrandCampaignsTodayRow): quien la usa la esconde cuando no hay
 * campañas. [onClick] abre [BrandCampaignsScreen].
 */
@Composable
fun BrandCampaignsTodayRow(campaigns: List<BrandCampaign>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedShape(16.dp))
            .background(colors.secondarySystemBackground)
            .iosClickable(onClick = onClick)
            .padding(12.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(MonAviBrand.headerGradient), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.LocalOffer, contentDescription = null, tint = MonAviBrand.accentOnDark, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(tr("Ofertas de marcas"), style = type.headline.rounded().weight(FontWeight.Bold), color = colors.label)
            Text(brandCampaignsSubtitle(campaigns), style = type.caption, color = colors.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.tertiaryLabel, modifier = Modifier.size(20.dp))
    }
}

/** "Marca: +5% y 2 más". */
fun brandCampaignsSubtitle(campaigns: List<BrandCampaign>): String {
    val first = campaigns.firstOrNull() ?: return ""
    val bonus = BrandCampaignText.bonusText(first)?.let { "${first.brand}: $it" } ?: first.brand
    val others = campaigns.size - 1
    return if (others > 0) tr("%@ y %@ más", bonus, others) else bonus
}
