package app.monavi.core

import app.monavi.core.categories.CategoryHistoryLearner
import app.monavi.core.categories.CategoryHistoryLearner.Entry
import app.monavi.core.categories.CategoryKeywordGuesser
import app.monavi.data.model.TransactionCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Sugerencia de categoria a partir de "¿Qué fue?" en Anotar movimiento. */
class CategoryKeywordGuesserTests {
    private fun expense(text: String): TransactionCategory? = CategoryKeywordGuesser.category(text, isInflow = false)

    private fun income(text: String): TransactionCategory? = CategoryKeywordGuesser.category(text, isInflow = true)

    @Test
    fun testFoodWords() {
        assertEquals(TransactionCategory.FOOD, expense("Hamburguesa"))
        assertEquals(TransactionCategory.FOOD, expense("pizzas con los panas"))
        assertEquals(TransactionCategory.FOOD, expense("Almuerzo"))
        assertEquals(TransactionCategory.FOOD, expense("café"))
        assertEquals(TransactionCategory.FOOD, expense("CAFE de la mañana"))
        assertEquals(TransactionCategory.FOOD, expense("Restaurante"))
    }

    @Test
    fun testGroceriesBeatsFood() {
        assertEquals(TransactionCategory.GROCERIES, expense("Super"))
        assertEquals(TransactionCategory.GROCERIES, expense("supermercado"))
        assertEquals(TransactionCategory.GROCERIES, expense("Mercado de abastos"))
    }

    @Test
    fun testTransport() {
        assertEquals(TransactionCategory.TRANSPORT, expense("gasolina"))
        assertEquals(TransactionCategory.TRANSPORT, expense("Taxi al trabajo"))
        assertEquals(TransactionCategory.TRANSPORT, expense("uber"))
        assertEquals(TransactionCategory.TRANSPORT, expense("peaje corredor"))
    }

    @Test
    fun testUtilities() {
        assertEquals(TransactionCategory.UTILITIES, expense("Luz"))
        assertEquals(TransactionCategory.UTILITIES, expense("ENSA"))
        assertEquals(TransactionCategory.UTILITIES, expense("Naturgy"))
        assertEquals(TransactionCategory.UTILITIES, expense("Cable Onda"))
        assertEquals(TransactionCategory.UTILITIES, expense("pago del internet"))
    }

    @Test
    fun testOtherCategories() {
        assertEquals(TransactionCategory.HOUSING, expense("Alquiler"))
        assertEquals(TransactionCategory.HEALTH, expense("farmacia"))
        assertEquals(TransactionCategory.CLOTHING, expense("zapatos nuevos"))
        assertEquals(TransactionCategory.SUBSCRIPTIONS, expense("Netflix"))
        assertEquals(TransactionCategory.ENTERTAINMENT, expense("cine"))
        assertEquals(TransactionCategory.EDUCATION, expense("libros del colegio"))
        assertEquals(TransactionCategory.PETS, expense("Veterinario"))
        assertEquals(TransactionCategory.GIFTS, expense("regalo de cumpleaños"))
        assertEquals(TransactionCategory.TRAVEL, expense("vuelo a Bocas"))
    }

    @Test
    fun testIncomeWordsOnlyForInflow() {
        assertEquals(TransactionCategory.INCOME, income("Quincena"))
        assertEquals(TransactionCategory.INCOME, income("salario"))
        assertEquals(TransactionCategory.INCOME, income("me pagaron el sueldo"))
        assertEquals(TransactionCategory.INCOME, income("Pago de cliente"))
        assertNull(expense("quincena"))
    }

    @Test
    fun testMatchesStartOfWordOnly() {
        // "bar" no debe coincidir dentro de "barberia".
        assertNotEquals(TransactionCategory.GOING_OUT, expense("barberia"))
        // "super" si coincide al inicio de "supermercado".
        assertEquals(TransactionCategory.GROCERIES, expense("el supermercado"))
    }

