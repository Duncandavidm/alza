package app.monavi.features.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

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
        assertEquals("28 nov 2026", formatAbbreviatedDate(Instant.parse("2026-11-28T15:00:00Z"), ZoneOffset.UTC))
        assertEquals("2 sept 2026, 3:04 p. m.", formatDateTimeShort(Instant.parse("2026-09-02T15:04:00Z"), ZoneOffset.UTC))
        assertTrue(formatTimeOfDay(20 * 60).startsWith("8:00"))
        assertEquals(
            "Únete a MonAvi y gana \$0.50 de cashback con mi código MARIA7: ${PlayStore.APP_URL}",
            referralShareMessage(app.monavi.data.model.ReferralRewardCents.DEFAULT, "MARIA7"),
        )
    }
}
