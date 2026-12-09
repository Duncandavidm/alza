package app.monavi.features.rewards

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.monavi.core.dgi.DgiLookupOutcome
import app.monavi.core.dgi.InvoiceMonthSummaryText
import app.monavi.core.dgi.PurchaseComparison
import app.monavi.data.model.BrandCampaign
import app.monavi.data.model.DgiReceiptStatus
import app.monavi.data.model.FinancialMonth
import app.monavi.data.model.HabitCouponRule
import app.monavi.data.model.HabitCouponsResponse
import app.monavi.data.model.InvoiceMonthSummary
import app.monavi.data.model.Purchase
import app.monavi.data.model.RewardCurrency
import app.monavi.data.model.RewardRedemptionSource
import app.monavi.data.model.RewardRedemptionStatus
import app.monavi.data.model.WelcomeMissionStatus
import app.monavi.features.dgi.DgiConsentContent
import app.monavi.features.dgi.DgiFixtures
import app.monavi.features.dgi.DgiReceiptsListContent
import app.monavi.features.dgi.InvoiceMonthSummaryContent
import app.monavi.features.dgi.ProductPricesDetail
import app.monavi.features.dgi.PurchasesContent
import app.monavi.features.dgi.ScanInvoiceContent
import app.monavi.features.dgi.ScanInvoiceUiState
import app.monavi.features.dgi.ScanReviewContent
import app.monavi.features.dgi.ScannerOverlay
import app.monavi.ui.theme.MonAviTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import java.time.Instant
import java.util.TimeZone

