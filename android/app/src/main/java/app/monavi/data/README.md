# Capa de datos (port de iOS MonAvi 1.1.5 (52))

`model/` = modelos `@Serializable` (mismas claves snake_case, opcionales,
enums y valores crudos que iOS). `repo/` = un repositorio (`object`) por
dominio con las mismas tablas, filtros, orden, columnas, claves de upsert,
RPC y cuerpos de Edge Functions que iOS. `Backend.kt` = el cliente único
(Auth, Postgrest, Functions, Storage; sin Realtime porque iOS no lo usa).

## iOS → Kotlin

### Core/Models
| iOS | Kotlin |
|---|---|
| AIInsight.swift | model/AIInsight.kt |
| Account.swift | model/Account.kt |
| AppDiagnosticReport.swift | model/AppDiagnosticReport.kt |
| Bill.swift | model/Bill.kt |
| BrandCampaign.swift | model/BrandCampaign.kt |
| Budget.swift | model/Budget.kt |
| Debt.swift | model/Debt.kt |
| DgiReceipt.swift | model/DgiReceipt.kt |
| FeedbackSuggestion.swift | model/FeedbackSuggestion.kt |
| InvoiceDateFormat.swift | model/InvoiceDateFormat.kt |
| LinkedCard.swift | model/LinkedCard.kt |
| Merchant.swift | model/Merchant.kt |
| PartnerMerchant.swift | model/PartnerMerchant.kt |
| ProfileEnrichment.swift | model/ProfileEnrichment.kt |
| RecurringTransaction.swift | model/RecurringTransaction.kt |
| SavingsGoal.swift | model/SavingsGoal.kt |
| SubscriptionRow.swift | model/SubscriptionRow.kt |
| Transaction.swift | model/Transaction.kt |

Modelos que en iOS viven junto a su repositorio, servicio o pantalla:
| iOS | Kotlin |
|---|---|
| Supabase/CardPointsRepository.swift (PointsBalance) | model/PointsBalance.kt |
| Supabase/ConsentRepository.swift | model/Consent.kt |
| Supabase/ReferralRepository.swift | model/Referral.kt |
| Supabase/UserCategoriesRepository.swift | model/UserCategory.kt |
| Features/Rewards/RewardModels.swift, BenefitModels.swift | model/RewardModels.kt, model/BenefitModels.kt |
| AccountTransfers.swift (SavingsAvailability, AccountBalanceAdjustment) | model/AccountTransfers.kt |
| PaymentAdviceService, VoiceTransactionRecognizer, ExchangeRateService, AIErrorMessage (AIQuotaEntry), DgiInvoiceLookup (respuesta) | model/FunctionModels.kt |
| IncomeVerification, WelcomeMissionCard, InvoiceMonthSummaryView, PurchasesView, HabitCouponsView, RewardsRepository (estado de canje) | model/RpcModels.kt |
| AppState / ProfileSettingsView / FinancialHealthView / OnboardingViewModel (filas de `profiles`) | model/Profile.kt |
| Cashback.swift, Config.swift (URLs públicas) | core/Cashback.kt, core/Config.kt |
| (decodificación de `Decimal` / `Date` de supabase-swift) | model/Serializers.kt (`MonAviJson`) |

### Acceso a Supabase
| iOS | Kotlin |
|---|---|
| Supabase/SupabaseManager.swift | Backend.kt + repo/RepoSupport.kt |
| Supabase/TransactionsRepository.swift | repo/TransactionsRepository.kt |
| Supabase/CardPointsRepository.swift (+ DetectBankMovementIntent: aliados) | repo/CardPointsRepository.kt |
| Supabase/DgiReceiptsRepository.swift, DgiInvoiceLookup.swift, PurchasesView, InvoiceMonthSummaryView | repo/DgiReceiptsRepository.kt |
| Supabase/BrandCampaigns-, Consent-, Referral-, UserCategoriesRepository.swift; FeedbackViewModel; PushTokenService; DiagnosticsReporter | repo/SmallRepositories.kt |
| Features/Rewards/RewardsRepository.swift, HabitCouponsView, WelcomeMissionCard | repo/RewardsRepository.kt |
| Dashboard*, DayJournalViewModel, AccountTransferView, AddAccountView, AccountTransfers.swift, PrimaryAccount.swift, atajos/Watch | repo/AccountsRepository.kt |
| Budgets/BudgetsViewModel.swift (+ Levels, FinancialPlanView, Onboarding) | repo/BudgetsRepository.kt |
| Savings/SavingsGoalsViewModel.swift (+ Levels, SurplusAdviceService) | repo/SavingsRepository.kt |
| Debts/DebtsViewModel.swift (+ SurplusAdviceService, AddAccountView) | repo/DebtsRepository.kt |
| Recurring/RecurringTransactionsViewModel.swift, RecurringSuggestionsModel.swift, ReminderScheduler | repo/RecurringRepository.kt |
| Bills/BillsViewModel.swift | repo/BillsRepository.kt |
| PaymentAdviceService.swift, PaymentAdviceActions.swift | repo/PaymentAdviceRepository.kt |
| Insights/InsightsViewModel.swift, preguntas de VoiceTransactionRecognizer | repo/InsightsRepository.kt |
| App/AppState.swift, ProfileSettingsView, OnboardingViewModel, FinancialHealthView, DgiReceiptsViewModel (consentimiento) | repo/ProfileRepository.kt |
| ExchangeRateService, DeviceCheckService (llamada), VoiceTransactionRecognizer (parse) | repo/UtilityFunctionsRepository.kt |
| StorageUploadService, LogoUploadService, IncomeVerification, EmailVerification, AuthViewModel, PasswordResetSheet, MFAService | repo/AccountServicesRepositories.kt |

