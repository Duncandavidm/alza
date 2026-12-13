import SwiftUI

/// Las medidas comunes de MonAvi (1.1.8): un solo lugar para el aire, el
/// radio y las letras, para que todas las pantallas se vean de la misma
/// familia.
///
/// 1. Espaciado: de 8 en 8. 16 dentro de cada tarjeta, 24 entre secciones.
/// 2. Jerarquía: título grande, una línea corta y un solo botón lleno; lo
///    secundario va como texto.
/// 3. Grid: márgenes de 16 a los lados; todo arranca en el mismo borde.
/// 4. Contraste: texto oscuro sobre fondo de tarjeta; sobre fotos, siempre
///    con un degradado oscuro detrás.
/// 5. Consistencia: el mismo radio (16) en tarjetas y botones; dos letras:
///    SF redondeada (títulos y montos) y SF normal (el resto).
enum MonAviLayout {
    /// Radio de tarjetas y botones.
    static let radius: CGFloat = 16
    /// Aire dentro de una tarjeta.
    static let cardPadding: CGFloat = 16
    /// Aire entre secciones de una pantalla.
    static let sectionSpacing: CGFloat = 24
    /// Aire entre tarjetas de una misma sección.
    static let itemSpacing: CGFloat = 12
    /// Margen a los lados de la pantalla.
    static let margin: CGFloat = 16
    /// Ícono de una tarjeta (círculo con el emoji).
    static let iconSize: CGFloat = 32

    static var shape: RoundedRectangle {
        RoundedRectangle(cornerRadius: radius, style: .continuous)
    }
}

/// Las dos letras de la app.
enum MonAviFont {
    /// Título de tarjeta.
    static let cardTitle = Font.system(.headline, design: MonAviBrand.fontDesign, weight: .bold)
    /// Título de sección («PARA HACER HOY»).
    static let sectionTitle = Font.system(.footnote, design: MonAviBrand.fontDesign, weight: .bold)
    /// Texto de apoyo de una tarjeta.
    static let body = Font.subheadline
    /// Botones.
    static let button = Font.subheadline.weight(.semibold)
}

/// Fondo de las pantallas con tarjetas (gris claro; negro en modo oscuro).
extension Color {
    static let monaviScreen = Color(.systemGroupedBackground)
    static let monaviCard = Color(.secondarySystemGroupedBackground)
    /// Texto de apoyo con más contraste que `.secondary` sobre la tarjeta.
    static let monaviSecondaryText = Color(.secondaryLabel)
    /// Naranja de avisos de pago: más oscuro que `.orange` para que el texto
    /// blanco del botón se lea.
    static let monaviWarning = Color(red: 0.76, green: 0.40, blue: 0.0)
    /// Verde de los botones de texto: oscuro en modo claro y claro en modo
    /// oscuro, para que siempre se lea.
    static let monaviLink = Color(UIColor { trait in
        UIColor(trait.userInterfaceStyle == .dark ? MonAviBrand.accentOnDark : MonAviBrand.primaryDark)
    })
    /// Rojo de los títulos de alerta, legible en los dos modos.
    static let monaviAlertText = Color(UIColor { trait in
        UIColor(trait.userInterfaceStyle == .dark ? MonAviBrand.alertOnDark : MonAviBrand.alert)
    })
}

extension View {
    /// Tarjeta de MonAvi: aire de 16, fondo de tarjeta y radio de 16.
    func monaviCard(
        fill: Color = .monaviCard,
        padding: CGFloat = MonAviLayout.cardPadding
    ) -> some View {
        self
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(fill, in: MonAviLayout.shape)
    }
}

/// El botón lleno de una tarjeta: uno solo por tarjeta.
struct MonAviPrimaryButtonStyle: ButtonStyle {
    var tint: Color = MonAviBrand.primary

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(MonAviFont.button)
            .foregroundStyle(.white)
            .padding(.vertical, 10)
            .padding(.horizontal, 16)
            .background(tint, in: MonAviLayout.shape)
            .opacity(configuration.isPressed ? 0.75 : 1)
    }
}

/// Lo secundario de una tarjeta («Aún no», «Ahora no»): solo texto.
struct MonAviTextButtonStyle: ButtonStyle {
    var tint: Color = .monaviLink

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(MonAviFont.button)
            .foregroundStyle(tint)
            .padding(.vertical, 10)
            .contentShape(Rectangle())
            .opacity(configuration.isPressed ? 0.5 : 1)
    }
}

/// La X para cerrar una tarjeta, igual en todas partes.
struct CardCloseButton: View {
    var label: LocalizedStringKey = "Cerrar"
    /// Aire alrededor del círculo (área de toque). 12 = a 12 del borde de
    /// la tarjeta cuando va encima, arriba a la derecha.
    var inset: CGFloat = 12
    let action: () -> Void

