import XCTest
@testable import MonAvi

/// 1.1.5 (52) se cerraba sola al abrir: el reporte de MetricKit se
/// decodificaba recursivamente y desbordaba la pila. Ahora se manda como
/// texto sin tocarlo, sin importar lo profundo que venga.
final class DiagnosticsReporterTests: XCTestCase {
    /// Un arbol de llamadas como el de MetricKit, anidado `depth` niveles.
    private func deepPayload(depth: Int) -> Data {
        var frame = "{\"binaryName\": \"MonAvi\", \"offsetIntoBinaryTextSegment\": 1}"
        for _ in 0..<depth {
            frame = "{\"binaryName\": \"MonAvi\", \"subFrames\": [\(frame)]}"
        }
        let json = "{\"crashDiagnostics\": [{\"callStackTree\": {\"callStacks\": [{\"callStackRootFrames\": [\(frame)]}]}}]}"
        return Data(json.utf8)
    }

    func testDeepPayloadIsSentAsPlainTextWithoutDecoding() throws {
        let data = deepPayload(depth: 5_000)
        let params = try XCTUnwrap(DiagnosticsReporter.uploadParams(kind: "diagnostic", data: data, appVersion: "1.1.6", osVersion: "iOS"))
        XCTAssertEqual(params.pPayload, String(data: data, encoding: .utf8))
        XCTAssertEqual(params.pKind, "diagnostic")

        // Lo que viaja al servidor tambien es plano: codificarlo no recorre el arbol.
        let encoded = try JSONEncoder().encode(params)
        let object = try XCTUnwrap(JSONSerialization.jsonObject(with: encoded) as? [String: Any])
        XCTAssertEqual(object["p_kind"] as? String, "diagnostic")
        XCTAssertEqual(object["p_app_version"] as? String, "1.1.6")
        XCTAssertNotNil(object["p_payload"] as? String)
    }

    func testEmptyOrHugePayloadIsSkipped() {
        XCTAssertNil(DiagnosticsReporter.uploadParams(kind: "metric", data: Data(), appVersion: nil, osVersion: nil))
        let huge = Data(repeating: 0x20, count: DiagnosticsReporter.maxPayloadBytes + 1)
        XCTAssertNil(DiagnosticsReporter.uploadParams(kind: "metric", data: huge, appVersion: nil, osVersion: nil))
    }
}
