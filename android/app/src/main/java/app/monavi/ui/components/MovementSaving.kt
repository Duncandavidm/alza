package app.monavi.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.R
import app.monavi.core.i18n.AppLanguage
import app.monavi.core.i18n.tr
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.IosMotion
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviShapes
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.systemFont
import app.monavi.ui.theme.tracking
import app.monavi.ui.theme.weight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor
import kotlin.math.sin

/**
 * Al guardar un gasto (Features/Dashboard/CartLoadingView.swift): el emoji cae dentro de un
 * carrito que se mece y se va "llenando" de color.
 */
@Composable
fun CartLoadingView(
    itemEmoji: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    val colors = MonAviTheme.colors
    val cartSize = 72.dp
    val itemOffset = remember { Animatable(-90f) }
    val itemOpacity = remember { Animatable(0f) }
    val itemScale = remember { Animatable(0.6f) }
    val fill = remember { Animatable(0f) }
    val rock = rememberInfiniteTransition(label = "cartRock").animateFloat(
        initialValue = -4f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(tween(400, easing = IosMotion.easeInOutCurve), RepeatMode.Reverse),
        label = "rock",
    )
    LaunchedEffect(Unit) {
        val spring = IosMotion.interpolatingSpring<Float>(stiffness = 170f, damping = 12f)
        launch { delay(100); itemOffset.animateTo(4f, spring) }
        launch { delay(100); itemScale.animateTo(1f, spring) }
        launch { delay(100); itemOpacity.animateTo(1f, spring) }
        launch { delay(550); itemOffset.animateTo(-6f, IosMotion.easeIn(0.25f)) }
        launch { delay(550); itemOpacity.animateTo(0f, IosMotion.easeIn(0.25f)) }
        launch { fill.animateTo(1f, IosMotion.easeInOut(1.1f)) }
    }
    Column(
        modifier
            .iosShadow(Color.Black.copy(alpha = 0.33f), radius = 12.dp, y = 4.dp, shape = MonAviShapes.xxl)
            .clip(MonAviShapes.xxl)
            .background(colors.regularMaterial)
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(Modifier.height(cartSize + 40.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(cartSize)
                    .graphicsLayer {
                        rotationZ = rock.value
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    },
            ) {
                Icon(Icons.Filled.ShoppingCart, contentDescription = null, tint = colors.tertiarySystemFill, modifier = Modifier.size(cartSize))
                Icon(
                    Icons.Filled.ShoppingCart,
                    contentDescription = null,
                    tint = MonAviBrand.primary,
                    modifier = Modifier
                        .size(cartSize)
                        .drawWithContent {
                            val visible = size.height * fill.value
                            clipRect(top = size.height - visible) { this@drawWithContent.drawContent() }
                        },
                )
            }
            Text(
                itemEmoji,
                fontSize = 30.sp,
                modifier = Modifier.graphicsLayer {
                    translationY = itemOffset.value * density
                    scaleX = itemScale.value
                    scaleY = itemScale.value
                    alpha = itemOpacity.value.coerceIn(0f, 1f)
                },
            )
        }
        Text(
            message,
            style = MonAviTheme.type.subheadline.weight(FontWeight.Medium),
            color = colors.secondaryLabel,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Al guardar un ingreso (Features/Dashboard/ReceiptStampView.swift): un recibo sale de una
 * impresora y le cae el sello de PAGADO. El papel siempre es blanco con tinta negra.
 *
 * @param amountText el total ya formateado (`amount.formatted(.appCurrency)`).
 * @param dateText fecha y hora impresas (por defecto, ahora).
 */
@Composable
fun ReceiptStampView(
    description: String,
    amountText: String,
    message: String,
    modifier: Modifier = Modifier,
    dateText: String = remember { receiptDateFormatter.format(LocalDateTime.now()) },
    playFeedback: Boolean = true,
) {
    val colors = MonAviTheme.colors
    val feedback = rememberCelebrationFeedback()
    val receiptWidth = 220.dp
    val maxReceiptHeight = 228.dp
    val printerHeight = 34.dp
    val slotOverlap = 6.dp
    val ink = Color.Black.copy(alpha = 0.88f)
    val fadedInk = Color.Black.copy(alpha = 0.55f)

    val receiptProgress = remember { Animatable(0f) }
    val stampScale = remember { Animatable(1.8f) }
    val stampOpacity = remember { Animatable(0f) }
    val stampRotation = remember { Animatable(-24f) }
    LaunchedEffect(Unit) {
        launch { receiptProgress.animateTo(1f, IosMotion.easeOut(0.9f)) }
        val spring = IosMotion.interpolatingSpring<Float>(stiffness = 200f, damping = 13f)
        launch { delay(850); stampScale.animateTo(1f, spring) }
        launch { delay(850); stampOpacity.animateTo(0.92f, spring) }
        launch { delay(850); stampRotation.animateTo(-10f, spring) }
        // Vibración + sonido justo cuando cae el sello.
        launch { delay(850); if (playFeedback) feedback.playIncome() }
    }

    val a11y = tr("Recibo de pago de MonAvi. %@. Total %@. Pagado.", description.ifEmpty { tr("Pago recibido") }, amountText)
    Column(
        modifier
            .padding(horizontal = 24.dp)
            .iosShadow(Color.Black.copy(alpha = 0.28f), radius = 24.dp, y = 10.dp, shape = MonAviShapes.sheet)
            .clip(MonAviShapes.sheet)
            .background(colors.systemBackground)
            .border(1.dp, colors.label.copy(alpha = 0.08f), MonAviShapes.sheet)
            .padding(start = 26.dp, end = 26.dp, top = 24.dp, bottom = 22.dp)
            .clearAndSetSemantics { contentDescription = a11y },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Box(Modifier.size(receiptWidth + 28.dp, printerHeight - slotOverlap + maxReceiptHeight), contentAlignment = Alignment.TopCenter) {
            // Papel (crece desde arriba, recortado a la altura impresa)
            Box(
                Modifier
                    .offset(y = printerHeight - slotOverlap)
                    .size(receiptWidth, maxReceiptHeight * receiptProgress.value)
                    .iosShadow(Color.Black.copy(alpha = 0.18f), radius = 4.dp, y = 3.dp)
                    .clipToBounds(),
                contentAlignment = Alignment.TopCenter,
            ) {
                ReceiptPaper(
                    description = description,
                    amountText = amountText,
                    dateText = dateText,
                    ink = ink,
                    fadedInk = fadedInk,
                    width = receiptWidth,
                    height = maxReceiptHeight,
                    stamp = {
                        Text(
                            tr("PAGADO"),
                            style = systemFont(24f, FontWeight.Black, rounded = true).tracking(2.sp),
                            color = StampGreen,
                            modifier = Modifier
                                .graphicsLayer {
                                    rotationZ = stampRotation.value
                                    scaleX = stampScale.value
                                    scaleY = stampScale.value
                                    alpha = stampOpacity.value.coerceIn(0f, 1f)
                                }
                                .border(3.dp, StampGreen, androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                                .padding(horizontal = 12.dp, vertical = 3.dp),
                        )
                    },
                )
            }
            Printer(receiptWidth = receiptWidth, height = printerHeight)
        }
        Row(
            Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IosActivityIndicator(size = 16.dp)
            Text(
                message,
                style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold),
                color = colors.secondaryLabel,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private val StampGreen = Color(red = 0f, green = 0.58f, blue = 0.40f)

private val receiptDateFormatter: DateTimeFormatter
    get() = if (AppLanguage.current == AppLanguage.ENGLISH) {
        DateTimeFormatter.ofPattern("M/d/yyyy, h:mm a", Locale.US)
    } else {
        DateTimeFormatter.ofPattern("d/M/yyyy, h:mm a", Locale.forLanguageTag("es-PA"))
    }

@Composable
private fun Printer(receiptWidth: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp) {
    val shape = ContinuousRoundedShape(10.dp)
    Box(
        Modifier
            .size(receiptWidth + 28.dp, height)
            .iosShadow(Color.Black.copy(alpha = 0.25f), radius = 3.dp, y = 2.dp, shape = shape)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0.30f, 0.30f, 0.30f), Color(0.16f, 0.16f, 0.16f)))),
    ) {
        // Ranura por donde sale el papel.
        Box(
            Modifier
                .align(Alignment.Center)
                .offset(y = height / 2 - 8.dp)
                .size(receiptWidth + 6.dp, 5.dp)
                .background(Color.Black, MonAviShapes.capsule),
        )
        // Luz verde de "imprimiendo".
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = 12.dp)
                .size(6.dp)
                .iosShadow(StampGreen.copy(alpha = 0.8f), radius = 3.dp, shape = CircleShape)
                .background(StampGreen, CircleShape),
        )
    }
}

/** Rectángulo con el borde inferior en zigzag (11 dientes de 8 dp), como un recibo térmico. */
private val ReceiptShape = GenericShape { size, _ ->
    val teeth = 11
    val toothHeight = 8f * (size.width / 220f) // 8 pt en un papel de 220 pt
    val bodyBottom = size.height - toothHeight
    val step = size.width / teeth
    moveTo(0f, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width, bodyBottom)
    var x = size.width
    repeat(teeth) {
        lineTo(x - step / 2f, bodyBottom + toothHeight)
        lineTo(x - step, bodyBottom)
        x -= step
    }
    lineTo(0f, bodyBottom)
    close()
}

@Composable
private fun ReceiptPaper(
    description: String,
    amountText: String,
    dateText: String,
    ink: Color,
    fadedInk: Color,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    stamp: @Composable BoxScope.() -> Unit,
) {
    Box(
        Modifier
            .size(width, height)
            .clip(ReceiptShape)
            .background(Color.White),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("MonAvi", style = systemFont(17f, FontWeight.Black, monospaced = true), color = ink)
                    Text(tr("RECIBO DE PAGO"), style = systemFont(9f, FontWeight.SemiBold, monospaced = true).tracking(1.sp), color = fadedInk)
                }
                Image(
                    painterResource(R.drawable.monavi_mark_color),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(22.dp),
                )
            }
            DashedLine(fadedInk)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    description.ifEmpty { tr("Pago recibido") },
                    style = systemFont(11f, FontWeight.Medium, monospaced = true),
                    color = ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row {
                    val style = systemFont(10f, monospaced = true)
                    Text(tr("FECHA"), style = style, color = fadedInk)
                    Spacer(Modifier.weight(1f))
                    Text(dateText, style = style, color = fadedInk)
                }
            }
            DashedLine(fadedInk)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(tr("TOTAL"), style = systemFont(12f, FontWeight.Bold, monospaced = true), color = ink)
                Spacer(Modifier.weight(1f))
                Text(amountText, style = systemFont(15f, FontWeight.ExtraBold, monospaced = true), color = ink, maxLines = 1)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp)) { stamp() }
    }
}

