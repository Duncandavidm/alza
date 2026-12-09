package app.monavi.core.rewards

import app.monavi.data.model.PartnerMerchant
import app.monavi.data.model.RewardCurrency
import app.monavi.data.model.RewardItem

/**
 * Port de `PartnerMerchantSummary` (Features/Rewards/PartnerMerchantRow.swift):
 * "Donde canjear", los premios agrupados por comercio.
 */
data class PartnerMerchantSummary(
    val id: String,
    val name: String,
    val merchant: PartnerMerchant?,
    /** Premios que se canjean con cashback (vacio si el comercio solo da descuentos). */
    val items: List<RewardItem>,
    /** Descuentos gratis por ser de MonAvi (1.0.3). */
    val benefits: List<RewardItem> = emptyList(),
) {
    val currency: RewardCurrency get() = items.firstOrNull()?.currency ?: RewardCurrency.CASHBACK
    val cheapestCost: Int get() = items.minOfOrNull { it.pointsCost } ?: 0
    val category: String? get() = merchant?.category

    companion object {
        /**
         * Agrupa por comercio, en el orden en que aparece cada uno: primero
         * los del catalogo, luego los que solo tienen descuentos.
         */
        fun group(items: List<RewardItem>, benefits: List<RewardItem> = emptyList()): List<PartnerMerchantSummary> {
            // Los ids son UUID: iOS los compara sin importar mayusculas.
            fun key(id: String) = id.uppercase()
            val order = ArrayList<String>()
            val info = HashMap<String, RewardItem>()
            val byMerchant = HashMap<String, MutableList<RewardItem>>()
            val benefitsByMerchant = HashMap<String, MutableList<RewardItem>>()
            for (item in items) {
                val k = key(item.merchantId)
                if (k !in info) { order.add(k); info[k] = item }
                byMerchant.getOrPut(k) { mutableListOf() }.add(item)
            }
            for (benefit in benefits) {
                val k = key(benefit.merchantId)
                if (k !in info) { order.add(k); info[k] = benefit }
                benefitsByMerchant.getOrPut(k) { mutableListOf() }.add(benefit)
            }
            return order.mapNotNull { k ->
                val first = info[k] ?: return@mapNotNull null
                PartnerMerchantSummary(
                    id = first.merchantId,
                    name = first.merchantName,
                    merchant = first.merchant,
                    items = byMerchant[k] ?: emptyList(),
                    benefits = benefitsByMerchant[k] ?: emptyList(),
                )
            }
        }
    }
}
