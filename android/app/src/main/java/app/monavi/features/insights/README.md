# Deudas, Ahorro, Análisis y Niveles (grupo D): port de iOS 1.1.5 (52)

Cuatro carpetas: `features/debts`, `features/savings`, `features/insights` y `features/levels`.
Este README cubre las cuatro. Cada pantalla tiene una parte con estado, que lee y escribe con
`data/repo` (nunca Supabase directo) y usa la lógica de `core/`, y un `...Content` sin estado que
usan las capturas (`GroupDScreenshotTest` → `android/screenshots-d/`, 38 PNG). Las reglas de los
ViewModel tienen pruebas en `GroupDLogicTest`.

## iOS → Kotlin

| iOS | Kotlin |
|---|---|
| Features/Debts/DebtsView.swift | debts/DebtsScreen.kt (`DebtsEntry`, `DebtsScreen`, `DebtsContent`, `DebtsUiState`) |
| Features/Debts/DebtsViewModel.swift | debts/DebtsViewModel.kt (`DebtsBackend` para pruebas) |
| Features/Debts/AddDebtView.swift | debts/AddDebtSheet.kt (`AddDebtSheet`, `AddDebtForm`, `AddDebtContent`) |
| Features/Debts/CreditCardFields.swift | debts/CreditCardFields.kt |
| Features/Debts/DebtFreedomSection.swift | debts/DebtFreedomSection.kt (usa `core` `DebtPayoffPlanner`) |
| Features/Debts/QuickDebtPaymentView.swift | debts/QuickDebtPaymentSheet.kt (`QuickDebtPaymentSheet`, `QuickDebtPaymentLogic`, `QuickDebtPaymentContent`) |
| Features/Savings/SavingsGoalsView.swift | savings/SavingsGoalsScreen.kt (`SavingsGoalsEntry`, `SavingsGoalsContent`, `ContributeToGoalContent`) |
| Features/Savings/SavingsGoalsViewModel.swift | savings/SavingsGoalsViewModel.kt (`SavingsGoalsBackend`; fiestas de meta cumplida y escalón del fondo) |
| Features/Savings/AddSavingsGoalView.swift | savings/AddSavingsGoalSheet.kt (`SavingsGoalDraft` = cuota, meses y aviso de lo realista) |
| Features/Savings/QuickSavingsContributionView.swift | savings/QuickSavingsContributionSheet.kt |
| Features/Savings/SavingsChallengesView.swift | savings/SavingsChallengesScreen.kt (`SavingsChallengesLogic`; estado en `core` `SavingsChallengeStore`) |
| Features/Insights/InsightsView.swift | insights/InsightsScreen.kt (`InsightsEntry`, `InsightsScreen`, `InsightsContent`, pila propia `InsightsRoute`) |
| Features/Insights/InsightsViewModel.swift | insights/InsightsViewModel.kt (`InsightsBackend`, `InsightsViewModel`, `VoiceQuestionAnswerer`) |
| Features/Insights/FinancialPlanView.swift (+ `FinancialPlanLoader`) | insights/FinancialPlanScreen.kt (`FinancialPlanEntry`, `FinancialPlanLoader`, `FinancialPlanContent`) |
| Features/Insights/FinancialHealthView.swift (+ `FinancialHealthLoader`) | insights/FinancialHealthScreen.kt, insights/FinancialHealthLoader.kt |
| Features/Insights/SpendingInsightsView.swift | insights/SpendingInsightsScreen.kt (`SpendingInsightsEntry`; dona con `Canvas`) |
| Features/Insights/SpendingInsightsViewModel.swift | insights/SpendingInsightsViewModel.kt (`SpendingInsightsMath`) |
| Core/AIConsentCenter.swift (presenta UI, por eso no está en core/) | insights/AIConsentCenter.kt (`AIConsentCenter`, `AIConsentHost`, `AIConsentSheet`) |
| Core/UI/Celebration.swift (`CelebrationCenter.shared`) | insights/GroupDCommon.kt (`CelebrationCenter`, `CelebrationCenterHost`; dibuja `ui/components` `CelebrationHost`) |
| Features/Levels/LevelsView.swift | levels/LevelsScreen.kt (`LevelsEntry`, `LevelsContent`) |
| Features/Levels/LevelsViewModel.swift | levels/LevelsViewModel.kt (`LevelsBackend`) |
| Features/Levels/HabitEngine.swift | ya estaba en `core/levels/HabitEngine.kt` (no se tocó) |
| `WidgetCenter`, `NotificationManager.scheduleCardPayments`, `ReviewPrompter` + StoreKit | insights/GroupDCommon.kt (`WidgetRefresher`, `GroupDHooks`) |
| `UserDefaults` / App Group para core | MonAviApp.kt → `DashboardStores.install` (features/dashboard; `MonAviStores.standard/shared` sobre el archivo "monavi") |

Las piezas de UIKit genéricas (barra de navegación, hoja, alerta, segmentado, menú) se toman
de `features/settings` (`SettingsPage`, `IosSheet`, `GlassTextButton`, `MenuPickerRow`...) y los
formularios de `features/onboarding` (`FormSection`, `CaptionText`). La única barra propia es
`GroupDSheetNavBar`: el título se recorta con "…" entre los botones, igual que una barra inline
de iOS, en vez de quedar debajo de un botón ancho como "Registrar pago".

