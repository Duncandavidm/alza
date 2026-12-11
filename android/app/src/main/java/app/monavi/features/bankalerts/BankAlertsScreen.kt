package app.monavi.features.bankalerts

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.monavi.core.AppCountry
import app.monavi.core.bankalerts.BankAlertParser
import app.monavi.core.i18n.tr
import app.monavi.features.settings.ButtonRow
import app.monavi.features.settings.SettingsPage
import app.monavi.features.settings.SettingsSection
import app.monavi.features.settings.Sep
import app.monavi.features.settings.TextRow
import app.monavi.features.settings.ToggleRow
import app.monavi.system.bankalerts.BankAlertsPrefs
import app.monavi.system.bankalerts.BankAppAllowlist
import app.monavi.system.bankalerts.BankAppKind
import app.monavi.system.bankalerts.BankAppRegion
import app.monavi.system.bankalerts.BankNotificationListener
import app.monavi.system.bankalerts.BankNotificationReader
import app.monavi.system.bankalerts.DetectedMovementActions
import app.monavi.ui.components.IosTextField
import app.monavi.ui.components.ListRow
import app.monavi.ui.components.MonAviButton
import app.monavi.ui.components.MonAviButtonStyle
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviDimens
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rounded
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import java.time.Instant

// Port de MonAvi/Features/BankAlerts/BankAlertsGuideView.swift. En iOS la guía arma una
// automatización de Atajos; en Android se da el acceso a notificaciones (con el aviso claro
// de qué se lee y por qué que pide Google Play) y se eligen las apps que se escuchan.

/** Una app permitida instalada en este teléfono, con su nombre visible. */
internal data class InstalledBankApp(val packageName: String, val label: String, val kind: BankAppKind, val region: BankAppRegion)

/** Las apps de la lista que están instaladas (primero las billeteras, luego las del país elegido). */
internal fun installedBankApps(context: Context): List<InstalledBankApp> {
    val country = if (AppCountry.current == AppCountry.COLOMBIA) BankAppRegion.COLOMBIA else BankAppRegion.PANAMA
    return BankAppAllowlist.apps.mapNotNull { app ->
        BankNotificationListener.appLabel(context, app.packageName)?.let { InstalledBankApp(app.packageName, it, app.kind, app.region) }
    }.sortedWith(compareBy({ it.kind != BankAppKind.WALLET }, { it.region != country && it.region != BankAppRegion.ANY }, { it.label.lowercase() }))
}

