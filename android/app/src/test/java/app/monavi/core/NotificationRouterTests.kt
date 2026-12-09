package app.monavi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class NotificationRouterTests {
    @Before
    fun setUp() = resetCountry()

    @Test
    fun testPointsScreenOpensPoints() {
        val router = NotificationRouter()
        router.open(screen = "points")
        assertEquals(NotificationDestination.POINTS, router.destination)
    }

    @Test
    fun testUnknownOrMissingScreenDoesNothing() {
        val router = NotificationRouter()
        router.open(screen = null)
        assertNull(router.destination)
        router.open(screen = "otra-cosa")
        assertNull(router.destination)
    }

    @Test
    fun testRedemptionsScreenOpensMyRedemptions() {
        val router = NotificationRouter()
        router.open(screen = "redemptions")
        assertEquals(NotificationDestination.REDEMPTIONS, router.destination)
    }

    @Test
    fun testHomeScreenClearsAnyOpenDestination() {
        val router = NotificationRouter()
        router.open(screen = "rewards")
        assertEquals(NotificationDestination.REWARDS, router.destination)
        router.open(screen = "home")
        assertNull(router.destination)
    }
}