## Pantallas de entrada (para el integrador y otros grupos)

| Composable | Se abre desde (en iOS) |
|---|---|
| `DebtsEntry(onBack)` | Ajustes → Deudas; Presupuesto recomendado (RecommendedBudgetView) |
| `QuickDebtPaymentSheet(onDismiss, accounts, preselectedDebtId, prefilledAmount, onPaid)` | Hoy (DashboardTabView, DayJournalView, QuickAddView, VoiceCaptureView) y Deudas |
| `SavingsGoalsEntry(onBack)` | Ajustes → Metas de ahorro; Hoy (DayJournalView); Puntos (PointsHubView); Cupones (HabitCouponsView); Niveles |
| `QuickSavingsContributionSheet(onDismiss)` | Hoy (DayJournalView) |
| `InsightsEntry(modifier)` / `InsightsScreen()` | pestaña Análisis (índice 3 de `MainScreen`, ya conectada) |
| `FinancialPlanEntry(onBack)`, `FinancialHealthEntry(onBack)`, `SpendingInsightsEntry(onBack)` | Análisis; Salud financiera y Gastos por categoría también desde Hoy (DayJournalView) |
| `LevelsEntry(onBack)` | ninguna pantalla de iOS 1.1.5 abre `LevelsView` (está sin enlazar); queda lista |
| `VoiceQuestionAnswerer().answer(pregunta)` | voz de Hoy (`VoiceListeningView`): devuelve `Answered(VoiceAnswer)` o `Failed(mensaje)` |
| `AIConsentHost()` + `AIConsentCenter.requestIfNeeded(userId)` | cualquier función con IA |

Ajustes, Hoy, Presupuestos, Puntos y Cupones ya abren estas pantallas (`DebtsEntry`,
`SavingsGoalsEntry`, `QuickSavingsContributionSheet`, `FinancialHealthEntry`, `SpendingInsightsEntry`).

**Destinos que este grupo necesita de otros: ninguno.** Las pantallas de iOS del grupo D solo
abren pantallas del mismo grupo. Por ejemplo, Niveles → Metas de ahorro y Metas → Retos de ahorro.

## Preferencias compartidas

SharedPreferences `"monavi"` (`MonAviStores.standard`), mismas claves que `UserDefaults` en iOS:
`debtPayoffStrategy`, `monavi.debtExtraPayment`, `monavi.payYourselfFirst` (true),
`monavi.roundUp.enabled` (false), `monavi.roundUp.goalId`, `monavi.roundUp.pending.<UUID>`,
`monavi.savingsChallenges.<UUID>`, además de las que ya usa core (`monavi.country`, cuenta
principal...). El permiso de IA se guarda en `user_consents` (propósito `ia`). En el teléfono solo
queda en memoria, igual que en iOS.

## Solo Apple (no portado o no-op)

- **Haptics** (`UINotificationFeedbackGenerator`): la fiesta usa `CelebrationFeedback` de
  `ui/components`, a través de `CelebrationCenter`.
- **Widgets** (`WidgetCenter.reloadAllTimelines`): `WidgetRefresher.refresh()` redibuja los widgets de Glance (`system/widgets`).
- **Notificaciones locales** del día de pago de tarjetas
  (`NotificationManager.scheduleCardPayments`): `GroupDHooks.scheduleCardPayments` lo asigna
  `ReminderSystem.install` (`system/reminders`).
- **Reseña** (StoreKit `requestReview`): `GroupDHooks.happyMoment` cuenta el momento con `core`
  `ReviewPrompter`. `GroupDHooks.requestReview` no hace nada hasta conectar Play In-App Review.
- **Live Activities, Siri / App Intents y Wallet**: omitidos. La pregunta por voz queda como
  `VoiceQuestionAnswerer`, sin atajo de Siri.
- **Swift Charts** (`SectorMark`): la dona de Gastos por categoría se dibuja con `Canvas`.

## Diferencias conocidas con iOS

- Al deslizar un análisis, el botón dice "Eliminar" (con papelera) y no "Descartar". El texto lo
  fija `ui/components/SwipeActionsRow`, que este grupo no edita. La acción es la misma (descartar).
- `AIConsentHost()` tiene que estar montado para que salga la hoja de permiso. Si no hay ninguno,
  `requestIfNeeded` devuelve `false` y la función dice que falta el permiso. `MainScreen` lo monta
  una vez para toda la app (voz de Hoy, Análisis); el de `InsightsScreen` no hace nada debajo de
  ese (`LocalAIConsentHostMounted`).
- `CelebrationCenter` es la única fuente de fiestas de la app (Hoy usa la misma). `MainScreen` la
  dibuja una vez con `AppOverlays`, como `RootView` en iOS; `CelebrationCenterHost` solo la dibuja
  si no hay un host más arriba (`LocalCelebrationHostMounted`: pantallas sueltas y capturas).
- La cuota de preguntas (`askQuota`) se carga pero no se muestra. iOS tampoco la muestra.
- En las capturas de Robolectric el emoji 🛟 (Emoji 14, fondo de emergencia) sale como un cuadro.
  Es la fuente del simulador. En teléfonos con Android 12L o superior se ve bien.