/** Ajustes > Automatizaciones > "Movimientos del banco, solos". */
@Composable
internal fun BankAlertsScreen(
    onBack: () -> Unit,
    onOpenPending: () -> Unit,
    onOpenCards: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { BankAlertsPrefs() }
    var enabled by remember { mutableStateOf(BankNotificationListener.isEnabled(context)) }
    // Al volver de Ajustes de Android: se lee de nuevo si el acceso está activado.
    LifecycleResumeEffect(Unit) {
        enabled = BankNotificationListener.isEnabled(context)
        onPauseOrDispose { }
    }
    val apps = remember { installedBankApps(context) }
    var appsVersion by remember { mutableIntStateOf(0) }
    val disabled = remember(appsVersion) { prefs.disabledPackages }
    var autoRegister by remember { mutableStateOf(prefs.walletAutoRegister) }
    val pending = rememberPendingMovements()

    SettingsPage(title = tr("Movimientos del banco"), onBack = onBack, large = false) {
        SettingsSection {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.NotificationsActive, null, tint = MonAviBrand.primary, modifier = Modifier.size(40.dp))
                Text(
                    tr("Tus movimientos del banco, solos"),
                    style = MonAviTheme.type.title2.rounded().weight(FontWeight.Bold),
                    color = MonAviTheme.colors.label,
                )
                Text(
                    tr("Cuando llega el aviso de tu banco o de tu app de pagos, MonAvi lo detecta y te pregunta si quieres registrarlo. Nada se guarda sin que lo confirmes."),
                    style = MonAviTheme.type.subheadline,
                    color = MonAviTheme.colors.secondaryLabel,
                )
            }
        }

        SettingsSection(header = tr("Cómo funciona")) {
            StepRow(1, tr("Llega la notificación de tu banco, de tu app de pagos o de tu billetera"))
            Sep()
            StepRow(2, tr("MonAvi lee el monto y el comercio en tu teléfono"))
            Sep()
            StepRow(3, tr("Te avisa «Pago detectado» o «Ingreso detectado»: tocas Registrar, Revisar o Descartar"))
        }

        if (enabled) {
            SettingsSection(
                header = tr("Acceso a notificaciones"),
                footer = tr("MonAvi solo lee las notificaciones de las apps encendidas abajo. Puedes quitar el acceso cuando quieras."),
            ) {
                ListRow(tr("Acceso a notificaciones activado"), icon = Icons.Filled.CheckCircle, titleColor = MonAviBrand.primary)
                Sep()
                ButtonRow(tr("Quitar el acceso en Ajustes de Android"), { BankNotificationListener.openSettings(context) }, icon = Icons.Filled.Settings)
            }
        } else {
            DisclosureSection(onAccept = { BankNotificationListener.openSettings(context) }, onDecline = onBack)
        }

        SettingsSection(
            header = tr("Apps que MonAvi escucha"),
            footer = if (apps.isEmpty()) null else tr("Solo se leen las apps encendidas. Las notificaciones de cualquier otra app se ignoran sin leerlas."),
        ) {
            if (apps.isEmpty()) {
                TextRow(
                    tr("No encontramos en este teléfono apps de bancos, de pagos o de billetera compatibles. Si tu banco no está, cuéntanos en Sugerencias."),
                    color = MonAviTheme.colors.secondaryLabel,
                    subheadline = true,
                )
            } else {
                apps.forEachIndexed { index, app ->
                    if (index > 0) Sep(icon = false)
                    ToggleRow(app.label, app.packageName !in disabled, { on ->
                        prefs.setListening(app.packageName, on)
                        appsVersion++
                    })
                }
            }
        }

        SettingsSection {
            ListRow(
                tr("Movimientos por confirmar"),
                icon = Icons.Filled.Inbox,
                value = if (pending.isEmpty()) null else pending.size.toString(),
                showsChevron = true,
                onClick = onOpenPending,
            )
        }

        SettingsSection(
            header = tr("Pagos con tu billetera"),
            footer = if (autoRegister) {
                tr("Cada pago se anota solo en la cuenta de esa tarjeta, con la categoría del comercio. Si parece repetido, te lo preguntamos.")
            } else {
                tr("Cada pago te llega como «Pago detectado» para que lo confirmes.")
            },
        ) {
            ToggleRow(tr("Anotar mis pagos automáticamente"), autoRegister, { on ->
                prefs.walletAutoRegister = on
                autoRegister = on
            })
        }

        SettingsSection(footer = tr("Mira o cambia a qué cuenta va cada tarjeta.")) {
            ListRow(tr("Tus tarjetas y sus cuentas"), icon = Icons.Filled.CreditCard, showsChevron = true, onClick = onOpenCards)
        }

        TestSection(context)

        SettingsSection(header = tr("Bueno saber")) {
            NoteRow(Icons.Filled.Lock, tr("El texto del aviso se lee en tu teléfono y no se guarda: solo el movimiento que confirmes."))
            Sep()
            NoteRow(Icons.Filled.PanTool, tr("Los códigos de seguridad, las compras rechazadas y las promociones se ignoran siempre."))
            Sep()
            NoteRow(Icons.Filled.FilterNone, tr("Si el mismo movimiento llega dos veces (la app del banco y la billetera), se cuenta una sola vez."))
            Sep()
            NoteRow(Icons.Filled.Info, tr("Si el teléfono cierra MonAvi para ahorrar batería o apagas las notificaciones de tu banco, puede faltar algún movimiento. Si falta uno, anótalo a mano."))
        }
    }
}

/**
 * El aviso claro antes de pedir el acceso (Google Play lo exige para el acceso a
 * notificaciones): qué se lee, para qué, qué se guarda y cómo apagarlo. «Aceptar»
 * solo abre la pantalla del sistema (la persona decide ahí); «Ahora no» cierra la
 * pantalla sin pedir nada, para que rechazar sea tan claro como aceptar.
 */
