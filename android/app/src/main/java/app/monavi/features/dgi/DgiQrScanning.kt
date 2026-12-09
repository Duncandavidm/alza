package app.monavi.features.dgi

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import app.monavi.core.dgi.InvoiceFileReader
import app.monavi.core.i18n.tr
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.math.min

// Port de MonAvi/Features/DgiReceipts/DgiQRScanning.swift e InvoiceFileReader.swift: cámara con
// CameraX + ML Kit (modelo incluido en la app), QR desde una foto y facturas en PDF o imagen.

/**
 * Cómo se lee un QR: la cámara en vivo, una foto o un archivo. Detrás de una interfaz para que las
 * capturas y las pruebas usen un falso ([LocalQrScanner]).
 */
interface QrScanner {
    /** Vista previa de la cámara; llama a [onScan] con cada QR nuevo y a [onError] si falla. */
    @Composable
    fun CameraPreview(modifier: Modifier, onScan: (String) -> Unit, onError: (String) -> Unit)

    /** QR de una foto de la galería (null si no hay). */
    suspend fun scanImage(context: Context, uri: Uri): String?

    /** El enlace de la DGI de una factura en PDF o imagen (null si no se encuentra). */
    suspend fun payloadFromFile(context: Context, uri: Uri): String?
}

val LocalQrScanner = staticCompositionLocalOf<QrScanner> { MlKitQrScanner }

private suspend fun <T> Task<T>.await(): T? = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resume(null) }
    addOnCanceledListener { continuation.resume(null) }
}

/** CameraX + ML Kit (barcode-scanning con modelo incluido, text-recognition para el texto). */
object MlKitQrScanner : QrScanner {
    private val options = BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()

