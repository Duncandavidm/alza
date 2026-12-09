package app.monavi.features.dgi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.monavi.core.dgi.ProductPrices
import app.monavi.core.dgi.PurchaseComparison
import app.monavi.core.L
import app.monavi.core.i18n.tr
import app.monavi.data.repo.DgiReceiptsRepository
import app.monavi.features.rewards.PushedScreen
import app.monavi.features.rewards.Refreshable
import app.monavi.features.rewards.RewardDates
import app.monavi.features.rewards.UnavailableView
import app.monavi.features.settings.SettingsPage
import app.monavi.ui.components.GroupedSection
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.iosClickable
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight

// Port de PurchasesView y ProductPricesDetail (MonAvi/Features/DgiReceipts/PurchasesView.swift).

/** Productos cuyo nombre normalizado contiene lo buscado. */
fun filterProducts(products: List<ProductPrices>, query: String): List<ProductPrices> {
    val needle = PurchaseComparison.normalized(query)
    if (needle.isEmpty()) return products
    return products.filter { it.key.contains(needle) }
}

/** «Tus compras»: lo que compraste y en qué comercio te salió más barato. */
@Composable
fun PurchasesScreen(onBack: () -> Unit) {
    var products by remember { mutableStateOf(emptyList<ProductPrices>()) }
    var hasLoaded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf<ProductPrices?>(null) }

    suspend fun load() {
        products = PurchaseComparison.group(runCatching { DgiReceiptsRepository.fetchPurchases() }.getOrDefault(emptyList()))
        hasLoaded = true
    }
    LaunchedEffect(Unit) { load() }

    Box {
        Refreshable(onRefresh = { load() }) {
            PurchasesContent(products, hasLoaded, query, onBack, onQueryChange = { query = it }, onOpen = { detail = it })
        }
        PushedScreen(detail) { ProductPricesDetail(it, onBack = { detail = null }) }
    }
}

@Composable
fun PurchasesContent(
    products: List<ProductPrices>,
    hasLoaded: Boolean,
    query: String,
    onBack: (() -> Unit)?,
    onQueryChange: (String) -> Unit = {},
    onOpen: (ProductPrices) -> Unit = {},
) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    SettingsPage(title = tr("Tus compras"), onBack = onBack) {
        SearchPill(query, tr("Busca un producto, ej. leche"), onQueryChange, Modifier.padding(horizontal = 16.dp))
        when {
            !hasLoaded -> Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) { IosActivityIndicator() }
            products.isEmpty() -> UnavailableView(
                title = tr("Todavía no hay productos"),
                icon = Icons.Filled.ShoppingCart,
                description = tr("Cuando escanees facturas, aquí verás lo que compraste y cuánto pagaste en cada comercio."),
                modifier = Modifier.padding(top = 12.dp),
            )
            else -> GroupedSection(footer = tr("Precios por unidad de tus facturas de los últimos 6 meses.")) {
                filterProducts(products, query).forEachIndexed { index, product ->
                    if (index > 0) RowSeparator()
                    ProductRow(product, onClick = { onOpen(product) })
                }
            }
        }
    }
}

@Composable
private fun ProductRow(product: ProductPrices, onClick: () -> Unit) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    val compares = product.offers.size > 1
    Row(
        Modifier.fillMaxWidth().iosClickable(pressedAlpha = 0.6f, onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(product.name.swiftCapitalized(), style = type.subheadline.weight(FontWeight.SemiBold), color = colors.label, maxLines = 2)
            Text(PurchaseComparison.summary(product), style = type.caption, color = if (compares) MonAviBrand.primary else colors.secondaryLabel)
            if (compares && product.savingsPerUnit > 0) {
                Text(
                    tr("Ahorras %@ por unidad frente a %@", PurchaseComparison.price(product.savingsPerUnit), product.offers.lastOrNull()?.merchant.orEmpty()),
                    style = type.caption2,
                    color = colors.secondaryLabel,
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.tertiaryLabel,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Buscador de iOS (`.searchable`): cápsula gris con lupa. */
@Composable
internal fun SearchPill(query: String, prompt: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    Row(
        modifier.fillMaxWidth().height(36.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).background(colors.tertiarySystemFill).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = colors.secondaryLabel, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text(prompt, style = type.body, color = colors.secondaryLabel, maxLines = 1)
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = type.body.copy(color = colors.label),
                cursorBrush = SolidColor(MonAviBrand.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                Icons.Filled.Cancel,
                contentDescription = tr("Borrar"),
                tint = colors.tertiaryLabel,
                modifier = Modifier.size(18.dp).iosClickable { onQueryChange("") },
            )
        }
    }
}

/** Detalle de un producto: lo que pagaste en cada comercio. */
@Composable
fun ProductPricesDetail(product: ProductPrices, onBack: () -> Unit) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    SettingsPage(title = product.name.swiftCapitalized(), onBack = onBack, large = false) {
        GroupedSection(header = tr("Dónde lo compraste")) {
            product.offers.forEachIndexed { index, offer ->
                if (index > 0) RowSeparator()
                val isCheapest = offer == product.cheapest && product.offers.size > 1
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(offer.merchant, style = type.body, color = colors.label)
                        Text(offerDetail(offer), style = type.caption, color = colors.secondaryLabel)
                    }
                    Text(
                        PurchaseComparison.price(offer.lastPrice),
                        style = type.body.weight(if (isCheapest) FontWeight.Bold else FontWeight.Normal),
                        color = if (isCheapest) MonAviBrand.primary else colors.label,
                    )
                }
            }
        }
    }
}

/** "3 compras · lo más bajo: $1.10 · última: 9 dic 2026". */
fun offerDetail(offer: ProductPrices.Offer): String {
    val parts = mutableListOf(if (offer.purchases == 1) tr("1 compra") else tr("%@ compras", offer.purchases))
    if (offer.lowestPrice < offer.lastPrice) parts += L("lo más bajo: %@", PurchaseComparison.price(offer.lowestPrice))
    offer.lastDate?.let { parts += L("última: %@", RewardDates.abbreviated(it)) }
    return parts.joinToString(" · ")
}
