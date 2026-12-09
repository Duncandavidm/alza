package app.monavi.core

import app.monavi.core.rewards.MoneyRain
import app.monavi.data.model.MonAviJson
import app.monavi.data.model.PartnerMerchant
import app.monavi.data.model.RewardsMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

/**
 * Port de MonAviTests/BranchesAndCelebrationTests.swift: sucursales de
 * comercios (0076) y la mezcla de la lluvia de billetes al canjear.
 */
class BranchesAndCelebrationTests {
    private val json = """
    {
      "id": "7F9619FF-8B86-D011-B42D-00C04FC964FF",
      "name": "Café La Esquina",
      "ruc": "155-1-2024",
      "status": "active",
      "logo_url": null,
      "maps_url": "https://maps.app.goo.gl/principal",
      "category": "Cafetería",
      "address": "Calle 50, Obarrio",
      "created_at": "2026-11-01T10:00:00Z",
      "updated_at": "2026-11-01T10:00:00Z",
      "merchant_branches": [
        {"id": "8F9619FF-8B86-D011-B42D-00C04FC964FF", "name": "San Francisco", "address": "Vía Porras", "maps_url": null, "sort_order": 1},
        {"id": "9F9619FF-8B86-D011-B42D-00C04FC964FF", "name": "Costa del Este", "address": "Town Center", "maps_url": "https://maps.app.goo.gl/costa", "sort_order": 0}
      ]
    }
    """

    private fun decode(text: String): PartnerMerchant = MonAviJson.decodeFromString(PartnerMerchant.serializer(), text)

    @Test fun testDecodesBranchesInPanelOrder() {
        val merchant = decode(json)
        assertEquals(listOf("Costa del Este", "San Francisco"), merchant.sortedBranches.map { it.name })
        assertEquals("y 2 sucursales más", RewardsMath.branchesText(merchant))
    }

    @Test fun testDirectionsOptionsListMainThenBranches() {
        val options = RewardsMath.directionsOptions(decode(json))
        assertEquals(3, options.size)
        assertEquals("Café La Esquina · Principal", options.first().title)
        assertEquals("https://maps.app.goo.gl/principal", options.first().url)
        assertEquals("https://maps.app.goo.gl/costa", options[1].url)
        // Sin enlace propio: busqueda en Apple Maps con el nombre y la direccion.
        assertEquals("maps.apple.com", URI(options[2].url).host)
    }

    @Test fun testMerchantWithoutBranchesHasOneOption() {
        val single = json.replace(Regex("""(?s),\s*"merchant_branches": \[.*\]"""), "")
        val merchant = decode(single)
        assertNull(RewardsMath.branchesText(merchant))
        val options = RewardsMath.directionsOptions(merchant)
        assertEquals(1, options.size)
        assertEquals("Café La Esquina", options.first().title)
    }

    @Test fun testRainHasMoreBillsThanEmojis() {
        val pieces = MoneyRain.makePieces(count = 50)
        val bills = pieces.count { it.kind is MoneyRain.Piece.Kind.Bill }
        assertEquals(30, bills)
        assertTrue(bills > pieces.size - bills)
        assertTrue(MoneyRain.celebrationEmojis.contains("🎉"))
    }
}