    @Composable
    override fun CameraPreview(modifier: Modifier, onScan: (String) -> Unit, onError: (String) -> Unit) {
        val context = LocalContext.current
        var granted by remember {
            mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
        }
        val currentError by rememberUpdatedState(onError)
        // Como iOS: el permiso se pide al abrir la cámara por primera vez.
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            granted = ok
            if (!ok) currentError(tr("No se pudo acceder a la cámara."))
        }
        LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
        Box(modifier.background(Color.Black)) {
            if (granted) LiveCamera(Modifier.fillMaxSize(), onScan, onError)
            ScannerOverlay(Modifier.fillMaxSize())
        }
    }

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    @Composable
    private fun LiveCamera(modifier: Modifier, onScan: (String) -> Unit, onError: (String) -> Unit) {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val view = LocalView.current
        val currentScan by rememberUpdatedState(onScan)
        val currentError by rememberUpdatedState(onError)
        val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
        DisposableEffect(lifecycleOwner) {
            val executor = Executors.newSingleThreadExecutor()
            val scanner = BarcodeScanning.getClient(options)
            val providerFuture = ProcessCameraProvider.getInstance(context)
            var lastPayload: String? = null
            var lastScanAt = 0L
            providerFuture.addListener({
                val provider = runCatching { providerFuture.get() }.getOrNull() ?: run {
                    currentError(tr("No se pudo acceder a la cámara."))
                    return@addListener
                }
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { proxy ->
                    val media = proxy.image
                    if (media == null) {
                        proxy.close()
                        return@setAnalyzer
                    }
                    scanner.process(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees))
                        .addOnSuccessListener { codes ->
                            val payload = codes.firstOrNull { it.format == Barcode.FORMAT_QR_CODE }?.rawValue ?: return@addOnSuccessListener
                            val now = System.currentTimeMillis()
                            // El mismo código en menos de 3 s se ignora.
                            if (payload == lastPayload && now - lastScanAt < 3_000) return@addOnSuccessListener
                            lastPayload = payload
                            lastScanAt = now
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            currentScan(payload)
                        }
                        .addOnCompleteListener { proxy.close() }
                }
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }.onFailure { currentError(tr("No se pudo configurar el escaneo.")) }
            }, ContextCompat.getMainExecutor(context))
            onDispose {
                runCatching { providerFuture.get().unbindAll() }
                scanner.close()
                executor.shutdown()
            }
        }
        AndroidView(factory = { previewView }, modifier = modifier)
    }

    override suspend fun scanImage(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        val image = runCatching { InputImage.fromFilePath(context, uri) }.getOrNull() ?: return@withContext null
        scan(image)
    }

    private suspend fun scan(image: InputImage): String? {
        val scanner = BarcodeScanning.getClient(options)
        return try {
            scanner.process(image).await()?.firstOrNull { it.format == Barcode.FORMAT_QR_CODE }?.rawValue
        } finally {
            scanner.close()
        }
    }

    private suspend fun recognizeText(bitmap: Bitmap): String? {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()?.text
        } finally {
            recognizer.close()
        }
    }

    /**
     * En orden (como iOS): el enlace de la DGI escrito en el PDF (links sin comprimir), el QR
     * dibujado en sus páginas y, si nada de eso, el enlace o el CUFE en el texto (OCR).
     * Una imagen se lee como foto.
     */
    override suspend fun payloadFromFile(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        val type = context.contentResolver.getType(uri).orEmpty()
        val isPdf = type == "application/pdf" || uri.toString().lowercase().endsWith(".pdf")
        if (!isPdf) return@withContext scanImage(context, uri)

        val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
        if (bytes != null) {
            InvoiceFileReader.payload(fromText = String(bytes, Charsets.ISO_8859_1))
                ?.substringBefore(')')
                ?.takeIf { InvoiceFileReader.isDgiLink(it) }
                ?.let { return@withContext it }
        }

        val pages = renderPdf(context, uri)
        try {
            for (page in pages) scan(InputImage.fromBitmap(page, 0))?.let { return@withContext it }
            for (page in pages) recognizeText(page)?.let(InvoiceFileReader::payload)?.let { return@withContext it }
            null
        } finally {
            pages.forEach { it.recycle() }
        }
    }

    /** Las primeras páginas a 2000 px de ancho, sobre fondo blanco. */
    private fun renderPdf(context: Context, uri: Uri): List<Bitmap> {
        val descriptor: ParcelFileDescriptor = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull() ?: return emptyList()
        return descriptor.use { fd ->
            runCatching {
                PdfRenderer(fd).use { renderer ->
                    (0 until min(renderer.pageCount, InvoiceFileReader.MAX_PAGES)).map { index ->
                        renderer.openPage(index).use { page ->
                            val width = 2000
                            val height = (width.toFloat() * page.height / page.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
                            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                                bitmap.eraseColor(AndroidColor.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

private val ScanGreen = Color(red = 0.13f, green = 0.85f, blue = 0.55f)

/**
 * Marco del escáner: fondo oscurecido con un hueco redondeado (72 % del lado corto), esquinas
 * verdes y una línea verde que sube y baja cada 1.6 s.
 */
@Composable
fun ScannerOverlay(modifier: Modifier = Modifier, animated: Boolean = true) {
    val transition = rememberInfiniteTransition(label = "scanLine")
    val progress by if (animated) {
        transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse), label = "line")
    } else {
        remember { mutableStateOf(0.5f) }
    }
    BoxWithConstraints(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val side = min(size.width, size.height) * 0.72f
            val left = (size.width - side) / 2
            val top = (size.height - side) / 2
            val radius = 18.dp.toPx()
            val dim = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                addRoundRect(RoundRect(left, top, left + side, top + side, CornerRadius(radius, radius)))
            }
            drawPath(dim, Color.Black.copy(alpha = 0.45f))

            val corner = 34.dp.toPx()
            val (minX, minY, maxX, maxY) = listOf(left, top, left + side, top + side)
            val frame = Path().apply {
                moveTo(minX, minY + corner); lineTo(minX, minY); lineTo(minX + corner, minY)
                moveTo(maxX - corner, minY); lineTo(maxX, minY); lineTo(maxX, minY + corner)
                moveTo(maxX, maxY - corner); lineTo(maxX, maxY); lineTo(maxX - corner, maxY)
                moveTo(minX + corner, maxY); lineTo(minX, maxY); lineTo(minX, maxY - corner)
            }
            drawPath(frame, ScanGreen, style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round))

            val inset = 10.dp.toPx()
            val boxTop = top + inset
            val boxHeight = side - inset * 2
            val lineY = boxTop + 2.dp.toPx() + (boxHeight - 4.dp.toPx()) * progress
            drawRoundRect(
                ScanGreen.copy(alpha = 0.35f),
                topLeft = Offset(left + inset, lineY - 4.dp.toPx()),
                size = Size(side - inset * 2, 9.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
            drawRoundRect(
                ScanGreen,
                topLeft = Offset(left + inset, lineY - 1.5.dp.toPx()),
                size = Size(side - inset * 2, 3.dp.toPx()),
                cornerRadius = CornerRadius(1.5.dp.toPx()),
            )
        }
    }
}
