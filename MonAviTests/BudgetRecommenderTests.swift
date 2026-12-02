import XCTest
@testable import MonAvi

/// Presupuesto recomendado (reparto 60/10/10/10/10) y sus consejos (1.1.2).
/// Lo más importante: el plan nunca reparte más de lo que entra (salvo que
/// los pagos fijos ya pasen del ingreso, y entonces avisa) y los consejos
/// cuentan deudas y pagos fijos.
@MainActor
final class BudgetRecommenderTests: XCTestCase {
    private func total(_ r: BudgetRecommender.Recommendation) -> Decimal {
        r.lines.reduce(Decimal(0)) { $0 + $1.amount }
    }

    func testPlainIncomeFollowsCeliaRubio() {
        let r = BudgetRecommender.recommend(income: 1500)
        XCTAssertEqual(total(r), 1500)
        XCTAssertEqual(r.total(.basics), 900)      // 60 %
        XCTAssertEqual(r.total(.luxuries), 150)    // 10 %
        XCTAssertEqual(r.total(.education), 150)   // 10 %
        XCTAssertEqual(r.total(.savings), 300)     // 10 % ahorro + 10 % inversión
        XCTAssertNil(r.note)
    }

    func testNeverSpendsMoreThanIncome() {
        let cases: [(Decimal, [String: Decimal], Decimal)] = [
            (1500, ["Vivienda": 650], 80),
            (800, ["Vivienda": 450, "Servicios": 90], 60),
            (3000, ["Vivienda": 700, "Suscripciones": 120, "Educación": 250], 0),
            (1000, ["Suscripciones": 200], 0),
            (999, [:], 0),
            (2500, ["Vivienda": 900, "Otro": 150, "Suscripciones": 15], 120),
        ]
        for (income, fixed, debts) in cases {
            let r = BudgetRecommender.recommend(income: income, fixedByCategory: fixed, debtMinimums: debts)
            XCTAssertLessThanOrEqual(total(r), income, "ingreso \(income), fijos \(fixed)")
            XCTAssertTrue(r.lines.allSatisfy { $0.amount >= 0 }, "sin montos negativos")
            // Lujos dentro del 10 % (salvo que una suscripción fija ya pase de eso).
            XCTAssertLessThanOrEqual(r.total(.luxuries), max(income / 10, fixed["Suscripciones"] ?? 0))
        }
    }

    func testFixedPaymentsReplaceTheirShare() {
        let r = BudgetRecommender.recommend(income: 3000, fixedByCategory: ["Vivienda": 700, "Suscripciones": 120])
        XCTAssertEqual(r.lines.first { $0.id == "Vivienda" }?.amount, 700)
        XCTAssertEqual(r.lines.first { $0.id == "Suscripciones" }?.amount, 120)
        XCTAssertTrue(r.lines.first { $0.id == "Suscripciones" }?.isFixed == true)
    }

    func testOverspentFixedPaymentsWarn() {
        let r = BudgetRecommender.recommend(income: 700, fixedByCategory: ["Vivienda": 450, "Suscripciones": 60])
        XCTAssertNotNil(r.note)
        XCTAssertNil(r.lines.first { $0.id == "_invest" })
    }

    func testTightMonthStillShowsEveryGroup() {
        // Pagos fijos y deudas por encima del ingreso: lujos, formación y
        // ahorro siguen apareciendo (en $0) para que se puedan usar.
        let r = BudgetRecommender.recommend(
            income: 1300,
            fixedByCategory: ["Vivienda": 650, "Servicios": 127, "Otro": 302, "Suscripciones": 6],
            debtMinimums: 174
        )
        XCTAssertNotNil(r.note)
        XCTAssertNotNil(r.lines.first { $0.id == "Salir" })
        XCTAssertNotNil(r.lines.first { $0.id == "Comida" })
        XCTAssertNotNil(r.lines.first { $0.id == "Educación" })
        XCTAssertNotNil(r.lines.first { $0.id == "_savings" })
    }

