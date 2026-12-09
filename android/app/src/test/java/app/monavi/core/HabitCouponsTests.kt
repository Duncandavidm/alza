package app.monavi.core

import app.monavi.core.rewards.HabitCouponsMath
import app.monavi.data.model.HabitCouponsResponse
import app.monavi.data.model.ReferralRewardCents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Port de MonAviTests/HabitCouponsTests.swift: decodificado de
 * `my_habit_coupons()` y textos de progreso.
 */
class HabitCouponsTests {
    private val json = """
    {
      "this_month": {
        "month": "2026-11", "income": 1500, "expenses": 1275.5, "savings_rate": 15,
        "logged_days": 9, "expense_count": 40, "budgets": 3, "budgets_met": 2,
        "receipts": 4, "overdue_bills": 0, "score": 61
      },
      "rules": [
        {
          "id": "6F9619FF-8B86-D011-B42D-00C04FC964FF", "name": "Ahorro 20%",
          "reason": "por ahorrar el 20% de tus ingresos en el mes", "rule_type": "ahorro_ingresos",
          "threshold": 20, "min_logged_days": 15, "coupon": "Cupón de ${'$'}20", "merchant": "Bungla",
          "merchant_logo_url": null, "photo_url": null, "earned_count": 0
        },
        {
          "id": "7F9619FF-8B86-D011-B42D-00C04FC964FF", "name": "Para todos",
          "reason": "por ser de MonAvi", "rule_type": "todos",
          "threshold": 0, "min_logged_days": 15, "coupon": "Cupón de ${'$'}5", "merchant": "Café Duran",
          "merchant_logo_url": null, "photo_url": null, "earned_count": 1
        }
      ]
    }
    """

    private fun decode(): HabitCouponsResponse = HabitCouponsMath.decodeResponse(json)

    @Test fun testDecodesMonthAndRules() {
        val response = decode()
        assertEquals(15.0, response.thisMonth?.savingsRate!!, 0.0)
        assertEquals(2, response.thisMonth?.budgetsMet)
        assertEquals(2, response.rules.size)
        assertEquals("Bungla", response.rules.firstOrNull()?.merchant)
    }

    @Test fun testProgressTexts() {
        val response = decode()
        val savings = response.rules[0]
        val everyone = response.rules[1]
        assertEquals(
            "Este mes vas en 15% de ahorro (meta 20%).",
            HabitCouponsMath.progressText(rule = savings, month = response.thisMonth),
        )
        assertEquals(
            "Anota tus movimientos al menos 15 días del mes (llevas 9).",
            HabitCouponsMath.loggedDaysHint(rule = savings, month = response.thisMonth),
        )
        assertNull(HabitCouponsMath.loggedDaysHint(rule = everyone, month = response.thisMonth))
        assertEquals("Ya está en Mis cupones y canjes con su código.", HabitCouponsMath.progressText(rule = everyone, month = response.thisMonth))
        assertEquals("¡Ya lo ganaste!", HabitCouponsMath.earnedText(1))
        assertEquals("Ganado 3 veces", HabitCouponsMath.earnedText(3))
        assertNull(HabitCouponsMath.earnedText(0))
    }

    @Test fun testEmptyResponseIsTolerated() {
        val empty = HabitCouponsMath.decodeResponse("{}")
        assertNull(empty.thisMonth)
        assertTrue(empty.rules.isEmpty())
    }

    @Test fun testReferralRewardTexts() {
        assertEquals(Cashback.format(cents = 100), ReferralRewardCents.DEFAULT.referrerText)
        assertEquals(Cashback.format(cents = 250), ReferralRewardCents(referrer = 250, referee = 0).referrerText)
    }
}
