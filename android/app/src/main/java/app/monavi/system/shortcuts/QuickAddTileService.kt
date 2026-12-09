package app.monavi.system.shortcuts

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.monavi.MainActivity
import app.monavi.R
import app.monavi.core.i18n.tr

/**
 * Mosaico "Anotar gasto" de Ajustes rápidos: el `QuickAddControl` del Centro de control de iOS
 * (InvoiceScanWidget.swift). Tocarlo cierra el panel y abre MonAvi en Anotar (monavi://add).
 */
class QuickAddTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        // Es un botón, no un interruptor: siempre "inactivo" (sin estado encendido/apagado).
        tile.state = Tile.STATE_INACTIVE
        // En el idioma de la app (el de la lista de mosaicos del sistema sigue al teléfono).
        tile.label = tr("Anotar gasto")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = getString(R.string.tile_quick_add_subtitle)
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val intent = quickAddIntent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14+: solo se acepta un PendingIntent.
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        const val QUICK_ADD_URL = "monavi://add"

        /** monavi://add hacia MainActivity (singleTask: si la app ya está abierta, llega a onNewIntent). */
        fun quickAddIntent(context: Context): Intent =
            Intent(Intent.ACTION_VIEW, Uri.parse(QUICK_ADD_URL), context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
