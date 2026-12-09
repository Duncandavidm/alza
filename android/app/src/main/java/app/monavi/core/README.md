# `app.monavi.core`: lógica pura portada de iOS

Este paquete contiene la lógica de negocio de MonAvi iOS (`MonAvi/Core/**`, `MonAvi/Shared/**` y los helpers puros de `MonAvi/Features/**`), portada a Kotlin para que las dos plataformas calculen exactamente lo mismo.

Las reglas del paquete:

- **Sin `android.*`.** Nada de este paquete usa clases de Android.
- **Sin estado del dispositivo.** El reloj, la zona horaria y el almacenamiento llegan como parámetros:
  - `Instant now`
  - `MonAviCalendar(zone, firstWeekday)`
  - `KeyValueStore`
  
  Los valores por defecto son los mismos de iOS: `Date()`, `Calendar.current` y `UserDefaults.standard`, que aquí son `MonAviStores.standard`.
- **Textos al usuario en español, idénticos a iOS.** Pasan por `L(...)` (`Foundation.kt`), que sustituye `%@` y `%%` igual que `Shared/Localize.swift`.
- **Swift `Decimal` se convierte en `BigDecimal`.** Las divisiones usan `dividedBy` (38 dígitos, HALF_UP), nunca `/`. `NSDecimalRound .plain/.up/.down` corresponde a HALF_UP, CEILING y FLOOR. Los `NumberFormatter` redondean con HALF_EVEN.
- **Fechas con `MonAviCalendar`.** Es el gregoriano con zona y primer día de semana explícitos, y reproduce `Calendar.date(byAdding:)`, `startOfDay`, `dateInterval(of: .weekOfYear)` y demás.

Las pruebas están en `app/src/test/java/app/monavi/core/`: una clase JUnit4 por cada clase `XCTestCase`, con los mismos nombres de prueba, entradas y aserciones.

## iOS → Kotlin (código)

