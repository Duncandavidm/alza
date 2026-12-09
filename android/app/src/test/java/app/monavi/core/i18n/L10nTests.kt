package app.monavi.core.i18n

import app.monavi.core.SpanishDates
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

class L10nTests {
    @Before fun setUp() {
        L10n.installEnglish("""{"Guardar":"Save","Te quedan %@":"You have %@ left","+%lld de cashback":"+%lld cashback","%1${'$'}@ de %2${'$'}@":"%2${'$'}@ of %1${'$'}@"}""")
    }

    @After fun tearDown() {
        L10n.resetForTests()
        AppLanguage.resetForTests()
    }

    @Test fun spanishIsTheKeyItself() {
        assertEquals("Guardar", tr("Guardar"))
        assertEquals("Te quedan $12.00", tr("Te quedan %@", "$12.00"))
    }

    @Test fun englishUsesTheTable() {
        AppLanguage.choose(AppLanguage.ENGLISH)
        assertEquals("Save", tr("Guardar"))
        assertEquals("You have $12.00 left", tr("Te quedan %@", "$12.00"))
        assertEquals("+5 cashback", tr("+%lld de cashback", 5))
        assertEquals("B of A", tr("%1${'$'}@ de %2${'$'}@", "A", "B"))
    }

    @Test fun missingEnglishFallsBackToSpanishAndIsRecorded() {
        AppLanguage.choose(AppLanguage.ENGLISH)
        assertEquals("Sin traducir", tr("Sin traducir"))
        assert("Sin traducir" in L10n.missingKeys)
    }

    @Test fun percentSignsAreLeftAloneWithoutArgs() {
        assertEquals("1% de cashback", tr("1% de cashback"))
        assertEquals("10% de 5", tr("10%% de %lld", 5))
    }

    @Test fun defaultIsSpanishUntilRestore() {
        assertEquals(AppLanguage.SPANISH, AppLanguage.current)
        AppLanguage.restore(Locale.US)
        assertEquals(AppLanguage.ENGLISH, AppLanguage.current)
    }

    @Test fun datesFollowTheLanguage() {
        val instant = LocalDate.of(2028, 8, 12).atStartOfDay().toInstant(ZoneOffset.UTC)
        assertEquals("agosto de 2028", SpanishDates.monthYear(instant, ZoneOffset.UTC))
        AppLanguage.choose(AppLanguage.ENGLISH)
        assertEquals("August 2028", SpanishDates.monthYear(instant, ZoneOffset.UTC))
        assertEquals("August 12", SpanishDates.dayMonth(instant, ZoneOffset.UTC))
        assertEquals("Sat", SpanishDates.format(instant, ZoneOffset.UTC, "EEE"))
    }
}
