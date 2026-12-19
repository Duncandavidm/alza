package app.monavi.system.reminders

import app.monavi.system.NotificationPrivacy
import android.Manifest
import android.app.NotificationChannel
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import app.monavi.MainActivity
import app.monavi.R
import app.monavi.core.i18n.tr
import app.monavi.core.notifications.NotificationManager
import app.monavi.features.settings.SettingsNotifications

/**
 * Muestra un [PlannedReminder] en la barra de notificaciones: el `UNMutableNotificationContent`
 * de iOS con su sonido (el del canal «Recordatorios»), sus botones (`UNNotificationCategory`) y
 * a dónde lleva al tocarlo (`userInfo["screen"]` → `NotificationRouter`).
 *
 * Sin permiso de notificaciones (Android 13+) no se muestra nada y nunca falla.
 */
object ReminderNotifier {
    /** Cada aviso se publica con su id como etiqueta y este número fijo. */
    const val NOTIFICATION_ID = 7341

    /** Toque en el aviso: abre MainActivity (singleTask) con el destino. */
    const val ACTION_OPEN = "app.monavi.reminders.OPEN"
    const val EXTRA_SCREEN = "screen"
    const val EXTRA_USER_INFO = "app.monavi.reminders.userInfo"
    const val EXTRA_REMINDER_ID = "app.monavi.reminders.id"

    /** Botón de un aviso: lo atiende [ReminderAlarmReceiver] sin abrir la app. */
    const val EXTRA_ACTION = "app.monavi.reminders.action"
    const val EXTRA_REMINDER_JSON = "app.monavi.reminders.json"

    /** Texto escrito en "Pagué otro monto" (`UNTextInputNotificationResponse.userText`). */
    const val KEY_TYPED_TEXT = "app.monavi.reminders.typedText"

    /** Lo pone [ReminderSystem]: con la app abierta, los avisos llegan callados (como iOS 1.0.3). */
    @Volatile var isAppInForeground: Boolean = false

