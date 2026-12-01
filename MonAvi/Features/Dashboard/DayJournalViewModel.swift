import Foundation
import Supabase

/// Resumen de cierre del dia (mejora #5): un mensaje simple de si fue buen
/// dia, dia normal, o dia flojo, comparado contra como le ha ido antes.
struct DaySummary {
    enum Mood {
        case good, normal, slow

        var title: String {
            switch self {
            case .good: return L("¡Buen día!")
            case .normal: return L("Día normal")
            case .slow: return L("Día flojo")
            }
        }

        var message: String {
            switch self {
            case .good: return L("Te fue mejor que en un día normal. ¡Sigue así!")
            case .normal: return L("Un día como cualquier otro. Todo en orden.")
            case .slow: return L("Estuvo más flojo de lo normal, pero ya quedó anotado.")
            }
        }

        var emoji: String {
            switch self {
            case .good: return "🎉"
            case .normal: return "👍"
            case .slow: return "😕"
            }
        }
    }

    let income: Decimal
    let expense: Decimal
    let mood: Mood
    /// "Así estuvo tu día de ayer" cuando el dia se cerro solo a las 12.
    var headline: String? = nil
    /// Ej. "Martes 10 de noviembre".
    var dayLabel: String? = nil

    var net: Decimal { income - expense }
}

@MainActor
final class DayJournalViewModel: ObservableObject {
    @Published private(set) var todayTransactions: [FinanceTransaction] = []
    /// Lo que la pareja anoto hoy en cuentas compartidas (solo lectura).
    @Published private(set) var partnerTransactions: [FinanceTransaction] = []
    @Published private(set) var accounts: [Account] = []
    /// Deudas y tarjetas (cupo, dia de pago): cupo disponible en Hoy y al
    /// anotar, y avisos del dia de pago.
    @Published private(set) var debts: [Debt] = []
    @Published private(set) var isLoading = false
    @Published var errorMessage: String?

    /// El dia que se esta viendo — por default hoy. Cambiarlo y llamar a
    /// `refresh` de nuevo es como "hojear" otro dia desde el icono de
    /// calendario del dashboard.
    @Published var selectedDate = Date()
    var isViewingToday: Bool { Calendar.current.isDateInToday(selectedDate) }

    @Published var searchQuery = ""
    @Published private(set) var searchResults: [FinanceTransaction]?
    @Published private(set) var isSearching = false

    private let repository = TransactionsRepository.shared
    private let supabase = SupabaseManager.shared.client

    /// Cuenta a usar por default al anotar (voz, Anotar rápido): siempre la
    /// principal (1.1.2). Si se elige otra en "De: ...", vale solo para ese
    /// movimiento. Sin principal: la primera del día a día.
    var defaultAccountId: UUID? {
        PrimaryAccount.defaultAccount(in: accounts)?.id
    }

    /// La cuenta del día a día con más movimientos en los últimos 30 días:
    /// la sugerencia de cuenta principal (1.1.2).
    func mostUsedAccountId(userId: UUID) async -> UUID? {
        struct Row: Decodable {
            let accountId: UUID
            enum CodingKeys: String, CodingKey { case accountId = "account_id" }
        }
        let since = Calendar.current.date(byAdding: .day, value: -30, to: Date()) ?? Date()
        let rows: [Row] = (try? await supabase
            .from("transactions")
            .select("account_id")
            .eq("user_id", value: userId)
            .gte("occurred_at", value: since.ISO8601Format())
            .limit(1000)
            .execute()
            .value) ?? []
        let everyday = Set(accounts.filter { !$0.type.isReserve && !$0.type.isLiability }.map(\.id))
        let counts = Dictionary(grouping: rows.filter { everyday.contains($0.accountId) }, by: \.accountId)
            .mapValues(\.count)
        return counts.max { $0.value < $1.value }?.key
    }

    /// Deuda vinculada a una cuenta de tarjeta.
    func debt(for account: Account) -> Debt? {
        guard let debtId = account.debtId else { return nil }
        return debts.first { $0.id == debtId }
    }

    /// Cupo disponible de una tarjeta, al dia con su cuenta (lo que debe =
    /// -saldo de la cuenta). nil si no es tarjeta o no tiene cupo.
    func availableCredit(for account: Account) -> Decimal? {
        guard account.type == .creditCard, let limit = debt(for: account)?.creditLimit, limit > 0 else { return nil }
        return max(limit + min(account.balance, 0), 0)
    }

