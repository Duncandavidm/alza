import Foundation
import MetricKit
import Supabase

/// Suscriptor de MetricKit — Apple junta crashes, hangs y excepciones de
/// CPU/disco/memoria durante uso real (~24h de ventana) y los entrega aqui
/// (los diagnosticos, al abrir la app despues del problema), sin que haga
/// falta ningun SDK de terceros. Como MetricKit no tiene dashboard propio,
/// cada reporte se sube tal cual (su JSON nativo) a la tabla
/// `app_diagnostics` de nuestro propio Supabase, para revisarlos ahi.
///
/// IMPORTANTE: el JSON se manda como texto, sin decodificarlo aqui. El arbol
/// de llamadas de un reporte de cierre o de bloqueo se anida cientos de
/// niveles; convertirlo a `AnyJSON` (recursivo) desbordaba la pila y cerraba
/// la app, y ese cierre generaba otro reporte igual: la app abria y se
/// cerraba sola (1.1.5 build 52). Postgres lo convierte a jsonb en
/// `report_app_diagnostic`.
///
/// Los crashes "duros" tambien quedan disponibles sin este codigo: Xcode
/// Organizer -> Crashes/Metrics los junta automaticamente para cualquier
/// build distribuido por TestFlight o App Store.
final class DiagnosticsReporter: NSObject, MXMetricManagerSubscriber {
    static let shared = DiagnosticsReporter()

    private let supabase = SupabaseManager.shared.client

    private override init() {}

    func start() {
        MXMetricManager.shared.add(self)
    }

    func didReceive(_ payloads: [MXMetricPayload]) {
        for payload in payloads {
            upload(kind: "metric", data: payload.jsonRepresentation())
        }
    }

    func didReceive(_ payloads: [MXDiagnosticPayload]) {
        for payload in payloads {
            upload(kind: "diagnostic", data: payload.jsonRepresentation())
        }
    }

    private func upload(kind: String, data: Data) {
        guard let params = Self.uploadParams(
            kind: kind,
            data: data,
            appVersion: Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String,
            osVersion: ProcessInfo.processInfo.operatingSystemVersionString
        ) else { return }

        let client = supabase
        Task.detached(priority: .utility) {
            // Best-effort: si no hay sesion o falla la subida, el reporte
            // simplemente se pierde — nunca debe afectar nada mas de la app.
            guard (try? await client.auth.session) != nil else { return }
            _ = try? await client
                .rpc("report_app_diagnostic", params: params)
                .execute()
        }
    }

    /// Lo que se manda al servidor. Solo texto plano: nada recursivo que
    /// pueda desbordar la pila, sea cual sea la profundidad del reporte.
    struct UploadParams: Encodable, Equatable {
        let pKind: String
        let pAppVersion: String?
        let pOsVersion: String?
        let pPayload: String

        enum CodingKeys: String, CodingKey {
            case pKind = "p_kind"
            case pAppVersion = "p_app_version"
            case pOsVersion = "p_os_version"
            case pPayload = "p_payload"
        }
    }

    /// Reportes mas grandes que esto se descartan (el servidor tampoco los
    /// guardaria enteros y no vale la pena gastar datos del usuario).
    static let maxPayloadBytes = 1_000_000

    static func uploadParams(kind: String, data: Data, appVersion: String?, osVersion: String?) -> UploadParams? {
        guard !data.isEmpty, data.count <= maxPayloadBytes,
              let text = String(data: data, encoding: .utf8) else { return nil }
        return UploadParams(pKind: kind, pAppVersion: appVersion, pOsVersion: osVersion, pPayload: text)
    }
}