    /** `authorizationStatus == .authorized`: el sistema deja mostrar avisos. */
    fun canPost(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    /** El canal «Recordatorios» (mismo id que Ajustes > Notificaciones) con el sonido de MonAvi. */
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(android.app.NotificationManager::class.java) ?: return
        manager.getNotificationChannel(SettingsNotifications.CHANNEL_ID)?.let { existing ->
            // Ya existe: solo se pone su nombre en el idioma de la app (el sonido no cambia).
            if (existing.name != tr("Recordatorios")) {
                existing.name = tr("Recordatorios")
                manager.createNotificationChannel(existing)
            }
            return
        }
        val sound = Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.monavi_alert}")
        val channel = NotificationChannel(SettingsNotifications.CHANNEL_ID, tr("Recordatorios"), android.app.NotificationManager.IMPORTANCE_HIGH).apply {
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

    fun post(context: Context, reminder: PlannedReminder) {
        val app = context.applicationContext
        if (!canPost(app)) return
        runCatching {
            ensureChannel(app)
            val presentation = NotificationManager.foregroundPresentation(reminder.id)
            val builder = NotificationCompat.Builder(app, SettingsNotifications.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(reminder.title)
                .setContentText(reminder.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.body))
                .setPriority(if (reminder.timeSensitive) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setWhen(reminder.fireAtEpochMillis)
                .setShowWhen(true)
                .setContentIntent(openIntent(app, reminder, reminder.userInfo["screen"]))
                // Con la app abierta: al centro de notificaciones sin sonar ni asomarse, salvo el
                // de prueba y el de "te sobró dinero" (`foregroundPresentation` de iOS).
                .setSilent(isAppInForeground && NotificationManager.Presentation.BANNER !in presentation)
            addActions(app, builder, reminder)
            NotificationPrivacy.apply(app, builder, SettingsNotifications.CHANNEL_ID)
            NotificationManagerCompat.from(app).notify(reminder.id, NOTIFICATION_ID, builder.build())
        }
    }

    /** `removeDeliveredNotifications(withIdentifiers:)`. */
    fun cancelDelivered(context: Context, ids: Collection<String>) {
        val manager = NotificationManagerCompat.from(context.applicationContext)
        ids.forEach { runCatching { manager.cancel(it, NOTIFICATION_ID) } }
    }

    private fun openIntent(context: Context, reminder: PlannedReminder, screen: String?): PendingIntent {
        val userInfo = Bundle().apply { reminder.userInfo.forEach { (k, v) -> putString(k, v) } }
        val intent = Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN)
            .setData(Uri.Builder().scheme(URI_SCHEME).authority("open").appendPath(reminder.id).appendPath(screen ?: "").build())
            .putExtra(EXTRA_REMINDER_ID, reminder.id)
            .putExtra(EXTRA_USER_INFO, userInfo)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (screen != null) intent.putExtra(EXTRA_SCREEN, screen)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun actionIntent(context: Context, reminder: PlannedReminder, action: String, mutable: Boolean): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
            .setAction(ReminderAlarmReceiver.ACTION_RESPOND)
            .setData(Uri.Builder().scheme(URI_SCHEME).authority("action").appendPath(action).appendPath(reminder.id).build())
            .putExtra(EXTRA_ACTION, action)
            .putExtra(EXTRA_REMINDER_JSON, reminder.toJson())
        val mutability = if (mutable && Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else if (mutable) 0 else PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or mutability)
    }

    private fun simple(context: Context, reminder: PlannedReminder, action: String, title: String) =
        NotificationCompat.Action.Builder(0, title, actionIntent(context, reminder, action, mutable = false))
            .setAuthenticationRequired(true)
            .build()

    /** `UNTextInputNotificationAction`: se escribe el monto en la misma notificación. */
    private fun textInput(context: Context, reminder: PlannedReminder, action: String, title: String, placeholder: String) =
        NotificationCompat.Action.Builder(0, title, actionIntent(context, reminder, action, mutable = true))
            .addRemoteInput(RemoteInput.Builder(KEY_TYPED_TEXT).setLabel(placeholder).build())
            .setAllowGeneratedReplies(false)
            .setAuthenticationRequired(true)
            .build()

    /**
     * Botones por categoría (registerNotificationCategories de iOS). Android muestra 3 como
     * máximo: en "¿Ya pagaste X este mes?" queda fuera «No es un gasto fijo» (se puede descartar
     * desde la tarjeta de Hoy).
     */
    private fun addActions(context: Context, builder: NotificationCompat.Builder, reminder: PlannedReminder) {
        when (reminder.category) {
            NotificationManager.recurringExpenseCategory -> {
                builder.addAction(simple(context, reminder, NotificationManager.recurringConfirmAction, tr("Sí, ya lo pagué")))
                builder.addAction(textInput(context, reminder, NotificationManager.recurringOtherAmountAction, tr("Pagué otro monto"), tr("Monto, ej. 52.30")))
                builder.addAction(simple(context, reminder, NotificationManager.recurringSnoozeAction, tr("Recordarme más tarde")))
            }
            NotificationManager.recurringIncomeCategory -> {
                builder.addAction(simple(context, reminder, NotificationManager.recurringConfirmAction, tr("Sí, ya lo recibí")))
                builder.addAction(textInput(context, reminder, NotificationManager.recurringOtherAmountAction, tr("Recibí otro monto"), tr("Monto, ej. 480")))
                builder.addAction(simple(context, reminder, NotificationManager.recurringSnoozeAction, tr("Recordarme más tarde")))
            }
            ReminderPlanner.SUGGESTED_CATEGORY -> {
                builder.addAction(simple(context, reminder, ReminderPlanner.SUGGESTED_SAME_ACTION, tr("Sí, el mismo monto")))
                builder.addAction(textInput(context, reminder, ReminderPlanner.SUGGESTED_OTHER_ACTION, tr("Sí, pero otro monto"), tr("Monto, ej. 52.30")))
                builder.addAction(simple(context, reminder, ReminderPlanner.SUGGESTED_NOT_YET_ACTION, tr("Aún no lo pago")))
            }
            ReminderPlanner.SAVINGS_CATEGORY -> {
                // "Sí, pasarlo a otra cuenta" abre la app (`.foreground` en iOS).
                builder.addAction(NotificationCompat.Action.Builder(0, tr("Sí, pasarlo a otra cuenta"), openIntent(context, reminder, "account_transfer")).build())
                builder.addAction(simple(context, reminder, ReminderPlanner.SAVINGS_NOT_YET_ACTION, tr("Aún no, pregúntame en una semana")))
            }
        }
    }

    private const val URI_SCHEME = "monavi-reminder"
}