    var todayIncome: Decimal {
        todayTransactions
            .filter { $0.movementType.isInflow }
            .reduce(Decimal(0)) { $0 + $1.amount }
    }

    var todayExpense: Decimal {
        // Las salidas se guardan en negativo; aqui se regresa la magnitud.
        -todayTransactions
            .filter { !$0.movementType.isInflow }
            .reduce(Decimal(0)) { $0 + $1.amount }
    }

    var todayNet: Decimal { todayIncome - todayExpense }

    func refresh(userId: UUID) async {
        isLoading = true
        defer { isLoading = false }

        do {
            async let txTask = repository.fetchDay(userId: userId, date: selectedDate)
            // Sin filtro de dueño: la base (RLS) devuelve las propias y las
            // que la pareja comparte (0106).
            async let accountsTask: [Account] = supabase
                .from("accounts")
                .select()
                .order("created_at", ascending: true)
                .execute()
                .value

            todayTransactions = try await txTask
            // Primero las propias, despues las que comparte la pareja.
            let loaded = try await accountsTask
            accounts = loaded.filter { $0.userId == userId } + loaded.filter { $0.userId != userId }
            if accounts.contains(where: \.isShared) {
                partnerTransactions = (try? await repository.fetchPartnerDay(userId: userId, date: selectedDate)) ?? []
            } else {
                partnerTransactions = []
            }
            debts = (try? await supabase
                .from("debts")
                .select()
                .eq("user_id", value: userId)
                .execute()
                .value) ?? debts
            NotificationManager.scheduleCardPayments(debts)
            NotificationManager.scheduleSavingsAvailability(accounts)
        } catch {
            errorMessage = L("No se pudo cargar tu día: %@", "\(error.localizedDescription)")
        }
    }

    /// Busqueda en vivo (texto, o "#etiqueta") sobre TODOS los movimientos,
    /// no solo el dia que se esta viendo — activa por el icono de lupa.
    func search(userId: UUID) async {
        guard !searchQuery.trimmingCharacters(in: .whitespaces).isEmpty else {
            searchResults = nil
            return
        }
        isSearching = true
        defer { isSearching = false }
        searchResults = try? await repository.search(userId: userId, query: searchQuery)
    }

    func clearSearch() {
        searchQuery = ""
        searchResults = nil
    }

    /// El ingreso ultra-rapido (mejora #2): solo monto + descripcion. El
    /// tipo de movimiento se pre-selecciona (gasto, lo mas comun) y se puede
    /// cambiar con un toque; la cuenta se infiere sola.
    @discardableResult
    func quickAdd(
        userId: UUID,
        accountId: UUID,
        magnitude: Decimal,
        description: String,
        movementType: MovementType,
        category: String? = nil
    ) async throws -> FinanceTransaction {
        let created = try await repository.add(
            NewTransaction(
                userId: userId,
                accountId: accountId,
                amount: movementType.signedAmount(from: magnitude),
                movementType: movementType,
                category: category,
                description: description.isEmpty ? nil : description,
                occurredAt: Date()
            )
        )
        // Lo mas nuevo arriba (mismo orden que fetchDay).
        todayTransactions.insert(created, at: 0)

        if let index = accounts.firstIndex(where: { $0.id == accountId }) {
            accounts[index].balance += created.amount
        }
        return created
    }

    /// Corregir un movimiento ya anotado (monto, tipo, categoria o
    /// descripcion) — antes de esto, un typo quedaba anotado para siempre.
    /// La cuenta no cambia aqui (ver TransactionsRepository.update).
    func updateTransaction(
        _ transaction: FinanceTransaction,
        magnitude: Decimal,
        movementType: MovementType,
        category: String?,
        description: String?
    ) async throws {
        let oldAmount = transaction.amount
        let updated = try await repository.update(
            transaction,
            magnitude: magnitude,
            movementType: movementType,
            category: category,
            description: description
        )

        if let index = todayTransactions.firstIndex(where: { $0.id == updated.id }) {
            todayTransactions[index] = updated
        }
        if let index = searchResults?.firstIndex(where: { $0.id == updated.id }) {
            searchResults?[index] = updated
        }
        if let index = accounts.firstIndex(where: { $0.id == updated.accountId }) {
            accounts[index].balance += updated.amount - oldAmount
        }
    }

