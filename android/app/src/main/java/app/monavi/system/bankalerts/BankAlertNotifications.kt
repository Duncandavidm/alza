package app.monavi.system.bankalerts

import app.monavi.system.NotificationPrivacy
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.monavi.MainActivity
import app.monavi.R
import app.monavi.core.bankalerts.DetectedMovement
import app.monavi.core.i18n.tr

/**
 * Las notificaciones de MonAvi para los movimientos detectados (la parte de
 * UNUserNotificationCenter de DetectedMovementActions en iOS): «Pago
 * detectado… Toca para registrar» con los botones Registrar, Revisar y editar
 * y Descartar, y los avisos simples ("Gasto anotado ✓", "Listo ✓"…).
 * Tocar la notificación abre monavi://detected?id=… en MainActivity.
 */
object BankAlertNotifications {
    /** Mismo `threadIdentifier` que iOS. */
    const val CHANNEL_ID = "monavi-detectados"

    const val ACTION_REGISTER = "app.monavi.detected.REGISTER"
    const val ACTION_DISMISS = "app.monavi.detected.DISMISS"
    const val EXTRA_ID = "detectedId"

    private fun tag(id: String) = "detected-$id"

    private fun canPost(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.getNotificationChannel(CHANNEL_ID)?.let { existing ->
            // Ya existe: solo se ponen su nombre y descripción en el idioma de la app.
            if (existing.name != tr("Movimientos detectados")) {
                existing.name = tr("Movimientos detectados")
                existing.description = tr("Los pagos e ingresos que MonAvi lee de los avisos de tu banco o billetera.")
                manager.createNotificationChannel(existing)
            }
            return
        }
        val sound = Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.monavi_alert}")
        val channel = NotificationChannel(CHANNEL_ID, tr("Movimientos detectados"), NotificationManager.IMPORTANCE_HIGH).apply {
            description = tr("Los pagos e ingresos que MonAvi lee de los avisos de tu banco o billetera.")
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

    /** Abre MainActivity con un enlace monavi:// (singleTask: llega por onNewIntent si ya está abierta). */
    private fun openIntent(context: Context, url: String, requestCode: Int): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun actionIntent(context: Context, action: String, id: String): PendingIntent {
        val intent = Intent(context, DetectedMovementActionReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(context, (action + id).hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Botón que guarda algo: con el teléfono bloqueado pide desbloquear primero. */
    private fun lockedAction(title: String, intent: PendingIntent) =
        NotificationCompat.Action.Builder(0, title, intent).setAuthenticationRequired(true).build()

    /** «Pago detectado» / «Ingreso detectado»: "Café La Esquina · $12.40 (•4021) · Toca para registrar." */
    fun showDetected(context: Context, movement: DetectedMovement) {
        val app = context.applicationContext
        if (!canPost(app)) return
        ensureChannel(app)
        val body = movement.displayNotificationBody + if (movement.possibleDuplicate) {
            tr(" · Parece que ya lo anotaste: revísalo antes de guardarlo.")
        } else {
            tr(" · Toca para registrar.")
        }
        val review = openIntent(app, DetectedMovementLinks.reviewUrl(movement.id), tag(movement.id).hashCode())
        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(movement.displayNotificationTitle)
            .setContentText(body)
            .setSubText(movement.source)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setGroup(CHANNEL_ID)
            .setAutoCancel(true)
            .setContentIntent(review)
            .addAction(lockedAction(tr("Registrar"), actionIntent(app, ACTION_REGISTER, movement.id)))
            .addAction(0, tr("Revisar y editar"), review)
            .addAction(lockedAction(tr("Descartar"), actionIntent(app, ACTION_DISMISS, movement.id)))
            .let { NotificationPrivacy.apply(app, it, CHANNEL_ID) }
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(tag(movement.id), 0, notification) }
    }

    /** Un aviso simple (resultado de registrar desde la notificación o de anotar un pago solo). */
    fun showSimple(context: Context, tag: String, title: String, body: String, openUrl: String = "monavi://home") {
        val app = context.applicationContext
        if (!canPost(app)) return
        ensureChannel(app)
        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setGroup(CHANNEL_ID)
            .setAutoCancel(true)
            .setContentIntent(openIntent(app, openUrl, tag.hashCode()))
            .let { NotificationPrivacy.apply(app, it, CHANNEL_ID) }
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(tag, 0, notification) }
    }

    fun cancelDetected(context: Context, id: String) {
        runCatching { NotificationManagerCompat.from(context.applicationContext).cancel(tag(id), 0) }
    }
}
