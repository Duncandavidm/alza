import XCTest
@testable import MonAvi

final class CoupleTests: XCTestCase {
    private let decoder: JSONDecoder = {
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        return decoder
    }()

    func testOverviewWithoutCouple() throws {
        let overview = try decoder.decode(HouseholdOverview.self, from: Data(#"{"in_household":false}"#.utf8))
        XCTAssertFalse(overview.inHousehold)
        XCTAssertNil(overview.inviteCode)
        XCTAssertNil(overview.partner)
    }

    func testOverviewFindsPartner() throws {
        let json = #"""
        {"in_household":true,"household_id":"7d0f2d3e-8d1f-4b3f-9b0a-1f4f0d7a6c11","invite_code":"AB23CD",
         "members":[{"user_id":"11111111-1111-1111-1111-111111111111","name":"Ana","is_me":true},
                    {"user_id":"22222222-2222-2222-2222-222222222222","name":"Luis","is_me":false}]}
        """#
        let overview = try decoder.decode(HouseholdOverview.self, from: Data(json.utf8))
        XCTAssertTrue(overview.inHousehold)
        XCTAssertEqual(overview.inviteCode, "AB23CD")
        XCTAssertEqual(overview.partner?.name, "Luis")
    }

    func testAccountAndBudgetSharedFlag() throws {
        let base = #""id":"33333333-3333-3333-3333-333333333333","user_id":"11111111-1111-1111-1111-111111111111","created_at":"2026-11-01T10:00:00Z","updated_at":"2026-11-01T10:00:00Z""#
        let privateAccount = try decoder.decode(Account.self, from: Data(#"{\#(base),"name":"Efectivo","type":"cash","balance":10,"currency":"USD"}"#.utf8))
        XCTAssertFalse(privateAccount.isShared)
        let sharedAccount = try decoder.decode(Account.self, from: Data(#"{\#(base),"name":"Casa","type":"cash","balance":10,"currency":"USD","household_id":"7d0f2d3e-8d1f-4b3f-9b0a-1f4f0d7a6c11"}"#.utf8))
        XCTAssertTrue(sharedAccount.isShared)
        let budget = try decoder.decode(Budget.self, from: Data(#"{\#(base),"category":"Comida","period":"monthly","limit_amount":200,"household_id":"7d0f2d3e-8d1f-4b3f-9b0a-1f4f0d7a6c11"}"#.utf8))
        XCTAssertTrue(budget.isShared)
    }
}
