package app.monavi.play

import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.monavi.core.AppCountry
import app.monavi.core.InMemoryKeyValueStore
import app.monavi.core.MonAviStores
import app.monavi.core.PrimaryAccount
import app.monavi.core.i18n.AppLanguage
import app.monavi.core.i18n.L10n
import app.monavi.data.model.AIInsight
import app.monavi.data.model.AccountType
import app.monavi.data.model.BenefitEntry
import app.monavi.data.model.BenefitsResponse
import app.monavi.data.model.BudgetProgress
import app.monavi.data.model.InsightKind
import app.monavi.data.model.MerchantCategory
import app.monavi.data.model.MovementType
import app.monavi.data.model.RewardKind
import app.monavi.data.model.TransactionCategory
import app.monavi.features.dashboard.DashboardKeys
import app.monavi.features.dashboard.DayJournalContent
import app.monavi.features.dashboard.DayJournalModel
import app.monavi.features.dashboard.FakeDashboardBackend
import app.monavi.features.dashboard.HoyActions
import app.monavi.features.dashboard.HoyUiState
import app.monavi.features.dashboard.ListeningState
import app.monavi.features.dashboard.LocalDashboardUserId
import app.monavi.features.dashboard.USER
import app.monavi.features.dashboard.VoiceListeningView
import app.monavi.features.dashboard.account
import app.monavi.features.dashboard.budget
import app.monavi.features.dashboard.goal
import app.monavi.features.dashboard.tx
import app.monavi.features.budgets.BudgetsContent
import app.monavi.features.dgi.ScanInvoiceContent
import app.monavi.features.dgi.ScanInvoiceUiState
import app.monavi.features.dgi.ScannerOverlay
import app.monavi.features.groupd.GroupDFixtures
import app.monavi.features.insights.InsightsContent
import app.monavi.features.insights.InsightsUiState
import app.monavi.features.rewards.RewardsActions
import app.monavi.features.rewards.RewardsContent
import app.monavi.features.rewards.RewardsFixtures
import app.monavi.features.rewards.RewardsMode
import app.monavi.features.rewards.RewardsUiState
import app.monavi.features.savings.SavingsGoalsContent
import app.monavi.features.savings.SavingsGoalsUiState
import app.monavi.features.summary.GroupCData
import app.monavi.ui.main.MainShell
import app.monavi.ui.theme.MonAviTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

/** Español o inglés para las capturas de la ficha de Google Play. */
private val PANAMA: ZoneId = ZoneId.of("America/Panama")

internal enum class PlayLang(val dir: String) { ES("es"), EN("en") }

/** Instala las tablas de inglés de assets/i18n/ (lo mismo que hace MonAviApp al arrancar). */
internal fun installPlayLanguage(lang: PlayLang) {
    if (lang != PlayLang.EN) return
    val dir = listOf(File("src/main/assets/i18n"), File("app/src/main/assets/i18n")).first { it.isDirectory }
    val tables = dir.listFiles { f -> f.name.endsWith(".json") }!!.sortedBy { it.name }.map { it.readText() }
    L10n.installEnglish(*tables.toTypedArray())
    AppLanguage.choose(AppLanguage.ENGLISH)
}

/** Carpeta android/screenshots-play/<idioma>/ (capturas crudas, sin titular). */
internal fun playOutputDir(lang: PlayLang): File {
    val base = System.getProperty("roborazzi.output.dir")?.let { File(it).parentFile } ?: File("..")
    return base.resolve("screenshots-play").resolve(lang.dir).apply { mkdirs() }
}

/** Las llaves sin traducción quedan en build/ para revisarlas (no deben aparecer en la ficha). */
internal fun reportMissingKeys(name: String, lang: PlayLang) {
    if (lang != PlayLang.EN) return
    val missing = L10n.missingKeys
    val file = File("build/play-missing/$name.txt").apply { parentFile.mkdirs() }
    file.writeText(missing.sorted().joinToString("\n"))
    if (missing.isNotEmpty()) println("[play] $name: ${missing.size} textos sin traducir -> ${file.path}")
}

