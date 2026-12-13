import Foundation

/// La X de los avisos de próximos pagos en Hoy («Tu tarjeta vence en 3
/// días»). Cerrado = no vuelve a salir para ese vencimiento. El día que
/// vence («Hoy vence») sale una vez más, por si no se ha pagado; también
/// se puede cerrar. El mes siguiente, con el vencimiento nuevo, vuelve a
/// salir solo.
enum DueAlertDismissal {
    /// Llave del aviso: deuda + fecha de vencimiento + si es el mismo día.
    static func key(debtId: UUID, due: Date, daysUntil: Int, calendar: Calendar = .current) -> String {
        let parts = calendar.dateComponents([.year, .month, .day], from: due)
        let day = String(format: "%04d-%02d-%02d", parts.year ?? 0, parts.month ?? 0, parts.day ?? 0)
        return "\(debtId.uuidString)|\(day)|\(daysUntil <= 0 ? "hoy" : "antes")"
    }

    static func decode(_ raw: String) -> [String: Double] {
        (try? JSONDecoder().decode([String: Double].self, from: Data(raw.utf8))) ?? [:]
    }

    static func isDismissed(_ key: String, raw: String) -> Bool {
        decode(raw)[key] != nil
    }

    /// Cerrado hace menos de `seconds` (ej. «¿Ya está disponible tu
    /// dinero?» vuelve a salir a la semana si no se hizo nada).
    static func isDismissed(_ key: String, raw: String, within seconds: TimeInterval, now: Date = Date()) -> Bool {
        guard let stamp = decode(raw)[key] else { return false }
        return now.timeIntervalSince1970 - stamp < seconds
    }

    /// Llave de «¿Ya está disponible tu dinero?»: cuenta + fecha marcada
    /// (si cambia la fecha, es otro aviso).
    static func savingsKey(accountId: UUID, availableOn: String?) -> String {
        "savings|\(accountId.uuidString)|\(availableOn ?? "")"
    }

    /// Guarda el cierre y borra los de hace más de 60 días.
    static func dismiss(_ key: String, raw: String, now: Date = Date()) -> String {
        let stamp = now.timeIntervalSince1970
        var map = decode(raw).filter { stamp - $0.value < 60 * 24 * 3600 }
        map[key] = stamp
        guard let data = try? JSONEncoder().encode(map), let text = String(data: data, encoding: .utf8) else { return raw }
        return text
    }
}
