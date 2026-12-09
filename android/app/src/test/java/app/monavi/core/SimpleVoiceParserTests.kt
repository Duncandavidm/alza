package app.monavi.core

import app.monavi.core.voice.SimpleVoiceParser
import app.monavi.data.model.MovementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

/** Interprete local de frases de voz simples: solo responde cuando esta seguro. */
class SimpleVoiceParserTests {
    private fun assertParsed(transcript: String, amount: Double, type: MovementType, description: String, category: String?) {
        val parsed = SimpleVoiceParser.parse(transcript) ?: return fail("Se esperaba un resultado para «$transcript»")
        assertEquals(transcript, amount, parsed.amount, 0.001)
        assertEquals(transcript, type, parsed.movementType)
        assertEquals(transcript, description, parsed.description)
        assertEquals(transcript, category, parsed.category)
    }

    private fun assertNil(transcript: String) {
        assertNull("«$transcript» debería ir a la IA", SimpleVoiceParser.parse(transcript))
    }

    // MARK: - Gastos

    @Test
    fun testSpendWithDollars() {
        assertParsed("gasté 12 dólares en almuerzo", 12.0, MovementType.GASTO, "Almuerzo", "Comida")
    }

    @Test
    fun testSpendWithDollarSignAndNoAccent() {
        assertParsed("gaste $12 en almuerzo", 12.0, MovementType.GASTO, "Almuerzo", "Comida")
        assertParsed("Gasté 12$ en almuerzo.", 12.0, MovementType.GASTO, "Almuerzo", "Comida")
    }

    @Test
    fun testDecimalsWithDotOrComma() {
        assertParsed("pagué 45.50 de luz", 45.5, MovementType.GASTO, "Luz", "Servicios")
        assertParsed("pagué 45,50 de luz", 45.5, MovementType.GASTO, "Luz", "Servicios")
    }

    @Test
    fun testConceptBeforeAmount() {
        assertParsed("compré café por 3", 3.0, MovementType.GASTO, "Café", "Comida")
    }

    @Test
    fun testReflexiveSpendStripsArticle() {
        assertParsed("me gasté 20 en el super", 20.0, MovementType.GASTO, "Super", "Supermercado")
    }

    @Test
    fun testVerblessKnownConcept() {
        assertParsed("12 dólares de gasolina", 12.0, MovementType.GASTO, "Gasolina", "Transporte")
        assertParsed("almuerzo 8 dólares", 8.0, MovementType.GASTO, "Almuerzo", "Comida")
    }

    @Test
    fun testTimeWordsAreNotPartOfTheConcept() {
        assertParsed("hoy gasté 15 en taxi", 15.0, MovementType.GASTO, "Taxi", "Transporte")
    }

    @Test
    fun testLongerConceptKeepsWords() {
        assertParsed("gasté 30 en almuerzo con mi esposa", 30.0, MovementType.GASTO, "Almuerzo con mi esposa", "Comida")
    }

    // MARK: - Ingresos

    @Test
    fun testIncomeWithConcept() {
        assertParsed("me pagaron 500 de salario", 500.0, MovementType.INGRESO, "Salario", "Ingreso")
        assertParsed("recibí 150 de un cliente", 150.0, MovementType.INGRESO, "Cliente", "Ingreso")
        assertParsed("ingreso de 300 por venta", 300.0, MovementType.INGRESO, "Venta", "Ingreso")
    }

    @Test
    fun testIncomeWithoutConceptUsesGenericDescription() {
        assertParsed("cobré 200", 200.0, MovementType.INGRESO, "Ingreso", "Ingreso")
        assertParsed("me depositaron 1000", 1000.0, MovementType.INGRESO, "Ingreso", "Ingreso")
        assertParsed("me depositaron 1,000", 1000.0, MovementType.INGRESO, "Ingreso", "Ingreso")
    }

    // MARK: - Numeros en palabras

    @Test
    fun testNumberWords() {
        assertParsed("gasté veinticinco en taxi", 25.0, MovementType.GASTO, "Taxi", "Transporte")
        assertParsed("gasté treinta y cinco dólares en gasolina", 35.0, MovementType.GASTO, "Gasolina", "Transporte")
        assertParsed("pagué doscientos cincuenta de alquiler", 250.0, MovementType.GASTO, "Alquiler", "Vivienda")
        assertParsed("me pagaron mil quinientos de salario", 1500.0, MovementType.INGRESO, "Salario", "Ingreso")
        assertParsed("cobré cien de una venta", 100.0, MovementType.INGRESO, "Venta", "Ingreso")
    }

    @Test
    fun testNumericFormats() {
        assertEquals(12.0, SimpleVoiceParser.parseNumeric("12"))
        assertEquals(1000.0, SimpleVoiceParser.parseNumeric("1.000"))
        assertEquals(1250.75, SimpleVoiceParser.parseNumeric("1,250.75"))
        assertNull(SimpleVoiceParser.parseNumeric("3:30"))
        assertNull(SimpleVoiceParser.parseNumeric("5k"))
        assertNull(SimpleVoiceParser.parseNumeric("12.5.3"))
    }

    // MARK: - Casos que van a la IA

    @Test
    fun testTransfersDebtsSuppliersAndInvestmentsGoToAI() {
        assertNil("transferí 100 a ahorros")
        assertNil("pasé 20 de la tarjeta")
        assertNil("le debo 50 a Juan")
        assertNil("pagué el préstamo 200")
        assertNil("pagué 200 al proveedor")
        assertNil("invertí 500 en acciones")
    }

    @Test
    fun testTwoNumbersGoToAI() {
        assertNil("compré 2 cafés por 5")
        assertNil("gasté 12 en almuerzo y 5 en taxi")
        assertNil("gasté 12 dólares con 50 en almuerzo")
        assertNil("compré dos cafés por 5")
    }

    @Test
    fun testMissingPiecesGoToAI() {
        assertNil("")
        assertNil("gasté en almuerzo") // sin monto
        assertNil("gasté 20") // gasto sin concepto
        assertNil("salario 500") // sin verbo y concepto desconocido
    }

    @Test
    fun testAmbiguousPhrasesGoToAI() {
        assertNil("pagaron 50 de luz") // ¿a quien le pagaron?
        assertNil("gasté 12 y me pagaron 20") // gasto e ingreso
        assertNil("gasté 5 mil en el carro") // cifra + palabra
        assertNil("gasté 50 centavos en chicle")
        assertNil("pagué 20 por ciento de la cuenta")
        assertNil("¿cuánto gasté en comida?")
        assertNil("no gasté 20 en taxi")
        assertNil("gasté 20 euros en comida")
        assertNil("gasté treinta cinco en taxi") // falta la "y"
    }
}