@Composable
private fun DisclosureSection(onAccept: () -> Unit, onDecline: () -> Unit) {
    val colors = MonAviTheme.colors
    SettingsSection(
        header = tr("Qué lee MonAvi y por qué"),
        footer = tr("Android te pedirá permitir el acceso a notificaciones para MonAvi. Puedes quitarlo cuando quieras."),
    ) {
        ListRow(tr("Acceso a notificaciones desactivado"), icon = Icons.Filled.NotificationsOff, iconTint = colors.secondaryLabel)
        Sep()
        NoteRow(Icons.Filled.NotificationsActive, tr("MonAvi lee el título y el texto de las notificaciones solo de las apps de bancos, de pagos y de billetera de la lista de abajo. Las de cualquier otra app (mensajes, correo, redes) se ignoran sin leerlas."), primary = true)
        Sep()
        NoteRow(Icons.Filled.PlayCircle, tr("Las usa para una sola cosa: encontrar el monto, el comercio y los últimos 4 dígitos de la tarjeta de cada compra, pago o dinero recibido, y preguntarte si quieres registrarlo."), primary = true)
        Sep()
        NoteRow(Icons.Filled.Lock, tr("Todo pasa en tu teléfono: el texto de la notificación no se guarda ni se envía a ningún servidor. Solo se guarda en tu cuenta el movimiento que confirmes (o el pago con tu billetera, si eliges anotarlo solo)."), primary = true)
        Sep()
        Box(Modifier.fillMaxWidth().padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MonAviButton(tr("Aceptar y activar el acceso"), onAccept, fillMaxWidth = true)
                MonAviButton(tr("Ahora no"), onDecline, style = MonAviButtonStyle.Borderless, fillMaxWidth = true)
            }
        }
    }
}

/** "Pruébalo": pega un aviso y mira si MonAvi lo lee (y te llega la notificación). */
@Composable
private fun TestSection(context: Context) {
    val scope = rememberCoroutineScope()
    var sampleText by rememberSaveable { mutableStateOf("Compra por B/.12.40 en CAFE LA ESQUINA con tarjeta terminada en 4021") }
    var testResult by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }
    SettingsSection(
        header = tr("Pruébalo"),
        footer = tr("Te llega la notificación «Pago detectado» y el movimiento queda en «Movimientos por confirmar». Si no lo quieres, descártalo."),
    ) {
        IosTextField(
            sampleText,
            { sampleText = it },
            placeholder = tr("Pega aquí un aviso de tu banco"),
            singleLine = false,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MonAviDimens.listRowMinHeight)
                .padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 11.dp),
        )
        Sep(icon = false)
        ButtonRow(
            if (isTesting) tr("Probando…") else tr("Probar con este aviso"),
            onClick = {
                scope.launch {
                    isTesting = true
                    val parsed = BankAlertParser.parse(sampleText)
                    testResult = if (parsed == null) {
                        tr("No encontramos un movimiento en ese texto. El aviso tiene que traer el monto con su moneda (B/., $ o USD) y decir si fue una compra, un pago o un dinero recibido.")
                    } else {
                        val movement = BankNotificationReader.movement(parsed, tr("Prueba"), Instant.now())
                        if (DetectedMovementActions.detect(context, movement) != null) {
                            tr("¡Listo! Te llegó «Pago detectado» y quedó en «Movimientos por confirmar».")
                        } else {
                            tr("Ya tienes uno igual por confirmar (el mismo monto hace pocos minutos).")
                        }
                    }
                    isTesting = false
                }
            },
            icon = Icons.Filled.PlayCircle,
            enabled = !isTesting && sampleText.isNotBlank(),
        )
        testResult?.let {
            Sep(icon = false)
            TextRow(it, color = MonAviTheme.colors.secondaryLabel, small = true)
        }
    }
}

/** Paso numerado (círculo con el número, como la guía de iOS). */
@Composable
private fun StepRow(number: Int, text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MonAviDimens.listRowMinHeight)
            .padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(22.dp).background(MonAviBrand.primary, CircleShape), contentAlignment = Alignment.Center) {
            Text(number.toString(), style = MonAviTheme.type.caption.weight(FontWeight.Bold), color = Color.White)
        }
        Spacer(Modifier.width(14.dp))
        Text(text, style = MonAviTheme.type.subheadline, color = MonAviTheme.colors.label)
    }
}

/** `Label(text, systemImage:)` con texto chico (secciones "Bueno saber" y el aviso de acceso). */
@Composable
private fun NoteRow(icon: ImageVector, text: String, primary: Boolean = false) {
    val colors = MonAviTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MonAviDimens.listRowMinHeight)
            .padding(horizontal = MonAviDimens.listRowHorizontalPadding, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, null, tint = if (primary) MonAviBrand.primary else colors.secondaryLabel, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(
            text,
            style = if (primary) MonAviTheme.type.subheadline else MonAviTheme.type.footnote,
            color = if (primary) colors.label else colors.secondaryLabel,
        )
    }
}