    func testTightMonthGetsAStepByStepPlan() {
        let fixed: [String: Decimal] = ["Vivienda": 650, "Servicios": 127, "Otro": 302, "Suscripciones": 6]
        let r = BudgetRecommender.recommend(income: 1300, fixedByCategory: fixed, debtMinimums: 174)
        let plan = BudgetBalancePlan.make(recommendation: r, fixedByCategory: fixed, debtMinimums: 174, debtsWithoutMinimum: 2)
        XCTAssertNotNil(plan)
        XCTAssertGreaterThan(plan?.gap ?? 0, 0)
        XCTAssertEqual(plan?.steps.first?.action, .debts)          // primero, la cifra real
        XCTAssertTrue(plan?.steps.contains { $0.emoji == "💳" } == true) // deudas
        XCTAssertEqual(plan?.steps.last?.emoji, "🐷")              // y ahorro automático
    }

    func testHealthyBudgetHasNoPlan() {
        let r = BudgetRecommender.recommend(income: 1500)
        XCTAssertNil(BudgetBalancePlan.make(recommendation: r, fixedByCategory: [:], debtMinimums: 0, debtsWithoutMinimum: 0))
    }

    func testHighBasicsKeepSomeSavings() {
        let r = BudgetRecommender.recommend(income: 800, fixedByCategory: ["Vivienda": 450, "Servicios": 90], debtMinimums: 60)
        XCTAssertGreaterThan(r.lines.first { $0.id == "_savings" }?.amount ?? 0, 0)
        XCTAssertNotNil(r.note) // básicos sobre el 60 %
    }

    func testCustomCategoryGroups() {
        XCTAssertEqual(BudgetRecommender.group(forCategory: "Curso de inglés"), .education)
        XCTAssertEqual(BudgetRecommender.group(forCategory: "Facebook ads"), .luxuries) // no es «book»
        XCTAssertEqual(BudgetRecommender.group(forCategory: "Colegio"), .basics)
        XCTAssertNil(BudgetRecommender.group(forCategory: "Ahorros viaje"))
        XCTAssertEqual(BudgetRecommender.group(forCategory: "Otro"), .basics)
    }

    // MARK: - Consejos

    private func budget(_ category: String, _ limit: Decimal) -> Budget {
        Budget(
            id: UUID(), userId: UUID(), category: category,
            period: .monthly, limitAmount: limit, color: nil,
            createdAt: Date(), updatedAt: Date()
        )
    }

    func testRaisingSuggestsLoweringAnotherWithoutZeroingIt() {
        let plan = BudgetPlanContext(income: 1000, fixedByCategory: [:], debtMinimums: 0)
        let advice = BudgetAdvisor.advice(
            category: "Salir", period: .monthly, oldLimit: 20, newLimit: 200,
            others: [budget("Comida", 30)], plan: plan
        )
        XCTAssertEqual(advice?.tone, .caution)
        if let advice, advice.lowerBudgetId != nil {
            XCTAssertLessThan(advice.lowerBy, 30) // Comida no queda en cero
            XCTAssertGreaterThan(advice.lowerBy, 0)
        }
    }

    func testLoweringPushesSavings() {
        let plan = BudgetPlanContext(income: 1000, fixedByCategory: [:], debtMinimums: 0)
        let advice = BudgetAdvisor.advice(
            category: "Salir", period: .monthly, oldLimit: 100, newLimit: 50,
            others: [], plan: plan
        )
        XCTAssertEqual(advice?.tone, .save)
    }

    func testAdviceCountsDebtsAndFixedPayments() {
        // Alquiler fijo de 650 sin presupuesto + 80 de mínimos: un súper de
        // 180 ya pasa el 60 % de 1500, y no se sugiere bajar el alquiler.
        let plan = BudgetPlanContext(income: 1500, fixedByCategory: ["Vivienda": 650], debtMinimums: 80)
        let advice = BudgetAdvisor.advice(
            category: "Supermercado", period: .monthly, oldLimit: 0, newLimit: 180,
            others: [], plan: plan
        )
        XCTAssertEqual(advice?.tone, .caution)
        XCTAssertNil(advice?.lowerBudgetId)
    }
}
