import XCTest
@testable import MonAvi

final class AppleAccountLinkTests: XCTestCase {
    func testDetectsHiddenAppleEmail() {
        XCTAssertTrue(AppleAccountLinkLogic.isHiddenAppleEmail("abc123@privaterelay.appleid.com"))
        XCTAssertTrue(AppleAccountLinkLogic.isHiddenAppleEmail("  ABC@PrivateRelay.AppleID.com "))
        XCTAssertFalse(AppleAccountLinkLogic.isHiddenAppleEmail("persona@icloud.com"))
        XCTAssertFalse(AppleAccountLinkLogic.isHiddenAppleEmail(nil))
    }

    func testAsksOnlyForNewHiddenAccounts() {
        let now = Date()
        let hidden = "abc@privaterelay.appleid.com"
        XCTAssertTrue(AppleAccountLinkLogic.shouldAsk(email: hidden, createdAt: now.addingTimeInterval(-5), now: now))
        // Ya usaba MonAvi con Apple: vuelve a su cuenta solo, no se pregunta.
        XCTAssertFalse(AppleAccountLinkLogic.shouldAsk(email: hidden, createdAt: now.addingTimeInterval(-86_400), now: now))
        // Correo real: Supabase ya lo une con su cuenta.
        XCTAssertFalse(AppleAccountLinkLogic.shouldAsk(email: "persona@gmail.com", createdAt: now, now: now))
    }

    func testRecognizesNoAccountError() {
        XCTAssertTrue(AppleAccountLinkLogic.isNoAccountError("Signups not allowed for otp"))
        XCTAssertTrue(AppleAccountLinkLogic.isNoAccountError("AuthError code: otp_disabled"))
        XCTAssertFalse(AppleAccountLinkLogic.isNoAccountError("Email rate limit exceeded"))
    }

    func testPlausibleEmail() {
        XCTAssertTrue(AppleAccountLinkLogic.isPlausibleEmail("a@b.com"))
        XCTAssertFalse(AppleAccountLinkLogic.isPlausibleEmail("a@b"))
        XCTAssertFalse(AppleAccountLinkLogic.isPlausibleEmail("@b.com"))
        XCTAssertFalse(AppleAccountLinkLogic.isPlausibleEmail("ab.com"))
    }
}
