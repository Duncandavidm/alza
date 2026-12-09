import SwiftUI

/// «Retos de ahorro» (1.1.5): unirse, ver la racha y el progreso.
struct SavingsChallengesView: View {
    @EnvironmentObject private var appState: AppState
    @State private var state = SavingsChallengeState()
    @State private var expenseDates: [Date] = []
    @State private var deliveryDates: [Date] = []
    @State private var isSaving = false
    @State private var errorMessage: String?

    var body: some View {
        List {
            Section {
                Text(L("Elige un reto y MonAvi lleva la cuenta con lo que anotas. Puedes tener varios a la vez."))
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            ForEach(SavingsChallenge.allCases) { challenge in
                Section {
                    card(challenge)
                }
            }
        }
        .navigationTitle(L("Retos de ahorro"))
        .task { await load() }
        .refreshable { await load() }
        .alert(L("Algo salió mal"), isPresented: Binding(get: { errorMessage != nil }, set: { if !$0 { errorMessage = nil } })) {
            Button("OK") { errorMessage = nil }
        } message: {
            Text(errorMessage ?? "")
        }
    }

    // MARK: - Tarjeta

    @ViewBuilder
    private func card(_ challenge: SavingsChallenge) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top, spacing: 10) {
                Text(challenge.emoji).font(.title)
                VStack(alignment: .leading, spacing: 4) {
                    Text(challenge.title).font(.headline)
                    Text(challenge.summary)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }

            if let start = state.started[challenge] {
                let status = progress(challenge, start: start)
                ProgressView(value: status.value)
                    .tint(status.value >= 1 ? .green : MonAviBrand.primary)
                HStack {
                    Text(status.label)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    Spacer()
                    if status.streak > 0 {
                        Text(status.streakLabel)
                            .font(.caption.bold())
                            .foregroundStyle(MonAviBrand.primary)
                    }
                }
                if challenge == .weeks52, let week = SavingsChallengeMath.nextWeek(done: Set(state.weeks.keys)) {
                    Button {
                        Task { await markWeek(week) }
                    } label: {
                        Text(L("Aparté la semana %@ (%@)", "\(week)", SavingsChallengeMath.weekAmount(week).formatted(.appCurrency)))
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(MonAviBrand.primary)
                    .disabled(isSaving)
                }
                Button(role: .destructive) {
                    leave(challenge)
                } label: {
                    Text(L("Dejar el reto")).font(.caption)
                }
                .buttonStyle(.borderless)
            } else {
                Button {
                    join(challenge)
                } label: {
                    Text(L("Unirme al reto")).frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
                .tint(MonAviBrand.primary)
            }
        }
        .padding(.vertical, 4)
    }

    private struct ChallengeProgress {
        let value: Double
        let label: String
        let streak: Int
        let streakLabel: String
    }

    private func progress(_ challenge: SavingsChallenge, start: Date) -> ChallengeProgress {
        let now = Date()
        switch challenge {
        case .weeks52:
            let done = state.weeks.count
            let streak = SavingsChallengeMath.weekStreak(marks: Array(state.weeks.values), now: now)
            let saved = state.weeks.keys.reduce(Decimal(0)) { $0 + SavingsChallengeMath.weekAmount($1) }
            return ChallengeProgress(
                value: Double(done) / 52,
                label: L("%@ de 52 semanas · %@ apartados", "\(done)", saved.formatted(.appCurrency)),
                streak: streak,
                streakLabel: L("🔥 %@ semanas seguidas", "\(streak)")
            )
        case .noSpendWeekend:
            let result = SavingsChallengeMath.weekends(start: start, expenseDates: expenseDates, now: now)
            let goal = SavingsChallengeMath.weekendGoal
            return ChallengeProgress(
                value: min(1, Double(result.successes) / Double(goal)),
                label: L("%@ de %@ fines de semana sin gastos", "\(min(result.successes, goal))", "\(goal)"),
                streak: result.streak,
                streakLabel: L("🔥 %@ seguidos", "\(result.streak)")
            )
        case .noDelivery30:
            let days = SavingsChallengeMath.daysWithoutDelivery(start: start, deliveryDates: deliveryDates, now: now)
            let goal = SavingsChallengeMath.deliveryGoalDays
            return ChallengeProgress(
                value: min(1, Double(days) / Double(goal)),
                label: L("%@ de %@ días sin delivery", "\(min(days, goal))", "\(goal)"),
                streak: days,
                streakLabel: L("🔥 %@ días", "\(days)")
            )
        }
    }

    // MARK: - Acciones

    private func load() async {
        guard let userId = appState.currentUserId else { return }
        state = SavingsChallengeStore.load(userId: userId)
        if let earliest = state.started.values.min(),
           let rows = try? await TransactionsRepository.shared.fetchSince(userId: userId, date: earliest) {
            let expenses = rows.filter { $0.movementType == .gasto }
            expenseDates = expenses.map(\.occurredAt)
            deliveryDates = expenses
                .filter { SavingsChallengeMath.isDelivery(description: $0.description, tags: $0.tags) }
                .map(\.occurredAt)
        }
        celebrateFinished(userId: userId)
    }

    private func join(_ challenge: SavingsChallenge) {
        guard let userId = appState.currentUserId else { return }
        state.started[challenge] = Date()
        state.celebrated.remove(challenge)
        if challenge == .weeks52 { state.weeks = [:] }
        SavingsChallengeStore.save(state, userId: userId)
        Task { await load() }
    }

    private func leave(_ challenge: SavingsChallenge) {
        guard let userId = appState.currentUserId else { return }
        state.started[challenge] = nil
        if challenge == .weeks52 { state.weeks = [:] }
        SavingsChallengeStore.save(state, userId: userId)
    }

    /// Aparta lo de la semana en la meta sugerida (si hay) y la marca.
    private func markWeek(_ week: Int) async {
        guard let userId = appState.currentUserId else { return }
        isSaving = true
        defer { isSaving = false }
        let viewModel = SavingsGoalsViewModel()
        await viewModel.refresh(userId: userId)
        if let goal = SavingsAutomation.suggestedGoal(in: viewModel.goals, userId: userId) {
            do {
                try await viewModel.contribute(to: goal, amount: SavingsChallengeMath.weekAmount(week), userId: userId)
            } catch {
                errorMessage = L("No se pudo apartar. Revisa tu conexión e inténtalo de nuevo.")
                return
            }
        }
        state.weeks[week] = Date()
        SavingsChallengeStore.save(state, userId: userId)
        celebrateFinished(userId: userId)
    }

    /// Un reto cumplido se celebra una sola vez.
    private func celebrateFinished(userId: UUID) {
        for challenge in SavingsChallenge.allCases where !state.celebrated.contains(challenge) {
            guard let start = state.started[challenge], progress(challenge, start: start).value >= 1 else { continue }
            state.celebrated.insert(challenge)
            SavingsChallengeStore.save(state, userId: userId)
            CelebrationCenter.shared.celebrate(CelebrationEvent(
                emoji: "🏅",
                title: L("¡Reto cumplido!"),
                message: L("Completaste «%@». Eso es disciplina: tu yo del futuro te lo agradece.", challenge.title)
            ))
            ReviewPrompter.happyMoment(.savingsGoal)
            return
        }
    }
}
