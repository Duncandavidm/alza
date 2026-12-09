package app.monavi.features.onboarding

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

// Ayudas de `Decimal` para el onboarding. La lógica de Core/ y Shared/ de iOS
// (AppCountry, RecurringAmountParser, CreditCardMath, DebtPayoffPlanner,
// SavingsAutomationMath, GoalPlanner, FinancialSnapshot, BudgetRecommender)
// viene de app.monavi.core.

internal val MC: MathContext = MathContext.DECIMAL128

/** `Decimal.roundedTo(_:)` (NSDecimalRound `.plain` = mitad hacia afuera). */
internal fun BigDecimal.roundedTo(scale: Int): BigDecimal = setScale(scale, RoundingMode.HALF_UP)

/** División con 34 dígitos (como `Decimal` de Swift); nunca usar `/` con BigDecimal. */
internal fun BigDecimal.dv(other: BigDecimal): BigDecimal = divide(other, MC)

internal fun BigDecimal.dv(other: Int): BigDecimal = divide(BigDecimal(other), MC)

internal fun BigDecimal.mul(other: Int): BigDecimal = multiply(BigDecimal(other))
