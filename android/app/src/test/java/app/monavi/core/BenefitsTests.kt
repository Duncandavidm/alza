package app.monavi.core

import app.monavi.data.model.BenefitPeriod
import app.monavi.data.model.BenefitState
import app.monavi.data.model.BenefitsMath
import app.monavi.data.model.BenefitsResponse
import app.monavi.data.model.MerchantCategory
import app.monavi.data.model.MonAviJson
import app.monavi.data.model.RewardItem
import app.monavi.data.model.RewardKind
import app.monavi.data.model.RewardRedemptionStatus
import app.monavi.data.model.RewardsMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant

/**
 * Port de MonAviTests/BenefitsTests.swift: descuentos gratis de aliados
 * (0067): decodificado de `my_benefits()`, estados del boton y textos.
 */
class BenefitsTests {
    private val itemId = "6F9619FF-8B86-D011-B42D-00C04FC964FF"
    private val merchantId = "7F9619FF-8B86-D011-B42D-00C04FC964FF"

    private fun benefitsJSON(unlocked: Boolean, activeExpires: String?, againAt: String?, usedUp: Boolean = false): String {
        val active = activeExpires?.let { expires ->
            """
            {
              "id": "8F9619FF-8B86-D011-B42D-00C04FC964FF",
              "user_id": "9F9619FF-8B86-D011-B42D-00C04FC964FF",
              "reward_item_id": "$itemId",
              "merchant_id": "$merchantId",
              "points_cost": 0,
              "code": "AB23CD",
              "status": "emitido",
              "expires_at": "$expires",
              "created_at": "2026-11-20T10:00:00Z",
              "source": "beneficio",
              "currency": "cashback"
            }
            """
        } ?: "null"
        return """
        {
          "unlocked": $unlocked,
          "benefits": [
            {
              "item": {
                "id": "$itemId",
                "merchant_id": "$merchantId",
                "name": "20% de descuento",
                "description": "En toda la tienda",
                "photo_url": null,
                "points_cost": 0,
                "status": "active",
                "sort_order": 0,
                "reward_type": "porcentaje",
                "free_benefit": true,
                "per_user_limit": 1,
                "per_user_period": "semana",
                "max_redemptions": 50,
                "used_count": 47,
                "partner_merchants": {
                  "id": "$merchantId",
                  "name": "Café Duran",
                  "ruc": "155-1-2024",
                  "status": "active",
                  "logo_url": null,
                  "maps_url": null,
                  "category": "Cafés",
                  "address": "Calle 50",
                  "created_at": "2026-11-01T10:00:00Z",
                  "updated_at": "2026-11-01T10:00:00Z"
                }
              },
              "uses_in_period": ${if (againAt == null) 0 else 1},
              "available_again_at": ${againAt?.let { "\"$it\"" } ?: "null"},
              "used_up": $usedUp,
              "active_redemption": $active
            }
          ]
        }
        """
    }

    private fun decode(json: String): BenefitsResponse = MonAviJson.decodeFromString(BenefitsResponse.serializer(), json)

    private val now = Instant.parse("2026-11-20T12:00:00Z")

    @Test fun testDecodesBenefitWithMerchantAndLimit() {
        val response = decode(benefitsJSON(unlocked = true, activeExpires = null, againAt = null))
        assertTrue(response.unlocked)
        val entry = response.benefits.firstOrNull() ?: return fail("sin beneficios")
        assertTrue(entry.item.isFreeBenefit)
        assertEquals(RewardKind.PORCENTAJE, entry.item.kind)
        assertEquals("Café Duran", entry.item.merchantName)
        assertEquals(BenefitPeriod.SEMANA, entry.item.perUserPeriod)
        assertEquals(3, entry.item.remaining)
        assertEquals(BenefitState.Available, BenefitsMath.state(entry, unlocked = response.unlocked, now = now))
        assertEquals("1 vez por semana", BenefitsMath.limitText(limit = entry.item.perUserLimit, period = entry.item.perUserPeriod))
    }

    @Test fun testLockedUntilFirstInvoice() {
        val response = decode(benefitsJSON(unlocked = false, activeExpires = null, againAt = null))
        val entry = response.benefits.firstOrNull() ?: return fail("sin beneficios")
        assertEquals(BenefitState.Locked, BenefitsMath.state(entry, unlocked = response.unlocked, now = now))
        assertEquals("hasta 20%", BenefitsMath.bestPercentText(response.benefits))
    }

