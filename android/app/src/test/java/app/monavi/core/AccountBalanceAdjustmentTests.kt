package app.monavi.core

import app.monavi.data.model.AccountBalanceAdjustment
import app.monavi.data.model.AccountType
import org.junit.Test

class AccountBalanceAdjustmentTests {
    @Test
    fun testCreditCardStoresDebtAsNegative() {
        assertDec("-412.35", AccountBalanceAdjustment.storedBalance(d("412.35"), AccountType.CREDIT_CARD))
        assertDec(-50, AccountBalanceAdjustment.storedBalance(d(-50), AccountType.CREDIT_CARD))
    }

    @Test
    fun testOtherAccountsStoreWhatIsTyped() {
        assertDec("1245.30", AccountBalanceAdjustment.storedBalance(d("1245.30"), AccountType.CHECKING))
        assertDec(0, AccountBalanceAdjustment.storedBalance(d(0), AccountType.SAVINGS))
    }
}
