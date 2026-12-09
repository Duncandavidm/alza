package app.monavi.system.widgets

import app.monavi.core.AppCountry
import app.monavi.core.MoneyFormat

/** Textos de los widgets que no dependen de Glance (se prueban en la JVM). */
object WidgetFormat {
    /** Lo que se ve con el ojo cerrado (`"$•••"` de iOS). */
    const val HIDDEN_AMOUNT = "$•••"

    /** Monto en la moneda de la cuenta: Panamá "$52.30", Colombia "$ 50.000". */
    fun money(value: Double, hideAmounts: Boolean, country: AppCountry = AppCountry.current): String =
        if (hideAmounts) HIDDEN_AMOUNT else MoneyFormat.appCurrency(value, country)

    /** "+$1,100.00" si entra dinero, "−$4.50" (signo menos U+2212) si sale. */
    fun signedMoney(item: DayWidgetSnapshot.Recent, hideAmounts: Boolean, country: AppCountry = AppCountry.current): String =
        (if (item.isIncome) "+" else "−") + money(item.amount, hideAmounts, country)

    /** "1 mov." / "3 mov." */
    fun movementCount(count: Int): String = if (count == 1) "1 mov." else "$count mov."
}
