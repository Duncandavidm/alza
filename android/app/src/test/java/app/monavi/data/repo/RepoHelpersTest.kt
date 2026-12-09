package app.monavi.data.repo

import app.monavi.data.model.BrandCampaign
import app.monavi.data.model.RewardCurrency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Logica pura de los repositorios (sin red). */
class RepoHelpersTest {

    @Test
    fun aiErrorMessageReadsServerText() {
        val body = """{"error": "Usaste tus 100 preguntas de este mes. Se renuevan el 1 de diciembre.", "code": "ai_quota"}"""
        assertEquals("Usaste tus 100 preguntas de este mes. Se renuevan el 1 de diciembre.", AIErrorMessage.message(body))
        assertNull(AIErrorMessage.message("no json"))
        assertNull(AIErrorMessage.message(""))
        assertNull(AIErrorMessage.message("""{"error": "   "}"""))
    }

    @Test
    fun referralCodeIsNormalized() {
        assertEquals("AB12CD", ReferralRepository.normalized(" ab-12 cd99 "))
        assertEquals("", ReferralRepository.normalized("--"))
    }

    @Test
    fun emailVerificationHelpers() {
        assertTrue(EmailVerificationRepository.isVerificationRequired("VERIFICA tu correo para canjear"))
        assertFalse(EmailVerificationRepository.isVerificationRequired("Saldo insuficiente"))
        assertEquals(true, EmailVerificationRepository.parseBool(" \"true\" "))
        assertEquals(false, EmailVerificationRepository.parseBool("f"))
        assertNull(EmailVerificationRepository.parseBool("null"))
    }

    private fun campaign(brand: String, starts: String?, ends: String?) = BrandCampaign(
        id = brand, brand = brand, name = brand, bonusCurrency = RewardCurrency.CASHBACK,
        startsAt = starts?.let(Instant::parse), endsAt = ends?.let(Instant::parse),
    )

    @Test
    fun brandCampaignsCurrentFiltersAndSorts() {
        val now = Instant.parse("2026-12-09T12:00:00Z")
        val result = BrandCampaignsRepository.current(
            listOf(
                campaign("zeta", null, null),
                campaign("Alfa", null, null),
                campaign("late", null, "2026-12-31T00:00:00Z"),
                campaign("soon", "2026-12-01T00:00:00Z", "2026-12-10T00:00:00Z"),
                campaign("future", "2026-12-20T00:00:00Z", null),
                campaign("past", null, "2026-12-01T00:00:00Z"),
            ),
            now,
        )
        assertEquals(listOf("soon", "late", "Alfa", "zeta"), result.map { it.brand })
    }
}
