package app.monavi

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import app.monavi.features.security.BiometricLock
import app.monavi.features.security.BiometricPromptAuthenticator
import app.monavi.ui.AppRoot
import app.monavi.ui.theme.MonAviTheme

/** FragmentActivity: BiometricPrompt (bloqueo con huella) la necesita. */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        BiometricLock.get(this).authenticator = BiometricPromptAuthenticator(this)
        setContent { MonAviTheme { AppRoot() } }
    }
}
