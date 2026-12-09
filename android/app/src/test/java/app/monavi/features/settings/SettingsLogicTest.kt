package app.monavi.features.settings

import app.monavi.data.model.MovementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant

/** Reglas puras de Ajustes, con los mismos casos que el código Swift. Sin red. */
class SettingsLogicTest {

    @Test fun phone_rules_match_profiles_check() {
        assertNull(ProfileSettingsLogic.parsePhone("   ").getOrThrow())
        assertEquals("+507 6123-4567", ProfileSettingsLogic.parsePhone(" +507 6123-4567 ").getOrThrow())
        assertEquals("(507) 612-3456", ProfileSettingsLogic.parsePhone("(507) 612-3456").getOrThrow())
        assertTrue(ProfileSettingsLogic.parsePhone("123").isFailure)
        assertTrue(ProfileSettingsLogic.parsePhone("abc1234567").isFailure)
        assertTrue(ProfileSettingsLogic.parsePhone("+1234567890123456789012").isFailure)
        assertNull(ProfileSettingsLogic.phoneError(""))
        assertEquals(ProfileSettingsLogic.PHONE_ERROR, ProfileSettingsLogic.phoneError("12"))
    }

    @Test fun age_rules() {
        assertNull(ProfileSettingsLogic.parseAge("").getOrThrow())
        assertEquals(34, ProfileSettingsLogic.parseAge(" 34 ").getOrThrow())
        assertTrue(ProfileSettingsLogic.parseAge("0").isFailure)
        assertTrue(ProfileSettingsLogic.parseAge("121").isFailure)
        assertEquals(82, ProfileSettingsLogic.ageOptions(30).size)
        val withOld = ProfileSettingsLogic.ageOptions(105)
        assertEquals(83, withOld.size)
        assertEquals(105, withOld.last())
        assertEquals(listOf(16) + (18..99).toList(), ProfileSettingsLogic.ageOptions(16))
    }

    @Test fun cleaned_text_and_sign_in_method() {
        assertNull(ProfileSettingsLogic.cleanedText("  "))
        assertEquals("Ana", ProfileSettingsLogic.cleanedText(" Ana "))
        assertEquals("Correo y contraseña", ProfileSettingsLogic.signInMethod("email"))
        assertEquals("Apple", ProfileSettingsLogic.signInMethod("Apple"))
        assertNull(ProfileSettingsLogic.signInMethod("github"))
    }

    @Test fun csv_field_quoting_and_parsing() {
        assertEquals("simple", SettingsCsv.field("simple"))
        assertEquals("\"a,b\"", SettingsCsv.field("a,b"))
        assertEquals("\"di \"\"hola\"\"\"", SettingsCsv.field("di \"hola\""))
        assertEquals(listOf("a,b", "di \"hola\"", ""), SettingsCsv.parseLine("\"a,b\",\"di \"\"hola\"\"\","))
        assertEquals("12.5", SettingsCsv.decimal(BigDecimal("12.50")))
        assertEquals("-3", SettingsCsv.decimal(BigDecimal("-3.00")))
        assertEquals("0", SettingsCsv.decimal(BigDecimal("0.00")))
        assertEquals("2026-11-28T15:04:05Z", SettingsCsv.isoDate(Instant.parse("2026-11-28T15:04:05.789Z")))
    }

    @Test fun csv_parse_rows() {
        val text = SettingsCsv.row(SettingsCsv.header) +
            "movimiento,2026-11-28T15:04:05Z,,\"Almuerzo, con IVA\",Comida,gasto,-12.5,trabajo|cliente\r\n" +
            "recurrente,,15,Alquiler,Vivienda,gasto,650,\n" +
            "\n" +
            "corta,1,2\n" +
            "movimiento,,,Ingreso,,desconocido,abc,\n"
        val rows = SettingsCsv.parse(text)
        assertEquals(3, rows.size)
        val first = rows[0]
        assertFalse(first.isRecurring)
        assertEquals(Instant.parse("2026-11-28T15:04:05Z"), first.occurredAt)
        assertEquals("Almuerzo, con IVA", first.name)
        assertEquals(BigDecimal("-12.5"), first.amount)
        assertEquals(listOf("trabajo", "cliente"), first.tags)
        val second = rows[1]
        assertTrue(second.isRecurring)
        assertEquals(15, second.dayOfMonth)
        assertNull(second.occurredAt)
        assertTrue(second.tags.isEmpty())
        val third = rows[2]
        assertEquals(MovementType.GASTO, third.movementType)
        assertEquals(BigDecimal.ZERO, third.amount)
        assertNull(third.category)
        assertTrue(SettingsCsv.parse(SettingsCsv.row(SettingsCsv.header)).isEmpty())
    }

    @Test fun category_rules() {
        assertTrue(UserCategoryRules.duplicatesBuiltIn("educacion"))
        assertTrue(UserCategoryRules.duplicatesBuiltIn("COMIDA"))
        assertFalse(UserCategoryRules.duplicatesBuiltIn("Gimnasio"))
        assertTrue(UserCategoryRules.canSave(" Gym ", "🏋️", isSaving = false))
        assertFalse(UserCategoryRules.canSave("   ", "🏋️", isSaving = false))
        assertFalse(UserCategoryRules.canSave("x".repeat(31), "🏋️", isSaving = false))
        assertFalse(UserCategoryRules.canSave("Gym", "🏋️", isSaving = true))
        assertEquals("💇‍♀️", UserCategoryRules.firstGrapheme("💇‍♀️abc"))
        assertTrue(UserCategoryRules.isEmoji("🍔"))
        assertTrue(UserCategoryRules.isEmoji("☕️"))
        assertTrue(UserCategoryRules.isEmoji("⚽"))
        assertFalse(UserCategoryRules.isEmoji("a"))
        assertFalse(UserCategoryRules.isEmoji("7"))
        assertFalse(UserCategoryRules.isEmoji("✈"))
        assertTrue(UserCategoryRules.isEmoji("✈️"))
        assertEquals(40, UserCategoryRules.suggestedEmojis.size)
    }

    @Test fun delete_confirmation() {
        assertTrue(DeleteAccountRules.isConfirmed(" eliminar "))
        assertTrue(DeleteAccountRules.isConfirmed("ELIMINAR"))
        assertFalse(DeleteAccountRules.isConfirmed("ELIMINA"))
    }

    @Test fun notification_preference_defaults() {
        assertEquals(20 * 60, SettingsKeys.clampedDailyLogMinutes(-5))
        assertEquals(20 * 60, SettingsKeys.clampedDailyLogMinutes(1440))
        assertEquals(0, SettingsKeys.clampedDailyLogMinutes(0))
        assertEquals(3, SettingsKeys.normalizedLeadDays(null))
        assertEquals(3, SettingsKeys.normalizedLeadDays(0))
        assertEquals(5, SettingsKeys.normalizedLeadDays(5))
        assertEquals("marketStudyConsentPrompted-ABC-1", SettingsKeys.marketStudyPrompted("abc-1"))
    }

    @Test fun formats() {
        assertEquals("$3,000.00", formatAppCurrency(BigDecimal(3000)))
        assertTrue(formatTimeOfDay(20 * 60).startsWith("8:00"))
        assertEquals(
            "Únete a MonAvi y gana \$0.50 de cashback con mi código MARIA7: ${PlayStore.APP_URL}",
            referralShareMessage(app.monavi.data.model.ReferralRewardCents.DEFAULT, "MARIA7"),
        )
    }
}
