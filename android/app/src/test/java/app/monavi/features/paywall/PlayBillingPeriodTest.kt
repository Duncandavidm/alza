package app.monavi.features.paywall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayBillingPeriodTest {
    @Test fun parsesPlayPeriods() {
        assertEquals(BillingPeriod(1, BillingPeriod.Unit.Month), PlayBillingGateway.parsePeriod("P1M"))
        assertEquals(BillingPeriod(1, BillingPeriod.Unit.Year), PlayBillingGateway.parsePeriod("P1Y"))
        assertEquals(BillingPeriod(1, BillingPeriod.Unit.Week), PlayBillingGateway.parsePeriod("P1W"))
        assertEquals(BillingPeriod(3, BillingPeriod.Unit.Day), PlayBillingGateway.parsePeriod("P3D"))
    }

    @Test fun fourteenDaysReadsAsTwoWeeks() {
        assertEquals(BillingPeriod(2, BillingPeriod.Unit.Week), PlayBillingGateway.parsePeriod("P14D"))
        assertEquals("2 semanas", PaywallStore.formattedPeriod(PlayBillingGateway.parsePeriod("P14D")!!))
    }

    @Test fun rejectsUnknownFormats() {
        assertNull(PlayBillingGateway.parsePeriod(""))
        assertNull(PlayBillingGateway.parsePeriod("P1M2D"))
        assertNull(PlayBillingGateway.parsePeriod("1M"))
    }
}