/**
 * Capturas del grupo E (Recompensas, Cashback y cupones, Facturas que suman) a 393×852 dp, el
 * tamaño del iPhone de referencia. Se guardan en android/screenshots-e/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class GroupEScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val outputDir: File
        get() {
            val base = System.getProperty("roborazzi.output.dir")?.let { File(it).parentFile } ?: File("..")
            return base.resolve("screenshots-e").apply { mkdirs() }
        }

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Panama"))
    }

    private fun shot(name: String, advanceMs: Long = 400, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MonAviTheme(darkTheme = dark) {
                Box(Modifier.fillMaxSize().background(MonAviTheme.colors.systemGroupedBackground)) { content() }
            }
        }
        compose.mainClock.advanceTimeBy(advanceMs + 16)
        compose.onRoot().captureRoboImage(File(outputDir, "$name.png").path)
    }

    /** Las hojas de iOS: se dibujan a pantalla completa debajo de la barra de estado. */
    @Composable
    private fun Sheet(content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 10.dp)) { content() }
    }

    private val loaded = RewardsUiState(
        items = RewardsFixtures.items,
        benefits = RewardsFixtures.benefits(),
        categoryInfo = RewardsFixtures.categories,
        balance = RewardsFixtures.balance,
        hasLoaded = true,
    )

    private val noActions = object : RewardsActions {}

    // MARK: - Dónde canjear / Descuentos

    @Test fun rewards_merchants() = shot("e01_donde_canjear") { RewardsContent(loaded, noActions) }

    @Test fun rewards_benefits() = shot("e02_descuentos") { RewardsContent(loaded.copy(mode = RewardsMode.Benefits), noActions) }

    @Test fun rewards_benefitsLocked() = shot("e03_descuentos_bloqueados_prueba") {
        RewardsContent(loaded.copy(mode = RewardsMode.Benefits, benefits = RewardsFixtures.benefits(unlocked = false), isInFreeTrial = true), noActions)
    }

    @Test fun rewards_merchantRewards() = shot("e04_premios_de_un_comercio") {
        RewardsContent(loaded.copy(mode = RewardsMode.Rewards, merchantFilter = "m-cafe"), noActions)
    }

    @Test fun rewards_category() = shot("e05_comercios_categoria") {
        RewardsContent(loaded.copy(selectedCategory = "Supermercados"), noActions)
    }

    @Test fun rewards_error() = shot("e06_comercios_error") {
        RewardsContent(
            RewardsUiState(hasLoaded = true, balance = RewardsFixtures.balance, errorMessage = "No pudimos cargar los comercios aliados. Desliza hacia abajo para intentar de nuevo."),
            noActions,
        )
    }

    @Test fun rewards_confirm() = shot("e07_confirmar_canje") {
        Box(Modifier.fillMaxSize()) {
            RewardsContent(loaded, noActions)
            // La ventana del diálogo oscurece lo de atrás.
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
            val state = loaded.copy(pendingItem = RewardsFixtures.latte)
            ConfirmationDialogContent(
                title = state.confirmationTitle,
                actions = listOf(DialogAction(state.confirmButtonTitle(RewardsFixtures.latte), onClick = {})),
                onDismiss = {},
            )
        }
    }

    @Test fun rewards_dark() = shot("e08_donde_canjear_oscuro", dark = true) { RewardsContent(loaded, noActions) }

    // MARK: - Código del canje

    @Test fun code_product() = shot("e09_codigo_producto") {
        Sheet { RedemptionCodeContent(RewardsFixtures.redemption(), celebrate = false, now = RewardsFixtures.NOW, onDone = {}, onScanInvoice = {}, onOpenUrl = {}) }
    }

    @Test fun code_benefit() = shot("e10_codigo_descuento") {
        Sheet {
            RedemptionCodeContent(
                RewardsFixtures.redemption(item = RewardsFixtures.benefit20, source = RewardRedemptionSource.BENEFICIO, expiresIn = Duration.ofMinutes(12)),
                celebrate = true,
                now = RewardsFixtures.NOW,
                onDone = {},
                onScanInvoice = {},
                onOpenUrl = {},
            )
        }
    }

    @Test fun code_gift() = shot("e11_codigo_regalo") {
        Sheet {
            RedemptionCodeContent(
                RewardsFixtures.redemption(source = RewardRedemptionSource.REGALO, gift = "¡Gracias por pedir factura todo el mes! Este café va por nosotros."),
                celebrate = false,
                now = RewardsFixtures.NOW,
                onDone = {},
                onScanInvoice = {},
                onOpenUrl = {},
            )
        }
    }

    @Test fun code_delivered() = shot("e12_codigo_entregado") {
        Sheet {
            val delivered = RewardsFixtures.redemption(status = RewardRedemptionStatus.ENTREGADO)
            Box(Modifier.fillMaxSize()) {
                RedemptionCodeContent(delivered, celebrate = false, now = RewardsFixtures.NOW, onDone = {}, onScanInvoice = {}, onOpenUrl = {})
                DeliveredCard(delivered, onScanInvoice = {}, onDone = {})
            }
        }
    }

    @Test fun code_dark() = shot("e13_codigo_oscuro", dark = true) {
        Sheet { RedemptionCodeContent(RewardsFixtures.redemption(), celebrate = false, now = RewardsFixtures.NOW, onDone = {}, onScanInvoice = {}, onOpenUrl = {}) }
    }

    // MARK: - Mis canjes, Cashback y cupones, hábitos, marcas

    @Test fun myRedemptions() = shot("e14_mis_canjes") {
        MyRedemptionsContent(
            MyRedemptionsUiState(
                redemptions = listOf(
                    RewardsFixtures.redemption("g1", source = RewardRedemptionSource.REGALO, gift = "Por tu racha de 30 días"),
                    RewardsFixtures.redemption("r1"),
                    RewardsFixtures.redemption("r2", item = RewardsFixtures.canasta, status = RewardRedemptionStatus.ENTREGADO, createdAgo = Duration.ofDays(4)),
                    RewardsFixtures.redemption("r3", item = RewardsFixtures.entrada, status = RewardRedemptionStatus.VENCIDO, expiresIn = Duration.ofDays(-2), createdAgo = Duration.ofDays(12)),
                ),
                hasLoaded = true,
            ),
            onBack = {},
            onOpen = {},
            now = RewardsFixtures.NOW,
        )
    }

    private val campaigns = listOf(
        BrandCampaign(id = "c1", brand = "Nestlé", name = "Doble cashback en Nescafé", description = "Por cada frasco en tu factura", bonusCurrency = RewardCurrency.CASHBACK, bonusPerUnit = 25, maxUnitsPerReceipt = 4, endsAt = RewardsFixtures.NOW.plus(Duration.ofDays(20))),
        BrandCampaign(id = "c2", brand = "Coca-Cola", name = "+2% en bebidas", bonusCurrency = RewardCurrency.PUNTOS, bonusPercent = 2.0),
    )

    @Test fun pointsHub() = shot("e15_cashback_y_cupones") {
        PointsHubContent(PointsHubUiState(balance = RewardsFixtures.balance, brandCampaigns = campaigns, activeCodesCount = 2), onBack = {})
    }

    @Test fun pointsHubDark() = shot("e16_cashback_y_cupones_oscuro", dark = true) {
        PointsHubContent(PointsHubUiState(balance = RewardsFixtures.balance, activeCodesCount = 0, isInFreeTrial = true), onBack = {})
    }

    @Test fun habitCoupons() = shot("e17_cupones_por_habitos") {
        HabitCouponsContent(
            HabitCouponsResponse(
                thisMonth = FinancialMonth("2026-12", income = 1800.0, expenses = 1210.0, savingsRate = 32.8, loggedDays = 7, budgets = 4, budgetsMet = 3, receipts = 9, overdueBills = 0, score = 72.0),
                rules = listOf(
                    HabitCouponRule("h1", "Ahorra 10% este mes", "Por ahorrar parte de tus ingresos", "ahorro_ingresos", 10.0, 10, "Café latte gratis", "Café Durán", earnedCount = 1),
                    HabitCouponRule("h2", "Cumple tus presupuestos", "Por cumplir tus presupuestos", "presupuestos", 3.0, 15, "Bono de \$5", "Súper 99", earnedCount = 0),
                ),
            ),
            hasLoaded = true,
            onBack = {},
            onMyRedemptions = {},
            onSavingsGoals = {},
        )
    }

    @Test fun brandCampaigns() = shot("e18_ofertas_de_marcas") { BrandCampaignsContent(campaigns, onBack = {}) }

    @Test fun hoyCards() = shot("e19_hoy_premios_y_mision") {
        Column(Modifier.statusBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            WelcomeMissionCard(
                status = WelcomeMissionStatus(enabled = true, expenses = 3, invoice = true, budget = false, claimed = false, reward = "un café latte", cashbackCents = 100),
                isClaiming = false,
                onAddExpense = {},
                onScanInvoice = {},
                onAddBudget = {},
                onHide = {},
                onClaim = {},
            )
            RewardsForYouCard(RewardsFixtures.items, RewardsFixtures.balance, onOpenRewards = {})
            BrandCampaignsTodayRow(campaigns, onClick = {})
        }
    }

    // MARK: - Facturas que suman

    @Test fun dgiConsent() = shot("e20_facturas_permiso") { Sheet { DgiConsentContent(errorMessage = null, isSaving = false, onCancel = {}, onAccept = {}) } }

    private val receipts = listOf(
        DgiFixtures.receipt("r1", DgiReceiptStatus.CONFIRMADA),
        DgiFixtures.receipt("r2", DgiReceiptStatus.PENDIENTE, merchantName = null, paymentMethod = null),
        DgiFixtures.receipt("r3", DgiReceiptStatus.RECHAZADA, merchantName = "Farmacias Arrocha"),
        DgiFixtures.receipt("r4", DgiReceiptStatus.EXPIRADA, merchantName = "El Machetazo", paymentMethod = "Efectivo"),
    )

    @Test fun dgiList() = shot("e21_facturas_lista") { DgiReceiptsListContent(receipts, isLoading = false, onBack = {}) }

    @Test fun dgiListEmpty() = shot("e22_facturas_vacia") { DgiReceiptsListContent(emptyList(), isLoading = false, onBack = {}) }

    @Test fun dgiListDark() = shot("e23_facturas_lista_oscuro", dark = true) { DgiReceiptsListContent(receipts, isLoading = false, onBack = {}) }

    @Composable
    private fun FakeCamera(modifier: Modifier) {
        Box(modifier.background(Brush.verticalGradient(listOf(Color(0xFF3A3F3C), Color(0xFF1C1F1D))))) {
            ScannerOverlay(Modifier.fillMaxSize(), animated = false)
        }
    }

    @Test fun scanCamera() = shot("e24_escanear_camara") {
        Sheet { ScanInvoiceContent(ScanInvoiceUiState(savedCount = 2), onClose = {}, camera = { FakeCamera(it) }, onPickPhoto = {}) }
    }

    @Test fun scanCameraError() = shot("e25_escanear_error") {
        Sheet {
            ScanInvoiceContent(
                ScanInvoiceUiState(savedCount = 1, invalidMessage = "Esa factura ya la guardaste. Apunta a la siguiente."),
                onClose = {},
                camera = { FakeCamera(it) },
                onPickPhoto = {},
            )
        }
    }

    @Test fun scanFile() = shot("e26_factura_compartida", advanceMs = 600) {
        Sheet { ScanInvoiceContent(ScanInvoiceUiState(isFromFile = true, isProcessing = true, progressText = "Revisando tu factura…"), onClose = {}, camera = {}, onPickPhoto = {}) }
    }

    @Test fun scanFileError() = shot("e27_factura_compartida_error") {
        Sheet {
            ScanInvoiceContent(
                ScanInvoiceUiState(isFromFile = true, invalidMessage = "No encontramos el código de la factura en ese archivo."),
                onClose = {},
                camera = {},
                onPickPhoto = {},
            )
        }
    }

    @Test fun review() = shot("e28_confirmar_factura") {
        Sheet {
            ScanReviewContent(
                draft = DgiFixtures.draft(),
                accounts = DgiFixtures.accounts,
                selectedAccountId = "acc-1",
                isSaving = false,
                errorMessage = null,
                onDraftChange = {},
                onSelectAccount = {},
                onCancel = {},
                onAccept = {},
                onRegisterIncome = {},
            )
        }
    }

    @Test fun reviewManual() = shot("e29_confirmar_factura_manual") {
        Sheet {
            ScanReviewContent(
                draft = DgiFixtures.draft(DgiLookupOutcome.Manual(incomeTotal = null)),
                accounts = DgiFixtures.accounts,
                selectedAccountId = "acc-1",
                isSaving = false,
                errorMessage = null,
                onDraftChange = {},
                onSelectAccount = {},
                onCancel = {},
                onAccept = {},
                onRegisterIncome = {},
            )
        }
    }

    @Test fun reviewDuplicateDark() = shot("e30_confirmar_factura_duplicada_oscuro", dark = true) {
        Sheet {
            ScanReviewContent(
                draft = DgiFixtures.draft(DgiLookupOutcome.Duplicate("Esta factura ya fue registrada en MonAvi por otra persona.", mine = false)),
                accounts = DgiFixtures.accounts,
                selectedAccountId = "acc-1",
                isSaving = false,
                errorMessage = null,
                onDraftChange = {},
                onSelectAccount = {},
                onCancel = {},
                onAccept = {},
                onRegisterIncome = {},
            )
        }
    }

    private val summary = InvoiceMonthSummary(
        month = "2026-12",
        receipts = 12,
        spent = 410.55,
        cashbackCents = 840,
        merchantCount = 3,
        merchants = listOf(
            InvoiceMonthSummary.MerchantLine("Súper 99", 6, 250.10),
            InvoiceMonthSummary.MerchantLine("Farmacias Arrocha", 4, 98.45),
            InvoiceMonthSummary.MerchantLine("Café Durán", 2, 62.00),
        ),
    )
    private val months = InvoiceMonthSummaryText.recentMonths(from = Instant.parse("2026-12-09T15:00:00Z"))

    @Test fun monthSummary() = shot("e31_resumen_del_mes") {
        InvoiceMonthSummaryContent(months, months.first(), summary, isLoading = false, referralCode = "ANA7K2", onBack = {})
    }

    @Test fun monthSummaryNoCode() = shot("e32_resumen_del_mes_sin_codigo", dark = true) {
        InvoiceMonthSummaryContent(months, months[1], summary.copy(month = months[1], cashbackCents = 0), isLoading = false, referralCode = null, onBack = {})
    }

    private val products = PurchaseComparison.group(
        listOf(
            Purchase("LECHE ENTERA 1L", "Súper 99", 1.0, 1.35, boughtAt = Instant.parse("2026-12-05T15:00:00Z")),
            Purchase("Leche entera 1L", "Riba Smith", 1.0, 1.65, boughtAt = Instant.parse("2026-12-01T15:00:00Z")),
            Purchase("Leche Entera 1L", "Súper 99", 1.0, 1.25, boughtAt = Instant.parse("2026-11-20T15:00:00Z")),
            Purchase("PAN MOLDE INTEGRAL", "El Rey", 1.0, 2.89, boughtAt = Instant.parse("2026-12-03T15:00:00Z")),
            Purchase("Café molido 340g", "Súper 99", 1.0, 6.10, boughtAt = Instant.parse("2026-12-02T15:00:00Z")),
            Purchase("CAFE MOLIDO 340G", "Riba Smith", 1.0, 6.75, boughtAt = Instant.parse("2026-11-28T15:00:00Z")),
        ),
    )

    @Test fun purchases() = shot("e33_tus_compras") { PurchasesContent(products, hasLoaded = true, query = "", onBack = {}) }

    @Test fun purchasesSearch() = shot("e34_tus_compras_buscar") { PurchasesContent(products, hasLoaded = true, query = "leche", onBack = {}) }

    @Test fun productDetail() = shot("e35_producto_precios") { ProductPricesDetail(products.first(), onBack = {}) }
}
