package app.monavi.system.widgets

import app.monavi.core.AppCountry
import app.monavi.core.MoneyFormat
import app.monavi.core.i18n.tr
import app.monavi.data.model.TransactionCategory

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
    fun movementCount(count: Int): String = if (count == 1) tr("1 mov.") else tr("%lld mov.", count)

    /** Nombres de los tipos de movimiento en español: la llave que guarda el snapshot. */
    private val movementTypeKeys = setOf("Ingreso", "Gasto", "Pago a proveedor", "Inversión", "Transferencia")

    /**
     * Título de un movimiento reciente en el idioma de la app. El snapshot guarda la descripción
     * tal cual, o la categoría / el tipo en español (su llave), y aquí se traducen al pintar.
     */
    fun recentTitle(title: String): String =
        if (TransactionCategory.fromRaw(title) != null || title in movementTypeKeys) tr(title) else title

    /** Categoría de un presupuesto: las fijas en el idioma de la app; las propias tal cual. */
    fun budgetCategory(category: String): String =
        if (TransactionCategory.fromRaw(category) != null) tr(category) else category
}
