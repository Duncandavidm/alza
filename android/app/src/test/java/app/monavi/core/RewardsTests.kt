package app.monavi.core

import app.monavi.core.rewards.PartnerMerchantSummary
import app.monavi.data.model.MonAviJson
import app.monavi.data.model.PartnerMerchant
import app.monavi.data.model.PointsBalance
import app.monavi.data.model.RewardCurrency
import app.monavi.data.model.RewardItem
import app.monavi.data.model.RewardKind
import app.monavi.data.model.RewardRedemption
import app.monavi.data.model.RewardRedemptionStatus
import app.monavi.data.model.RewardsMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI
import java.net.URLDecoder
import java.time.Instant
import java.util.UUID

/**
 * Port de MonAviTests/RewardsTests.swift: logica pura del catalogo de canje
 * y el decodificado de los embeds de PostgREST.
 */
class RewardsTests {
    private fun merchant(
        name: String,
        category: String? = null,
        address: String? = null,
        mapsUrl: String? = null,
        currency: RewardCurrency? = null,
    ): PartnerMerchant = PartnerMerchant(
        id = UUID.randomUUID().toString().uppercase(),
        name = name,
        ruc = "155-1-2024",
        status = "active",
        logoUrl = null,
        mapsUrl = mapsUrl,
        category = category,
        address = address,
        createdAt = Instant.now(),
        updatedAt = Instant.now(),
        rewardCurrency = currency,
    )

    private fun item(name: String, merchant: PartnerMerchant?, sortOrder: Int = 0, cost: Int = 100): RewardItem = RewardItem(
        id = UUID.randomUUID().toString().uppercase(),
        merchantId = merchant?.id ?: UUID.randomUUID().toString().uppercase(),
        name = name,
        itemDescription = null,
        photoUrl = null,
        pointsCost = cost,
        status = "active",
        sortOrder = sortOrder,
        merchant = merchant,
    )

    private fun queryValue(url: String, name: String): String? =
        URI(url).rawQuery?.split("&")?.map { it.split("=", limit = 2) }
            ?.firstOrNull { it[0] == name }?.getOrNull(1)?.let { URLDecoder.decode(it, "UTF-8") }

    private fun redemption(json: String): RewardRedemption = MonAviJson.decodeFromString(RewardRedemption.serializer(), json)

    // MARK: - Donde canjear (agrupado por comercio)

    @Test fun testMerchantSummaryGroupsItemsInCatalogOrder() {
        val cafe = merchant(name = "Café Uno", currency = RewardCurrency.PUNTOS)
        val panaderia = merchant(name = "Panadería Dos")
        val items = listOf(
            item(name = "Capuchino", merchant = cafe, cost = 150),
            item(name = "Pan", merchant = panaderia, cost = 300),
            item(name = "Galleta", merchant = cafe, cost = 80),
        )

        val summaries = PartnerMerchantSummary.group(items)

        assertEquals(listOf("Café Uno", "Panadería Dos"), summaries.map { it.name })
        assertEquals(2, summaries[0].items.size)
        assertEquals(80, summaries[0].cheapestCost)
        assertEquals(RewardCurrency.PUNTOS, summaries[0].currency)
        assertEquals(RewardCurrency.CASHBACK, summaries[1].currency)
    }

    @Test fun testMerchantSummaryEmptyCatalog() {
        assertTrue(PartnerMerchantSummary.group(emptyList()).isEmpty())
    }

    // MARK: - Cashback faltante (en centavos)

    @Test fun testPointsMissing() {
        assertEquals(50, RewardsMath.pointsMissing(cost = 150, balance = 100))
        assertEquals(0, RewardsMath.pointsMissing(cost = 150, balance = 150))
        assertEquals(0, RewardsMath.pointsMissing(cost = 150, balance = 400))
        assertEquals(150, RewardsMath.pointsMissing(cost = 150, balance = -20))
    }

    @Test fun testCanAfford() {
        assertTrue(RewardsMath.canAfford(cost = 100, balance = 100))
        assertFalse(RewardsMath.canAfford(cost = 101, balance = 100))
    }

    // MARK: - Textos de cashback (centavos -> dolares)

