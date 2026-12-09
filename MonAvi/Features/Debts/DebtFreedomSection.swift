import SwiftUI

/// «Tu fecha de libertad» (1.1.5) en Deudas: cuándo queda sin deudas,
/// cuándo termina cada una y qué pasa si paga algo más al mes.
struct DebtFreedomSection: View {
    let debts: [Debt]
    let strategy: DebtPayoffStrategy
    /// Lo extra elegido en el simulador (se recuerda en este iPhone).
    @AppStorage("monavi.debtExtraPayment") private var extraRaw = "0"

    private var extra: Decimal { Decimal(string: extraRaw) ?? 0 }

    private var extraBinding: Binding<Decimal> {
        Binding(
            get: { extra },
            set: { extraRaw = NSDecimalNumber(decimal: $0).stringValue }
        )
    }

    var body: some View {
        let items = DebtPayoffPlanner.items(from: debts)
        if !items.isEmpty {
            let comparison = DebtPayoffPlanner.compare(items, extra: extra, strategy: strategy)
            let plan = extra > 0 ? comparison.withExtra : comparison.base
            Section {
                headline(plan)

                ForEach(DebtPayoffPlanner.order(items, strategy: strategy), id: \.id) { item in
                    HStack {
                        Text(item.name)
                            .font(.subheadline)
                        Spacer(minLength: 8)
                        if let months = plan.monthsByDebt[item.id] {
                            Text(DebtPayoffPlanner.monthText(DebtPayoffPlanner.date(afterMonths: months)))
                                .font(.subheadline.weight(.semibold))
                        } else {
                            Text("No termina")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.red)
                        }
                    }
                }

                VStack(alignment: .leading, spacing: 10) {
                    Text("¿Y si pagas más cada mes?")
                        .font(.subheadline.weight(.semibold))
                    Picker("Pago extra", selection: extraBinding) {
                        Text("Nada").tag(Decimal(0))
                        ForEach(DebtPayoffPlanner.extraOptions, id: \.self) { amount in
                            Text(verbatim: "+\(amount.formatted(.appCurrency))").tag(amount)
                        }
                    }
                    .pickerStyle(.segmented)
                    if extra > 0 {
                        Text(simulatorText(comparison))
                            .font(.footnote.weight(.semibold))
                            .foregroundStyle(MonAviBrand.primary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
                .padding(.vertical, 4)
            } header: {
                Text("Tu fecha de libertad")
            } footer: {
                Text(footnote(items))
            }
        }
    }

    @ViewBuilder
    private func headline(_ plan: DebtPayoffPlanner.Result) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            if let months = plan.months {
                Text(L("🎉 Sin deudas en %@", DebtPayoffPlanner.monthText(DebtPayoffPlanner.date(afterMonths: months))))
                    .font(.title3.bold())
                Text(L("En %@, si sigues pagando así.", DebtPayoffPlanner.durationText(months)))
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            } else {
                Text("⚠️ Con lo que pagas hoy no terminas")
                    .font(.title3.bold())
                    .foregroundStyle(.red)
                Text("En alguna deuda el interés es más que el pago. Sube el pago de esa deuda o prueba pagar algo extra.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .padding(.vertical, 4)
    }

    private func simulatorText(_ comparison: DebtPayoffPlanner.Comparison) -> String {
        let money = extra.formatted(.appCurrency)
        let saved = comparison.interestSaved
        if let sooner = comparison.monthsSooner {
            if sooner > 0 {
                return saved > 0
                    ? L("Pagando %@ más al mes terminas %@ antes y te ahorras %@ de intereses.", money, DebtPayoffPlanner.durationText(sooner), saved.formatted(.appCurrency))
                    : L("Pagando %@ más al mes terminas %@ antes.", money, DebtPayoffPlanner.durationText(sooner))
            }
            return saved > 0
                ? L("Pagando %@ más al mes te ahorras %@ de intereses.", money, saved.formatted(.appCurrency))
                : L("Pagando %@ más al mes terminas en la misma fecha.", money)
        }
        if let months = comparison.withExtra.months {
            return L("Pagando %@ más al mes sí terminas: en %@.", money, DebtPayoffPlanner.durationText(months))
        }
        return L("Con %@ más al mes todavía no alcanza para cubrir los intereses.", money)
    }

    private func footnote(_ items: [DebtPayoffPlanner.Item]) -> String {
        var text = L("Con tus pagos mínimos y tus tasas de interés. Cuando terminas una deuda, lo que pagabas en ella pasa a la siguiente.")
        if items.contains(where: { $0.monthlyRate == 0 }) {
            text += L(" A alguna deuda le falta la tasa de interés: agrégala en Editar para que el cálculo sea exacto.")
        }
        return text
    }
}
