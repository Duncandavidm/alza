package app.monavi.core.dgi

import app.monavi.core.L
import app.monavi.data.model.Purchase
import java.text.Normalizer
import java.time.Instant
import java.util.Locale

/** Port de `ProductPrices` (Features/DgiReceipts/PurchasesView.swift). */
data class ProductPrices(
    val key: String,
    val name: String,
    /** De mas barato a mas caro (por el ultimo precio). */
    val offers: List<Offer>,
    val purchases: Int,
    val lastDate: Instant?,
) {
    data class Offer(
        val merchant: String,
        /** Precio de la compra mas reciente en ese comercio. */
        val lastPrice: Double,
        val lowestPrice: Double,
        val lastDate: Instant?,
        val purchases: Int,
    ) {
        val id: String get() = merchant
    }

    val id: String get() = key
    val cheapest: Offer? get() = offers.firstOrNull()

    /** Cuanto ahorras comprandolo donde sale mas barato vs. donde mas caro. */
    val savingsPerUnit: Double
        get() {
            val low = offers.firstOrNull()?.lastPrice ?: return 0.0
            val high = offers.lastOrNull()?.lastPrice ?: return 0.0
            return maxOf(high - low, 0.0)
        }
}

/** Port de `PurchaseComparison` (Features/DgiReceipts/PurchasesView.swift). */
object PurchaseComparison {
    /** "LECHE  Entera 1L*" -> "leche entera 1l". */
    fun normalized(text: String): String {
        val folded = Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.forLanguageTag("es"))
        val cleaned = buildString {
            var i = 0
            while (i < folded.length) {
                val cp = folded.codePointAt(i)
                if (Character.isLetter(cp) || Character.isDigit(cp) || Character.getType(cp).let {
                        it == Character.LETTER_NUMBER.toInt() || it == Character.OTHER_NUMBER.toInt()
                    }
                ) appendCodePoint(cp) else append(' ')
                i += Character.charCount(cp)
            }
        }
        return cleaned.split(' ').filter { it.isNotEmpty() }.joinToString(" ")
    }

    fun group(purchases: List<Purchase>): List<ProductPrices> {
        val byKey = LinkedHashMap<String, MutableList<Purchase>>()
        for (purchase in purchases) {
            val price = purchase.unitPrice ?: continue
            if (price <= 0) continue
            val key = normalized(purchase.description)
            if (key.isEmpty()) continue
            byKey.getOrPut(key) { mutableListOf() }.add(purchase)
        }
        val groups = byKey.map { (key, items) ->
            val sorted = items.sortedByDescending { it.boughtAt ?: Instant.MIN }
            val offers = sorted.groupBy { it.merchant }.map { (merchant, merchantItems) ->
                val prices = merchantItems.mapNotNull { it.unitPrice }
                ProductPrices.Offer(
                    merchant = merchant,
                    lastPrice = merchantItems.firstOrNull()?.unitPrice ?: 0.0,
                    lowestPrice = prices.minOrNull() ?: 0.0,
                    lastDate = merchantItems.firstOrNull()?.boughtAt,
                    purchases = merchantItems.size,
                )
            }.sortedWith { a, b ->
                if (a.lastPrice == b.lastPrice) a.merchant.compareTo(b.merchant) else a.lastPrice.compareTo(b.lastPrice)
            }
            ProductPrices(
                key = key,
                name = sorted.firstOrNull()?.description?.trim { it == ' ' || it == '\t' || Character.getType(it) == Character.SPACE_SEPARATOR.toInt() } ?: key,
                offers = offers,
                purchases = items.size,
                lastDate = sorted.firstOrNull()?.boughtAt,
            )
        }
        // Primero lo que se compara en varios comercios, luego lo mas comprado.
        return groups.sortedWith { a, b ->
            val aMulti = a.offers.size > 1
            val bMulti = b.offers.size > 1
            when {
                aMulti != bMulti -> if (aMulti) -1 else 1
                a.purchases != b.purchases -> b.purchases.compareTo(a.purchases)
                else -> a.name.compareTo(b.name)
            }
        }
    }

    fun price(value: Double): String = InvoiceMonthSummaryText.money(value)

    fun summary(product: ProductPrices): String {
        val cheapest = product.cheapest ?: return ""
        if (product.offers.size > 1) {
            return L("Más barato en %@: %@", cheapest.merchant, price(cheapest.lastPrice))
        }
        return L("%@ en %@", price(cheapest.lastPrice), cheapest.merchant)
    }
}
