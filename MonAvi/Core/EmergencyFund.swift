import Foundation

/// «Fondo de emergencia por escalones» (1.1.5): una meta de ahorro que se
/// crea sola para quien no tiene colchón, y que sube de escalón en escalón:
/// primero un colchón inicial ($500), luego 1, 3 y 6 meses de gastos.
/// Cada escalón se celebra. Lógica pura (EmergencyFundLadderTests).
enum EmergencyFundLadder {
    struct Step: Equatable {
        /// 1 = el primero.
        let number: Int
        let amount: Decimal
        let title: String
    }

    static let emoji = "🛟"

    static var goalName: String { L("Fondo de emergencia") }

    /// El primer colchón: lo que cubre un imprevisto chico.
    static var starterAmount: Decimal { AppCountry.current == .colombia ? 2_000_000 : 500 }

    /// Para que los montos queden redondos ($1,460 y no $1,453.27).
    private static var roundingUnit: Decimal { AppCountry.current == .colombia ? 50_000 : 10 }

    static func roundUp(_ value: Decimal, to unit: Decimal) -> Decimal {
        guard unit > 0 else { return value }
        var quotient = value / unit
        var rounded = Decimal()
        NSDecimalRound(&rounded, &quotient, 0, .up)
        return rounded * unit
    }

    /// Los escalones según lo que gasta al mes. Los que no superan al
    /// anterior se saltan (si un mes de gastos es menos que el colchón
    /// inicial, no se repite).
    static func steps(monthlySpending: Decimal) -> [Step] {
        var raw: [(Decimal, String)] = [(starterAmount, L("Primer colchón"))]
        if monthlySpending > 0 {
            for (months, title) in [(1, L("1 mes de gastos")), (3, L("3 meses de gastos")), (6, L("6 meses de gastos"))] {
                let amount = roundUp(monthlySpending * Decimal(months), to: roundingUnit)
                if amount > (raw.last?.0 ?? 0) { raw.append((amount, title)) }
            }
        }
        return raw.enumerated().map { Step(number: $0.offset + 1, amount: $0.element.0, title: $0.element.1) }
    }

    /// El escalón en el que va (el primero que todavía no alcanza). nil si
    /// ya completó todos.
    static func currentStep(saved: Decimal, steps: [Step]) -> Step? {
        steps.first { saved < $0.amount }
    }

    static func completedCount(saved: Decimal, steps: [Step]) -> Int {
        steps.filter { saved >= $0.amount }.count
    }
}

/// Crea la meta, la reconoce y la sube de escalón.
@MainActor
enum EmergencyFund {
    private static func goalIdKey(_ userId: UUID) -> String { "monavi.emergencyGoalId.\(userId.uuidString)" }
    private static func createdKey(_ userId: UUID) -> String { "monavi.emergencyGoalCreated.\(userId.uuidString)" }
    private static func spendingKey(_ userId: UUID) -> String { "monavi.emergencyMonthlySpending.\(userId.uuidString)" }

    /// Cuenta reiniciada: la meta vieja ya no existe y se puede volver a crear.
    static func clearLocal(userId: UUID) {
        for key in [goalIdKey(userId), createdKey(userId), spendingKey(userId)] {
            UserDefaults.standard.removeObject(forKey: key)
        }
    }

    static func monthlySpending(userId: UUID) -> Decimal {
        UserDefaults.standard.string(forKey: spendingKey(userId)).flatMap { Decimal(string: $0) } ?? 0
    }

    static func steps(userId: UUID) -> [EmergencyFundLadder.Step] {
        EmergencyFundLadder.steps(monthlySpending: monthlySpending(userId: userId))
    }

