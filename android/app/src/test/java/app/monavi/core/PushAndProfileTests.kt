package app.monavi.core

import app.monavi.data.model.ConsentPurpose
import app.monavi.data.model.DgiReceipt
import app.monavi.data.model.MonAviJson
import app.monavi.data.model.ProfileGender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Token de push a hex, genero del perfil, validacion de edad y el titulo de una factura DGI. */
class PushAndProfileTests {
    @Test
    fun testPushTokenHexIsLowercaseAndZeroPadded() {
        val data = byteArrayOf(0x00, 0x0A, 0xFF.toByte(), 0x7B, 0xC4.toByte())
        assertEquals("000aff7bc4", PushTokenFormatter.hexString(data))
    }

    @Test
    fun testPushTokenHexOfEmptyDataIsEmpty() {
        assertEquals("", PushTokenFormatter.hexString(ByteArray(0)))
    }

    @Test
    fun testProfileGenderRawValuesMatchDatabaseCheck() {
        assertEquals(listOf("femenino", "masculino", "otro", "prefiero_no_decir"), ProfileGender.entries.map { it.raw })
        assertEquals("Prefiero no decir", ProfileGender.PREFIERO_NO_DECIR.displayName)
    }

    @Test
    fun testParseAge() {
        assertEquals(null, ProfileSettingsLogic.parseAge("").getOrThrow())
        assertEquals(34, ProfileSettingsLogic.parseAge(" 34 ").getOrThrow())
        assertTrue(ProfileSettingsLogic.parseAge("0").isFailure)
        assertTrue(ProfileSettingsLogic.parseAge("abc").isFailure)
        assertTrue(ProfileSettingsLogic.parseAge("130").isFailure)
    }

    @Test
    fun testParsePhoneMatchesDatabaseCheck() {
        assertEquals(null, ProfileSettingsLogic.parsePhone("").getOrThrow())
        assertEquals(null, ProfileSettingsLogic.parsePhone("  ").getOrThrow())
        assertEquals("+507 6123-4567", ProfileSettingsLogic.parsePhone(" +507 6123-4567 ").getOrThrow())
        assertEquals("(507) 6123 4567", ProfileSettingsLogic.parsePhone("(507) 6123 4567").getOrThrow())
        assertTrue(ProfileSettingsLogic.parsePhone("123456").isFailure)
        assertTrue(ProfileSettingsLogic.parsePhone("6123-4567 ext. 2").isFailure)
        assertTrue(ProfileSettingsLogic.parsePhone("507+61234567").isFailure)
        assertTrue(ProfileSettingsLogic.parsePhone("1".repeat(22)).isFailure)
    }

    @Test
    fun testCleanedTextTurnsBlankIntoNil() {
        assertNull(ProfileSettingsLogic.cleanedText("   "))
        assertEquals("Ana", ProfileSettingsLogic.cleanedText(" Ana "))
    }

    @Test
    fun testOffersConsentPurposeRawValue() {
        assertEquals("ofertas", ConsentPurpose.OFERTAS.raw)
    }

    private fun receiptJSON(merchantName: String?): String {
        val nameValue = merchantName?.let { "\"$it\"" } ?: "null"
        return """
        {
          "id": "1F9619FF-8B86-D011-B42D-00C04FC964FF",
          "user_id": "2F9619FF-8B86-D011-B42D-00C04FC964FF",
          "transaction_id": null,
          "merchant_id": null,
          "cufe": "FE0120000155-1-2024-0000",
          "i_amb": "1",
          "digest_value": null,
          "jwt": null,
          "tipo_doc": "01",
          "tipo_contribuyente": "2",
          "ruc": "155-1-2024",
          "dv": "12",
          "sucursal": "0001",
          "fecha_factura": "2026-11-01",
          "numero_documento": "0000001",
          "punto_facturacion": "001",
          "tipo_emision": "01",
          "numero_seguridad": "123456789",
          "digito_verificador": "1",
          "status": "confirmada",
          "confirmed_amount": 12.5,
          "payment_method": null,
          "merchant_name": $nameValue,
          "authorized_at": "2026-11-01T15:30:00Z",
          "scanned_at": "2026-11-01T16:00:00Z",
          "dgi_checked_at": null,
          "dgi_check_count": 1,
          "created_at": "2026-11-01T16:00:00Z",
          "updated_at": "2026-11-01T16:00:00Z"
        }
        """
    }

    @Test
    fun testDgiReceiptTitlePrefersMerchantName() {
        val named = MonAviJson.decodeFromString<DgiReceipt>(receiptJSON("Super 99"))
        assertEquals("Super 99", named.displayTitle)
        assertTrue(named.hasMerchantName)
        assertNotNull(named.authorizedAt)

        val unnamed = MonAviJson.decodeFromString<DgiReceipt>(receiptJSON(null))
        assertEquals("RUC 155-1-2024", unnamed.displayTitle)
        assertFalse(unnamed.hasMerchantName)
    }
}
