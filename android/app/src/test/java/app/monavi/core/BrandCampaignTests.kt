package app.monavi.core

import app.monavi.core.notifications.NotificationManager
import app.monavi.data.model.BrandCampaign
import app.monavi.data.model.BrandCampaignText
import app.monavi.data.model.MonAviJson
import app.monavi.data.model.RewardCurrency
import app.monavi.data.repo.BrandCampaignsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/**
 * Port de MonAviTests/BrandCampaignTests.swift: "Ofertas de marcas" y el
 * aviso de pago con tarjeta en un comercio aliado.
 */
class BrandCampaignTests {
    // MARK: - Texto del bono

    @Test fun testPerUnitPoints() {
        assertEquals("+10 pts por unidad", BrandCampaignText.bonusText(currency = RewardCurrency.PUNTOS, perUnit = 10, percent = null))
    }

    @Test fun testPerUnitCashbackCents() {
        assertEquals("+25¢ por unidad", BrandCampaignText.bonusText(currency = RewardCurrency.CASHBACK, perUnit = 25, percent = null))
    }

    @Test fun testPerUnitWinsOverPercent() {
        assertEquals("+5 pts por unidad", BrandCampaignText.bonusText(currency = RewardCurrency.PUNTOS, perUnit = 5, percent = 2.0))
    }

    @Test fun testDoubleCashback() {
        assertEquals("Doble cashback", BrandCampaignText.bonusText(currency = RewardCurrency.CASHBACK, perUnit = null, percent = 1.0))
        assertEquals("Doble cashback", BrandCampaignText.bonusText(currency = RewardCurrency.CASHBACK, perUnit = 0, percent = 1.0))
    }

    @Test fun testPercentCashback() {
        assertEquals("+2¢ por cada $1", BrandCampaignText.bonusText(currency = RewardCurrency.CASHBACK, perUnit = null, percent = 2.0))
        assertEquals("+1.5¢ por cada $1", BrandCampaignText.bonusText(currency = RewardCurrency.CASHBACK, perUnit = null, percent = 1.5))
    }

    @Test fun testPercentPoints() {
        assertEquals("+1 pts por cada $1", BrandCampaignText.bonusText(currency = RewardCurrency.PUNTOS, perUnit = null, percent = 1.0))
    }

    @Test fun testNoBonus() {
        assertNull(BrandCampaignText.bonusText(currency = RewardCurrency.CASHBACK, perUnit = null, percent = null))
        assertNull(BrandCampaignText.bonusText(currency = RewardCurrency.PUNTOS, perUnit = 0, percent = 0.0))
    }

    @Test fun testUnitsLimitText() {
        assertEquals("Hasta 3 unidades por factura", BrandCampaignText.unitsLimitText(3))
        assertEquals("Hasta 1 unidad por factura", BrandCampaignText.unitsLimitText(1))
        assertNull(BrandCampaignText.unitsLimitText(null))
        assertNull(BrandCampaignText.unitsLimitText(0))
    }

    @Test fun testNumberFormatting() {
        assertEquals("2", BrandCampaignText.number(2.0))
        assertEquals("1.5", BrandCampaignText.number(1.5))
        assertEquals("0.25", BrandCampaignText.number(0.25))
    }

    // MARK: - Filtro y orden

    @Test fun testCurrentFiltersByDatesAndSortsByEnd() {
        val now = Instant.now()
        val day = 86_400L
        val expired = BrandCampaign(brand = "Vieja", name = "", bonusCurrency = RewardCurrency.CASHBACK, endsAt = now.minusSeconds(day))
        val future = BrandCampaign(brand = "Futura", name = "", bonusCurrency = RewardCurrency.CASHBACK, startsAt = now.plusSeconds(day))
        val late = BrandCampaign(brand = "Tarde", name = "", bonusCurrency = RewardCurrency.CASHBACK, endsAt = now.plusSeconds(10 * day))
        val soon = BrandCampaign(brand = "Pronto", name = "", bonusCurrency = RewardCurrency.CASHBACK, endsAt = now.plusSeconds(day))
        val open = BrandCampaign(brand = "Abierta", name = "", bonusCurrency = RewardCurrency.CASHBACK)

        val result = BrandCampaignsRepository.current(listOf(expired, future, open, late, soon), now = now)
        assertEquals(listOf("Pronto", "Tarde", "Abierta"), result.map { it.brand })
    }