@Composable
private fun DashedLine(color: Color) {
    Canvas(Modifier.fillMaxWidth().height(1.dp)) {
        val px = 3.dp.toPx()
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2),
            end = Offset(size.width, size.height / 2),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(px, px)),
        )
    }
}

/**
 * Fondo sutil de billetes flotando hacia arriba (FloatingBillsBackground.swift), solo detrás
 * del recibo al registrar un ingreso. Nunca pasa de ~0.14 de opacidad.
 */
@Composable
fun FloatingBillsBackground(modifier: Modifier = Modifier) {
    val emojis = remember { listOf("💵", "💸", "💵", "💰", "💵", "💸") }
    val time by rememberFrameTime(absolute = true)
    Canvas(modifier.fillMaxSize().clearAndSetSemantics { }) {
        val pt = 1.dp.toPx()
        emojis.forEachIndexed { index, emoji ->
            val seed = index.toDouble()
            val duration = 6.5 + (seed * 1.7) % 3
            val phase = seed / emojis.size
            val progress = ((time / duration) + phase) % 1.0
            val noise = sin(seed * 12.9898) * 43758.5453
            val baseX = size.width * (0.1 + 0.8 * (noise - floor(noise)))
            val sway = sin((progress + phase) * 2 * Math.PI * 2) * 16 * pt
            val y = size.height * (1.08 - progress * 1.16)
            val opacity = sin(progress * Math.PI) * 0.14
            val rotation = sin((progress + phase) * 2 * Math.PI) * 12
            val center = Offset((baseX + sway).toFloat(), y.toFloat())
            rotate(rotation.toFloat(), center) {
                drawCenteredText(emoji, center, 20f * pt, alpha = maxOf(0.0, opacity).toFloat())
            }
        }
    }
}

/**
 * Qué animación mostrar al guardar un movimiento (MovementSavingOverlay.swift): recibo con
 * sello cuando entra dinero, carrito cuando sale. Va encima del formulario, con el fondo
 * oscurecido al 35 %.
 *
 * @param movementName nombre del tipo ("Gasto", "Pago a proveedor"...); el mensaje usa su minúscula.
 */
@Composable
fun MovementSavingOverlay(
    isIncome: Boolean,
    itemEmoji: String,
    description: String,
    amountText: String,
    movementName: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        if (isIncome) {
            FloatingBillsBackground()
            ReceiptStampView(description = description, amountText = amountText, message = tr("Imprimiendo tu recibo..."))
        } else {
            CartLoadingView(itemEmoji = itemEmoji, message = tr("Anotando tu %@...", movementName.lowercase(AppLanguage.current.formattingLocale)))
        }
    }
}

object MovementSavingTiming {
    /** Mínimo antes de cerrar, para que la animación no se sienta cortada. */
    fun minDisplayMillis(isIncome: Boolean): Long = if (isIncome) 1_600 else 1_200
}
