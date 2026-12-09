package app.monavi.core

import app.monavi.core.voice.VoiceQuestionDetector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Preguntas por voz vs. movimientos para anotar. */
class VoiceQuestionDetectorTests {
    @Test
    fun testQuestionsAreDetected() {
        assertTrue(VoiceQuestionDetector.isQuestion("Cuánto gasté en súper este mes"))
        assertTrue(VoiceQuestionDetector.isQuestion("¿Cuánto llevo gastado esta semana?"))
        assertTrue(VoiceQuestionDetector.isQuestion("oye cuanto me queda del presupuesto de comida"))
        assertTrue(VoiceQuestionDetector.isQuestion("En qué gasté más el mes pasado"))
        assertTrue(VoiceQuestionDetector.isQuestion("Cómo voy este mes"))
        assertTrue(VoiceQuestionDetector.isQuestion("a ver dime cuánto gané en octubre"))
        assertTrue(VoiceQuestionDetector.isQuestion("Qué gasté ayer"))
    }

    @Test
    fun testMovementsAreNotQuestions() {
        assertFalse(VoiceQuestionDetector.isQuestion("Gasté 12 dólares en almuerzo"))
        assertFalse(VoiceQuestionDetector.isQuestion("Me pagaron 500 de salario"))
        assertFalse(VoiceQuestionDetector.isQuestion("súper 45"))
        assertFalse(VoiceQuestionDetector.isQuestion(""))
    }

    @Test
    fun testPurchaseAdviceIsAQuestion() {
        assertTrue(VoiceQuestionDetector.isQuestion("Me quiero comprar un reloj que cuesta 200 dólares"))
        assertTrue(VoiceQuestionDetector.isQuestion("oye monavi puedo comprarme unos zapatos de 80"))
        assertTrue(VoiceQuestionDetector.isQuestion("Debería comprar un celular de 600"))
        assertTrue(VoiceQuestionDetector.isQuestion("cuánto me gasté el mes pasado"))
    }

    @Test
    fun testPastPurchaseIsAMovement() {
        assertFalse(VoiceQuestionDetector.isQuestion("Me compré un reloj de 200"))
        assertFalse(VoiceQuestionDetector.isQuestion("compré zapatos 80"))
    }

    @Test
    fun testWeakStartIsAMovementWhenItParses() {
        assertFalse(VoiceQuestionDetector.isQuestion("Que me pagaron 500 de salario"))
    }
}
