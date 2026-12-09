# MonAvi Android: sistema de diseño (port de iOS)

Port 1:1 del diseño de la app iOS (`MonAvi/`, versión 1.1.5 (52)). La regla es **no cambiar el
diseño**: colores, tamaños, radios, textos en español y tiempos de animación salen del código
SwiftUI. Cuando algo no tiene equivalente exacto en Android, la decisión está anotada en el KDoc
del archivo y resumida aquí.

Uso: envolver la UI en `MonAviTheme { ... }` y leer tokens con `MonAviTheme.colors` /
`MonAviTheme.type`. Ningún componente de `ui/components/` depende de `data/**`: reciben valores
ya formateados (`String`) y callbacks.

## Tema (`ui/theme/`)

| iOS | Compose | Notas |
|---|---|---|
| `Brand.primary` / `primaryDark` / `darkSurface` / `onDarkSurface` / `alert` / `accentOnDark` / `alertOnDark` / `border` | `MonAviBrand.*` | Mismos hex (#00A585, #027A64, #0E1614, #F2F5F4, #B5453A, #5FE3C4, #FF9A8B, #E4E9E7). |
| `Brand.headerGradient` | `MonAviBrand.headerGradient` | primaryDark → darkSurface, topLeading → bottomTrailing. |
| `BudgetColorPalette` | `BudgetColorPalette.color(storedHex, index)`, `.swatches` | Misma paleta y regla de fallback por índice. |
| `Color(hex:)` / `.hexString` | `colorFromHex(hex)`, `Color.hexString()` | |
| `Color(.systemBackground)`, `.secondaryLabel`, `.systemFill`, `.systemGreen`… | `MonAviTheme.colors.systemBackground`, `.secondaryLabel`, `.systemFill`, `.systemGreen`… | Valores exactos de UIKit en claro y oscuro (`MonAviColors`). |
| `.regularMaterial`, `.ultraThinMaterial` | `colors.regularMaterial`, `colors.ultraThinMaterial` | Tinte translúcido: Android no difumina lo de atrás. |
| `.font(.largeTitle)` … `.caption2` | `MonAviTheme.type.largeTitle` … `.caption2` | Tamaños, interlineado y tracking de Dynamic Type (tamaño por defecto). |
| `.fontDesign(.rounded)` | `TextStyle.rounded()` | Ver fuentes abajo. |
| `.monospaced()` / `.monospacedDigit()` | `TextStyle.monospaced()` / `.monospacedDigit()` | |
| `.font(.system(size:weight:design:))` | `systemFont(size, weight, rounded, monospaced)` | |
| `RoundedRectangle(cornerRadius:, style: .continuous)` | `ContinuousRoundedShape(radius)` | Esquina "squircle" (suavizado 0.6), igual que iOS. |
| radios usados en la app (4…28) | `MonAviRadius.*`, `MonAviShapes.*` (`capsule`, `card`, `xxl`, `heroCard`…) | |
| espaciados / 44 pt mínimos / alto de campo 50 | `MonAviSpacing`, `MonAviDimens` | 1 pt iOS = 1 dp. |
| `.spring(response:dampingFraction:)`, `.interpolatingSpring`, `.snappy`, `.easeInOut` | `IosMotion.spring(...)`, `.interpolatingSpring(...)`, `.snappy(...)`, `.easeInOut(...)` | Conversión matemática exacta (rigidez = (2π/response)²). |
| `@Environment(\.accessibilityReduceMotion)` | `rememberReduceMotion()` | Lee "Quitar animaciones" de Android. |
| `Brand` (compat. pantallas viejas) | `Brand.background/card/secondaryText/border/mint` | Solo para que las pantallas existentes compilen. |

### Decisiones

- **Fuentes.** SF Pro → fuente del sistema (Roboto). SF Pro Rounded → **Nunito** incluida en
  `res/font/` (6 pesos estáticos, licencia OFL en `assets/licenses/NUNITO_OFL.txt`); es la rounded
  libre más parecida y sus dígitos ya son tabulares. Monoespaciada (recibo) → `FontFamily.Monospace`.
  SF Pro no puede distribuirse fuera de plataformas Apple.
- **Modo oscuro.** iOS **no** fuerza modo claro (no hay `UIUserInterfaceStyle` ni
  `.preferredColorScheme`), así que Android sigue el modo del sistema (`isSystemInDarkTheme()`),
  con los colores dinámicos exactos de UIKit. Las superficies de marca (gradiente, launch #0E1614)
  son iguales en ambos modos, como en iOS.
- **Íconos.** SF Symbols no se pueden redistribuir: se usan Material Icons con la forma más parecida
  (`book.pages`→`MenuBook`, `chart.pie`→`PieChart`, `sparkles`→`AutoAwesome`…).
- **Barra de pestañas.** La app iOS se compila con Xcode 26 sin `UIDesignRequiresCompatibility`, así
  que en iOS 26 se ve la barra flotante "Liquid Glass". `TabBarStyle.Glass` (por defecto) la
  replica: cápsula flotante, píldora de selección que se desliza, ícono 24 + etiqueta 10 pt.
  `TabBarStyle.Classic` replica la barra de iOS 17/18 (49 pt, línea superior, translúcida).
- **Sin desenfoque de fondo.** Materiales y vidrio se aproximan con rellenos translúcidos.

## Componentes (`ui/components/`)

| iOS (archivo) | Compose | Parámetros principales |
|---|---|---|
| `BrandLoadingView` (Core/UI/BrandLoadingView.swift) | `BrandLoadingView` | `message = "Con sabiduría"`, `animated` (respeta reducir movimiento). Billetes flotando + logo con pulso 1.6 s. |
| `EmojiParty`, `CelebrationOverlay`, `.celebration(...)` (Core/UI/Celebration.swift) | `EmojiParty`, `CelebrationOverlay`, `CelebrationHost` | `CelebrationEvent(emoji, title, message)`, `onDismiss`, `playFeedback`. Botón "¡Genial!". |
| `CountryPicker` (Core/UI/CountryPicker.swift) | `CountryPicker` | `selectedCode`, `onSelect(CountryOption)`, `countries = AppCountries.available` (PA, CO). |
| `SwipeActionsRow` (Core/UI/SwipeActionsRow.swift) | `SwipeActionsRow` | `onEdit?`, `onDelete`, `rowBackground`, `content`. Botones "Editar"/"Eliminar", mismos umbrales. |
| `PressableButtonStyle`, `.pressable()` (Core/Microinteractions.swift) | `Modifier.pressable(scale = 0.96f)`, `Modifier.iosClickable` | Escala al presionar con el mismo resorte. |
| `MonAviCatLoader` (Core/Microinteractions.swift) | `MonAviCatLoader` | `message`, `size`. 48 cuadros a 24 fps (mismos PNG). |
| `CelebrationFeedback` (Core/CelebrationFeedback.swift) | `rememberCelebrationFeedback()` → `playIncome()`, `playCelebration()`, `playRedemption()`, `selection()` | Mismos WAV (`res/raw/`) y patrón háptico; respeta modo silencio. Requiere permiso `VIBRATE` (agregado). |
| `AmountKeypad` (Features/Dashboard/AmountKeypad.swift) | `AmountKeypad` | `text`, `onTextChange`, `isInflow`, `onToggleSign`, `keyHeight = 44.dp`. Reglas en `AmountKeypadRules.applying` (2 decimales, 9 enteros). |
| `BudgetCandyBar` (Features/Dashboard/BudgetCandyBar.swift) | `BudgetCandyBar`, `BudgetCandyBarRow` | `BudgetBarItem(id, emoji, spent, ratio, status, color)`, `onSelect`, `barHeight = 130.dp`. Montos compactos con `BudgetCandyBarFormat.compactAmount`. |
| `BudgetProgressChip` (Features/Budgets/BudgetProgressChip.swift) | `BudgetProgressChip` | `emoji`, `categoryLabel`, `ratio`, `spentText`, `limitText`, `status: BudgetChipStatus`. |
| `CartLoadingView` (Features/Dashboard/CartLoadingView.swift) | `CartLoadingView` | `itemEmoji`, `message`. |
| `ReceiptStampView` (Features/Dashboard/ReceiptStampView.swift) | `ReceiptStampView` | `description`, `amountText`, `message`, `dateText`, `playFeedback`. Sello "PAGADO". |
| `FloatingBillsBackground` (Features/Dashboard/FloatingBillsBackground.swift) | `FloatingBillsBackground` | — |
| `MovementSavingOverlay` (Features/Dashboard/MovementSavingOverlay.swift) | `MovementSavingOverlay` | `isIncome`, `itemEmoji`, `description`, `amountText`, `movementName` ("Anotando tu gasto..."). Mínimos de 1.6 s / 1.2 s en `MovementSavingTiming`. |
| `MovementTypePicker` (Features/Dashboard/MovementTypePicker.swift) | `MovementTypePicker` | `types: List<MovementTypeOption(id, emoji, displayName, tint)>`, `selectedId`, `onSelect`, `compact`. Segmentado (≤3), fila deslizable o cuadrícula adaptable de 104 dp, igual que iOS. |
| `MoneyRainView` (Features/Rewards/MoneyRainView.swift) | `MoneyRainView` | `onFinish`, `pieceCount = 46`, `durationSeconds = 2.8`, `random`. |
| `RewardPhotoView`, `MerchantLogoView`, `RewardPointsPill`, `RewardCurrencyBadge`, `RewardBalanceTile`, `RewardBalancesHeader`, `RedemptionStatusBadge`, `GiftBadge`, `GiftCouponCard`, `GiftsTodayCard`, `RewardProgressBar` (Features/Rewards/RewardComponents.swift) | mismos nombres | Textos ya formateados (`String`); fotos como `Painter?`; `MerchantLogoAnalyzer.analyze(Bitmap)` decide fondo claro/oscuro del logo como en iOS. Textos fijos en `RewardTexts`. |
| `MarqueeRow` (Features/Paywall/PaywallMarquee.swift) | `MarqueeRow` | `chips: List<MarqueeChip(icon, text)>`, `reversed`, `speed = 28.dp` por segundo. |
| `TrialLockedBanner`, `.trialLocked()` (Features/Paywall/TrialUnlockViews.swift) | `TrialLockedBanner(detail)`, `Modifier.trialLocked(locked)`, `TrialUnlockText.bannerDetail(fecha)` | Escala de grises + bloqueo de toques. |
| `AuthHeaderShape` (Features/Auth/AuthHeaderShape.swift) | `AuthHeaderShape` (`Shape`) | Misma curva. |
| `RevealablePasswordField` (Features/Auth/RevealablePasswordField.swift) | `RevealablePasswordField` | `title`, `value`, `onValueChange`, `imeAction`. |
| `CategoryIcon` (Features/Summary/CategoryIcon.swift) | `CategoryIcon` | `emoji`, `color`, `size = 40.dp`. |
| Campos de onboarding (`OnboardingFields`) | `IosTextField`, `AmountField`, `PercentField`, `LabeledField`, `DayChip`, `Modifier.onboardingInput()` | |
| tarjetas de la app (radio 20) | `Card`, `Modifier.monaviCard`, `SectionTitle` | Fondo `secondarySystemGroupedBackground`. |
| Controles de sistema: `ProgressView()`, `ProgressView(value:)`, `Toggle`, `.borderedProminent`/`.bordered`/`.borderless`, `.navigationTitle` grande/inline, `List(.insetGrouped)` | `IosActivityIndicator`, `IosProgressBar`, `IosSwitch`, `MonAviButton(style, size)`, `LargeNavigationTitle`, `InlineNavigationTitle`, `GroupedSection` + `RowSeparator`, `ListRow` | Medidas de UIKit (switch 51×31, fila 44, separador 0.33). |
| `.lineLimit(1).minimumScaleFactor(x)` | `ScaledText` | |
| `.shadow(color:radius:x:y:)`, `.strokeBorder(...)` | `Modifier.iosShadow(...)`, `Modifier.strokeBorder(...)` | Sombra con blur gaussiano como Core Animation. |
| `DashboardTabView` (Features/Dashboard/DashboardTabView.swift) | `MainShell` / `MainScreen` (`ui/main/MainScreen.kt`) + `MonAviTabBar` | 5 pestañas: Hoy, Resumen, Presupuestos, Análisis, Ajustes. `MonAviTabBar(tabs, selectedIndex, onSelect, style, tint)`. |
| pestaña Análisis | `features/insights/InsightsScreen.kt` | Marcador "Próximamente" hasta portar la pantalla. |

## Ícono y arranque

- Ícono adaptativo: primer plano = ícono iOS de 1024 px escalado a la zona segura (`mipmap-*/ic_launcher_foreground.png`),
  fondo `#0B5F4C`, monocromo = la "a" blanca (`drawable/ic_launcher_monochrome.xml`).
- Splash (`Theme.MonAvi.Starting`): fondo `#0E1614` (`LaunchBackground` de iOS) y la marca de 72×84 dp (`LaunchLogo`).

## Capturas

`./gradlew :app:recordRoborazziDebug` (Robolectric + Roborazzi, pantalla 393×852 dp como un iPhone 15/16)
escribe los PNG en `android/screenshots-ui/`. Pruebas en `app/src/test/java/app/monavi/ui/screenshots/`.
