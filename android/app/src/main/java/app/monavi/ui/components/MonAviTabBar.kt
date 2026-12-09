package app.monavi.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.ui.theme.IosMotion
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDefault
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme

/** Una pestaña: texto (igual a iOS) e icono de Material más parecido al SF Symbol. */
@Immutable
data class MonAviTab(val label: String, val icon: ImageVector)

enum class TabBarStyle {
    /**
     * iOS 26 (la app se compila con Xcode 26.6 sin `UIDesignRequiresCompatibility`, así que en
     * iPhone con iOS 26 se ve así): barra flotante en cápsula translúcida, separada de los
     * bordes; la pestaña elegida lleva una pastilla clara detrás y el tint de marca; las demás
     * van en el color de texto.
     */
    Glass,

    /** iOS 17/18: barra de ancho completo con línea fina arriba; las no elegidas en gris. */
    Classic,
}

private val tabLabelStyle = TextStyle(
    fontFamily = MonAviDefault,
    fontSize = 10.sp,
    lineHeight = 12.sp,
    letterSpacing = 0.1.sp,
)

/**
 * La barra de pestañas de iOS (`TabView` + `.tint(MonAviBrand.primary)`), sin el indicador de
 * Material. Va encima del contenido, abajo.
 */
@Composable
fun MonAviTabBar(
    tabs: List<MonAviTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    style: TabBarStyle = TabBarStyle.Glass,
    tint: Color = MonAviBrand.primary,
) {
    when (style) {
        TabBarStyle.Glass -> GlassTabBar(tabs, selectedIndex, onSelect, modifier, tint)
        TabBarStyle.Classic -> ClassicTabBar(tabs, selectedIndex, onSelect, modifier, tint)
    }
}

object MonAviTabBarDefaults {
    /** Margen inferior de la barra flotante: el de la barra de gestos, mínimo 12 dp. */
    @Composable
    fun glassBottomMargin(): Dp {
        val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        return maxOf(inset, 12.dp)
    }

    /** Lo que el contenido debe dejar libre abajo para no quedar detrás de la barra. */
    @Composable
    fun contentBottomPadding(style: TabBarStyle): Dp = when (style) {
        TabBarStyle.Glass -> MonAviDimens.tabBarGlassHeight + glassBottomMargin() + 8.dp
        TabBarStyle.Classic -> MonAviDimens.tabBarClassicHeight +
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    }
}

@Composable
private fun GlassTabBar(
    tabs: List<MonAviTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
    tint: Color,
) {
    val colors = MonAviTheme.colors
    val shape = MonAviShapes.capsule
    Box(
        modifier
            .fillMaxWidth()
            .padding(
                start = MonAviDimens.tabBarGlassSideInset,
                end = MonAviDimens.tabBarGlassSideInset,
                bottom = MonAviTabBarDefaults.glassBottomMargin(),
            ),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(MonAviDimens.tabBarGlassHeight)
                .iosShadow(Color.Black.copy(alpha = if (colors.isDark) 0.4f else 0.12f), radius = 20.dp, y = 6.dp, shape = shape)
                .clip(shape)
                .background(colors.glassFill)
                .border(0.5.dp, colors.glassStroke, shape)
                .padding(4.dp),
        ) {
            val itemWidth = maxWidth / tabs.size
            val pillOffset by animateDpAsState(itemWidth * selectedIndex, IosMotion.spring(0.4f, 0.8f), label = "tabPill")
            // La "lente" de la pestaña elegida se desliza entre pestañas.
            Box(
                Modifier
                    .offset(x = pillOffset)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(colors.glassSelection),
            )
            Row(Modifier.fillMaxSize().selectableGroup()) {
                tabs.forEachIndexed { index, tab ->
                    TabItem(
                        tab = tab,
                        selected = index == selectedIndex,
                        selectedColor = tint,
                        unselectedColor = colors.label,
                        labelWeight = FontWeight.SemiBold,
                        iconSize = 24.dp,
                        onClick = { onSelect(index) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ClassicTabBar(
    tabs: List<MonAviTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
    tint: Color,
) {
    val colors = MonAviTheme.colors
    Column(modifier.fillMaxWidth().background(colors.barBackground)) {
        HorizontalDivider(thickness = MonAviDimens.hairline, color = colors.barHairline)
        Row(
            Modifier
                .fillMaxWidth()
                .height(MonAviDimens.tabBarClassicHeight)
                .selectableGroup(),
        ) {
            tabs.forEachIndexed { index, tab ->
                TabItem(
                    tab = tab,
                    selected = index == selectedIndex,
                    selectedColor = tint,
                    unselectedColor = colors.tabUnselectedClassic,
                    labelWeight = FontWeight.Medium,
                    iconSize = 25.dp,
                    onClick = { onSelect(index) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun TabItem(
    tab: MonAviTab,
    selected: Boolean,
    selectedColor: Color,
    unselectedColor: Color,
    labelWeight: FontWeight,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val color by animateColorAsState(if (selected) selectedColor else unselectedColor, IosMotion.easeInOut(0.2f), label = "tabColor")
    Column(
        modifier.selectable(
            selected = selected,
            onClick = onClick,
            role = Role.Tab,
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(iconSize))
        Spacer(Modifier.height(2.dp))
        Text(tab.label, style = tabLabelStyle.copy(fontWeight = labelWeight), color = color, maxLines = 1, softWrap = false)
    }
}