    @Test fun testBalanceText() {
        assertEquals("Tienes $6.50 de cashback", RewardsMath.balanceText(cents = 650))
        assertEquals("Tienes $0.00 de cashback", RewardsMath.balanceText(cents = 0))
    }

    @Test fun testMissingText() {
        assertEquals("Te faltan $1.20", RewardsMath.missingText(cost = 350, balance = 230))
        assertNull(RewardsMath.missingText(cost = 350, balance = 350))
        assertNull(RewardsMath.missingText(cost = 350, balance = 1000))
    }

    @Test fun testConfirmationTitle() {
        assertEquals(
            "¿Canjear Capuchino en Café X por $3.50 de cashback?",
            RewardsMath.confirmationTitle(itemName = "Capuchino", merchantName = "Café X", cost = 350),
        )
    }

    // MARK: - Dos monedas (cashback y puntos)

    @Test fun testCurrencyFormatting() {
        assertEquals("$3.50", RewardCurrency.CASHBACK.format(350))
        assertEquals("150 pts", RewardCurrency.PUNTOS.format(150))
        assertEquals("1,500 pts", RewardCurrency.PUNTOS.format(1500))
        assertEquals("Canje con puntos", RewardCurrency.PUNTOS.badgeText)
        assertEquals("Canje con cashback", RewardCurrency.CASHBACK.badgeText)
    }

    @Test fun testMissingTextAndConfirmationInPoints() {
        assertEquals("Te faltan 30 pts", RewardsMath.missingText(cost = 150, balance = 120, currency = RewardCurrency.PUNTOS))
        assertEquals(
            "¿Canjear Capuchino en Café X por 150 pts?",
            RewardsMath.confirmationTitle(itemName = "Capuchino", merchantName = "Café X", cost = 150, currency = RewardCurrency.PUNTOS),
        )
    }

    @Test fun testAffordabilityUsesTheMerchantCurrency() {
        val puntosItem = item(name = "Galleta", merchant = merchant(name = "M1", currency = RewardCurrency.PUNTOS), cost = 200)
        val cashbackItem = item(name = "Café", merchant = merchant(name = "M2", currency = RewardCurrency.CASHBACK), cost = 200)
        val defaultItem = item(name = "Jugo", merchant = merchant(name = "M3"), cost = 200)

        assertEquals(RewardCurrency.PUNTOS, puntosItem.currency)
        assertEquals(RewardCurrency.CASHBACK, defaultItem.currency)
        assertEquals("200 pts", puntosItem.formattedCost)
        assertEquals("$2.00", cashbackItem.formattedCost)

        // 500 centavos de cashback, 50 puntos.
        assertFalse(RewardsMath.canAfford(item = puntosItem, cashbackCents = 500, habitPoints = 50))
        assertTrue(RewardsMath.canAfford(item = cashbackItem, cashbackCents = 500, habitPoints = 50))
        assertEquals(150, RewardsMath.pointsMissing(item = puntosItem, cashbackCents = 500, habitPoints = 50))

        val balance = PointsBalance(userId = UUID.randomUUID().toString(), confirmedPoints = 500, pendingPoints = 0, habitPoints = 50, habitPointsEarned = 80)
        assertEquals(50, balance.spendable(RewardCurrency.PUNTOS))
        assertEquals(500, balance.spendable(RewardCurrency.CASHBACK))
    }

    @Test fun testFeaturedPrefersAffordableThenNearest() {
        val cafe = merchant(name = "Café", currency = RewardCurrency.CASHBACK)
        val tienda = merchant(name = "Tienda", currency = RewardCurrency.PUNTOS)
        val items = listOf(
            item(name = "Lejos", merchant = cafe, cost = 5_000),
            item(name = "Cerca", merchant = tienda, cost = 120),
            item(name = "Alcanza barato", merchant = cafe, cost = 100),
            item(name = "Alcanza caro", merchant = tienda, cost = 90),
        )
        val featured = RewardsMath.featured(items, cashbackCents = 300, habitPoints = 100, limit = 3)
        assertEquals(listOf("Alcanza barato", "Alcanza caro", "Cerca"), featured.map { it.name })
    }

    // MARK: - QR del canje