    @Test
    fun testHousingRent() {
        assertEquals(TransactionCategory.HOUSING, expense("arriendo"))
        assertEquals(TransactionCategory.HOUSING, expense("Arriendo"))
        assertEquals(TransactionCategory.HOUSING, expense("pago del arriendo"))
        assertEquals(TransactionCategory.HOUSING, expense("alquiler del apto"))
        assertEquals(TransactionCategory.HOUSING, expense("Cuota de mantenimiento"))
        assertEquals(TransactionCategory.HOUSING, expense("hipoteca"))
    }

    @Test
    fun testPhrasesBeatSingleWords() {
        assertEquals(TransactionCategory.PETS, expense("comida de perro"))
        assertEquals(TransactionCategory.PETS, expense("comida para el perro"))
        assertEquals(TransactionCategory.HEALTH, expense("seguro médico"))
        assertEquals(TransactionCategory.FOOD, expense("uber eats"))
        assertEquals(TransactionCategory.FOOD, expense("perro caliente"))
        assertEquals(TransactionCategory.HEALTH, expense("Metro Plus"))
    }

    @Test
    fun testBrandsAndCommonWords() {
        assertEquals(TransactionCategory.TRANSPORT, expense("uber"))
        assertEquals(TransactionCategory.SUBSCRIPTIONS, expense("Netflix"))
        assertEquals(TransactionCategory.GROCERIES, expense("super 99"))
        assertEquals(TransactionCategory.GROCERIES, expense("Riba Smith"))
        assertEquals(TransactionCategory.UTILITIES, expense("+Móvil"))
        assertEquals(TransactionCategory.SUBSCRIPTIONS, expense("Disney+"))
        assertEquals(TransactionCategory.TRANSPORT, expense("gasolina"))
        assertEquals(TransactionCategory.GROCERIES, expense("aguacate"))
        assertEquals(TransactionCategory.SHOPPING, expense("Conway"))
        assertEquals(TransactionCategory.TRANSFERS, expense("Yappy a Juan"))
        assertEquals(TransactionCategory.SUPPLIERS, expense("mercancía"))
    }

    @Test
    fun testShortKeywordsNeedWholeWord() {
        // "gas" (Servicios) no debe coincidir dentro de "gasolina".
        assertEquals(TransactionCategory.UTILITIES, expense("gas"))
        assertEquals(TransactionCategory.TRANSPORT, expense("gasolina"))
        assertEquals(TransactionCategory.GOING_OUT, expense("bar"))
    }

    @Test
    fun testQuincenaIsIncomeOnlyForInflow() {
        assertEquals(TransactionCategory.INCOME, income("quincena"))
        assertEquals(TransactionCategory.INCOME, income("décimo tercer mes"))
        assertNull(expense("quincena"))
    }

    @Test
    fun testHistoryLearnerPicksHabitualCategory() {
        val learner = CategoryHistoryLearner(listOf(
            Entry("Chino de la esquina", "Comida rápida", false),
            Entry("chino", "Comida rápida", false),
            Entry("Chino de la esquina", "Supermercado", false),
            Entry("Pago arriendo", "Vivienda", false),
        ))
        // Descripcion completa: la mas usada.
        assertEquals("Comida rápida", learner.category("chino de la esquina", isInflow = false))
        // Primera palabra significativa ("pago" se salta).
        assertEquals("Comida rápida", learner.category("chino nuevo", isInflow = false))
        assertEquals("Vivienda", learner.category("pago del arriendo", isInflow = false))
        // Entradas y salidas no se mezclan; sin historial → nil.
        assertNull(learner.category("chino", isInflow = true))
        assertNull(learner.category("netflix", isInflow = false))
    }

    @Test
    fun testHistoryLearnerTieGoesToMostRecent() {
        // Las entradas vienen de la mas nueva a la mas vieja.
        val learner = CategoryHistoryLearner(listOf(
            Entry("Farmacia", "Salud", false),
            Entry("Farmacia", "Compras", false),
        ))
        assertEquals("Salud", learner.category("farmacia", isInflow = false))
    }

    @Test
    fun testNoMatchReturnsNil() {
        assertNull(expense(""))
        assertNull(expense("x"))
        assertNull(expense("qwerty zxcv"))
    }
}
