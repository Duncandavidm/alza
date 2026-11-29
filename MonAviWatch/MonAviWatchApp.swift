import SwiftUI

/// MonAvi en el Apple Watch: anotar un gasto en 3 toques (monto, categoría
/// y listo). El iPhone lo guarda en la cuenta de uso diario.
@main
struct MonAviWatchApp: App {
    @StateObject private var connector = PhoneConnector.shared

    init() {
        PhoneConnector.shared.activate()
    }

    var body: some Scene {
        WindowGroup {
            NavigationStack {
                AmountEntryView()
            }
            .environmentObject(connector)
            .tint(WatchBrand.primary)
        }
    }
}

enum WatchBrand {
    static let primary = Color(red: 0, green: 165 / 255, blue: 133 / 255)
}

/// Mismas categorías (y textos guardados) que la app.
struct WatchCategory: Identifiable, Hashable {
    let rawValue: String
    let emoji: String
    let label: LocalizedStringKey

    var id: String { rawValue }

    static let all: [WatchCategory] = [
        WatchCategory(rawValue: "Comida", emoji: "🍔", label: "Comida"),
        WatchCategory(rawValue: "Supermercado", emoji: "🛒", label: "Supermercado"),
        WatchCategory(rawValue: "Transporte", emoji: "🚗", label: "Transporte"),
        WatchCategory(rawValue: "Salir", emoji: "🍻", label: "Salir"),
        WatchCategory(rawValue: "Compras", emoji: "🛍️", label: "Compras"),
        WatchCategory(rawValue: "Servicios", emoji: "💡", label: "Servicios"),
        WatchCategory(rawValue: "Salud", emoji: "💊", label: "Salud"),
        WatchCategory(rawValue: "Entretenimiento", emoji: "🎬", label: "Entretenimiento"),
        WatchCategory(rawValue: "Mascotas", emoji: "🐾", label: "Mascotas"),
        WatchCategory(rawValue: "Otro", emoji: "🏷️", label: "Otro"),
    ]
}
