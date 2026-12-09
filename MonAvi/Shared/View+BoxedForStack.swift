import SwiftUI

extension View {
    /// Mete la vista en una caja (AnyView) para cortar una cadena larga de
    /// modificadores. SwiftUI guarda cada paso de la cadena en la pila con
    /// todo lo anterior adentro; en pantallas grandes eso pasaba de 1 MB
    /// (la pila del hilo principal en el iPhone) y la app se cerraba al
    /// abrir (1.1.5/1.1.6). Ver LaunchStackTests.
    func boxedForStack() -> AnyView {
        AnyView(self)
    }
}
