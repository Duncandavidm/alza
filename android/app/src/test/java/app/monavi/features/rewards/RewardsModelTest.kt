package app.monavi.features.rewards

import app.monavi.core.rewards.PartnerMerchantSummary
import app.monavi.data.model.RewardRedemptionSource
import app.monavi.data.model.RewardRedemptionStatus
import app.monavi.data.model.WelcomeMissionClaimResult
import app.monavi.data.model.WelcomeMissionStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class RewardsModelTest {
    private fun loaded(backend: FakeRewardsBackend = FakeRewardsBackend(), mode: RewardsMode = RewardsMode.Merchants) = runBlocking {
        RewardsModel(backend, mode).also { it.refresh("u1") }
    }

    @Test
    fun refreshCargaTodo() {
        val state = loaded().state
        assertTrue(state.hasLoaded)
        assertEquals(4, state.items.size)
        assertEquals(840, state.balance.confirmedPoints)
        assertEquals(2, state.benefits.benefits.size)
        assertNull(state.errorMessage)
        assertEquals("Dónde canjear", state.navigationTitle)
    }

    @Test
    fun refreshSinUsuarioNoHaceNada() = runBlocking {
        val backend = FakeRewardsBackend()
        val model = RewardsModel(backend)
        model.refresh(null)
        assertFalse(model.state.hasLoaded)
        assertEquals(0, backend.itemsCalls)
    }

    @Test
    fun errorAlCargarComercios() {
        val state = loaded(FakeRewardsBackend(failItems = true)).state
        assertEquals("No pudimos cargar los comercios aliados. Desliza hacia abajo para intentar de nuevo.", state.errorMessage)
        assertTrue(state.hasLoaded)
    }

    @Test
    fun categoriasEnElOrdenDelPanelYFiltro() {
        val model = loaded()
        assertEquals(listOf("Cafés", "Supermercados", "Entretenimiento"), model.state.chipCategories)
        model.selectCategory("Cafés")
        assertEquals(listOf("Café Durán"), model.state.merchantSummaries.map { it.name })
        assertTrue(model.state.visibleItems.all { it.merchant?.category == "Cafés" })
    }

    @Test
    fun cambiarDePestanaQuitaCategoriaQueNoExiste() {
        val model = loaded()
        model.selectCategory("Entretenimiento")
        model.selectMode(RewardsMode.Benefits)
        // Entretenimiento no tiene descuentos pero sí premios: Benefits mezcla ambos, se mantiene.
        assertEquals(RewardsMode.Benefits, model.state.mode)
        assertEquals("Descuentos para ti", model.state.navigationTitle)
        model.selectCategory("Inexistente")
        model.selectMode(RewardsMode.Merchants)
        assertNull(model.state.selectedCategory)
    }

    @Test
    fun verPremiosDeUnComercioYVolver() {
        val model = loaded()
        val cafe = PartnerMerchantSummary.group(model.state.items, model.state.benefitItems).first { it.name == "Café Durán" }
        model.showMerchant(cafe)
        assertEquals(RewardsMode.Rewards, model.state.mode)
        assertEquals(RewardsMode.Merchants, model.state.pickerSelection)
        assertEquals(listOf("Café latte", "Croissant de mantequilla"), model.state.visibleItems.map { it.name })
        assertEquals(listOf("20% de descuento"), model.state.visibleBenefits.map { it.item.name })
        assertEquals("Café Durán", model.state.merchantName("m-cafe"))
        model.clearMerchantFilter()
        assertEquals(RewardsMode.Merchants, model.state.mode)
        assertNull(model.state.merchantFilter)
    }

    @Test
    fun descuentoBloqueadoAbreElEscaner() {
        val model = loaded(FakeRewardsBackend(benefits = RewardsFixtures.benefits(unlocked = false)))
        assertTrue(model.primaryAction(model.state.benefits.benefits.first()))
    }

    @Test
    fun descuentoDisponiblePideConfirmar() {
        val model = loaded()
        assertFalse(model.primaryAction(model.state.benefits.benefits.first()))
        assertTrue(model.state.isConfirmingBenefit)
        assertEquals("b-20", model.state.pendingBenefit?.id)
    }

    @Test
    fun canjeExitosoMuestraElCodigoYCelebra() = runBlocking {
        val backend = FakeRewardsBackend()
        val model = loaded(backend)
        model.askToRedeem(RewardsFixtures.latte)
        assertTrue(model.state.isConfirming)
        assertEquals("Canjear por \$3.50", model.state.confirmButtonTitle(RewardsFixtures.latte))
        model.redeem(RewardsFixtures.latte, "u1")
        assertFalse(model.state.isRedeeming)
        assertEquals("r-1", model.state.presentedRedemption?.id)
        assertEquals("r-1", model.state.celebrateRedemptionId)
        assertNull(model.state.pendingItem)
        // Sin cupo: solo se recarga el saldo.
        assertEquals(2, backend.balanceCalls)
        model.dismissRedemption()
        assertNull(model.state.presentedRedemption)
        assertNull(model.state.celebrateRedemptionId)
    }

    @Test
    fun canjeFallidoMuestraElErrorYRecarga() = runBlocking {
        val backend = FakeRewardsBackend(redeemError = IllegalStateException("agotado"))
        val model = loaded(backend)
        var buzzed = false
        model.redeem(RewardsFixtures.latte, "u1", onError = { buzzed = true })
        assertTrue(buzzed)
        assertEquals("Este premio se agotó.", model.state.redeemErrorMessage)
        assertEquals(2, backend.itemsCalls)
        model.dismissRedeemError()
        assertNull(model.state.redeemErrorMessage)
    }

    @Test
    fun correoSinVerificarPideCodigoYReintenta() = runBlocking {
        val backend = FakeRewardsBackend(needsEmail = true)
        val model = loaded(backend)
        model.redeem(RewardsFixtures.croissant, "u1")
        assertTrue(model.state.isVerifyingEmail)
        assertNull(model.state.redeemErrorMessage)
        model.emailVerified()
        val retry = model.finishEmailVerification()
        assertEquals(RewardsFixtures.croissant to false, retry)
        assertFalse(model.state.isVerifyingEmail)
        model.redeem(retry!!.first, "u1")
        assertEquals(2, backend.redeemCalls)
        assertEquals("i-crois", model.state.presentedRedemption?.rewardItemId)
    }

    @Test
    fun cerrarLaVerificacionSinVerificarNoReintenta() = runBlocking {
        val model = loaded(FakeRewardsBackend(needsEmail = true))
        model.useBenefit(RewardsFixtures.benefit20)
        assertTrue(model.state.isVerifyingEmail)
        assertNull(model.finishEmailVerification())
    }

    @Test
    fun descuentoVerificadoSeReintentaComoDescuento() = runBlocking {
        val model = loaded(FakeRewardsBackend(needsEmail = true))
        model.useBenefit(RewardsFixtures.benefit20)
        model.emailVerified()
        assertEquals(RewardsFixtures.benefit20 to true, model.finishEmailVerification())
    }

    @Test
    fun comoLlegarConSucursalesPideElegir() {
        val model = loaded()
        val action = model.directions(RewardsFixtures.latte)
        assertTrue(action is DirectionsAction.ChooseBranch)
        assertEquals(2, model.state.directionsChoices.size)
        model.dismissBranchChooser()
        assertTrue(model.state.directionsChoices.isEmpty())
        assertTrue(model.directions(RewardsFixtures.canasta) is DirectionsAction.Open)
    }

    @Test
    fun textosDeMisCanjes() {
        val now = RewardsFixtures.NOW
        val vigente = RewardsFixtures.redemption(expiresIn = Duration.ofDays(6))
        assertTrue(MyRedemptionsText.detail(vigente, now).startsWith("Código AB23CD · vence el "))
        val entregado = RewardsFixtures.redemption(status = RewardRedemptionStatus.ENTREGADO)
        assertTrue(MyRedemptionsText.detail(entregado, now).startsWith("Entregado el "))
        val aplicado = RewardsFixtures.redemption(item = RewardsFixtures.canasta, status = RewardRedemptionStatus.ENTREGADO)
        assertTrue(MyRedemptionsText.detail(aplicado, now).startsWith("Aplicado el "))
        val regalo = RewardsFixtures.redemption(status = RewardRedemptionStatus.VENCIDO, source = RewardRedemptionSource.REGALO, expiresIn = Duration.ofDays(-1))
        assertTrue(MyRedemptionsText.detail(regalo, now).startsWith("Recibido el "))
        val vencido = RewardsFixtures.redemption(status = RewardRedemptionStatus.VENCIDO, expiresIn = Duration.ofDays(-1))
        assertTrue(MyRedemptionsText.detail(vencido, now).startsWith("Canjeado el "))
    }

    @Test
    fun misionDeBienvenidaEntregaCupon() = runBlocking {
        val status = WelcomeMissionStatus(enabled = true, expenses = 3, invoice = true, budget = true, claimed = false, cashbackCents = 100)
        val model = WelcomeMissionModel(
            fetch = { status },
            claimCall = { WelcomeMissionClaimResult(ok = true, kind = "cupon", reward = "un café latte", merchant = "Café Durán") },
        )
        model.refresh()
        val event = model.claim()
        assertEquals("¡Misión cumplida!", event?.title)
        assertEquals("Te ganaste un café latte en Café Durán. Lo tienes en «Mis canjes».", event?.message)
        assertFalse(model.isClaiming)
    }

    @Test
    fun misionDeBienvenidaConErrorDelServidor() = runBlocking {
        val model = WelcomeMissionModel(fetch = { null }, claimCall = { WelcomeMissionClaimResult(ok = false, error = "Te falta escanear una factura.") })
        assertNull(model.claim())
        assertEquals("Te falta escanear una factura.", model.errorMessage)
        val failing = WelcomeMissionModel(fetch = { null }, claimCall = { error("red") })
        assertNull(failing.claim())
        assertEquals("No se pudo entregar tu premio. Intenta de nuevo.", failing.errorMessage)
    }
}