| iOS | Kotlin |
|---|---|
| `Shared/Localize.swift`, helpers de `String`/`Double`/`Decimal` de Foundation | `Foundation.kt` (`L`, `Dec`, `dividedBy`, `swiftRounded`, `foldingDiacritics`, `swiftCapitalized`…) |
| `Calendar` / `DateComponents` / `DateInterval` (Foundation) | `MonAviCalendar.kt`, `DateInterval.kt`, `SpanishDates.kt` |
| `UserDefaults` | `KeyValueStore.kt` (`KeyValueStore`, `InMemoryKeyValueStore`, `MonAviStores`) |
| `Shared/AppRegion.swift` | `AppCountry.kt` |
| Formatos de moneda (`Decimal.formatted(.currency)`) | `MoneyFormat.kt` |
| `Core/Config.swift` | `Config.kt` |
| `Core/Cashback.swift` | `Cashback.kt` |
| `Core/AIErrorMessage.swift`, `InsightsViewModel.friendlyAIError` | `AIErrorMessage.kt` |
| `Core/PasswordPolicy.swift`, `Features/Auth/EmailVerification.swift`, `Features/Auth/PasswordReset.swift`, `Core/PushTokenService.swift` (partes puras) | `AuthLogic.kt` |
| `Core/CSV.swift`, `Core/CSVTransactions.swift` | `CSV.kt` |
| `Core/UserCategoriesStore.swift` (presentación) | `CategoryDisplay.kt` |
| `Core/CreditCardMath.swift`, `Core/RecurringAmountParser.swift` | `CreditCardMath.kt` |
| `Core/CreditCards.swift` | `CreditCards.kt` |
| `Features/Dashboard/DayJournalViewModel.swift` (ánimo del día) | `DayJournal.kt` |
| `Core/FinancialSnapshot.swift` | `FinancialSnapshot.kt` |
| `Core/MoneyGuard.swift` | `MoneyGuard.kt` |
| `Core/NotificationRouter.swift` | `NotificationRouter.kt` |
| `Core/PartnerMerchantMatcher.swift` | `PartnerMerchantMatcher.kt` |
| `Core/PrimaryAccount.swift` | `PrimaryAccount.kt` |
| `Features/Settings/ProfileSettingsView.swift` (validaciones) | `ProfileLogic.kt` |
| `Core/ReviewPrompter.swift` (cuándo pedir la reseña) | `ReviewPrompter.kt` |
| `Core/BankAlerts/BankAlertParser.swift` | `bankalerts/BankAlertParser.kt` |
| `Core/BankAlerts/DetectedMovementStore.swift` | `bankalerts/DetectedMovementStore.kt` |
| `Features/Budgets/BudgetRecommender.swift` | `budgets/BudgetRecommender.kt`, `budgets/BudgetAdvisor.kt`, `budgets/BudgetBalancePlan.kt` |
| `Features/Budgets/BudgetPlanContext.swift` | `budgets/BudgetPlanContext.kt` |
| `Core/CategoryKeywordGuesser.swift` | `categories/CategoryKeywordGuesser.kt` |
| `Core/CategoryHistoryLearner.swift` | `categories/CategoryHistoryLearner.kt` |
| `Core/MerchantCategoryGuesser.swift` | `categories/MerchantCategoryGuesser.kt` |
| `Core/CategoryUsageService.swift` (orden por uso) | `categories/CategoryUsage.kt` |
| `Core/DebtPayoffPlanner.swift` | `debts/DebtPayoffPlanner.kt` |
| `Core/DGI/CufeParser.swift` | `dgi/CufeParser.kt` |
| `Core/DGI/DgiReceiptValidation.swift` | `dgi/DgiReceiptValidation.kt` |
| `Features/DgiReceipts/InvoiceFileReader.swift` (texto → QR/CUFE), `Shared/InvoiceScanRequest.swift` | `dgi/InvoiceFileReader.kt` |
| `Features/DgiReceipts/DgiInvoiceLookup.swift` (`DgiInvoiceLookupLogic`, respuesta, resultado) | `dgi/DgiInvoiceLookup.kt` |
| `Features/DgiReceipts/InvoiceMonthSummaryView.swift` (`InvoiceMonthSummaryText`) | `dgi/InvoiceMonthSummaryText.kt` |
| `Features/DgiReceipts/PurchasesView.swift` (`ProductPrices`, `PurchaseComparison`) | `dgi/PurchaseComparison.kt` |
| `Features/Insights/FinancialHealthView.swift` (entradas del puntaje) | `insights/FinancialHealthInputs.kt` |
| `Features/Levels/HabitEngine.swift` | `levels/HabitEngine.kt` |
| `Core/NotificationManager.swift` (reglas, fechas, ids; sin programar avisos) | `notifications/NotificationManager.kt` |
| `Features/Onboarding/OnboardingViewModel.swift`, `OnboardingDrafts.swift` (cálculos) | `onboarding/OnboardingForm.kt` |
| `Core/FinancialPlan.swift`, `Features/Insights/FinancialPlanView.swift` | `plan/FinancialPlan.kt` |
| `Core/RecurringDetector.swift` | `recurring/RecurringDetector.kt` |
| `Core/Supabase/BrandCampaignsRepository.swift` (`current`) | `rewards/BrandCampaigns.kt` (el repositorio delega aquí) |
| `Features/Rewards/HabitCouponsView.swift` (`HabitCouponsMath`, decodificado tolerante) | `rewards/HabitCouponsMath.kt` (`RewardsRepository` delega aquí) |
| `Features/Rewards/MoneyRainView.swift` (`makePieces`, `isBill`) | `rewards/MoneyRain.kt` |
| `Features/Rewards/PartnerMerchantRow.swift` (`PartnerMerchantSummary`) | `rewards/PartnerMerchantSummary.kt` |
| `Core/EmergencyFund.swift` | `savings/EmergencyFund.kt` |
| `Core/GoalPlanner.swift` | `savings/GoalPlanner.kt` |
| `Core/SavingsAutomation.swift` | `savings/SavingsAutomation.kt` |
| `Core/SavingsChallenges.swift` | `savings/SavingsChallenges.kt` |
| `Features/Summary/SummaryCalculator.swift` (+ teclado de montos) | `summary/SummaryCalculator.kt` |
| `Core/SimpleVoiceParser.swift` | `voice/SimpleVoiceParser.kt` |
| `Core/VoiceQuestionDetector.swift` | `voice/VoiceQuestionDetector.kt` |

Una parte de la lógica pura de iOS ya estaba portada en la capa de datos (`data/model`) y se reutiliza sin moverla para no romper a quienes la importan. Las pruebas de core la cubren:

| iOS | Kotlin |
|---|---|
| `Features/Rewards/RewardModels.swift` (`RewardsMath`, `RewardItem`, `RewardRedemption`, `RewardCurrency`) | `data/model/RewardModels.kt` |
| `Features/Rewards/BenefitModels.swift` (`BenefitsMath`, `BenefitsResponse`) | `data/model/BenefitModels.kt` |
| `Core/Models/BrandCampaign.swift` (`BrandCampaignText`, decodificado) | `data/model/BrandCampaign.kt` |
| `Core/Models/PartnerMerchant.swift` | `data/model/PartnerMerchant.kt` |
| `Core/Models/Budget.swift` (`BudgetPeriod`, `BudgetProgress`) | `data/model/Budget.kt` |
| `Core/Models/SavingsGoal.swift` | `data/model/SavingsGoal.kt` |
| `Core/AccountTransfers.swift` (`SavingsAvailability`, ajustes de saldo) | `data/model/AccountTransfers.kt` |
| `Core/Models/RecurringTransaction.swift` | `data/model/RecurringTransaction.kt` |
| `Core/Supabase/CardPointsRepository.swift` (`PointsBalance`) | `data/model/PointsBalance.kt` |
| `Core/Supabase/ReferralRepository.swift` (`ReferralRewardCents`) | `data/model/Referral.kt` |

