package app.monavi.features.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.monavi.ui.components.Card
import app.monavi.ui.components.LargeNavigationTitle
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight

/**
 * Pestaña "Análisis" (InsightsView de iOS). Por ahora solo un aviso: la pantalla completa
 * (plan en 7 pasos, salud financiera, preguntas a la IA y análisis) se porta después.
 */
@Composable
fun InsightsScreen(modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .background(MonAviTheme.colors.systemGroupedBackground)
            .statusBarsPadding(),
    ) {
        LargeNavigationTitle("Análisis")
        Card(Modifier.padding(horizontal = MonAviDimens.screenPadding)) {
            Column(
                Modifier.padding(vertical = 24.dp).align(Alignment.CenterHorizontally),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(64.dp).background(MonAviBrand.primary.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MonAviBrand.primary, modifier = Modifier.size(32.dp))
                }
                Text(
                    "Próximamente",
                    style = MonAviTheme.type.title3.rounded().weight(FontWeight.Bold),
                    color = MonAviTheme.colors.label,
                )
            }
        }
    }
}
