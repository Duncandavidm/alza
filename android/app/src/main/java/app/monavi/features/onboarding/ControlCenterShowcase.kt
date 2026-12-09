package app.monavi.features.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import app.monavi.core.i18n.tr

private val ShowcaseShape = ContinuousRoundedShape(28.dp)
private val TileShape = ContinuousRoundedShape(20.dp)

/**
 * Ilustración de los botones de MonAvi en el Centro de control
 * (ControlCenterShowcase de Settings/ControlCenterGuideView.swift), dibujada
 * igual que en iOS. En Android equivale a los mosaicos de Ajustes rápidos.
 */
@Composable
fun ControlCenterShowcase(modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(ShowcaseShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF383838), Color(0xFF1A1A1A))))
            .padding(18.dp)
            .clearAndSetSemantics { contentDescription = tr("Centro de control con los botones Anotar gasto y Escanear factura de MonAvi") },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Icons.Filled.AddCircle, tr("Anotar gasto"), Modifier.weight(1f))
            Tile(Icons.Filled.QrCodeScanner, tr("Escanear factura"), Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf(Icons.Filled.Wifi, Icons.Filled.FlashlightOn, Icons.Filled.CameraAlt, Icons.Filled.Calculate).forEach { icon ->
                Box(Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Icon(icon, null, tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun Tile(icon: ImageVector, title: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .heightIn(min = 78.dp)
            .clip(TileShape)
            .background(MonAviBrand.headerGradient)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
        Text(title, style = MonAviTheme.type.footnote.weight(FontWeight.SemiBold), color = Color.White, maxLines = 1)
    }
}
