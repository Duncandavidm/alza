package app.monavi.system

import android.content.Context
import androidx.core.app.NotificationCompat
import app.monavi.R
import app.monavi.core.i18n.tr

/**
 * Montos, comercios y últimos dígitos de tarjeta no se muestran en la pantalla
 * bloqueada cuando el teléfono oculta contenido sensible: ahí sale esta versión
 * sin detalles. Los botones que guardan algo piden desbloquear antes (Android 12+).
 */
object NotificationPrivacy {
    fun apply(context: Context, builder: NotificationCompat.Builder, channelId: String): NotificationCompat.Builder {
        val generic = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("MonAvi")
            .setContentText(tr("Tienes un aviso nuevo. Desbloquea para verlo."))
            .build()
        return builder
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(generic)
    }
}