    @Test fun testRedeemURLEncodesCode() {
        val url = RewardsMath.redeemURL(code = "AB23CD")
        assertEquals("https://monavi.maday.app/canjear?code=AB23CD", url)
        assertEquals("AB23CD", queryValue(url, "code"))
    }

    // MARK: - Orden y filtros

    @Test fun testSortedByMerchantThenSortOrder() {
        val cafe = merchant(name = "Café Duran")
        val bakery = merchant(name = "Arrocha")
        val items = listOf(
            item(name = "Latte", merchant = cafe, sortOrder = 2),
            item(name = "Espresso", merchant = cafe, sortOrder = 1),
            item(name = "Jabón", merchant = bakery, sortOrder = 5),
        )
        assertEquals(listOf("Jabón", "Espresso", "Latte"), RewardsMath.sorted(items).map { it.name })
    }

    @Test fun testCategoriesAreDistinctTrimmedAndSorted() {
        val items = listOf(
            item(name = "A", merchant = merchant(name = "M1", category = "Restaurantes")),
            item(name = "B", merchant = merchant(name = "M2", category = " Cafés ")),
            item(name = "C", merchant = merchant(name = "M3", category = "Restaurantes")),
            item(name = "D", merchant = merchant(name = "M4", category = "")),
            item(name = "E", merchant = null),
        )
        assertEquals(listOf("Cafés", "Restaurantes"), RewardsMath.categories(items))
    }

    @Test fun testFilterByCategory() {
        val items = listOf(
            item(name = "A", merchant = merchant(name = "M1", category = "Restaurantes")),
            item(name = "B", merchant = merchant(name = "M2", category = "Cafés")),
        )
        assertEquals(2, RewardsMath.filter(items, category = null).size)
        assertEquals(listOf("B"), RewardsMath.filter(items, category = "Cafés").map { it.name })
    }

    // MARK: - Como llegar

    @Test fun testDirectionsPrefersMerchantMapsURL() {
        val url = RewardsMath.directionsURL(name = "Café Duran", address = "Calle 50", mapsUrl = "https://maps.app.goo.gl/abc123")
        assertEquals("https://maps.app.goo.gl/abc123", url)
    }

    @Test fun testDirectionsFallsBackToAppleMapsSearch() {
        val url = RewardsMath.directionsURL(name = "Café Duran", address = "Calle 50", mapsUrl = "  ")
        assertNotNull(url)
        assertEquals("maps.apple.com", URI(url!!).host)
        assertEquals("Café Duran, Calle 50", queryValue(url, "q"))
    }

    @Test fun testDirectionsIgnoresNonWebMapsURL() {
        val url = RewardsMath.directionsURL(name = "Tienda", address = null, mapsUrl = "javascript:alert(1)")
        assertNotNull(url)
        assertEquals("maps.apple.com", URI(url!!).host)
    }

    // MARK: - Estados de un canje

    @Test fun testRedemptionStatusDisplayNames() {
        assertEquals("Listo para usar", RewardRedemptionStatus.EMITIDO.displayName)
        assertEquals("Entregado", RewardRedemptionStatus.ENTREGADO.displayName)
        assertEquals("Cancelado", RewardRedemptionStatus.CANCELADO.displayName)
        assertEquals("Vencido", RewardRedemptionStatus.VENCIDO.displayName)
    }

    // MARK: - Decodificado (claves de PostgREST)

    @Test fun testDecodesRewardItemWithEmbeddedMerchant() {
        val json = """
        {
          "id": "6F9619FF-8B86-D011-B42D-00C04FC964FF",
          "merchant_id": "7F9619FF-8B86-D011-B42D-00C04FC964FF",
          "name": "Café latte",
          "description": "Grande, con leche de almendras",
          "photo_url": "https://example.com/latte.jpg",
          "points_cost": 150,
          "status": "active",
          "sort_order": 1,
          "created_at": "2026-11-01T10:00:00Z",
          "updated_at": "2026-11-01T10:00:00Z",
          "partner_merchants": {
            "id": "7F9619FF-8B86-D011-B42D-00C04FC964FF",
            "name": "Café Duran",
            "ruc": "155-1-2024",
            "status": "active",
            "logo_url": null,
            "maps_url": "https://maps.app.goo.gl/abc",
            "category": "Cafés",
            "address": "Calle 50",
            "created_at": "2026-11-01T10:00:00Z",
            "updated_at": "2026-11-01T10:00:00Z"
          }
        }
        """
        val decoded = MonAviJson.decodeFromString(RewardItem.serializer(), json)
        assertEquals(150, decoded.pointsCost)
        assertEquals("Grande, con leche de almendras", decoded.itemDescription)
        assertEquals("Café Duran", decoded.merchantName)
        assertEquals("Cafés", decoded.merchant?.category)
    }

