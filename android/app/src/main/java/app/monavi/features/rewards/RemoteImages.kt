package app.monavi.features.rewards

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.monavi.data.model.RewardKind
import app.monavi.ui.components.MerchantLogo
import app.monavi.ui.components.MerchantLogoAnalyzer
import app.monavi.ui.components.MerchantLogoView
import app.monavi.ui.components.RewardPhotoView
import app.monavi.ui.components.RewardPlaceholderIcons
import app.monavi.ui.theme.ContinuousRoundedShape
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fotos y logos remotos (AsyncImage / MerchantLogoCache de iOS). Caché en memoria, descarga en
 * un hilo de fondo y sin librerías extra. `overrides` deja a las capturas poner imágenes
 * falsas sin red.
 */
object RemoteImages {
    private val bitmaps = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val logos = HashMap<String, MerchantLogo>()

    /** Para capturas/pruebas: url → imagen ya lista. */
    val overrides = HashMap<String, Bitmap>()

    fun cached(url: String): Bitmap? = overrides[url] ?: bitmaps.get(url)

    suspend fun load(url: String): Bitmap? {
        cached(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                connection.inputStream.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
        }?.also { bitmaps.put(url, it) }
    }

    fun cachedLogo(url: String): MerchantLogo? = synchronized(logos) { logos[url] }

    suspend fun loadLogo(url: String): MerchantLogo? {
        cachedLogo(url)?.let { return it }
        val bitmap = load(url) ?: return null
        val logo = withContext(Dispatchers.Default) { runCatching { MerchantLogoAnalyzer.analyze(bitmap) }.getOrNull() } ?: return null
        synchronized(logos) { logos[url] = logo }
        return logo
    }
}

private fun String?.cleanUrl(): String? = this?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }

/** Imagen remota como `Painter` (null mientras carga o si falla) y si sigue cargando. */
@Composable
fun rememberRemotePainter(url: String?): Pair<Painter?, Boolean> {
    val clean = url.cleanUrl()
    var bitmap by remember(clean) { mutableStateOf(clean?.let { RemoteImages.cached(it) }) }
    var loading by remember(clean) { mutableStateOf(clean != null && bitmap == null) }
    LaunchedEffect(clean) {
        if (clean != null && bitmap == null) {
            bitmap = RemoteImages.load(clean)
            loading = false
        }
    }
    val painter = remember(bitmap) { bitmap?.let { BitmapPainter(it.asImageBitmap()) } }
    return painter to loading
}

/** Logo analizado (fondo, recorte) de una URL; null mientras carga o si no hay. */
@Composable
fun rememberMerchantLogo(url: String?): MerchantLogo? {
    val clean = url.cleanUrl()
    var logo by remember(clean) { mutableStateOf(clean?.let { RemoteImages.cachedLogo(it) }) }
    LaunchedEffect(clean) {
        if (clean != null && logo == null) logo = RemoteImages.loadLogo(clean)
    }
    return logo
}

/** Icono de foto vacía por tipo (`RewardKind.placeholderSymbol`). */
fun RewardKind?.placeholderIcon(): ImageVector = when (this ?: RewardKind.PRODUCTO) {
    RewardKind.PRODUCTO -> RewardPlaceholderIcons.producto
    RewardKind.PORCENTAJE -> RewardPlaceholderIcons.porcentaje
    RewardKind.MONTO -> RewardPlaceholderIcons.monto
}

/** `RewardPhotoView(urlString:cornerRadius:placeholderSymbol:)`. */
@Composable
fun RemoteRewardPhoto(url: String?, kind: RewardKind?, modifier: Modifier = Modifier, cornerRadius: Dp = 20.dp) {
    val (painter, loading) = rememberRemotePainter(url)
    RewardPhotoView(photo = painter, isLoading = loading, cornerRadius = cornerRadius, placeholderIcon = kind.placeholderIcon(), modifier = modifier)
}

/** `MerchantLogoView(urlString:name:size:)`. */
@Composable
fun RemoteMerchantLogo(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    MerchantLogoView(name = name, logo = rememberMerchantLogo(url), size = size, modifier = modifier)
}

/**
 * Logo de una campaña de marca (AsyncImage `.scaledToFit().padding(5)` sobre blanco, 52×52,
 * esquina 12 con borde). Mientras carga, `tertiarySystemFill`.
 */
@Composable
fun BrandCampaignLogo(url: String, modifier: Modifier = Modifier) {
    val (painter, _) = rememberRemotePainter(url)
    val shape = ContinuousRoundedShape(12.dp)
    Box(
        modifier
            .size(52.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, MonAviBrand.border, shape),
    ) {
        if (painter != null) {
            Image(painter, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(5.dp))
        } else {
            Box(Modifier.fillMaxSize().background(MonAviTheme.colors.tertiarySystemFill))
        }
    }
}