Tablas: transactions, accounts, budgets, savings_goals, savings_contributions,
debts, recurring_transactions, bills, profiles, ai_insights,
feedback_suggestions, device_push_tokens, app_diagnostics, user_consents,
current_consents, user_categories, brand_campaigns, linked_cards,
partner_merchants, partner_merchant_offers, points_balances,
card_transactions, points_rules, points_ledger, reward_items,
merchant_categories, reward_redemptions, dgi_receipts, merchants.
RPC: increment_account_balance, delete_finance_account, set_primary_account,
get_entitlement_status, get_app_flags, my_ai_quota, referral_reward_cents,
my_referral_summary, apply_referral_code, redeem_reward, use_benefit,
my_benefits, my_redemption_items, my_habit_coupons, welcome_mission_status,
claim_welcome_mission, my_purchases, my_invoice_month_summary,
my_income_status, submit_income_verification, register_device,
mark_email_verified, email_is_verified.
Edge Functions: prioritize-payments, generate-insights, ask-finances,
delete-account, exchange-rate, device-check, parse-voice-transaction,
lookup-dgi-receipt, read-income-document. Storage: income-docs,
business-logos.

## No portado (y por qué)
- `verify-apple-receipt` (AppState / StoreKit): valida compras de App Store;
  Android necesitaría Google Play Billing y otra función del servidor.
- `wallet-pass` (Rewards/WalletPass.swift): devuelve un PKPass de Apple Wallet.
- Sign in with Apple (`signInWithIdToken` con proveedor apple).
- Generar el token de DeviceCheck (`DCDevice`) y `DeviceIdentity.id`: son de
  Apple. La llamada a `device-check` / `register_device` sí está; quien llama
  da el token y el id del dispositivo.
- El texto en inglés de `AIErrorMessage` (1.1.0) y demás `L()`: la app
  Android habla solo español por ahora.
- Widgets, Watch, Shortcuts y extensión de notificaciones: no tienen
  consultas propias (reusan los repositorios).

Efectos laterales de los repositorios iOS que quedan para quien llama:
notificaciones locales (`NotificationManager`: las conecta `system/reminders`, con `TransactionsRepository.onAdded/onDeleted`), `SavingsAutomation.didAdd` (este sí: `TransactionsRepository.onAdded`, que conecta `MonAviApp`),
`CardPaymentTracker`, `CelebrationCenter`, `ReviewPrompter`, `EmergencyFund`,
widgets, y recordar en el teléfono "ya se subió el token / ya se celebró".
`DgiInvoiceLookupLogic.outcome`, `SurplusAdviceService.buildAdvice` y
`DayJournalViewModel` son lógica de pantalla: aquí solo están sus consultas.

## Supuestos de formato
- Dinero: `BigDecimal`, se manda como número JSON (igual que `Decimal`).
- Fechas `timestamptz`: se aceptan ISO con o sin fracción/zona; se mandan con
  milisegundos y `Z` (como supabase-swift). Los filtros que iOS arma con
  `ISO8601DateFormatter` van sin fracción (`isoSeconds`).
- Columnas `date` ("yyyy-MM-dd") se guardan como texto y se leen a
  medianoche UTC (InvoiceDateFormat y similares). `last_logged_on` se
  decodifica igual (supuesto: así lo hace supabase-swift). Las campañas de
  marca usan el `parseDate` propio de iOS (solo-día = medianoche local).
- `nil` no viaja (Encodable sintetizado); donde iOS manda `null` explícito
  (editar deuda, perfil, quitar `available_on`) también se manda.
- Los `userId` que van en el cuerpo de una Edge Function se mandan en
  mayúsculas, como `uuidString` de iOS.