    @Test fun testDecodesMerchantRewardCurrency() {
        fun merchantJSON(currency: String?): String {
            val field = currency?.let { ", \"reward_currency\": $it" } ?: ""
            return """
            {
              "id": "7F9619FF-8B86-D011-B42D-00C04FC964FF",
              "name": "Café Duran",
              "ruc": "155-1-2024",
              "status": "active",
              "created_at": "2026-11-01T10:00:00Z",
              "updated_at": "2026-11-01T10:00:00Z"$field
            }
            """
        }
        fun decode(text: String) = MonAviJson.decodeFromString(PartnerMerchant.serializer(), text)
        assertEquals(RewardCurrency.PUNTOS, decode(merchantJSON("\"puntos\"")).currency)
        assertEquals(RewardCurrency.CASHBACK, decode(merchantJSON("\"cashback\"")).currency)
        assertEquals(RewardCurrency.CASHBACK, decode(merchantJSON("null")).currency)
        assertEquals(RewardCurrency.CASHBACK, decode(merchantJSON(null)).currency)
        assertEquals(RewardCurrency.CASHBACK, decode(merchantJSON("\"millas\"")).currency)
    }

    @Test fun testDecodesPointsBalanceWithAndWithoutHabitColumns() {
        val full = """
        {"user_id": "2F9619FF-8B86-D011-B42D-00C04FC964FF", "confirmed_points": 650, "pending_points": 120,
         "habit_points": 340, "habit_points_earned": 900}
        """
        val balance = MonAviJson.decodeFromString(PointsBalance.serializer(), full)
        assertEquals(650, balance.confirmedPoints)
        assertEquals(120, balance.pendingPoints)
        assertEquals(340, balance.habitPoints)
        assertEquals(900, balance.habitPointsEarned)

        val old = """
        {"user_id": "2F9619FF-8B86-D011-B42D-00C04FC964FF", "confirmed_points": 650, "pending_points": 0}
        """
        val legacy = MonAviJson.decodeFromString(PointsBalance.serializer(), old)
        assertEquals(0, legacy.habitPoints)
        assertEquals(0, legacy.habitPointsEarned)
    }

    private fun redemptionJSON(
        status: String,
        expiresAt: String,
        withItem: Boolean,
        currency: String? = null,
        source: String? = null,
        giftMessage: String? = null,
    ): String {
        var currencyField = currency?.let { ",\n  \"currency\": \"$it\"" } ?: ""
        if (source != null) currencyField += ",\n  \"source\": \"$source\""
        if (giftMessage != null) currencyField += ",\n  \"gift_message\": \"$giftMessage\""
        val itemJSON = """
        {
          "id": "6F9619FF-8B86-D011-B42D-00C04FC964FF",
          "merchant_id": "7F9619FF-8B86-D011-B42D-00C04FC964FF",
          "name": "Café latte",
          "description": null,
          "photo_url": null,
          "points_cost": 150,
          "status": "active",
          "sort_order": 0,
          "partner_merchants": null
        }
        """
        val itemValue = if (withItem) itemJSON else "null"
        return """
        {
          "id": "1F9619FF-8B86-D011-B42D-00C04FC964FF",
          "user_id": "2F9619FF-8B86-D011-B42D-00C04FC964FF",
          "reward_item_id": "6F9619FF-8B86-D011-B42D-00C04FC964FF",
          "merchant_id": "7F9619FF-8B86-D011-B42D-00C04FC964FF",
          "points_cost": 150,
          "code": "AB23CD",
          "status": "$status",
          "expires_at": "$expiresAt",
          "delivered_at": null,
          "created_at": "2026-11-01T10:00:00Z",
          "reward_items": $itemValue$currencyField
        }
        """
    }

