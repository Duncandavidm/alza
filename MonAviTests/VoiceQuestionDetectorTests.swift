import XCTest
@testable import MonAvi

/// Preguntas por voz vs. movimientos para anotar.
final class VoiceQuestionDetectorTests: XCTestCase {
    func testQuestionsAreDetected() {
        XCTAssertTrue(VoiceQuestionDetector.isQuestion("Cuánto gasté en súper este mes"))
        XCTAssertTrue(VoiceQuestionDetector.isQuestion("¿Cuánto llevo gastado esta semana?"))
        XCTAssertTrue(VoiceQuestionDetector.isQuestion("oye cuanto me queda del presupuesto de comida"))
        XCTAssertTrue(VoiceQuestionDetector.isQuestion("En qué gasté más el mes pasado"))
        XCTAssertTrue(VoiceQuestionDetector.isQuestion("Cómo voy este mes"))
        XCTAssertTrue(VoiceQuestionDetector.isQuestion("a ver dime cuánto gané en octubre"))
        XCTAssertTrue(VoiceQuestionDetector.isQuestion("Qué gasté ayer"))
    }

    func testMovementsAreNotQuestions() {
        XCTAssertFalse(VoiceQuestionDetector.isQuestion("Gasté 12 dólares en almuerzo"))
        XCTAssertFalse(VoiceQuestionDetector.isQuestion("Me pagaron 500 de salario"))
        XCTAssertFalse(VoiceQuestionDetector.isQuestion("súper 45"))
        XCTAssertFalse(VoiceQuestionDetector.isQuestion(""))
    }

    func testPurchaseAdviceIsAQuestion() {
        XCTAssertTrue(VoiceQuestionDetector.isQuestion("Me quiero comprar un reloj que cuesta 200 dólares"))
        XCTAssertTrue(VoiceQuestionDetector.isQuestion("oye monavi puedo comprarme unos zapatos de 80"))
        XCTAssertTrue(VoiceQuestionDetector.isQuestion("Debería comprar un celular de 600"))
        XCTAssertTrue(VoiceQuestionDetector.isQuestion("cuánto me gasté el mes pasado"))
    }

    func testPastPurchaseIsAMovement() {
        XCTAssertFalse(VoiceQuestionDetector.isQuestion("Me compré un reloj de 200"))
        XCTAssertFalse(VoiceQuestionDetector.isQuestion("compré zapatos 80"))
    }

    func testWeakStartIsAMovementWhenItParses() {
        XCTAssertFalse(VoiceQuestionDetector.isQuestion("Que me pagaron 500 de salario"))
    }
}