    // MARK: - Decodificado

    @Test fun testDecodesTolerantly() {
        val json = """
        {
          "id": "6F9619FF-8B86-D011-B42D-00C04FC964FF",
          "brand": "Coca-Cola",
          "name": "Verano",
          "description": "Compra Coca-Cola 2L",
          "image_url": null,
          "merchant_rucs": ["155-1-2024"],
          "bonus_currency": "puntos",
          "bonus_per_unit": 10,
          "bonus_percent": null,
          "max_units_per_receipt": 3,
          "starts_at": "2026-11-01T00:00:00+00:00",
          "ends_at": "2026-11-30",
          "status": "active"
        }
        """
        val campaign = MonAviJson.decodeFromString(BrandCampaign.serializer(), json)
        assertEquals("Coca-Cola", campaign.brand)
        assertEquals(RewardCurrency.PUNTOS, campaign.bonusCurrency)
        assertEquals(10, campaign.bonusPerUnit)
        assertNull(campaign.bonusPercent)
        assertEquals(3, campaign.maxUnitsPerReceipt)
        assertEquals(listOf("155-1-2024"), campaign.merchantRucs)
        assertNotNull(campaign.startsAt)
        assertNotNull(campaign.endsAt)
        assertEquals("+10 pts por unidad", BrandCampaignText.bonusText(campaign))
    }

    @Test fun testDecodesNumericAsString() {
        val json = """
        {"id": "6F9619FF-8B86-D011-B42D-00C04FC964FF", "brand": "Nestlé", "name": "x",
         "bonus_currency": "cashback", "bonus_percent": "1", "status": "active"}
        """
        val campaign = MonAviJson.decodeFromString(BrandCampaign.serializer(), json)
        assertEquals(1.0, campaign.bonusPercent!!, 0.0)
        assertEquals("Doble cashback", BrandCampaignText.bonusText(campaign))
    }

    // MARK: - Comercio aliado (Atajos)

    @Test fun testPartnerMatchIgnoresCaseAndAccents() {
        val partners = listOf("Super 99", "Farmacias Arrocha", "Café Unido")
        assertEquals("Super 99", PartnerMerchantMatcher.match(merchant = "SUPER 99 VIA ESPAÑA", partnerNames = partners))
        assertEquals("Café Unido", PartnerMerchantMatcher.match(merchant = "cafe unido costa del este", partnerNames = partners))
        assertEquals("Farmacias Arrocha", PartnerMerchantMatcher.match(merchant = "ARROCHA", partnerNames = partners))
        assertNull(PartnerMerchantMatcher.match(merchant = "Riba Smith", partnerNames = partners))
    }

    @Test fun testPartnerMatchSkipsTooShortNames() {
        assertNull(PartnerMerchantMatcher.match(merchant = "ab", partnerNames = listOf("ab")))
        assertNull(PartnerMerchantMatcher.match(merchant = "Rey Panama", partnerNames = listOf("R")))
    }

    @Test fun testPartnerHintIdIsPerMerchantAndDay() {
        val calendar = MonAviCalendar(PANAMA, firstWeekday = 1)
        val date = calendar.date(2026, 11, 7, 15)
        val id = NotificationManager.partnerCardHintId(merchant = "Café Unido", date = date, calendar = calendar)
        assertEquals("partner-card-cafe unido-2026-11-07", id)
        assertEquals(NotificationManager.partnerCardHintId(merchant = "CAFE UNIDO", date = date, calendar = calendar), id)
    }
}
