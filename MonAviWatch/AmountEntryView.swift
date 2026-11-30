import SwiftUI
import WatchKit

/// Paso 1: el monto con un teclado grande.
struct AmountEntryView: View {
    @EnvironmentObject private var connector: PhoneConnector
    @State private var text = ""
    @State private var isChoosingCategory = false

    private var amount: Decimal? {
        guard let value = Decimal(string: text, locale: Locale(identifier: "en_US_POSIX")), value > 0 else { return nil }
        return value
    }

    /// Pesos colombianos sin centavos.
    private var allowsDecimals: Bool { connector.currency != "COP" }

    var body: some View {
        VStack(spacing: 4) {
            Text(verbatim: displayText)
                .font(.system(size: 30, weight: .bold, design: .rounded))
                .monospacedDigit()
                .lineLimit(1)
                .minimumScaleFactor(0.5)
                .foregroundStyle(text.isEmpty ? .secondary : .primary)
                .frame(maxWidth: .infinity)

            keypad
        }
        .navigationTitle("Gasto")
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    isChoosingCategory = true
                } label: {
                    Image(systemName: "arrow.right")
                }
                .accessibilityLabel("Siguiente")
                .disabled(amount == nil)
            }
        }
        .navigationDestination(isPresented: $isChoosingCategory) {
            if let amount {
                CategoryPickerView(amount: amount) {
                    text = ""
                    isChoosingCategory = false
                }
            }
        }
    }

    private var displayText: String {
        let symbol = "$"
        return text.isEmpty ? "\(symbol)0" : "\(symbol)\(text)"
    }

    private var keypad: some View {
        let rows: [[String]] = [["1", "2", "3"], ["4", "5", "6"], ["7", "8", "9"], [allowsDecimals ? "." : "", "0", "⌫"]]
        return VStack(spacing: 3) {
            ForEach(rows, id: \.self) { row in
                HStack(spacing: 3) {
                    ForEach(row, id: \.self) { key in
                        if key.isEmpty {
                            Color.clear.frame(maxWidth: .infinity, maxHeight: .infinity)
                        } else {
                            Button {
                                press(key)
                            } label: {
                                Text(verbatim: key)
                                    .font(.system(size: 18, weight: .semibold, design: .rounded))
                                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                            }
                            .buttonStyle(.plain)
                            .background(RoundedRectangle(cornerRadius: 8).fill(Color.white.opacity(0.12)))
                            .accessibilityLabel(key == "⌫" ? Text("Borrar") : Text(verbatim: key))
                        }
                    }
                }
            }
        }
    }

    private func press(_ key: String) {
        WKInterfaceDevice.current().play(.click)
        switch key {
        case "⌫":
            if !text.isEmpty { text.removeLast() }
        case ".":
            if !text.contains(".") { text = text.isEmpty ? "0." : text + "." }
        default:
            // Máximo 2 decimales y 7 cifras enteras.
            if let dot = text.firstIndex(of: ".") {
                guard text[text.index(after: dot)...].count < 2 else { return }
            } else {
                guard text.count < 7 else { return }
                if text == "0" { text = "" }
            }
            text.append(key)
        }
    }
}

/// Paso 2: la categoría. Al tocarla se anota.
struct CategoryPickerView: View {
    @EnvironmentObject private var connector: PhoneConnector
    let amount: Decimal
    var onDone: () -> Void

    @State private var isSending = false
    @State private var outcome: PhoneConnector.Outcome?

    var body: some View {
        Group {
            if let outcome {
                resultView(outcome)
            } else if isSending {
                ProgressView("Anotando…")
            } else {
                List(WatchCategory.all) { category in
                    Button {
                        Task { await send(category) }
                    } label: {
                        HStack(spacing: 8) {
                            Text(verbatim: category.emoji)
                            Text(category.label)
                        }
                    }
                }
            }
        }
        .navigationTitle("Categoría")
    }

    private func send(_ category: WatchCategory) async {
        isSending = true
        let result = await connector.sendExpense(amount: amount, category: category.rawValue, note: nil)
        isSending = false
        switch result {
        case .saved, .queued: WKInterfaceDevice.current().play(.success)
        case .failed: WKInterfaceDevice.current().play(.failure)
        }
        outcome = result
    }

    @ViewBuilder
    private func resultView(_ outcome: PhoneConnector.Outcome) -> some View {
        ScrollView {
            VStack(spacing: 10) {
                switch outcome {
                case .saved(let message):
                    Image(systemName: "checkmark.circle.fill")
                        .font(.system(size: 44))
                        .foregroundStyle(WatchBrand.primary)
                    Text(verbatim: message.isEmpty ? String(localized: "¡Anotado!") : message)
                        .multilineTextAlignment(.center)
                case .queued:
                    Image(systemName: "clock.badge.checkmark.fill")
                        .font(.system(size: 44))
                        .foregroundStyle(WatchBrand.primary)
                    Text("Se anotará cuando tu iPhone esté cerca.")
                        .multilineTextAlignment(.center)
                case .failed(let message):
                    Image(systemName: "exclamationmark.triangle.fill")
                        .font(.system(size: 40))
                        .foregroundStyle(.orange)
                    Text(verbatim: message.isEmpty ? String(localized: "No se pudo anotar.") : message)
                        .multilineTextAlignment(.center)
                }
                Button("Listo", action: onDone)
                    .buttonStyle(.borderedProminent)
            }
        }
    }
}