    @Test fun testDecodesRedemptionAndFallsBackWhenItemIsHidden() {
        val withItem = redemption(redemptionJSON(status = "emitido", expiresAt = "2099-01-01T00:00:00Z", withItem = true))
        assertEquals("AB23CD", withItem.code)
        assertEquals("Café latte", withItem.itemName)
        assertTrue(withItem.isUsable())

        val withoutItem = redemption(redemptionJSON(status = "entregado", expiresAt = "2099-01-01T00:00:00Z", withItem = false))
        assertNull(withoutItem.item)
        assertEquals("Comercio aliado", withoutItem.merchantName)
        assertFalse(withoutItem.isUsable())
    }

    @Test fun testDecodesRedemptionCurrency() {
        val puntos = redemption(redemptionJSON(status = "emitido", expiresAt = "2099-01-01T00:00:00Z", withItem = true, currency = "puntos"))
        assertEquals(RewardCurrency.PUNTOS, puntos.displayCurrency)
        assertEquals("150 pts", puntos.formattedCost)

        val legacy = redemption(redemptionJSON(status = "emitido", expiresAt = "2099-01-01T00:00:00Z", withItem = false))
        assertEquals(RewardCurrency.CASHBACK, legacy.displayCurrency)
        assertEquals("$1.50", legacy.formattedCost)
    }

    @Test fun testIssuedButExpiredRedemptionShowsAsExpired() {
        val redemption = redemption(redemptionJSON(status = "emitido", expiresAt = "2026-01-01T00:00:00Z", withItem = false))
        val now = Instant.parse("2026-02-01T00:00:00Z")
        assertEquals(RewardRedemptionStatus.VENCIDO, redemption.effectiveStatus(now = now))
        assertFalse(redemption.isUsable(now = now))

        val before = Instant.parse("2025-12-01T00:00:00Z")
        assertEquals(RewardRedemptionStatus.EMITIDO, redemption.effectiveStatus(now = before))
    }

    @Test fun testDecodesGiftSourceAndMessage() {
        val gift = redemption(
            redemptionJSON(
                status = "emitido",
                expiresAt = "2099-01-01T00:00:00Z",
                withItem = true,
                source = "regalo",
                giftMessage = "  ¡Gracias por usar MonAvi!  ",
            ),
        )
        assertTrue(gift.isGift)
        assertEquals("¡Gracias por usar MonAvi!", gift.displayGiftMessage)
        assertEquals("Gratis", gift.displayCostText)

        val legacy = redemption(redemptionJSON(status = "emitido", expiresAt = "2099-01-01T00:00:00Z", withItem = true))
        assertFalse(legacy.isGift)
        assertNull(legacy.displayGiftMessage)
        assertEquals("$1.50", legacy.displayCostText)

        val unknown = redemption(redemptionJSON(status = "emitido", expiresAt = "2099-01-01T00:00:00Z", withItem = false, source = "otro"))
        assertFalse(unknown.isGift)
    }

    @Test fun testActiveGiftsKeepsOnlyUsableGiftsSoonestFirst() {
        val later = redemption(redemptionJSON(status = "emitido", expiresAt = "2099-06-01T00:00:00Z", withItem = false, source = "regalo"))
        val sooner = redemption(redemptionJSON(status = "emitido", expiresAt = "2099-01-01T00:00:00Z", withItem = false, source = "regalo"))
        val expired = redemption(redemptionJSON(status = "emitido", expiresAt = "2026-01-01T00:00:00Z", withItem = false, source = "regalo"))
        val delivered = redemption(redemptionJSON(status = "entregado", expiresAt = "2099-01-01T00:00:00Z", withItem = false, source = "regalo"))
        val purchase = redemption(redemptionJSON(status = "emitido", expiresAt = "2099-01-01T00:00:00Z", withItem = false))
        val now = Instant.parse("2026-11-07T00:00:00Z")
        val gifts = RewardsMath.activeGifts(listOf(later, expired, purchase, delivered, sooner), now = now)
        assertEquals(listOf(sooner.expiresAt, later.expiresAt), gifts.map { it.expiresAt })
    }

