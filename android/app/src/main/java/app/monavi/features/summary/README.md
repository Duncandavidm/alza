# Grupo C: Resumen, Presupuestos, Recurrentes y Cuentas por pagar

This is the Android port of these iOS features: `MonAvi/Features/Summary`, `Budgets`, `Recurring` and `Bills`.

- The **Resumen** tab (`ui/main/MainScreen.kt`, index 1) now shows `SummaryEntry()`.
- The **Presupuestos** tab (index 2) now shows `BudgetsEntry()`.
- The old `ui/summary` and `ui/budgets` screens were removed.

Screens use the repositories in `data/repo` through small `*Backend` interfaces. Each interface has a `Supabase` default, and tests pass in fakes. The logic comes from `core/` (SummaryCalculator, BudgetAdvisor, BudgetRecommender, BudgetBalancePlan, BudgetPlanContext, RecurringDetector). `core/` was not edited.

## iOS → Kotlin

| iOS | Android |
|---|---|
| Summary/SummaryView.swift | features/summary/SummaryScreen.kt (hero card, period navigator, filters, category list, day list, FAB) |
| Summary/SummaryView.swift (Swift Charts) | features/summary/SummaryCharts.kt (Compose Canvas donut and bar chart, touch selection, average line) |
| Summary/SummaryViewModel.swift | features/summary/SummaryViewModel.kt (`SummaryViewModel`, plus `SummaryLogic` for headline, ticks and day groups) |
| Summary/SummaryCalculator.swift | core/summary/SummaryCalculator.kt (already ported) |
| Summary/CategoryIcon.swift | ui/components `CategoryIcon` (already ported) |
| Budgets/BudgetsView.swift | features/budgets/BudgetsScreen.kt |
| Budgets/BudgetsViewModel.swift | features/budgets/BudgetsViewModel.kt (`BudgetsViewModel`, `BudgetsLogic`) |
| Budgets/AddBudgetView.swift | features/budgets/AddBudgetSheet.kt |
| Budgets/BudgetAdviceCard.swift | features/budgets/AddBudgetSheet.kt (`BudgetAdviceCard`) |
| Budgets/BudgetDetailSheet.swift | features/budgets/BudgetDetailSheet.kt |
| Budgets/RecommendedBudgetView.swift | features/budgets/RecommendedBudgetSheet.kt (`RecommendedBudgetState` holds the edit logic) |
| Budgets/BudgetPlanContext.swift, BudgetRecommender.swift | core/budgets/* (already ported) |
| Budgets/BudgetProgressChip.swift | ui/components/BudgetBars.kt `BudgetProgressChip` (already ported) |
| Recurring/RecurringTransactionsView.swift | features/recurring/RecurringScreen.kt |
| Recurring/AddRecurringTransactionView.swift | features/recurring/RecurringScreen.kt (`AddRecurringForm`) |
| Recurring/RecurringTransactionsViewModel.swift | features/recurring/RecurringViewModel.kt (`RecurringViewModel`) |
| Recurring/RecurringSuggestionsModel.swift | features/recurring/RecurringViewModel.kt (`RecurringSuggestionsModel`) |
| Bills/BillsView.swift | features/bills/BillsScreen.kt |
| Bills/AddBillView.swift | features/bills/BillsScreen.kt (`AddBillForm`) |
| Bills/PaymentAdviceView.swift | features/bills/BillsScreen.kt (`PaymentAdviceEntry`, `PaymentAdviceContent`) |
| Bills/BillsViewModel.swift | features/bills/BillsViewModel.kt |
| (shared helpers) | features/budgets/GroupCUi.kt (large-title list page, sheet header, date row, dialogs, `WidgetRefresher`, `GroupCReminders`, prefs store) |

Tests:
- `test/.../features/summary/GroupCLogicTest.kt`: view-model and logic unit tests.
- `SummaryScreenshotTest.kt` and `test/.../features/budgets/GroupCScreenshotTest.kt`: Roborazzi screenshots, saved to `android/screenshots-c/`.
- `GroupCFixtures.kt`: shared fake data.

## Entry composables for other groups

| Entry | Opened from (iOS) |
|---|---|
| `SummaryEntry(destinations)` | Resumen tab |
| `BudgetsEntry(destinations)` | Presupuestos tab |
| `BudgetDetailEntry(progress, progresses, onDismiss, onChanged)` | Hoy (DayJournalView budget chips) |
| `RecurringEntry(onBack)` | Ajustes → Recurrentes, and the recommended-budget plan |
| `BillsEntry(onBack)` ("Cuentas por pagar") | Ajustes, Hoy (DayJournalView) |
| `PaymentAdviceEntry(advice, items, userId, onDismiss)` | QuickAdd / AddTransaction, after an income |

Also public:
- `RecurringViewModel`, including `dueToday` and `confirmPayment` for the Hoy reminder card.
- `RecurringSuggestionsModel`, for the "¿Es un pago fijo?" suggestions in Hoy and QuickAdd.
- `BudgetsViewModel.celebrateLastMonthIfWithinBudget(...)`. It returns a `CelebrationEvent` for Hoy to show.
- `DeltaBadge` and `FilterChip` from the Resumen screen.

## Destinations from other groups (wired)

| Hook | What it needs | Owner |
|---|---|---|
| `SummaryDestinations.quickAdd(existing, onDismiss)` | the quick-add and edit-movement sheet: `QuickAddEntry` | B (Hoy / movements) |
| `BudgetsDestinations.debts(onBack)` | the Deudas screen, opened from the recommended-budget plan: `DebtsEntry` | D |
| `BudgetsDestinations.recurring(onBack)` | already wired to `RecurringEntry` | C |

Ajustes (F) and Hoy (B) open `RecurringEntry`, `BillsEntry`, `BudgetDetailEntry`/`BudgetDetailByIdEntry`, `AddBudgetEntry` and `PaymentAdviceEntry`. No insights destination is needed: the iOS Summary and Budgets screens don't open Análisis.

## Apple-only features and how they map

- **WidgetKit reloads** become `WidgetRefresher.refresh(progresses)` in GroupCUi.kt, which publishes the Glance budgets widget snapshot (`system/widgets`).
- **Local notifications** go through the no-op `GroupCReminders` interface, which stage 3 implements. It covers bill reminders, recurring reminders and dismissing a recurring reminder after a payment is confirmed.
- **Haptics and celebrations**: the "¡Mes cumplido!" event is returned as a `CelebrationEvent`, and the host shows it with CelebrationOverlay / CelebrationFeedback.
- **ReviewPrompter** is omitted. iOS calls `ReviewPrompter.happyMoment(.budgetMonth)`, a StoreKit review request, when the month celebration fires. The Play In-App Review API would be its stage-3 replacement.
- Live Activities, Siri and Wallet are not used by these screens.

## Other gaps vs iOS

- **SurplusAdviceService** (the "you have money left over" notification after the last bill is paid) is not in `core/`. `BillsViewModel.markPaid` has a TODO and does nothing at that point.
- **Bill due dates** are stored as UTC midnight and formatted in the device zone. This deliberately copies the iOS display, which shows the previous day in negative-offset zones such as Panamá.
- **"Movimiento de factura bloqueado" alert**: iOS shows it when you edit a transaction tied to a card statement. It is omitted here. The edit sheet belongs to group B and should own that check.
- **Dismissed recurring suggestions** use the iOS key (`monavi.recurringSuggestions.dismissed.<USERID>`) in the shared `monavi` prefs. They are stored as a JSON string, because SharedPreferences has no string arrays. iOS cannot read this format, which doesn't matter because the stores are separate.
- **Date pickers** use Material's `DatePickerDialog`, styled with the design tokens, in place of the iOS compact or graphical picker.
- **Charts** are drawn with Canvas, not Swift Charts:
  - selection, the average rule and the axis ticks match;
  - there are no VoiceOver audio graphs;
  - the chart change animations are simpler.
- **🛟 emoji in screenshots**: it appears as an empty box in `budget_recommended_tight.png`, because Robolectric's emoji font predates Unicode 14. Real Android 12L+ devices render it.
- **Pull-to-refresh** is on Resumen, Presupuestos and Cuentas por pagar. Recurrentes has none, which matches iOS.
