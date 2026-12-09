package app.monavi.features.settings

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.monavi.R
import app.monavi.core.i18n.tr

/** `UNAuthorizationStatus` reducido a lo que distingue Ajustes. */
enum class NotificationAuthStatus { NOT_DETERMINED, DENIED, AUTHORIZED }

/**
 * Lo de Core/NotificationManager.swift que usa Ajustes: estado del permiso, pedirlo, abrir los
 * ajustes del sistema y el aviso de prueba. Aquí solo se guardan las preferencias con las mismas
 * claves; los recordatorios los programa system/reminders (`ReminderSystem` vigila esas claves).
 */
object SettingsNotifications {
    /** Mismo `threadIdentifier` que iOS: un solo canal para los recordatorios. */
    const val CHANNEL_ID = "monavi-recordatorios"

    fun status(context: Context, prefs: SettingsPreferences): NotificationAuthStatus {
        if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            if (Build.VERSION.SDK_INT < 33 || hasPostPermission(context)) return NotificationAuthStatus.AUTHORIZED
        }
        if (Build.VERSION.SDK_INT >= 33 && !hasPostPermission(context) &&
            !prefs.bool(SettingsKeys.NOTIFICATIONS_PERMISSION_ASKED, false)
        ) {
            return NotificationAuthStatus.NOT_DETERMINED
        }
        return NotificationAuthStatus.DENIED
    }

    private fun hasPostPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** "Activar en Ajustes de iOS" → los ajustes de notificaciones de la app en Android. */
    fun openSystemSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        }
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val sound = Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.monavi_alert}")
        val channel = NotificationChannel(CHANNEL_ID, tr("Recordatorios"), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(
                sound,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    /** NotificationManager.sendTestNotification: llega a los 5 segundos con el sonido de MonAvi. */
    fun sendTestNotification(context: Context) {
        val app = context.applicationContext
        ensureChannel(app)
        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(tr("Hoy toca pagar la luz"))
            .setContentText(tr("Así te van a llegar los recordatorios de MonAvi: con este sonido y vibración."))
            .setStyle(NotificationCompat.BigTextStyle().bigText(tr("Así te van a llegar los recordatorios de MonAvi: con este sonido y vibración.")))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        Handler(Looper.getMainLooper()).postDelayed({
            if (hasPostPermission(app)) {
                runCatching { NotificationManagerCompat.from(app).notify(("test-" + System.nanoTime()).hashCode(), notification) }
            }
        }, 5_000)
    }
}