    @Test fun testActiveCodeGetsItsProductAndCountsDown() {
        val response = decode(benefitsJSON(unlocked = true, activeExpires = "2026-11-20T12:14:32Z", againAt = null))
        val entry = response.benefits.firstOrNull() ?: return fail("sin beneficios")
        val state = BenefitsMath.state(entry, unlocked = true, now = now)
        val redemption = (state as? BenefitState.Active)?.redemption ?: return fail("Debia tener un codigo vigente")
        assertTrue(redemption.isBenefit)
        assertEquals("20% de descuento", redemption.itemName)
        assertEquals("Descuento", redemption.displayCostText)
        assertEquals("14:32", BenefitsMath.countdownText(redemption.expiresAt, now = now))
        assertNull(BenefitsMath.countdownText(redemption.expiresAt, now = redemption.expiresAt))
    }

    @Test fun testExpiredCodeFallsBackToAvailable() {
        val response = decode(benefitsJSON(unlocked = true, activeExpires = "2026-11-20T11:59:00Z", againAt = null))
        val entry = response.benefits.firstOrNull() ?: return fail("sin beneficios")
        assertEquals(BenefitState.Available, BenefitsMath.state(entry, unlocked = true, now = now))
    }

    @Test fun testCooldownAndUsedUp() {
        val again = "2026-11-23T05:00:00Z"
        val cooldown = decode(benefitsJSON(unlocked = true, activeExpires = null, againAt = again))
        val entry = cooldown.benefits.firstOrNull() ?: return fail("sin beneficios")
        assertEquals(BenefitState.Cooldown(Instant.parse(again)), BenefitsMath.state(entry, unlocked = true, now = now))

        val usedUp = decode(benefitsJSON(unlocked = true, activeExpires = null, againAt = null, usedUp = true))
        val usedEntry = usedUp.benefits.firstOrNull() ?: return fail("sin beneficios")
        assertEquals(BenefitState.UsedUp, BenefitsMath.state(usedEntry, unlocked = true, now = now))
    }

    @Test fun testEmptyOrMalformedResponseIsEmpty() {
        val empty = decode("""{"unlocked": false, "benefits": []}""")
        assertEquals(BenefitsResponse.EMPTY, empty)
        val missing = decode("{}")
        assertFalse(missing.unlocked)
        assertTrue(missing.benefits.isEmpty())
    }

    @Test fun testLimitTextsAndLeadingNumber() {
        assertEquals("2 veces por mes", BenefitsMath.limitText(limit = 2, period = BenefitPeriod.MES))
        assertEquals("1 vez por semana", BenefitsMath.limitText(limit = null, period = null))
        assertEquals("1 vez en total", BenefitsMath.limitText(limit = 1, period = BenefitPeriod.SIEMPRE))
        assertEquals(15, RewardsMath.leadingNumber("15% de descuento"))
        assertNull(RewardsMath.leadingNumber("Cupón de $20"))
    }

    @Test fun testUnknownPeriodAndSourceAreTolerated() {
        val json = """{"id": "6F9619FF-8B86-D011-B42D-00C04FC964FF", "merchant_id": "7F9619FF-8B86-D011-B42D-00C04FC964FF", "name": "10% de descuento", "points_cost": 0, "status": "active", "sort_order": 0, "free_benefit": true, "per_user_limit": 1, "per_user_period": "quincena"}"""
        val item = MonAviJson.decodeFromString(RewardItem.serializer(), json)
        assertEquals(BenefitPeriod.SEMANA, item.perUserPeriod)
    }

    @Test fun testHistoryHidesExpiredBenefitCodesOnly() {
        val response = decode(benefitsJSON(unlocked = true, activeExpires = "2026-11-20T11:59:00Z", againAt = null))
        val expiredBenefit = response.benefits.firstOrNull()?.activeRedemption
        assertNotNull(expiredBenefit)
        val delivered = expiredBenefit!!.copy(status = RewardRedemptionStatus.ENTREGADO)
        assertEquals(1, RewardsMath.historyRows(listOf(expiredBenefit, delivered), now = now).size)
        assertEquals("Aplicado", delivered.statusText(now = now))
    }

    @Test fun testCategoriesFollowPanelOrderAndEmoji() {
        val info = listOf(
            MerchantCategory(name = "Restaurantes y cafeterías", emoji = "🍽️", sortOrder = 1),
            MerchantCategory(name = "Mascotas", emoji = "🐾", sortOrder = 8),
        )
        assertEquals(
            listOf("Restaurantes y cafeterías", "Mascotas", "Belleza", "Zapatos"),
            RewardsMath.orderedCategories(listOf("Mascotas", "Zapatos", "Restaurantes y cafeterías", "Belleza"), info = info),
        )
        assertEquals("🐾 Mascotas", RewardsMath.categoryTitle("Mascotas", info = info))
        assertEquals("Belleza", RewardsMath.categoryTitle("Belleza", info = info))
    }
}
