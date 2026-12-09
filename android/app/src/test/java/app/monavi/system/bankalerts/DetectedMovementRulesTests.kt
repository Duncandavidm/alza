package app.monavi.system.bankalerts

import app.monavi.core.InMemoryKeyValueStore
import app.monavi.core.NotificationRouter
import app.monavi.core.bankalerts.DetectedMovement
import app.monavi.core.bankalerts.DetectedMovementStore
import app.monavi.core.d
import app.monavi.core.resetCountry
import app.monavi.data.model.Account
import app.monavi.data.model.AccountType
import app.monavi.data.model.FinanceTransaction
import app.monavi.data.model.MovementType
import app.monavi.data.model.TransactionCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** Cuenta y categoría sugeridas, "parece que ya lo anotaste" y el enlace de la notificación. */
class DetectedMovementRulesTests {
    private val now = Instant.parse("2026-12-09T15:30:00Z")
    private lateinit var store: DetectedMovementStore

    @Before
    fun setUp() {
        resetCountry()
        store = DetectedMovementStore(InMemoryKeyValueStore(), Clock.fixed(now, ZoneOffset.UTC))
    }

    private fun account(id: String, type: AccountType) = Account(
        id = id, userId = "U", name = id, type = type, balance = BigDecimal.ZERO, currency = "USD",
        createdAt = now, updatedAt = now,
    )

    private fun movement(last4: String? = null, cardName: String? = null, income: Boolean = false, counterpart: String? = null) =
        DetectedMovement(
            id = "M", amount = d("12.40"), isIncome = income, counterpart = counterpart, last4 = last4,
            detectedAt = now, possibleDuplicate = false, cardName = cardName,
        )

    private val card = account("AAAAAAAA-0000-0000-0000-000000000001", AccountType.CREDIT_CARD)
    private val savings = account("AAAAAAAA-0000-0000-0000-000000000002", AccountType.SAVINGS)
    private val checking = account("AAAAAAAA-0000-0000-0000-000000000003", AccountType.CHECKING)
    private val cash = account("AAAAAAAA-0000-0000-0000-000000000004", AccountType.CASH)

    @Test
    fun cuentaSugerida() {
        val accounts = listOf(card, savings, checking, cash)
        // Sin nada recordado: la primera de uso diario.
        assertEquals(checking.id, DetectedMovementRules.suggestedAccountId(movement(), accounts, store, null))
        // La principal manda (si no es tarjeta ni préstamo).
        assertEquals(cash.id, DetectedMovementRules.suggestedAccountId(movement(), accounts, store, cash.id))
        assertEquals(checking.id, DetectedMovementRules.suggestedAccountId(movement(), accounts, store, card.id))
        // La tarjeta enlazada gana a la principal.
        store.remember("4021", "•4021", card.id)
        assertEquals(card.id, DetectedMovementRules.suggestedAccountId(movement(last4 = "4021"), accounts, store, cash.id))
        // Tarjeta de la billetera con 4 dígitos: se enlaza por los dígitos.
        assertEquals(card.id, DetectedMovementRules.suggestedAccountId(movement(last4 = "4021", cardName = "Visa •••• 4021"), accounts, store, null))
        // La cuenta enlazada ya no existe: sigue con la regla normal.
        assertEquals(checking.id, DetectedMovementRules.suggestedAccountId(movement(last4 = "4021"), listOf(savings, checking), store, null))
        // Sin cuentas.
        assertNull(DetectedMovementRules.suggestedAccountId(movement(), emptyList(), store, null))
        // Solo ahorro: la primera.
        assertEquals(savings.id, DetectedMovementRules.suggestedAccountId(movement(), listOf(savings), store, null))
    }

    @Test
    fun categoriaSugerida() {
        assertEquals(TransactionCategory.INCOME, DetectedMovementRules.suggestedCategory(movement(income = true, counterpart = "Maria Gomez")))
        assertEquals(TransactionCategory.FOOD, DetectedMovementRules.suggestedCategory(movement(counterpart = "Burger King Albrook")))
    }

    @Test
    fun pareceQueYaLoAnotaste() {
        fun tx(amount: String, minutesAgo: Long) = FinanceTransaction(
            id = "T$minutesAgo", userId = "U", accountId = checking.id, amount = BigDecimal(amount),
            movementType = MovementType.GASTO, tags = emptyList(),
            occurredAt = now.minusSeconds(minutesAgo * 60), createdAt = now,
        )
        assertTrue(DetectedMovementRules.alreadyLogged(movement(), listOf(tx("-12.40", 10)), now))
        assertTrue(DetectedMovementRules.alreadyLogged(movement(), listOf(tx("-12.4", 44)), now))
        assertFalse(DetectedMovementRules.alreadyLogged(movement(), listOf(tx("-12.40", 50)), now))
        assertFalse(DetectedMovementRules.alreadyLogged(movement(), listOf(tx("12.40", 5)), now))
        assertFalse(DetectedMovementRules.alreadyLogged(movement(), emptyList(), now))
    }

    /** Tocar la notificación abre monavi://detected?id=… → la revisión de ese movimiento. */
    @Test
    fun enlaceDeLaNotificacion() {
        val router = NotificationRouter(onScanRequest = {})
        val id = "0E5C3B7A-1F2D-4C9B-8E7A-6D5C4B3A2F10"
        router.handleOpenURL(DetectedMovementLinks.reviewUrl(id))
        assertEquals(id.lowercase(), router.detectedMovementToReview)
        assertTrue(DetectedMovementLinks.isReviewUrl(DetectedMovementLinks.reviewUrl(id)))

        val other = NotificationRouter(onScanRequest = {})
        other.handleOpenURL(DetectedMovementLinks.reviewUrl(null))
        assertNull(other.detectedMovementToReview)
        assertTrue(DetectedMovementLinks.isReviewUrl("monavi://detected"))
        assertFalse(DetectedMovementLinks.isReviewUrl("monavi://scan"))
    }
}
