import Foundation

/// Idioma de la app (1.1.0): español o inglés. Lo elige la persona en
/// Ajustes > Idioma (o en Ajustes de iOS > MonAvi > Idioma). Por defecto
/// sigue el idioma del iPhone; si no es inglés, español.
enum AppLanguage: String, CaseIterable, Identifiable {
    case spanish = "es"
    case english = "en"

    var id: String { rawValue }

    /// Nombre en su propio idioma (así se reconoce aunque no entiendas el otro).
    var nativeName: String {
        switch self {
        case .spanish: return "Español"
        case .english: return "English"
        }
    }

    private static let groupKey = "monavi.language"
    private static var group: UserDefaults? { UserDefaults(suiteName: "group.app.monavi.shared") }

    /// Idioma elegido en esta sesion (Ajustes > Idioma). iOS solo aplica
    /// AppleLanguages al volver a abrir la app; hasta entonces manda este.
    private(set) static var runtimeOverride: AppLanguage?

    /// El idioma con que está corriendo la app (el del paquete de textos).
    static var current: AppLanguage {
        if let runtimeOverride { return runtimeOverride }
        let code = Bundle.main.preferredLocalizations.first ?? "es"
        return code.hasPrefix("en") ? .english : .spanish
    }

    /// Guarda la elección y la aplica de inmediato: los textos se buscan en
    /// el idioma nuevo desde ya (LanguageBundle) y RootView redibuja la app
    /// completa (AppState.switchLanguage). Al reabrir, iOS ya arranca en él.
    static func choose(_ language: AppLanguage) {
        UserDefaults.standard.set([language.rawValue], forKey: "AppleLanguages")
        group?.set(language.rawValue, forKey: groupKey)
        LanguageBundle.activate(language)
        runtimeOverride = language
    }

    /// Para el widget y lo que corre fuera de la app.
    static var stored: AppLanguage {
        group?.string(forKey: groupKey).flatMap(AppLanguage.init(rawValue:)) ?? current
    }

    /// Fechas, meses y números. Montos siempre con "$": es_US en español
    /// ("$3,480.00", "28 nov 2026") y en_US en inglés ("Nov 28, 2026").
    var formattingLocale: Locale {
        switch self {
        case .spanish: return Locale(identifier: "es_US")
        case .english: return Locale(identifier: "en_US")
        }
    }

    /// Reconocedores de voz a probar, en orden.
    var speechLocales: [String] {
        switch self {
        case .spanish: return ["es-PA", "es-419", "es-MX", "es-US", "es-CO", "es-ES"]
        case .english: return ["en-US", "en-GB", "en-CA", "en-AU"]
        }
    }
}


/// Textos en el idioma elegido sin reabrir la app: Bundle.main pasa a ser
/// esta subclase y cada búsqueda de texto va al paquete del idioma nuevo
/// (en.lproj). El español es el idioma de origen: si no hay es.lproj, la
/// llave misma es el texto.
private final class LanguageBundle: Bundle, @unchecked Sendable {
    private static var languageBundle: Bundle?
    private static var language: AppLanguage?
    private static var isInstalled = false

    static func activate(_ language: AppLanguage) {
        if !isInstalled {
            object_setClass(Bundle.main, LanguageBundle.self)
            isInstalled = true
        }
        self.language = language
        languageBundle = Bundle.main.path(forResource: language.rawValue, ofType: "lproj").flatMap(Bundle.init(path:))
    }

    override func localizedString(forKey key: String, value: String?, table tableName: String?) -> String {
        guard let language = Self.language else {
            return super.localizedString(forKey: key, value: value, table: tableName)
        }
        if let bundle = Self.languageBundle {
            return bundle.localizedString(forKey: key, value: value, table: tableName)
        }
        if language == .spanish {
            if let value, !value.isEmpty { return value }
            return key
        }
        return super.localizedString(forKey: key, value: value, table: tableName)
    }
}
