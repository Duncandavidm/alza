import SwiftUI

/// Las medidas comunes de MonAvi (1.1.8): un solo lugar para el aire, el
/// radio y las letras, para que todas las pantallas se vean de la misma
/// familia.
///
/// Fondo blanco (lo eligió David al ver el antes y después). Avisos con su
/// color de siempre, un solo botón lleno (lo secundario como texto), el
/// texto y el botón alineados, la misma X y el mismo radio (16) en todo.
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
    static let cardTitle = Font.subheadline.weight(.semibold)
    /// Título de sección («Tus cuentas»).
    static let sectionTitle = Font.headline
    /// Texto de apoyo de una tarjeta.
    static let body = Font.footnote
    /// Botones.
    static let button = Font.subheadline.weight(.semibold)
}

/// Fondo blanco (negro en modo oscuro) y tarjetas gris claro.
extension Color {
    static let monaviScreen = Color(.systemBackground)
    static let monaviCard = Color(.secondarySystemBackground)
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
            .padding(.vertical, 8)
            .padding(.horizontal, 14)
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
            .padding(.vertical, 8)
            .contentShape(Rectangle())
            .opacity(configuration.isPressed ? 0.5 : 1)
    }
}

/// La X para cerrar una tarjeta, igual en todas partes.
struct CardCloseButton: View {
    var label: LocalizedStringKey = "Cerrar"
    /// Aire alrededor del círculo (área de toque). 12 = a 12 del borde de
    /// la tarjeta cuando va encima, arriba a la derecha.
    var inset: CGFloat = 10
    let action: () -> Void

    var body: some View {
        Button {
            withAnimation(.easeOut(duration: 0.2)) { action() }
        } label: {
            Image(systemName: "xmark")
                .font(.system(size: 11, weight: .bold))
                .foregroundStyle(.secondary)
                .frame(width: 26, height: 26)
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
            .font(MonAviFont.sectionTitle)
            .foregroundStyle(.primary)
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
            HStack(alignment: .top, spacing: 10) {
                Text(verbatim: emoji)
                    .frame(width: 20)
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(MonAviFont.cardTitle)
                        .foregroundStyle(.primary)
                        .fixedSize(horizontal: false, vertical: true)
                    if let message, !message.isEmpty {
                        Text(message)
                            .font(MonAviFont.body)
                            .foregroundStyle(Color.monaviSecondaryText)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
            }
            .padding(.trailing, onClose == nil ? 0 : 28)
            // Los botones empiezan donde empieza el texto. Si no caben en
            // una línea (letra grande), van uno debajo del otro.
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 16) { actions() }
                VStack(alignment: .leading, spacing: 4) { actions() }
            }
            .padding(.top, 10)
            .padding(.leading, 30)
        }
        .padding(.vertical, 14)
        .padding(.horizontal, MonAviLayout.cardPadding)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(tint.opacity(0.12), in: MonAviLayout.shape)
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
    /// Sin uso visible por ahora (el emoji va solo); queda por si se pinta.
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
                .frame(width: 20)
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
