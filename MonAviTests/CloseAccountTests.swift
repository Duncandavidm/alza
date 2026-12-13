import XCTest
@testable import MonAvi

final class CloseAccountTests: XCTestCase {
    private func account(_ name: String, _ type: AccountType, balance: Decimal = 0, availableOn: String? = nil, id: UUID = UUID()) -> Account {
        Account(
            id: id, userId: UUID(), name: name, type: type, balance: balance, currency: "USD",
            createdAt: Date(), updatedAt: Date(), debtId: nil, availableOn: availableOn
        )
    }

    func testCardOrLoanWithDebtCannotClose() {
        XCTAssertTrue(CloseAccountLogic.isBlockedByDebt(account("Tarjeta", .creditCard, balance: -20)))
        XCTAssertTrue(CloseAccountLogic.isBlockedByDebt(account("Préstamo", .loan, balance: 500)))
        XCTAssertFalse(CloseAccountLogic.isBlockedByDebt(account("Tarjeta", .creditCard, balance: 0)))
        XCTAssertFalse(CloseAccountLogic.isBlockedByDebt(account("Ahorro", .savings, balance: 100)))
    }

    func testMoneyToMove() {
        XCTAssertTrue(CloseAccountLogic.hasMoneyToMove(account("Ahorro", .savings, balance: 100)))
        XCTAssertFalse(CloseAccountLogic.hasMoneyToMove(account("Banco", .checking, balance: 0)))
        XCTAssertFalse(CloseAccountLogic.hasMoneyToMove(account("Banco", .checking, balance: -5)))
    }

    func testOffersCloseOnlyWhenSavingsIsEmptied() {
        let savings = account("Ahorro", .savings, balance: 1843.42)
        XCTAssertTrue(CloseAccountLogic.shouldOfferClose(after: 1843.42, from: savings))
        XCTAssertFalse(CloseAccountLogic.shouldOfferClose(after: 100, from: savings))
        // Cuenta del día a día: pasar todo no es cerrar.
        XCTAssertFalse(CloseAccountLogic.shouldOfferClose(after: 50, from: account("Banco", .checking, balance: 50)))
        // Plazo fijo marcado con fecha aunque no sea tipo ahorro.
        XCTAssertTrue(CloseAccountLogic.shouldOfferClose(after: 50, from: account("Plazo", .other, balance: 50, availableOn: "2026-12-02")))
    }

    func testDefaultDestinationPrefersPrimary() {
        let closing = account("Ahorro", .savings, balance: 100)
        let bank = account("Banco", .checking)
        let cash = account("Efectivo", .cash)
        let card = account("Tarjeta", .creditCard)
        XCTAssertEqual(CloseAccountLogic.defaultDestination(for: closing, in: [card, bank, cash], primaryId: cash.id)?.id, cash.id)
        XCTAssertEqual(CloseAccountLogic.defaultDestination(for: closing, in: [card, bank, cash], primaryId: nil)?.id, bank.id)
        XCTAssertEqual(CloseAccountLogic.defaultDestination(for: closing, in: [card, bank], primaryId: card.id)?.id, bank.id)
    }
}