/**
 * Capturas para la ficha de Google Play, en español y en inglés, con datos ficticios (sin
 * nombres de bancos ni comercios reales). Teléfono 9:16 aprox. (393×760 dp a xxhdpi).
 * `./gradlew :app:recordRoborazziDebug --tests '*PlayStoreScreenshotTest*'` → android/screenshots-play/.
 * La composición con el titular la arma android/play/componer_graficos.py.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h760dp-xxhdpi", application = android.app.Application::class)
class PlayStoreScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val originalStandard = MonAviStores.standard
    private val originalShared = MonAviStores.shared
    private val originalZone: TimeZone = TimeZone.getDefault()
    private lateinit var store: InMemoryKeyValueStore

    @Before
    fun setUp() {
        store = InMemoryKeyValueStore()
        MonAviStores.standard = store
        MonAviStores.shared = InMemoryKeyValueStore()
        AppCountry.current = AppCountry.PANAMA
        TimeZone.setDefault(TimeZone.getTimeZone("America/Panama"))
    }

    @After
    fun tearDown() {
        AppLanguage.resetForTests()
        L10n.resetForTests()
        MonAviStores.standard = originalStandard
        MonAviStores.shared = originalShared
        TimeZone.setDefault(originalZone)
    }

    private fun shot(name: String, lang: PlayLang, advanceMs: Long = 900, content: @Composable () -> Unit) {
        installPlayLanguage(lang)
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { compose.activity.actionBar?.hide() }
        compose.setContent {
            CompositionLocalProvider(LocalDashboardUserId provides USER) {
                MonAviTheme(darkTheme = false) {
                    Box(Modifier.fillMaxSize().background(MonAviTheme.colors.systemGroupedBackground)) { content() }
                }
            }
        }
        compose.mainClock.advanceTimeBy(advanceMs)
        compose.onRoot().captureRoboImage(File(playOutputDir(lang), "$name.png").path)
        reportMissingKeys(name, lang)
    }

    private fun t(lang: PlayLang, es: String, en: String) = if (lang == PlayLang.EN) en else es

    // ---- 1. Hoy con el día lleno

    /** Hoy a las 6 p. m. (hora de Panamá), con movimientos desde la mañana. */
    private val hoyNow: Instant = LocalDate.now(PANAMA).atTime(18, 0).atZone(PANAMA).toInstant()

    private fun at(hour: Int, minute: Int): Instant = LocalDate.now(PANAMA).atTime(hour, minute).atZone(PANAMA).toInstant()

    private fun hoyModel(lang: PlayLang): DayJournalModel {
        PrimaryAccount.cache("a1")
        val model = DayJournalModel(FakeDashboardBackend(), store, clock = { hoyNow })
        model.accounts = listOf(
            account("a1", t(lang, "Cuenta corriente", "Checking account"), balance = "1240.50"),
            account("a2", t(lang, "Efectivo", "Cash"), AccountType.CASH, balance = "85"),
            account("s1", t(lang, "Ahorros", "Savings"), AccountType.SAVINGS, balance = "3000"),
        )
        model.transactions = listOf(
            tx("t1", "-38.20", category = TransactionCategory.GROCERIES.raw, description = t(lang, "Compras del súper", "Groceries"), at = at(17, 15), cufe = "CUFE1"),
            tx("t2", "120", type = MovementType.INGRESO, category = TransactionCategory.INCOME.raw, description = t(lang, "Venta de tortas", "Cake sale"), at = at(15, 0)),
            tx("t3", "-4.75", category = TransactionCategory.TRANSPORT.raw, description = "Taxi", at = at(13, 10)),
            tx("t4", "-12.50", category = TransactionCategory.FOOD.raw, description = t(lang, "Almuerzo", "Lunch"), at = at(12, 30)),
        )
        model.pointsByTransaction = mapOf("t1" to 38)
        model.savingsGoals = listOf(goal("g1", t(lang, "Viaje a la playa", "Beach trip"), "🏖️", "800", "320"))
        // Sin "Tu ahorro" ni presupuestos (tienen su propia captura): así se ve el día completo.
        model.setFlag(DashboardKeys.HIDE_SAVINGS_CARD, true)
        model.setFlag(DashboardKeys.HIDE_BUDGET_INVITE, true)
        return model
    }

    private fun hoy(lang: PlayLang) = shot("01_hoy", lang) {
        DayJournalContent(hoyModel(lang), HoyUiState().apply { didLoadBudgets = true }, HoyActions())
    }

    @Test fun hoy_es() = hoy(PlayLang.ES)
    @Test fun hoy_en() = hoy(PlayLang.EN)

    // ---- 2. Anotar por voz

    private fun voz(lang: PlayLang) = shot("02_voz", lang) {
        Box(Modifier.fillMaxSize()) {
            DayJournalContent(hoyModel(lang), HoyUiState().apply { didLoadBudgets = true }, HoyActions())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)))
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(520.dp)
                    .clip(RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp))
                    .background(MonAviTheme.colors.systemGroupedBackground),
            ) {
                VoiceListeningView(
                    ListeningState(true, false, false, t(lang, "Gasté doce dólares en el almuerzo", "I spent twelve dollars on lunch"), null, null),
                    {}, {}, {}, {},
                )
            }
        }
    }

    @Test fun voz_es() = voz(PlayLang.ES)
    @Test fun voz_en() = voz(PlayLang.EN)

    // ---- 3. Facturas con cashback

    private fun facturas(lang: PlayLang) = shot("03_escanear_factura", lang) {
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 10.dp)) {
            ScanInvoiceContent(ScanInvoiceUiState(savedCount = 2), onClose = {}, camera = { FakeReceiptCamera(it, lang) }, onPickPhoto = {})
        }
    }

    /** Lo que vería la cámara: una factura de papel ficticia con un QR inventado (no es un QR real). */
    @Composable
    private fun FakeReceiptCamera(modifier: Modifier, lang: PlayLang) {
        Box(modifier.background(Brush.verticalGradient(listOf(Color(0xFF5B5246), Color(0xFF2E2923)))), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    // El QR queda en el centro del recuadro del escáner.
                    .offset(y = (-64).dp)
                    .rotate(-2f)
                    .width(300.dp)
                    .background(Color(0xFFFBFAF6))
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                val ink = Color(0xFF3A3A3A)
                val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = ink)
                Text("MERCADO VERDE", style = mono.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold))
                Text(t(lang, "FACTURA ELECTRÓNICA", "ELECTRONIC INVOICE"), style = mono)
                Spacer(Modifier.height(6.dp))
                listOf(
                    t(lang, "LECHE 1L", "MILK 1L") to "1.35",
                    t(lang, "PAN INTEGRAL", "WHOLE WHEAT BREAD") to "2.89",
                    t(lang, "CAFE MOLIDO", "GROUND COFFEE") to "6.10",
                    t(lang, "MANZANAS", "APPLES") to "3.40",
                ).forEach { (name, price) ->
                    Row(Modifier.fillMaxWidth()) { Text(name, style = mono, modifier = Modifier.weight(1f)); Text(price, style = mono) }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text("TOTAL", style = mono.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                    Text("13.74", style = mono.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.height(12.dp))
                FakeQr(Modifier.size(170.dp))
                Spacer(Modifier.height(10.dp))
                Text(t(lang, "GRACIAS POR SU COMPRA", "THANK YOU FOR SHOPPING"), style = mono)
            }
            ScannerOverlay(Modifier.fillMaxSize(), animated = false)
        }
    }

    @Composable
    private fun FakeQr(modifier: Modifier) {
        val n = 25
        val random = java.util.Random(7)
        val cells = List(n * n) { random.nextBoolean() }
        Canvas(modifier) {
            val cell = size.width / n
            fun finder(x: Int, y: Int) {
                drawRect(Color.Black, Offset(x * cell, y * cell), Size(7 * cell, 7 * cell))
                drawRect(Color.White, Offset((x + 1) * cell, (y + 1) * cell), Size(5 * cell, 5 * cell))
                drawRect(Color.Black, Offset((x + 2) * cell, (y + 2) * cell), Size(3 * cell, 3 * cell))
            }
            for (y in 0 until n) for (x in 0 until n) {
                val inFinder = (x < 8 && y < 8) || (x >= n - 8 && y < 8) || (x < 8 && y >= n - 8)
                if (!inFinder && cells[y * n + x]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell, cell))
            }
            finder(0, 0); finder(n - 7, 0); finder(0, n - 7)
        }
    }

    @Test fun facturas_es() = facturas(PlayLang.ES)
    @Test fun facturas_en() = facturas(PlayLang.EN)

    // ---- 4. Descuentos y premios

    private fun descuentos(lang: PlayLang) = shot("04_descuentos", lang) {
        val cafes = t(lang, "Cafés", "Coffee")
        val supers = t(lang, "Supermercados", "Groceries")
        val fun_ = t(lang, "Entretenimiento", "Entertainment")
        val cafe = RewardsFixtures.merchant("m-cafe", "Café La Esquina", cafes)
        val market = RewardsFixtures.merchant("m-market", "Mercado Verde", supers)
        val cine = RewardsFixtures.merchant("m-cine", "Cine Plaza", fun_)
        val latte = RewardsFixtures.item("i-latte", cafe, t(lang, "Café latte", "Latte"), 350)
        val bono = RewardsFixtures.item("i-bono", market, t(lang, "Bono de \$5 en compras", "\$5 off your groceries"), 500, kind = RewardKind.MONTO)
        val entrada = RewardsFixtures.item("i-cine", cine, t(lang, "Entrada 2D", "2D movie ticket"), 900)
        val b20 = RewardsFixtures.item("b-20", cafe, t(lang, "20% de descuento", "20% off"), 0, kind = RewardKind.PORCENTAJE, free = true)
        val b10 = RewardsFixtures.item("b-10", market, t(lang, "10% en frutas y verduras", "10% off fruits and vegetables"), 0, kind = RewardKind.PORCENTAJE, free = true)
        val b15 = RewardsFixtures.item("b-15", cine, t(lang, "15% en combos", "15% off snack combos"), 0, kind = RewardKind.PORCENTAJE, free = true)
        val state = RewardsUiState(
            items = listOf(latte, bono, entrada),
            benefits = BenefitsResponse(unlocked = true, benefits = listOf(BenefitEntry(b20), BenefitEntry(b10), BenefitEntry(b15))),
            categoryInfo = listOf(MerchantCategory(cafes, "☕", 1), MerchantCategory(supers, "🛒", 2), MerchantCategory(fun_, "🎬", 3)),
            balance = RewardsFixtures.balance,
            hasLoaded = true,
            mode = RewardsMode.Benefits,
        )
        RewardsContent(state, object : RewardsActions {})
    }

    // Un poco más bajo: el borde de abajo cae en las imágenes de las tarjetas y no corta un texto a la mitad.
    @Test @Config(qualifiers = "w393dp-h728dp-xxhdpi") fun descuentos_es() = descuentos(PlayLang.ES)
    @Test @Config(qualifiers = "w393dp-h728dp-xxhdpi") fun descuentos_en() = descuentos(PlayLang.EN)

    // ---- 5. Presupuestos

    private fun presupuestos(lang: PlayLang) = shot("05_presupuestos", lang) {
        MainShell(selected = 2, onSelect = {}) {
            val budgets = GroupCData.progresses + listOf(
                BudgetProgress(GroupCData.budget("b5", TransactionCategory.UTILITIES.raw, "120"), BigDecimal("95.40")),
                BudgetProgress(GroupCData.budget("b6", TransactionCategory.HEALTH.raw, "60"), BigDecimal("18")),
            )
            BudgetsContent(budgets, isLoading = false, summary = null, cardHidden = true)
        }
    }

    @Test fun presupuestos_es() = presupuestos(PlayLang.ES)
    @Test fun presupuestos_en() = presupuestos(PlayLang.EN)

    // ---- 6. Metas de ahorro

    private fun metas(lang: PlayLang) = shot("06_metas", lang, advanceMs = 1200) {
        val goalsNow = Instant.parse("2026-12-09T15:00:00Z")
        val goals = listOf(
            GroupDFixtures.goal("g0", t(lang, "Fondo de emergencia", "Emergency fund"), "☂️", "1000", "620", "2027-03-31"),
            GroupDFixtures.goal("g1", t(lang, "Carro nuevo", "New car"), "🚗", "8000", "2350", "2028-06-30"),
            GroupDFixtures.goal("g2", t(lang, "Viaje a la playa", "Beach trip"), "🏖️", "600", "600", "2027-02-14"),
            GroupDFixtures.goal("g3", t(lang, "Laptop para estudiar", "Laptop for school"), "💻", "900", "310", "2027-08-31"),
        )
        val state = SavingsGoalsUiState(
            goals = goals,
            payYourselfFirst = true,
            roundUp = true,
            roundUpGoalId = "",
            pendingRoundUp = BigDecimal("3.40"),
            captions = mapOf("g0" to t(lang, "Escalón 2 de 4 · 1 mes de gastos", "Step 2 of 4 · 1 month of expenses")),
            now = goalsNow,
        )
        SavingsGoalsContent(state, onBack = {})
    }

    @Test fun metas_es() = metas(PlayLang.ES)
    @Test fun metas_en() = metas(PlayLang.EN)

    // ---- 7. Pregúntale a MonAvi (IA)

    private fun pregunta(lang: PlayLang) = shot("07_pregunta_ia", lang) {
        val created = Instant.parse("2026-12-09T15:00:00Z")
        val insights = listOf(
            AIInsight(
                "i1", GroupDFixtures.USER, InsightKind.SPENDING,
                t(lang, "Tu gasto en comida subió", "Your food spending went up"),
                t(
                    lang,
                    "Este mes llevas \$310 en comida, un 25% más que el mes pasado. Cocinar 2 veces más por semana te ahorraría unos \$60.",
                    "You've spent \$310 on food this month, 25% more than last month. Cooking 2 more times a week would save you about \$60.",
                ),
                false, created,
            ),
            AIInsight(
                "i2", GroupDFixtures.USER, InsightKind.SAVING,
                t(lang, "Vas bien con tu fondo", "Your emergency fund is on track"),
                t(
                    lang,
                    "Ya tienes \$620 en tu fondo de emergencia. Con \$50 por quincena completas el siguiente escalón en abril.",
                    "You already have \$620 in your emergency fund. With \$50 every payday you'll reach the next step in April.",
                ),
                false, created,
            ),
        )
        MainShell(selected = 3, onSelect = {}) {
            InsightsContent(
                InsightsUiState(
                    insights = insights,
                    question = t(lang, "¿Cuánto gasté en comida este mes?", "How much did I spend on food?"),
                    lastAnswer = t(
                        lang,
                        "Este mes gastaste \$310.40 en comida: \$180 en supermercado y \$130.40 en restaurantes.",
                        "This month you spent \$310.40 on food: \$180 at the supermarket and \$130.40 at restaurants.",
                    ),
                ),
            )
        }
    }

    @Test fun pregunta_es() = pregunta(PlayLang.ES)
    @Test fun pregunta_en() = pregunta(PlayLang.EN)
}