    var body: some View {
        Button {
            withAnimation(.easeOut(duration: 0.2)) { action() }
        } label: {
            Image(systemName: "xmark")
                .font(.system(size: 11, weight: .bold))
                .foregroundStyle(.secondary)
                .frame(width: 28, height: 28)
                .background(Circle().fill(Color(.tertiarySystemFill)))
                .padding(inset)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }
}

/// Título de sección: «PARA HACER HOY», «TUS MOVIMIENTOS».
struct MonAviSectionTitle: View {
    let text: LocalizedStringKey

    init(_ text: LocalizedStringKey) { self.text = text }

    var body: some View {
        Text(text)
            .textCase(.uppercase)
            .font(MonAviFont.sectionTitle)
            .tracking(0.5)
            .foregroundStyle(Color.monaviSecondaryText)
            .accessibilityAddTraits(.isHeader)
    }
}

/// La tarjeta de aviso de MonAvi: ícono, título grande, una línea corta y
/// los botones (uno lleno y, si hace falta, uno de texto). La X va arriba
/// a la derecha.
struct ActionCard<Actions: View>: View {
    let emoji: String
    let tint: Color
    let title: String
    let message: String?
    let onClose: (() -> Void)?
    let closeLabel: LocalizedStringKey
    let actions: () -> Actions

    init(emoji: String, tint: Color = MonAviBrand.primary, title: String, message: String? = nil,
         onClose: (() -> Void)? = nil, closeLabel: LocalizedStringKey = "Cerrar",
         @ViewBuilder actions: @escaping () -> Actions) {
        self.emoji = emoji
        self.tint = tint
        self.title = title
        self.message = message
        self.onClose = onClose
        self.closeLabel = closeLabel
        self.actions = actions
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(verbatim: emoji)
                .font(.system(size: 16))
                .frame(width: MonAviLayout.iconSize, height: MonAviLayout.iconSize)
                .background(Circle().fill(tint.opacity(0.14)))
                .accessibilityHidden(true)
                .padding(.bottom, 8)
            Text(title)
                .font(MonAviFont.cardTitle)
                .foregroundStyle(.primary)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.trailing, onClose == nil ? 0 : 28)
            if let message, !message.isEmpty {
                Text(message)
                    .font(MonAviFont.body)
                    .foregroundStyle(Color.monaviSecondaryText)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, 4)
            }
            // Si los botones no caben en una línea (letra grande), van uno
            // debajo del otro.
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 16) { actions() }
                VStack(alignment: .leading, spacing: 4) { actions() }
            }
            .padding(.top, 12)
        }
        .monaviCard()
        .overlay(alignment: .topTrailing) {
            if let onClose {
                CardCloseButton(label: closeLabel, action: onClose)
            }
        }
    }
}

extension ActionCard where Actions == EmptyView {
    /// Tarjeta sin botones (solo ícono, título y texto).
    init(emoji: String, tint: Color = MonAviBrand.primary, title: String, message: String? = nil,
         onClose: (() -> Void)? = nil, closeLabel: LocalizedStringKey = "Cerrar") {
        self.init(emoji: emoji, tint: tint, title: title, message: message,
                  onClose: onClose, closeLabel: closeLabel) { EmptyView() }
    }
}

/// Fila de una tarjeta que lleva a otra pantalla: ícono, título, una línea
/// y la flechita. Sin aire propio: lo pone quien la usa.
struct MonAviRowLabel: View {
    let emoji: String
    var tint: Color = MonAviBrand.primary
    let title: String
    var titleColor: Color = .primary
    var subtitle: String? = nil
    var subtitleColor: Color = .monaviSecondaryText
    /// Valor a la derecha («En camino»).
    var value: String? = nil
    var valueColor: Color = .primary
    var showsChevron = true

    var body: some View {
        HStack(spacing: 12) {
            Text(verbatim: emoji)
                .font(.system(size: 16))
                .frame(width: MonAviLayout.iconSize, height: MonAviLayout.iconSize)
                .background(Circle().fill(tint.opacity(0.14)))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(titleColor)
                    .multilineTextAlignment(.leading)
                    .fixedSize(horizontal: false, vertical: true)
                if let subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.footnote)
                        .foregroundStyle(subtitleColor)
                        .multilineTextAlignment(.leading)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            Spacer(minLength: 4)
            if let value {
                Text(value)
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(valueColor)
            }
            if showsChevron {
                Image(systemName: "chevron.right")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(.tertiary)
            }
        }
        .contentShape(Rectangle())
    }
}
