import XCTest
@testable import MonAvi

final class ScanAccountSuggesterTests: XCTestCase {
    private let userId = UUID()

    private func account(_ name: String, _ type: AccountType) -> Account {
        Account(
            id: UUID(), userId: userId, name: name, type: type, balance: 100, currency: "USD",
            createdAt: Date(), updatedAt: Date(), debtId: nil, availableOn: nil
        )
    }

    func testPaymentMethodTypes() {
        XCTAssertEqual(ScanAccountSuggester.accountType(forPaymentMethod: "Tarjeta Crédito"), .creditCard)
        XCTAssertEqual(ScanAccountSuggester.accountType(forPaymentMethod: "TARJETA CREDITO"), .creditCard)
        XCTAssertEqual(ScanAccountSuggester.accountType(forPaymentMethod: "Tarjeta Débito"), .checking)
        XCTAssertEqual(ScanAccountSuggester.accountType(forPaymentMethod: "Clave"), .checking)
        XCTAssertEqual(ScanAccountSuggester.accountType(forPaymentMethod: "ACH"), .checking)
        XCTAssertEqual(ScanAccountSuggester.accountType(forPaymentMethod: "Efectivo"), .cash)
        // "Crédito" solo es factura al crédito (a cuenta), no tarjeta.
        XCTAssertNil(ScanAccountSuggester.accountType(forPaymentMethod: "Crédito"))
        XCTAssertNil(ScanAccountSuggester.accountType(forPaymentMethod: "Otro"))
    }

    func testMixedOrUnknownPaymentGivesNoType() {
        XCTAssertNil(ScanAccountSuggester.accountType(forPaymentMethods: []))
        XCTAssertNil(ScanAccountSuggester.accountType(forPaymentMethods: ["Efectivo", "Tarjeta Crédito"]))
        XCTAssertNil(ScanAccountSuggester.accountType(forPaymentMethods: ["Efectivo", "Otro"]))
        XCTAssertEqual(ScanAccountSuggester.accountType(forPaymentMethods: ["Tarjeta Débito", "Clave"]), .checking)
    }

    func testCreditCardPaymentSuggestsCard() {
        let bank = account("Banco", .checking)
        let card = account("Visa", .creditCard)
        let options = ScanAccountSuggester.options(from: [bank, card], primaryId: bank.id)
        let suggested = ScanAccountSuggester.suggestedAccount(paymentMethods: ["Tarjeta Crédito"], options: options, primaryId: bank.id)
        XCTAssertEqual(suggested?.id, card.id)
    }

    func testCashPaymentSuggestsCash() {
        let bank = account("Banco", .checking)
        let cash = account("Billetera", .cash)
        let options = ScanAccountSuggester.options(from: [bank, cash], primaryId: bank.id)
        XCTAssertEqual(
            ScanAccountSuggester.suggestedAccount(paymentMethods: ["Efectivo"], options: options, primaryId: bank.id)?.id,
            cash.id
        )
    }

    func testPrimaryWinsWhenSameType() {
        let bankA = account("Banco A", .checking)
        let bankB = account("Banco B", .checking)
        let options = ScanAccountSuggester.options(from: [bankA, bankB], primaryId: bankB.id)
        XCTAssertEqual(
            ScanAccountSuggester.suggestedAccount(paymentMethods: ["Tarjeta Débito"], options: options, primaryId: bankB.id)?.id,
            bankB.id
        )
    }

    func testFallsBackToPrimaryWithoutMatchingAccount() {
        let bank = account("Banco", .checking)
        let savings = account("Ahorro", .savings)
        let options = ScanAccountSuggester.options(from: [savings, bank], primaryId: bank.id)
        XCTAssertEqual(
            ScanAccountSuggester.suggestedAccount(paymentMethods: ["Tarjeta Crédito"], options: options, primaryId: bank.id)?.id,
            bank.id
        )
        XCTAssertEqual(
            ScanAccountSuggester.suggestedAccount(paymentMethods: [], options: options, primaryId: bank.id)?.id,
            bank.id
        )
    }

    func testOptionsDropLoansAndPutPrimaryFirst() {
        let bank = account("Banco", .checking)
        let loan = account("Préstamo", .loan)
        let card = account("Visa", .creditCard)
        let options = ScanAccountSuggester.options(from: [bank, loan, card], primaryId: card.id)
        XCTAssertEqual(options.map(\.id), [card.id, bank.id])
    }

    func testWithoutPrimaryUsesEverydayAccount() {
        let savings = account("Ahorro", .savings)
        let bank = account("Banco", .checking)
        let options = ScanAccountSuggester.options(from: [savings, bank], primaryId: nil)
        XCTAssertEqual(
            ScanAccountSuggester.suggestedAccount(paymentMethods: [], options: options, primaryId: nil)?.id,
            bank.id
        )
    }
}