    @Test fun testGiftCountText() {
        assertEquals("Tienes 1 cupón", RewardsMath.giftCountText(1))
        assertEquals("Tienes 3 cupones", RewardsMath.giftCountText(3))
    }

    // MARK: - Cupo y descuentos (0065/0066, app 1.0.3)

    @Test fun testDecodesStockAndKindAndToleratesOldServer() {
        val json = """
        {
          "id": "6F9619FF-8B86-D011-B42D-00C04FC964FF",
          "merchant_id": "7F9619FF-8B86-D011-B42D-00C04FC964FF",
          "name": "10% de descuento",
          "description": null,
          "photo_url": null,
          "points_cost": 500,
          "status": "active",
          "sort_order": 0,
          "reward_type": "porcentaje",
          "discount_value": 10.00,
          "max_redemptions": 20,
          "used_count": 15
        }
        """
        val decoded = MonAviJson.decodeFromString(RewardItem.serializer(), json)
        assertEquals(RewardKind.PORCENTAJE, decoded.kind)
        assertTrue(decoded.kind.isDiscount)
        assertEquals(5, decoded.remaining)
        assertEquals("percent", decoded.kind.placeholderSymbol)

        // Servidor viejo (sin columnas nuevas) o tipo desconocido.
        val old = MonAviJson.decodeFromString(
            RewardItem.serializer(),
            """
            {"id": "6F9619FF-8B86-D011-B42D-00C04FC964FF", "merchant_id": "7F9619FF-8B86-D011-B42D-00C04FC964FF",
             "name": "Capuchino", "points_cost": 350, "status": "active", "sort_order": 0, "reward_type": "otro"}
            """,
        )
        assertEquals(RewardKind.PRODUCTO, old.kind)
        assertNull(old.remaining)
    }

    @Test fun testRemainingNeverNegativeAndText() {
        val limited = item(name = "Capuchino", merchant = merchant(name = "Café")).copy(maxRedemptions = 20, usedCount = 25)
        assertEquals(0, limited.remaining)
        assertNull(RewardsMath.remainingText(limited.remaining))
        assertNull(RewardsMath.remainingText(null))
        assertEquals("¡Queda 1!", RewardsMath.remainingText(1))
        assertEquals("Quedan 5", RewardsMath.remainingText(5))
    }

    @Test fun testAvailableHidesPausedAndSoldOut() {
        val cafe = merchant(name = "Café")
        val paused = item(name = "Pausado", merchant = cafe).copy(status = "paused")
        val soldOut = item(name = "Agotado", merchant = cafe).copy(status = "agotado")
        val active = item(name = "Activo", merchant = cafe)
        assertEquals(listOf("Activo"), RewardsMath.available(listOf(paused, soldOut, active)).map { it.name })
    }

    @Test fun testFillingMissingItemsRestoresHiddenProduct() {
        val hidden = redemption(redemptionJSON(status = "entregado", expiresAt = "2099-01-01T00:00:00Z", withItem = false))
        assertEquals("tu producto", hidden.itemName)

        var product = item(name = "Capuchino", merchant = merchant(name = "Café"))
        product = RewardItem(
            id = hidden.rewardItemId, merchantId = product.merchantId, name = "Cupón de $20", itemDescription = null,
            photoUrl = null, pointsCost = 2000, status = "agotado", sortOrder = 0, merchant = product.merchant,
            rewardType = RewardKind.MONTO,
        )
        val filled = RewardsMath.fillingMissingItems(listOf(hidden), listOf(product))
        assertEquals("Cupón de $20", filled.firstOrNull()?.itemName)
        assertTrue(filled.firstOrNull()?.isDiscount ?: false)
        assertEquals("Aplicado", filled.firstOrNull()?.statusText())

        // Un canje que ya traia su producto no se toca.
        val unrelated = RewardsMath.fillingMissingItems(listOf(hidden), emptyList())
        assertNull(unrelated.firstOrNull()?.item)
        assertEquals("Entregado", unrelated.firstOrNull()?.statusText())
    }
}
