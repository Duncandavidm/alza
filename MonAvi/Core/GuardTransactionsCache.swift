import Foundation

/// El guardián de Hoy compara con los movimientos de los últimos 3 meses.
/// Bajarlos todos cada vez que se vuelve a Hoy hacía la pantalla pesada:
/// se bajan completos una vez y, por un rato, solo se pone al día el día
/// que se está viendo (lo nuevo, lo editado y lo borrado de ese día).
enum GuardTransactionsCache {
    static let maxAge: TimeInterval = 10 * 60

    static func isFresh(fetchedAt: Date?, now: Date = Date()) -> Bool {
        guard let fetchedAt else { return false }
        let age = now.timeIntervalSince(fetchedAt)
        return age >= 0 && age < maxAge
    }

    /// Cambia los movimientos de `day` por los de `dayTransactions`; el
    /// resto queda igual. Ordenados del más nuevo al más viejo.
    static func merge(
        cached: [FinanceTransaction],
        day: Date,
        dayTransactions: [FinanceTransaction],
        calendar: Calendar = .current
    ) -> [FinanceTransaction] {
        let dayIds = Set(dayTransactions.map(\.id))
        let others = cached.filter { !calendar.isDate($0.occurredAt, inSameDayAs: day) && !dayIds.contains($0.id) }
        return (others + dayTransactions).sorted { $0.occurredAt > $1.occurredAt }
    }
}
