package app.monavi.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.unit.Dp
import app.monavi.core.i18n.tr
import app.monavi.ui.theme.IosMotion
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Fila que se desliza como en las listas de iOS (Core/UI/SwipeActionsRow.swift), para filas
 * que no están en una `List`:
 * - hacia la izquierda: «Eliminar» (deslizar hasta el final también elimina);
 * - hacia la derecha: «Editar», o un candado «Con factura» si `onEdit` es null.
 * El gesto solo se activa si el dedo va más en horizontal que en vertical (no estorba el scroll).
 */
@Composable
fun SwipeActionsRow(
    onEdit: (() -> Unit)?,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    rowBackground: Color = MonAviTheme.colors.systemBackground,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val actionWidth = with(density) { 88.dp.toPx() }
    val fullSwipe = with(density) { 190.dp.toPx() }
    val lockedPeek = with(density) { 96.dp.toPx() }
    val minimumDistance = with(density) { 14.dp.toPx() }
    val offset = remember { Animatable(0f) }
    val resting = remember { floatArrayOf(0f) }
    val scope = rememberCoroutineScope()
    val canEdit = onEdit != null

    fun settle(target: Float) {
        resting[0] = target
        scope.launch { offset.animateTo(target, IosMotion.snappy(0.25f)) }
    }

    val current = offset.value
    Box(
        modifier
            .clipToBounds()
            .semantics {
                customActions = buildList {
                    if (onEdit != null) add(CustomAccessibilityAction(tr("Editar")) { onEdit(); true })
                    add(CustomAccessibilityAction(tr("Eliminar")) { onDelete(); true })
                }
            }
            .pointerInput(canEdit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var dx = 0f
                    var dy = 0f
                    var horizontal: Boolean? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val delta = change.positionChange()
                        dx += delta.x
                        dy += delta.y
                        tracker.addPosition(change.uptimeMillis, change.position)
                        if (horizontal == null && (abs(dx) > minimumDistance || abs(dy) > minimumDistance)) {
                            horizontal = abs(dx) > abs(dy) * 1.4f
                            if (horizontal == false) return@awaitEachGesture
                        }
                        if (horizontal == true) {
                            change.consume()
                            var proposed = resting[0] + dx
                            if (!canEdit) proposed = min(proposed, lockedPeek)
                            scope.launch { offset.snapTo(proposed) }
                        }
                    }
                    if (horizontal != true) return@awaitEachGesture
                    // `predictedEndTranslation`: donde quedaría con la inercia del gesto.
                    val velocity = tracker.calculateVelocity().x
                    val predicted = resting[0] + dx + velocity * 0.2f
                    when {
                        predicted <= -fullSwipe -> { settle(0f); onDelete() }
                        predicted <= -actionWidth / 2 -> settle(-actionWidth)
                        predicted >= fullSwipe && onEdit != null -> { settle(0f); onEdit() }
                        predicted >= actionWidth / 2 && canEdit -> settle(actionWidth)
                        else -> settle(0f)
                    }
                }
            },
    ) {
        // Botones de atrás
        Row(Modifier.matchParentSize()) {
            if (current > 0f) {
                val width = with(density) { current.toDp() }
                if (onEdit != null) {
                    SwipeAction(Icons.Filled.Edit, tr("Editar"), MonAviBrand.primary, width) {
                        settle(0f)
                        onEdit()
                    }
                } else {
                    SwipeAction(Icons.Filled.Lock, tr("Con factura"), MonAviTheme.colors.systemGray, width, onClick = null)
                }
            }
            Spacer(Modifier.weight(1f))
            if (current < 0f) {
                SwipeAction(Icons.Filled.Delete, tr("Eliminar"), MonAviTheme.colors.systemRed, with(density) { (-current).toDp() }) {
                    settle(0f)
                    onDelete()
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(current.roundToInt(), 0) }
                .background(rowBackground),
        ) {
            content()
            if (resting[0] != 0f) {
                // Con la fila abierta, un toque la cierra en vez de abrir el movimiento.
                Box(
                    Modifier
                        .matchParentSize()
                        .clickable(remember { MutableInteractionSource() }, indication = null) { settle(0f) },
                )
            }
        }
    }
}

@Composable
private fun SwipeAction(icon: ImageVector, label: String, color: Color, width: Dp, onClick: (() -> Unit)?) {
    Column(
        Modifier
            .width(width)
            .fillMaxHeight()
            .background(color)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Text(label, style = MonAviTheme.type.caption2.weight(FontWeight.SemiBold), color = Color.White, maxLines = 1)
    }
}

/** Textos para eliminar o tocar un movimiento (Hoy y Resumen), iguales a iOS. */
object TransactionRowText {
    val deleteTitle: String get() = tr("¿Eliminar este movimiento?")

    fun deleteMessage(isFromInvoice: Boolean): String = if (isFromInvoice) {
        tr("Se borra de tus movimientos, su monto vuelve al saldo de la cuenta y se quita el cashback de esa factura.")
    } else {
        tr("Se borra de tus movimientos y su monto vuelve al saldo de la cuenta.")
    }

    val lockedTitle: String get() = tr("Movimiento con factura")
    val lockedMessage: String get() = tr("Este movimiento viene de una factura: el monto es el de la factura y no se puede cambiar. Puedes cambiar la categoría y la descripción, o eliminarlo (se quita su cashback).")
}
