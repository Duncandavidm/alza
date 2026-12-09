package app.monavi.features.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import app.monavi.data.model.ConsentPurpose
import app.monavi.features.security.BiometricLock
import app.monavi.data.model.FeedbackSuggestion
import app.monavi.data.model.IncomeStatus
import app.monavi.data.model.MaritalStatus
import app.monavi.data.model.ProfileGender
import app.monavi.data.model.ReferralSummary
import app.monavi.data.model.SubscriptionStatus
import app.monavi.data.model.UserCategory
import app.monavi.data.model.UserCategoryKind
import app.monavi.ui.main.MainShell
import app.monavi.ui.theme.MonAviTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.math.BigDecimal
import java.time.Instant

/**
 * Capturas de Ajustes (grupo F) a 393x852 dp, con datos falsos y sin Supabase.
 * `./gradlew :app:recordRoborazziDebug` → PNG en android/screenshots-f/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class SettingsScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File =
        System.getProperty("roborazzi.output.dir")?.let { File(it).parentFile?.resolve("screenshots-f") } ?: File("../screenshots-f")

    private fun shot(
        name: String,
        dark: Boolean = false,
        scrollTo: String? = null,
        content: @Composable () -> Unit,
    ) {
        compose.mainClock.autoAdvance = false
        compose.setContent { MonAviTheme(darkTheme = dark) { content() } }
        compose.mainClock.advanceTimeBy(600)
        if (scrollTo != null) {
            // Desplazamiento determinista: performScrollToNode se queda en bucle con el reloj pausado.
            val target = compose.onAllNodes(hasText(scrollTo), useUnmergedTree = true).fetchSemanticsNodes().first()
            val topPx = 64f * compose.activity.resources.displayMetrics.density
            val dy = target.positionInRoot.y - topPx
            compose.mainClock.autoAdvance = true
            compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, dy) }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            compose.mainClock.advanceTimeBy(600)
        }
        compose.onRoot().captureRoboImage(File(outDir, "$name.png").path)
    }

    private val rootState = SettingsUiState(
        notificationStatus = NotificationAuthStatus.AUTHORIZED,
        consents = mapOf(
            ConsentPurpose.ESTUDIO_MERCADO to ConsentRowState(granted = true, isLoaded = true),
            ConsentPurpose.OFERTAS to ConsentRowState(granted = false, isLoaded = true),
            ConsentPurpose.IA to ConsentRowState(granted = true, isLoaded = true),
        ),
        subscription = SubscriptionStatus.Active(Instant.parse("2026-12-28T15:00:00Z")),
    )

    @Composable
    private fun Root(state: SettingsUiState = rootState) {
        MainShell(selected = 4, onSelect = {}) { SettingsContent(state, SettingsActions()) }
    }

    // ---------- Ajustes (raíz), de arriba a abajo ----------

    @Test fun root_1_top() = shot("f01_ajustes_1_arriba") { Root() }

    @Test fun root_2_hoy() = shot("f02_ajustes_2_pantalla_hoy", scrollTo = "PANTALLA HOY") { Root() }

    @Test fun root_3_notifications() = shot("f03_ajustes_3_notificaciones", scrollTo = "NOTIFICACIONES") { Root() }

    @Test fun root_4_lists() = shot("f04_ajustes_4_listas", scrollTo = "Cuentas") { Root() }

    @Test fun root_5_privacy() = shot("f05_ajustes_5_privacidad", scrollTo = "PRIVACIDAD") { Root() }

    @Test fun root_6_legal() = shot("f06_ajustes_6_legal", scrollTo = "LEGAL Y AYUDA") { Root() }

    @Test fun root_7_bottom() = shot("f07_ajustes_7_suscripcion", scrollTo = "SUSCRIPCIÓN") { Root() }

    @Test fun root_notifications_off() = shot("f08_ajustes_notificaciones_sin_permiso", scrollTo = "NOTIFICACIONES") {
        Root(rootState.copy(notificationStatus = NotificationAuthStatus.NOT_DETERMINED, dailyLogReminder = false, reminderLeadDays = 1))
    }

    @Test fun root_dark() = shot("f09_ajustes_oscuro", dark = true) { Root() }

    // ---------- Mi perfil ----------

    private val profile = ProfileUiState(
        email = "maria.gonzalez@correo.com",
        signInMethod = "Correo y contraseña",
        isEmailVerified = false,
        fullName = "María González",
        phone = "+507 6123-4567",
        age = 34,
        gender = ProfileGender.FEMENINO,
        maritalStatus = MaritalStatus.CASADO,
        dependentsCount = 2,
        occupation = "Dueña de un negocio",
    )

    @Test fun profile_top() = shot("f10_mi_perfil_1") { ProfileSettingsContent(profile, onBack = {}, actions = ProfileActions()) }

    @Test fun profile_bottom() = shot("f11_mi_perfil_2", scrollTo = "Eliminar cuenta") {
        ProfileSettingsContent(profile.copy(isEmailVerified = true, didSave = true, phone = "12"), onBack = {}, actions = ProfileActions())
    }

    // ---------- Invita amigos ----------

    private val referral = ReferralUiState(
        summary = ReferralSummary(code = "MARIA7", invited = 3, rewarded = 2, pending = 1, pointsEarned = 200, canApplyCode = true),
    )

    @Test fun referral() = shot("f12_invita_amigos_1") { ReferralContent(referral, onBack = {}, actions = ReferralActions()) }

    @Test fun referral_bottom() = shot("f13_invita_amigos_2", scrollTo = "Usar código") {
        ReferralContent(referral.copy(codeInput = "ABC123"), onBack = {}, actions = ReferralActions())
    }

    @Test fun referral_loading() = shot("f14_invita_amigos_cargando") { ReferralContent(ReferralUiState(), onBack = {}, actions = ReferralActions()) }

    @Test fun referral_error() = shot("f15_invita_amigos_error") {
        ReferralContent(
            ReferralUiState(loadErrorMessage = "No se pudo cargar tu código. Revisa tu conexión e inténtalo de nuevo."),
            onBack = {},
            actions = ReferralActions(),
        )
    }

    // ---------- Verificar ingresos ----------

    @Test fun income() = shot("f16_verificar_ingresos") {
        IncomeVerificationContent(
            IncomeVerificationUiState(
                status = IncomeStatus(cap = BigDecimal(3000), income30d = BigDecimal("4250.00"), inReview = false),
                hasFile = true,
                consent = true,
            ),
            onBack = {},
            actions = IncomeVerificationActions(),
        )
    }

    // ---------- Categorías ----------

    private val categories = listOf(
        UserCategory(id = "1", name = "Gimnasio", emoji = "🏋️", kind = UserCategoryKind.GASTO),
        UserCategory(id = "2", name = "Ventas en línea", emoji = "💻", kind = UserCategoryKind.INGRESO),
        UserCategory(id = "3", name = "Mascota", emoji = "🐶", kind = UserCategoryKind.AMBOS),
    )

    @Test fun categories() = shot("f17_categorias") { CategoriesContent(CategoriesUiState(categories), onBack = {}) }

    @Test fun categories_empty() = shot("f18_categorias_vacia") { CategoriesContent(CategoriesUiState(), onBack = {}) }

    @Test fun category_editor() = shot("f19_categoria_nueva") {
        UserCategoryEditorContent(
            isNew = true, name = "Gimnasio", onNameChange = {}, kind = UserCategoryKind.GASTO, onKindChange = {},
            emoji = "🏋️", onEmojiPick = {}, customEmoji = "", onCustomEmojiChange = {}, canSave = true,
            errorMessage = null, onCancel = {}, onSave = {},
        )
    }

    // ---------- Exportar / Importar, Sugerencias, Seguridad, Eliminar cuenta ----------

    @Test fun data_portability() = shot("f20_exportar_importar") {
        DataPortabilityContent(
            DataPortabilityUiState(exportFileName = "monavi-export-1796000000.csv", importSummary = "Se importaron 42 movimientos y 3 recurrentes."),
            onBack = {},
        )
    }

    @Test fun feedback() = shot("f21_sugerencias") {
        FeedbackContent(
            FeedbackUiState(
                suggestions = listOf(
                    FeedbackSuggestion("1", "u", "Que se pueda compartir un presupuesto con mi pareja.", Instant.parse("2026-11-28T20:45:00Z")),
                    FeedbackSuggestion("2", "u", "Modo oscuro para los widgets.", Instant.parse("2026-11-02T14:10:00Z")),
                ),
            ),
            onBack = {},
        )
    }

    @Test fun security() = shot("f22_seguridad") {
        // La pantalla de features/security con un candado en memoria (huella, ya activado).
        val store = object : BiometricLock.Store {
            override fun enabled(): Boolean = true
            override fun setEnabled(value: Boolean) {}
        }
        SecuritySettingsRoute(onBack = {}, lock = BiometricLock(store, { BiometricLock.Kind.Fingerprint }))
    }

    @Test fun delete_account() = shot("f23_eliminar_cuenta") {
        DeleteAccountContent("ELIMINAR", {}, isDeleting = false, errorMessage = null, onBack = {}, onDelete = {})
    }

    // ---------- Otras ----------

    @Test fun market_study() = shot("f24_estudio_de_mercado") {
        MarketStudyConsentContent(false, {}, isSaving = false, errorMessage = null, onAccept = {}, onDecline = {}, onClose = {}, onPrivacyPolicy = {})
    }

    @Test fun coming_soon() = shot("f25_proximamente_movimientos_banco") {
        MainShell(selected = 4, onSelect = {}) { ComingSoonScreen("Movimientos del banco", onBack = {}, icon = Icons.Filled.NotificationsActive, inline = true) }
    }

    @Test fun alert() = shot("f26_alerta") {
        Box(Modifier.fillMaxSize()) {
            ReferralContent(referral, onBack = {}, actions = ReferralActions())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                IosAlertCard(
                    "¡Listo!",
                    "Ganarás \$0.50 de cashback cuando registres tu primera factura y se confirme.",
                    listOf(AlertButton("OK", bold = true) {}),
                )
            }
        }
    }

    @Test fun import_sheet() = shot("f27_importar_csv") {
        ImportConfirmContent("monavi-export.csv", emptyList(), null, {}, {}, {})
    }
}