## iOS → Kotlin (pruebas)

Los 40 archivos de `MonAviTests` tienen 357 pruebas. Las 357 están portadas, con los mismos nombres; se comprobó comparando las dos listas.

Cuando un archivo Swift contiene dos `XCTestCase`, el archivo Kotlin también contiene dos clases. Pasa en:

- `InvoiceFileReaderTests`, que también tiene `InvoiceScanRequestTests`.
- `InvoiceMonthSummaryTests`, que también tiene `PurchaseComparisonTests`.

| Swift | Kotlin | Pruebas |
|---|---|---|
| AIErrorTests | AIErrorTests | 8 |
| AccountBalanceAdjustmentTests | AccountBalanceAdjustmentTests | 2 |
| BankAlertParserTests | BankAlertParserTests | 7 |
| BenefitsTests | BenefitsTests | 10 |
| BranchesAndCelebrationTests | BranchesAndCelebrationTests | 4 |
| BrandCampaignTests | BrandCampaignTests | 15 |
| BudgetRecommenderTests | BudgetRecommenderTests | 12 |
| BudgetTests | BudgetTests | 4 |
| CSVTests | CSVTests | 5 |
| CashbackTests | CashbackTests | 1 |
| CategoryKeywordGuesserTests | CategoryKeywordGuesserTests | 15 |
| CreditCardMathTests | CreditCardMathTests | 3 |
| CufeParserTests | CufeParserTests | 9 |
| DayJournalMoodTests | DayJournalMoodTests | 6 |
| DebtPayoffPlannerTests | DebtPayoffPlannerTests | 8 |
| DgiInvoiceLookupTests | DgiInvoiceLookupTests | 18 |
| DgiReceiptValidationTests | DgiReceiptValidationTests | 9 |
| EmailVerificationTests | EmailVerificationTests | 8 |
| EmergencyFundLadderTests | EmergencyFundLadderTests | 6 |
| FinancialPlanTests | FinancialPlanTests | 9 |
| FinancialSnapshotTests | FinancialSnapshotTests | 28 |
| GoalPlannerTests | GoalPlannerTests | 10 |
| HabitCouponsTests | HabitCouponsTests | 4 |
| HabitEngineTests | HabitEngineTests | 12 |
| InvoiceFileReaderTests (+ InvoiceScanRequestTests) | InvoiceFileReaderTests (+ InvoiceScanRequestTests) | 6 |
| InvoiceMonthSummaryTests (+ PurchaseComparisonTests) | InvoiceMonthSummaryTests (+ PurchaseComparisonTests) | 6 |
| MoneyGuardTests | MoneyGuardTests | 9 |
| NotificationManagerTests | NotificationManagerTests | 11 |
| NotificationRouterTests | NotificationRouterTests | 4 |
| PasswordResetTests | PasswordResetTests | 6 |
| PushAndProfileTests | PushAndProfileTests | 8 |
| RecurringFrequencyTests | RecurringFrequencyTests | 13 |
| RewardsTests | RewardsTests | 32 |
| SavingsAutomationTests | SavingsAutomationTests | 4 |
| SavingsAvailabilityTests | SavingsAvailabilityTests | 4 |
| SavingsChallengesTests | SavingsChallengesTests | 6 |
| SavingsGoalTests | SavingsGoalTests | 6 |
| SimpleVoiceParserTests | SimpleVoiceParserTests | 16 |
| SummaryCalculatorTests | SummaryCalculatorTests | 8 |
| VoiceQuestionDetectorTests | VoiceQuestionDetectorTests | 5 |

### Pruebas omitidas

No se omitió ninguna. Las pocas que en iOS dependen de tipos de Apple se portaron con el equivalente de Kotlin, sin cambiar entradas ni resultados esperados:

| En iOS | En Kotlin |
|---|---|
| `URL` y `URLComponents` | `String` y `java.net.URI` |
| `JSONDecoder` | `MonAviJson` |
| `Calendar(identifier: .gregorian)` en America/Panama | `MonAviCalendar(PANAMA)` |
| Patrones de casos como `if case .bill = $0.kind` | `is` |

### Partes de iOS que no se portaron (solo Apple o con efectos)

No tienen pruebas en `MonAviTests`:

- Programar o borrar avisos con `UNUserNotificationCenter`. En `NotificationManager` solo se portaron las reglas: topes, fechas, ids, presentación en primer plano e ids obsoletos. La programación real vive en `system/reminders` (ver su README).
- Leer PDF e imágenes con PDFKit/Vision en `InvoiceFileReader`. Solo se portó la parte que, a partir del texto, encuentra el QR o el CUFE.
- `AppStore.requestReview` y la espera de 2 s de `ReviewPrompter`. Solo se portó cuándo pedir la reseña.
- Las llamadas de red de los ViewModels: `OnboardingViewModel.finish()`, `DgiInvoiceLookupService.lookup` y `CategoryUsageService` con su lectura de movimientos. Esas llamadas viven en `data/repo`.
- Las vistas SwiftUI: de `MoneyRainView`, por ejemplo, solo se portó la mezcla de piezas.

## Decisiones donde iOS es ambiguo

- **Orden de los diccionarios.** En Swift, `Dictionary` no tiene orden. Donde iOS agrupa con un diccionario y después ordena, Kotlin agrupa en orden de inserción (`groupBy`, `LinkedHashMap`). Después ordena de forma estable, así que los empates conservan el orden de entrada. Aplica a `RecurringDetector`, `SummaryCalculator`, `PurchaseComparison.group` y `MerchantCategoryGuesser`; en este último el orden de las categorías es fijo.
- **Comparación de textos.** Swift compara `String` por escalares Unicode canónicos y Kotlin por UTF-16 (`compareTo`). Solo cambia el desempate en textos con caracteres fuera del BMP o sin normalizar. `localizedCaseInsensitiveCompare` se emula en `Foundation.kt`.
- **Regex.** `BankAlertParser` usa `Pattern.UNICODE_CHARACTER_CLASS` para que `\b`, `\s` y `(?i)` se comporten como en ICU.
- **`String(format: "%.1f/%.2f")`.** C redondea el valor binario exacto y Java usa HALF_UP sobre el decimal. Kotlin usa `BigDecimal(double).setScale(n, HALF_EVEN)` en `HabitCouponsMath.number` y `BrandCampaignText.number`.
- **`NumberFormatter` con un `Double`.** Se toma la representación decimal más corta del double y se redondea con HALF_EVEN: `InvoiceMonthSummaryText.money`.
- **`(x * 100).rounded()`.** Se redondea al más cercano y los empates se alejan de cero, sobre el valor binario exacto: `DgiInvoiceLookupLogic.decimal(fromDollars:)`.
- **`swiftCapitalized`.** Cualquier carácter que no sea letra ni número inicia una palabra ("jean-luc" → "Jean-Luc").
- **IDs UUID.** Se guardan como `String`. Las claves de `UserDefaults` construidas con IDs van en mayúsculas, como `uuidString`. Las comparaciones de UUID ignoran mayúsculas: `staleIdentifiers` y `PartnerMerchantSummary.group`.
- **`DateInterval.contains`.** Incluye los dos extremos, como Foundation.
- **ISO 8601.** `DgiInvoiceLookupLogic.date(fromISO:)` exige segundos y zona, como `.withInternetDateTime`, con o sin fracción de segundo.
- **Igualdad de `Decimal`.** En Swift compara valores (0 == 0.00). `DgiLookupOutcome.Manual` compara su monto con `compareTo` y las pruebas usan `assertDec`.
- **Datos solo del dispositivo.** `DetectedMovement` y `SavingsChallengeState` se guardan como JSON propio de Android en el `KeyValueStore`. No se comparten con iOS.
- **`URLError`.** `UnknownHost`, `Connect` y `SocketTimeout` se traducen como `NoConnection` en `AIErrorMessage`.
- **`MoneyRain.makePieces`.** Recibe un `Random` inyectable. iOS usa el generador del sistema.
- **Búsqueda de Apple Maps en `RewardsMath.directionsURL`.** Ya estaba en `data/model`: codifica la consulta con `URLEncoder` y cambia `+` por `%20`. La URL es equivalente, pero puede codificar algunos signos, como `,`, que `URLComponents` deja tal cual.

## Cambios en `data/`

No se agregó ningún campo serializado.

- `BudgetPeriod.currentRange(containing, calendar: MonAviCalendar)`: sobrecarga con calendario explícito.
- `RecurringTransaction.isDueToday(calendar: MonAviCalendar, today)`: sobrecarga con calendario explícito.
- `BrandCampaign.id` ahora tiene un valor por defecto (un UUID en mayúsculas), como el `init(id: UUID = UUID(), ...)` de iOS.
- `BrandCampaignText.number` redondea como `String(format: "%.2f")` de C.
- `RewardsMath.leadingNumber` reproduce Swift: toma el prefijo que cumple `isNumber` y solo acepta dígitos ASCII, como `Int(...)`.
- Ahora delegan en core:
  - `BrandCampaignsRepository.current` → `rewards/BrandCampaigns.current`
  - `RewardsRepository.fetchHabitCoupons` → `HabitCouponsMath.decodeResponse`
  - `data/repo/AIErrorMessage` → `core/AIErrorMessage`
