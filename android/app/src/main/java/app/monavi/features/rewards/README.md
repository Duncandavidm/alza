# Group E: Rewards, Cashback/Points and DGI invoices

This folder holds the Android port of `MonAvi/Features/Rewards`, `MonAvi/Features/Points` and `MonAvi/Features/DgiReceipts`. The code lives in two packages:

- `app.monavi.features.rewards`: rewards, cashback and coupons.
- `app.monavi.features.dgi`: "Facturas que suman".

Screens read data through the repositories and backends in `core`/`data`. They never call Supabase directly. Pure logic (texts, filters, lookup, CUFE parsing, summaries) was already ported to `core` with its tests. These screens consume it.

## iOS → Kotlin map

### Rewards (`features/rewards`)

| iOS | Kotlin |
| --- | --- |
| `RewardsView.swift` | `RewardsScreen.kt` (`RewardsScreen`, `RewardsContent`, merchant and benefit tabs, branch chooser) |
| `RewardsViewModel.swift` | `RewardsViewModel.kt` (`RewardsModel`, `RewardsBackend`) |
| `RewardsRepository.swift`, `RewardModels.swift`, `BenefitModels.swift` | `core`/`data` (models and repositories from the earlier waves) |
| `RewardComponents.swift`, `RewardItemCard.swift`, `BenefitCard.swift`, `PartnerMerchantRow.swift` | `RewardCards.kt`, `RewardsUi.kt`, `RewardBindings.kt`, `RemoteImages.kt` |
| `RedemptionCodeView.swift` | `RedemptionCodeScreen.kt` (`RedemptionCodeSheet`, `RedemptionCodeContent`, `DeliveredCard`, on-screen ZXing QR) |
| `MoneyRainView.swift` | `ui/components/MoneyRainView.kt` (already existed), used from `RedemptionCodeScreen.kt` |
| `MyRedemptionsView.swift` | `MyRedemptionsScreen.kt` |
| `HabitCouponsView.swift` | `HabitCouponsScreen.kt` |
| `RewardsForYouCard.swift` | `HoyCards.kt` (`RewardsForYouCard`, `WelcomeMissionCard`) |
| `WalletPass.swift` | No equivalent. The QR shown on screen replaces it (see gaps). |

### Points / Cashback (`features/rewards`)

| iOS | Kotlin |
| --- | --- |
| `PointsHubView.swift` | `PointsHubScreen.kt` ("Cashback y cupones") |
| `PointsViewModel.swift` | `PointsHubScreen.kt` (state and load) + `RewardsViewModel.kt` |
| `BrandCampaignViews.swift` | `BrandCampaigns.kt` |
| `WalletAutomationGuideView.swift` | Omitted (iOS Shortcuts + Wallet) |
| `LinkedCardsView.swift`, `PartnerOffersView.swift` | Omitted: iOS never presents them (dead code, per the comment in `PointsHubView.swift`) |

### DgiReceipts (`features/dgi`)

| iOS | Kotlin |
| --- | --- |
| `DgiReceiptsViewModel.swift` | `DgiReceiptsViewModel.kt` (`DgiReceiptsModel`, `DgiBackend`, `ScanDraft`, validation and saving) |
| `DgiInvoiceLookup.swift` | `core` (lookup and CUFE) + `DgiReceiptsViewModel.kt` |
| `DgiConsentView.swift` | `DgiScreens.kt` (`DgiConsentSheet`, `DgiConsentContent`) |
| `DgiReceiptsListView.swift` | `DgiScreens.kt` (`DgiReceiptsListScreen`, `DgiReceiptsListContent`) |
| `ScanInvoiceView.swift` | `DgiScreens.kt` (`ScanInvoiceSheet`, `ScanInvoiceScreen`, `ScanInvoiceContent`) |
| `ScanReviewView.swift` | `DgiScreens.kt` (`ScanReviewSheet`, `ScanReviewContent`) |
| `InvoiceScanLauncher.swift` | `DgiScreens.kt` (`DgiScanEntry`) + `DgiEntries.kt` |
| `DgiQRScanning.swift` | `DgiQrScanning.kt` (`QrScanner` interface, `MlKitQrScanner` with CameraX + ML Kit, `LocalQrScanner` for fakes, runtime camera permission) |
| `InvoiceFileReader.swift` | `DgiQrScanning.kt` (photo and PDF via `PdfRenderer` + ML Kit barcode/OCR) |
| `InvoiceMonthSummaryView.swift` | `InvoiceMonthSummaryScreen.kt` (screen, `InvoiceShareCard`, 1080x1350 PNG export) |
| `PurchasesView.swift` | `PurchasesScreen.kt` (`PurchasesScreen`, `ProductPricesDetail`) |

## Entry points (for other groups and the integrator)

`features/rewards/RewardsEntries.kt`:

- `RewardsEntry(onBack)`: "Dónde canjear" (Comercios tab).
- `BenefitsEntry(onBack)`: "Descuentos para ti".
- `CashbackEntry(onBack, destinations)` / `PointsEntry(...)` (alias): "Cashback y cupones".
- `MyRedemptionsEntry(onBack)`: "Mis cupones y canjes".
- `HabitCouponsEntry(onBack, destinations)`: "Cupones por hábitos".
- `BrandCampaignsEntry(campaigns, onBack)`: "Ofertas de marcas".
- `RedemptionCodeEntry(redemption, onDismiss, celebrate)`: "Tu canje" as a sheet (for example, from a gift notification).
- Today cards: `RewardsForYouCard(...)` and `WelcomeMissionCard(...)` in `HoyCards.kt`.

`features/dgi/DgiEntries.kt` and `DgiScreens.kt`:

- `DgiReceiptsEntry(onBack, destinations)`: "Facturas que suman".
- `DgiScanEntry(payload?, linkTo?, onFinished, destinations)`: scan from anywhere. It asks for DGI consent first. `payload` is for a shared QR, PDF or photo.
- `DgiLinkInvoiceEntry(transaction, onFinished, destinations)`: "¿Te dieron factura?" after logging an expense.
- `InvoiceMonthSummaryEntry(onBack)`, `PurchasesEntry(onBack)`.

## Destinations from other groups (wired)

- `RewardsDestinations.savingsGoals`: "Metas de ahorro" → `SavingsGoalsEntry` (group D).
- `DgiDestinations.addIncome`: the income form from group B (AddTransactionView in income mode) → `QuickAddEntry(initialMovementType = INGRESO)`.
- `DgiConsentEntry(onAccepted, onDismiss)`: the consent sheet on its own (Hoy shows it before the first scan).
- Reused imports: `EmailVerificationSheet` (auth) for email gating, `MarketStudyConsentScreen` (settings) for cashback consent, `MenuPickerRow` and `PlayStore.APP_URL` (settings).

## Gaps compared with iOS (Apple-only or deferred)

- **Apple Wallet** (`WalletPass.swift`): there is no pass. "Tu canje" shows the code as an on-screen ZXing QR.
- **WalletAutomationGuideView** (iOS Shortcuts for automatic Wallet payments): omitted. Android has no equivalent.
- **LinkedCardsView / PartnerOffersView**: not ported because iOS does not present them.
- **ReviewPrompter** (first cashback, welcome mission, first invoice): `TODO` until the app has reviews (stage 3).
- **Scan reminder notification**: cancelling the local reminder when an invoice is linked is a `TODO` (stage 3, local notifications).
- **Widgets**: iOS reloads WidgetKit after saving. Android has no widgets yet, so nothing happens there.
- **Trial end date**: the trial banner uses `TrialUnlockText.bannerDetail(null)` because the app state does not expose the end date.
- **Pull to refresh**: Material `PullToRefreshBox` instead of the iOS `refreshable` control.
- **Branch chooser**: the SwiftUI `Menu`/`confirmationDialog` becomes a bottom action sheet.
- **"Descárgala en el App Store"** becomes "Descárgala en Google Play". The shared text uses the Play Store URL.
- **Share image**: drawn with `Canvas` (`InvoiceShareImage`) instead of `ImageRenderer`. The on-screen card grows if the headline needs 3 lines (iOS fixes it at 330 pt).
- **Receiving a QR/PDF shared from another app**: `MainActivity` accepts `ACTION_SEND` / `ACTION_VIEW` with a PDF or photo (the iOS document types) and monavi://scan; it reads the QR with `MlKitQrScanner.payloadFromFile` and `MainScreen` opens `DgiScanEntry(payload = …)` (or the "No encontramos la factura" alert).
- **Today cards**: iOS 1.1.5 does not place `RewardsForYouCard` or `BrandCampaignsTodayRow` in Hoy, and Hoy uses its own port of `WelcomeMissionCard` (features/dashboard). The ones in `HoyCards.kt` / `BrandCampaigns.kt` stay unused.
- **Swipe to delete**: DGI uses the shared `SwipeToDeleteRow` from features/settings, which only paints the red background while swiping (so it does not show at the rounded corners of the section).

## Tests

- Unit tests: `test/.../features/rewards/RewardsModelTest.kt` and `test/.../features/dgi/DgiReceiptsModelTest.kt`, with fake backends (`RewardsFixtures.kt`, `DgiFixtures.kt`).
- Screenshots: `GroupEScreenshotTest.kt` takes 35 Roborazzi captures at 393x852 dp (light and dark) and writes them to `android/screenshots-e/`.

```
./gradlew :app:recordRoborazziDebug --tests 'app.monavi.features.rewards.GroupEScreenshotTest'
```
