package app.monavi

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import app.monavi.features.dgi.MlKitQrScanner
import app.monavi.features.security.BiometricLock
import app.monavi.features.security.BiometricPromptAuthenticator
import app.monavi.system.reminders.ReminderIntents
import app.monavi.ui.AppRoot
import app.monavi.ui.main.AppLinks
import app.monavi.ui.theme.MonAviTheme
import kotlinx.coroutines.launch

/** FragmentActivity: BiometricPrompt (bloqueo con huella) la necesita. */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        BiometricLock.get(this).authenticator = BiometricPromptAuthenticator(this)
        // Solo el primer arranque: al recrearse (girar, tema) el pedido ya se atendió.
        if (savedInstanceState == null) handleIntent(intent)
        setContent { MonAviTheme { AppRoot() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /**
     * `.onOpenURL` de MonAviApp.swift → `NotificationRouter.handleOpenURL`: monavi://scan, add y
     * voice, y la factura en PDF o foto que llega por "Compartir → MonAvi" o "Abrir con".
     */
    private fun handleIntent(intent: Intent?) {
        intent ?: return
        // Toque en un aviso local (recordatorios): abre su destino (card_payment, scan_expense...).
        if (ReminderIntents.handle(intent)) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val data = intent.data ?: return
                if (data.scheme.equals("monavi", ignoreCase = true)) {
                    AppLinks.openUrl(data.toString())
                } else {
                    readSharedInvoice(data)
                }
            }
            Intent.ACTION_SEND -> sharedStream(intent)?.let(::readSharedInvoice)
        }
    }

    @Suppress("DEPRECATION")
    private fun sharedStream(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        } ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri

    /** Lee el QR de la factura mientras dura el permiso del archivo (InvoiceFileReader de iOS). */
    private fun readSharedInvoice(uri: Uri) {
        lifecycleScope.launch {
            val payload = runCatching { MlKitQrScanner.payloadFromFile(applicationContext, uri) }.getOrNull()
            AppLinks.receiveSharedInvoice(payload)
        }
    }
}
