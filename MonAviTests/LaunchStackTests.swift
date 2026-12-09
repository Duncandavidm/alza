import XCTest
import SwiftUI
@testable import MonAvi

/// El hilo principal del iPhone tiene 1 MB de pila. En 1.1.5/1.1.6 armar
/// la pantalla principal (Hoy) la llenaba y la app se cerraba al abrir
/// (MetricKit: «Stack Guard … thread 0»). En el simulador la pila es más
/// grande, así que el cierre no se ve: esta prueba mide cuánta pila usa
/// dibujar la pantalla principal y exige que quede muy por debajo de 1 MB.
///
/// Sirve de verdad en Release (la auditoría de pila de CI la corre así);
/// en Debug los números son otros, por eso el límite solo se exige ahí.
@MainActor
final class LaunchStackTests: XCTestCase {
    /// Margen: lo que usa iOS antes de llegar a la pantalla (UIKit, el
    /// ciclo de la app, el resto de SwiftUI) también sale de ese 1 MB.
    private let limit = 400_000

    func testMainScreenFitsInIPhoneMainThreadStack() {
        let used = StackHighWaterMark.measure {
            render(DashboardTabView())
        }
        print("STACK_USED_BYTES DashboardTabView \(used)")
        assertWithinLimit(used)
    }

    func testRootFitsInIPhoneMainThreadStack() {
        let used = StackHighWaterMark.measure {
            render(RootView())
        }
        print("STACK_USED_BYTES RootView \(used)")
        assertWithinLimit(used)
    }

    private func assertWithinLimit(_ used: Int) {
        #if DEBUG
        // En Debug los marcos son otros: solo se informa.
        #else
        XCTAssertLessThan(used, limit, "La pantalla principal usa \(used) bytes de pila; en el iPhone hay 1 MB en total.")
        #endif
    }

    private func render<V: View>(_ view: V) {
        let host = UIHostingController(rootView: view.environmentObject(AppState()))
        let window = UIWindow(frame: CGRect(x: 0, y: 0, width: 390, height: 844))
        window.rootViewController = host
        window.makeKeyAndVisible()
        host.view.setNeedsLayout()
        host.view.layoutIfNeeded()
        window.isHidden = true
        window.rootViewController = nil
    }
}

/// Mide la pila más profunda que usó un bloque: pinta la zona libre de la
/// pila con un patrón, corre el bloque y busca hasta dónde se borró.
enum StackHighWaterMark {
    private static let pattern: UInt8 = 0xA5
    /// Se deja sin pintar lo que queda justo debajo de este marco (para no
    /// pisar las funciones que pintan y miden).
    private static let margin: UInt = 64 * 1024

    @inline(never)
    static func measure(_ body: () -> Void) -> Int {
        var anchor: UInt8 = 0
        let top = withUnsafeMutablePointer(to: &anchor) { UInt(bitPattern: $0) }
        let thread = pthread_self()
        let stackTop = UInt(bitPattern: pthread_get_stackaddr_np(thread))
        let stackSize = UInt(pthread_get_stacksize_np(thread))
        let lowest = stackTop - stackSize + 64 * 1024
        let paintHigh = top - margin
        guard paintHigh > lowest else { body(); return 0 }
        let paintLow = max(lowest, paintHigh - 6 * 1024 * 1024)
        paint(from: paintLow, to: paintHigh)
        body()
        let deepest = firstDirty(from: paintLow, to: paintHigh)
        return Int(top - deepest)
    }

    @inline(never)
    private static func paint(from low: UInt, to high: UInt) {
        guard let pointer = UnsafeMutableRawPointer(bitPattern: low) else { return }
        memset(pointer, Int32(pattern), Int(high - low))
    }

    @inline(never)
    private static func firstDirty(from low: UInt, to high: UInt) -> UInt {
        guard let pointer = UnsafeRawPointer(bitPattern: low) else { return high }
        let bytes = pointer.assumingMemoryBound(to: UInt8.self)
        let count = Int(high - low)
        var index = 0
        while index < count, bytes[index] == pattern { index += 1 }
        return low + UInt(index)
    }
}