    /// La meta del fondo: la que creó MonAvi o una que la persona llamó así.
    static func goal(in goals: [SavingsGoal], userId: UUID) -> SavingsGoal? {
        if let raw = UserDefaults.standard.string(forKey: goalIdKey(userId)), let id = UUID(uuidString: raw),
           let goal = goals.first(where: { $0.id == id }) {
            return goal
        }
        return goals.first { goal in
            let name = goal.name.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: nil).lowercased()
            return name.contains("emergencia") || name.contains("emergency")
        }
    }

    static func isEmergencyGoal(_ goal: SavingsGoal, userId: UUID) -> Bool {
        self.goal(in: [goal], userId: userId) != nil
    }

    /// «Escalón 2 de 4 · 1 mes de gastos».
    static func caption(for goal: SavingsGoal, userId: UUID) -> String? {
        guard isEmergencyGoal(goal, userId: userId) else { return nil }
        let steps = steps(userId: userId)
        guard let step = EmergencyFundLadder.currentStep(saved: goal.currentAmount, steps: steps) else {
            return L("Fondo de emergencia completo 🎉")
        }
        return L("Escalón %@ de %@ · %@", "\(step.number)", "\(steps.count)", step.title)
    }

    /// Al abrir Hoy: guarda lo que gasta al mes, crea la meta una sola vez
    /// (solo si le falta colchón) y pone la meta en el escalón que toca.
    static func sync(userId: UUID, viewModel: SavingsGoalsViewModel, snapshot: FinancialSnapshot) async {
        if snapshot.monthlySpending > 0 {
            UserDefaults.standard.set(NSDecimalNumber(decimal: snapshot.monthlySpending).stringValue, forKey: spendingKey(userId))
        }
        let steps = steps(userId: userId)

        if goal(in: viewModel.goals, userId: userId) == nil {
            // Lo creado una vez no se vuelve a crear (si la borró, no la quiere).
            guard !UserDefaults.standard.bool(forKey: createdKey(userId)),
                  snapshot.hasEnoughData, (snapshot.reserveMonths ?? 0) < 3,
                  let first = steps.first else { return }
            // Que no se duplique si la lista todavía no había cargado.
            await viewModel.refresh(userId: userId)
            guard goal(in: viewModel.goals, userId: userId) == nil else { return }
            let targetDate = Calendar.current.date(byAdding: .month, value: 3, to: Date()) ?? Date()
            guard let created = try? await viewModel.add(NewSavingsGoal(
                userId: userId,
                name: EmergencyFundLadder.goalName,
                emoji: EmergencyFundLadder.emoji,
                targetAmount: first.amount,
                targetDate: SavingsGoalDateFormat.string(from: targetDate),
                accountId: nil
            )) else { return }
            UserDefaults.standard.set(created.id.uuidString, forKey: goalIdKey(userId))
            UserDefaults.standard.set(true, forKey: createdKey(userId))
            return
        }

        // Ya completó el escalón (o cambió lo que gasta): pasa al siguiente.
        if let goal = goal(in: viewModel.goals, userId: userId),
           goal.currentAmount >= goal.targetAmount,
           let next = EmergencyFundLadder.currentStep(saved: goal.currentAmount, steps: steps),
           next.amount > goal.targetAmount {
            try? await raise(goal, to: next, viewModel: viewModel)
        }
    }

    /// Llegó al monto del escalón con un aporte: se celebra y sube al
    /// siguiente. Devuelve true si era la meta del fondo.
    @discardableResult
    static func didReachTarget(_ goal: SavingsGoal, userId: UUID, viewModel: SavingsGoalsViewModel) async -> Bool {
        guard isEmergencyGoal(goal, userId: userId) else { return false }
        let steps = steps(userId: userId)
        let done = EmergencyFundLadder.completedCount(saved: goal.currentAmount, steps: steps)
        let money = goal.currentAmount.formatted(.appCurrency)
        if let next = EmergencyFundLadder.currentStep(saved: goal.currentAmount, steps: steps) {
            CelebrationCenter.shared.celebrate(CelebrationEvent(
                emoji: EmergencyFundLadder.emoji,
                title: L("¡Escalón %@ de %@!", "\(done)", "\(steps.count)"),
                message: L("Ya tienes %@ en tu fondo de emergencia. Siguiente escalón: %@ (%@).", money, next.title, next.amount.formatted(.appCurrency))
            ))
            if next.amount > goal.targetAmount {
                try? await raise(goal, to: next, viewModel: viewModel)
            }
        } else {
            CelebrationCenter.shared.celebrate(CelebrationEvent(
                emoji: "🏆",
                title: L("¡Fondo de emergencia completo!"),
                message: L("Tienes %@ guardados para imprevistos. Pase lo que pase, estás cubierto.", money)
            ))
        }
        ReviewPrompter.happyMoment(.savingsGoal)
        return true
    }

    private static func raise(_ goal: SavingsGoal, to step: EmergencyFundLadder.Step, viewModel: SavingsGoalsViewModel) async throws {
        let minimumDate = Calendar.current.date(byAdding: .month, value: 3, to: Date()) ?? Date()
        let date = max(goal.targetDateValue, minimumDate)
        try await viewModel.update(
            goal,
            name: goal.name,
            emoji: goal.emoji,
            targetAmount: step.amount,
            targetDate: SavingsGoalDateFormat.string(from: date),
            accountId: goal.accountId
        )
    }
}