    func deleteTransaction(_ transaction: FinanceTransaction) async throws {
        try await repository.delete(transaction)
        todayTransactions.removeAll { $0.id == transaction.id }
        searchResults?.removeAll { $0.id == transaction.id }
        if let index = accounts.firstIndex(where: { $0.id == transaction.accountId }) {
            accounts[index].balance -= transaction.amount
        }
    }

    func closeDaySummary(userId: UUID) async -> DaySummary {
        let pastNets = try? await repository.fetchPastDailyNets(userId: userId, days: 7)
        let mood = Self.mood(for: todayNet, comparedTo: pastNets ?? [])
        Self.markDayClosed(Date(), userId: userId)
        return DaySummary(income: todayIncome, expense: todayExpense, mood: mood)
    }

    // MARK: - Cierre automatico a las 12 de la noche

    /// Dias ya cerrados (con "Cerrar el día" o mostrados solos al dia
    /// siguiente), por usuario, en este iPhone.
    private static func closedDaysKey(_ userId: UUID) -> String { "monavi.closedDays.\(userId.uuidString)" }

    private static func dayKey(_ date: Date) -> String {
        let components = Calendar.current.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", components.year ?? 0, components.month ?? 0, components.day ?? 0)
    }

    static func isDayClosed(_ date: Date, userId: UUID) -> Bool {
        let days = UserDefaults.standard.stringArray(forKey: closedDaysKey(userId)) ?? []
        return days.contains(dayKey(date))
    }

    static func markDayClosed(_ date: Date, userId: UUID) {
        var days = UserDefaults.standard.stringArray(forKey: closedDaysKey(userId)) ?? []
        let key = dayKey(date)
        guard !days.contains(key) else { return }
        days.append(key)
        UserDefaults.standard.set(Array(days.suffix(30)), forKey: closedDaysKey(userId))
    }

    /// El dia termina solo a las 12 de la noche. Si la persona no lo cerro,
    /// la primera vez que abre la app al dia siguiente se le muestra el
    /// resumen de ayer, igual que si hubiera tocado "Cerrar el día".
    /// Devuelve nil si ayer ya se cerro, ya se mostro o no tuvo movimientos.
    func previousDaySummaryIfNeeded(userId: UUID) async -> DaySummary? {
        let calendar = Calendar.current
        guard let yesterday = calendar.date(byAdding: .day, value: -1, to: Date()) else { return nil }
        guard !Self.isDayClosed(yesterday, userId: userId) else { return nil }

        guard let rows = try? await repository.fetchDay(userId: userId, date: yesterday) else { return nil }
        // Pase lo que pase, ayer queda cerrado: no se vuelve a mostrar.
        Self.markDayClosed(yesterday, userId: userId)
        guard !rows.isEmpty else { return nil }

        let income = rows.filter { $0.movementType.isInflow }.reduce(Decimal(0)) { $0 + $1.amount }
        let expense = -rows.filter { !$0.movementType.isInflow }.reduce(Decimal(0)) { $0 + $1.amount }
        let pastNets = (try? await repository.fetchPastDailyNets(userId: userId, days: 7, before: yesterday)) ?? []
        let mood = Self.mood(for: income - expense, comparedTo: pastNets)

        let label = yesterday.formatted(.dateTime.weekday(.wide).day().month(.wide).locale(.monavi))
        return DaySummary(
            income: income,
            expense: expense,
            mood: mood,
            headline: L("Así estuvo tu día de ayer"),
            dayLabel: label.prefix(1).uppercased() + label.dropFirst()
        )
    }

    static func mood(for todayNet: Decimal, comparedTo pastNets: [Decimal]) -> DaySummary.Mood {
        guard !pastNets.isEmpty else {
            return todayNet > 0 ? .normal : .slow
        }

        let average = pastNets.reduce(Decimal(0), +) / Decimal(pastNets.count)
        let scale = max(abs(average), Decimal(1))
        let relativeDiff = (todayNet - average) / scale

        if relativeDiff >= 0.1 {
            return .good
        } else if relativeDiff >= -0.1 {
            return .normal
        } else {
            return .slow
        }
    }
}
