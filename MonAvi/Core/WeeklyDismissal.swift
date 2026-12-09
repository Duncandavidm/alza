import Foundation

/// Algo de Hoy que se cierra con la X «por esta semana» (p. ej. «Tu salud
/// financiera»): queda oculto hasta el lunes siguiente y ahí vuelve a
/// salir. Se guarda el momento en que se cerró (segundos desde 1970).
enum WeeklyDismissal {
    /// Semanas de lunes a domingo, en la zona horaria del teléfono.
    static var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.firstWeekday = 2
        calendar.minimumDaysInFirstWeek = 1
        calendar.timeZone = .current
        return calendar
    }

    /// Lunes 00:00 de la semana de `date`.
    static func weekStart(of date: Date, calendar: Calendar = WeeklyDismissal.calendar) -> Date {
        calendar.dateInterval(of: .weekOfYear, for: date)?.start ?? calendar.startOfDay(for: date)
    }

    /// true mientras siga la misma semana en que se cerró. 0 = nunca se cerró.
    static func isHidden(dismissedAt: Double, now: Date = Date(), calendar: Calendar = WeeklyDismissal.calendar) -> Bool {
        guard dismissedAt > 0 else { return false }
        let dismissed = Date(timeIntervalSince1970: dismissedAt)
        guard dismissed <= now else { return false }
        return weekStart(of: dismissed, calendar: calendar) == weekStart(of: now, calendar: calendar)
    }
}
