package app.monavi.features.dgi

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.monavi.core.Config
import app.monavi.core.dgi.InvoiceMonthSummaryText
import app.monavi.core.i18n.tr
import app.monavi.data.model.InvoiceMonthSummary
import app.monavi.data.repo.DgiReceiptsRepository
import app.monavi.data.repo.ReferralRepository
import app.monavi.features.rewards.PushedScreen
import app.monavi.features.rewards.Refreshable
import app.monavi.features.rewards.UnavailableView
import app.monavi.features.settings.ButtonRow
import app.monavi.features.settings.LabeledRow
import app.monavi.features.settings.MenuPickerRow
import app.monavi.features.settings.PlayStore
import app.monavi.features.settings.SettingsPage
import app.monavi.features.settings.csvAuthority
import app.monavi.ui.components.GroupedSection
import app.monavi.ui.components.IosActivityIndicator
import app.monavi.ui.components.ListRow
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

// Port de MonAvi/Features/DgiReceipts/InvoiceMonthSummaryView.swift.

/** `String.capitalized` de Swift: cada palabra con mayúscula inicial. */
internal fun String.swiftCapitalized(): String =
    split(" ").joinToString(" ") { word ->
        word.lowercase(Locale.forLanguageTag("es")).replaceFirstChar { it.titlecase(Locale.forLanguageTag("es")) }
    }

/** Texto para compartir con la ficha de Google Play en vez del App Store. */
internal fun invoiceShareText(summary: InvoiceMonthSummary, isCurrent: Boolean, code: String?): String =
    InvoiceMonthSummaryText.shareText(summary, isCurrent, code).replace(Config.APP_STORE_URL, PlayStore.APP_URL)

private val shareGradientStart = Color(red = 0f, green = 0.65f, blue = 0.52f)
private val shareGradientEnd = Color(red = 0.02f, green = 0.20f, blue = 0.16f)

/** Resumen del mes de facturas: cuántas, cuánto gastaste, el cashback y en qué comercios. */
@Composable
fun InvoiceMonthSummaryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val months = remember { InvoiceMonthSummaryText.recentMonths() }
    var selectedMonth by remember { mutableStateOf(months.firstOrNull().orEmpty()) }
    var summary by remember { mutableStateOf<InvoiceMonthSummary?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var referralCode by remember { mutableStateOf<String?>(null) }
    var showPurchases by remember { mutableStateOf(false) }

    suspend fun load() {
        isLoading = true
        summary = runCatching { DgiReceiptsRepository.fetchMonthSummary(selectedMonth) }.getOrNull()
        isLoading = false
    }
    LaunchedEffect(Unit) { referralCode = runCatching { ReferralRepository.fetchSummary().code }.getOrNull() }
    LaunchedEffect(selectedMonth) { load() }

    Box {
        Refreshable(onRefresh = { load() }) {
            InvoiceMonthSummaryContent(
                months = months,
                selectedMonth = selectedMonth,
                summary = summary,
                isLoading = isLoading,
                referralCode = referralCode,
                onBack = onBack,
                onSelectMonth = { selectedMonth = it },
                onPurchases = { showPurchases = true },
                onShare = { current ->
                    scope.launch { shareInvoiceSummary(context, current, selectedMonth == months.firstOrNull(), referralCode) }
                },
            )
        }
        PushedScreen(if (showPurchases) Unit else null) { PurchasesScreen(onBack = { showPurchases = false }) }
    }
}

@Composable
fun InvoiceMonthSummaryContent(
    months: List<String>,
    selectedMonth: String,
    summary: InvoiceMonthSummary?,
    isLoading: Boolean,
    referralCode: String?,
    onBack: (() -> Unit)?,
    onSelectMonth: (String) -> Unit = {},
    onPurchases: () -> Unit = {},
    onShare: (InvoiceMonthSummary) -> Unit = {},
) {
    val type = MonAviTheme.type
    val colors = MonAviTheme.colors
    val isCurrent = selectedMonth == months.firstOrNull()
    SettingsPage(title = tr("Resumen del mes"), onBack = onBack) {
        GroupedSection {
            MenuPickerRow(
                title = tr("Mes"),
                selected = selectedMonth,
                options = months,
                label = { InvoiceMonthSummaryText.monthName(it).swiftCapitalized() },
                onSelect = onSelectMonth,
            )
        }
        when {
            summary != null -> {
                InvoiceShareCard(summary, isCurrent, referralCode, Modifier.padding(horizontal = 16.dp))
                GroupedSection(header = tr("Tu mes con factura")) {
                    LabeledRow(tr("Facturas escaneadas"), "${summary.receipts}")
                    RowSeparator()
                    LabeledRow(tr("Gastaste con factura"), InvoiceMonthSummaryText.money(summary.spent))
                    RowSeparator()
                    LabeledRow(tr("Cashback ganado"), InvoiceMonthSummaryText.money(cents = summary.cashbackCents))
                    RowSeparator()
                    LabeledRow(tr("Comercios"), "${summary.merchantCount}")
                }
                if (summary.merchants.isNotEmpty()) {
                    GroupedSection(header = tr("Donde más compraste")) {
                        summary.merchants.forEachIndexed { index, line ->
                            if (index > 0) RowSeparator()
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(line.name, style = type.body, color = colors.label)
                                    Text(if (line.receipts == 1) tr("1 factura") else tr("%@ facturas", line.receipts), style = type.caption, color = colors.secondaryLabel)
                                }
                                Text(InvoiceMonthSummaryText.money(line.amount), style = type.body, color = colors.secondaryLabel)
                            }
                        }
                    }
                }
                GroupedSection {
                    ListRow(tr("Tus compras: dónde sale más barato"), icon = Icons.Filled.ShoppingCart, showsChevron = true, onClick = onPurchases)
                }
                GroupedSection(
                    footer = if (referralCode == null) {
                        tr("Se comparte como imagen con el enlace de descarga.")
                    } else {
                        tr("Se comparte como imagen con tu código de invitación: si tus amigos se unen con él, los dos ganan cashback.")
                    },
                ) {
                    ButtonRow(tr("Compartir en redes"), onClick = { onShare(summary) }, icon = Icons.Filled.IosShare, enabled = summary.receipts > 0, centered = true)
                }
            }
            isLoading -> Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) { IosActivityIndicator() }
            else -> UnavailableView(
                title = tr("Sin datos"),
                icon = Icons.Filled.FindInPage,
                description = tr("No pudimos cargar el resumen. Desliza hacia abajo para reintentar."),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

/** La tarjeta del resumen (en pantalla, 330 dp de alto). */
@Composable
fun InvoiceShareCard(summary: InvoiceMonthSummary, isCurrent: Boolean, code: String?, modifier: Modifier = Modifier) {
    val rounded = MonAviTheme.type.body.fontFamily
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = 330.dp) // iOS fija 330; aquí crece si el titular ocupa 3 líneas en vez de recortar el pie
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(shareGradientStart, shareGradientEnd), start = Offset.Zero, end = Offset.Infinite))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Eco, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Text("MonAvi", style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = rounded), color = Color.White)
            Spacer(Modifier.weight(1f))
            Text(
                InvoiceMonthSummaryText.monthName(summary.month).swiftCapitalized(),
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                color = Color.White,
                modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            InvoiceMonthSummaryText.headline(summary, isCurrent),
            style = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = rounded, lineHeight = 30.sp),
            color = Color.White,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ShareStat("${summary.receipts}", if (summary.receipts == 1) tr("factura") else tr("facturas"), Modifier.weight(1f))
            ShareStat(InvoiceMonthSummaryText.money(cents = summary.cashbackCents), tr("cashback"), Modifier.weight(1f))
            ShareStat("${summary.merchantCount}", if (summary.merchantCount == 1) tr("comercio") else tr("comercios"), Modifier.weight(1f))
        }
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!code.isNullOrEmpty()) {
                Text(tr("Únete con mi código"), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium), color = Color.White.copy(alpha = 0.85f))
                Text(code, style = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 4.sp), color = Color.White)
            } else {
                Text(tr("Pide factura y gana cashback"), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = Color.White)
            }
            Text(tr("Descárgala en Google Play"), style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium), color = Color.White.copy(alpha = 0.8f))
        }
    }
}

@Composable
private fun ShareStat(value: String, label: String, modifier: Modifier) {
    val rounded = MonAviTheme.type.body.fontFamily
    Column(
        modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.14f)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = rounded), color = Color.White, maxLines = 1)
        Text(label, style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium), color = Color.White.copy(alpha = 0.85f))
    }
}

/** Comparte la tarjeta como PNG (1080x1350, formato de feed) más el texto con el enlace. */
private suspend fun shareInvoiceSummary(context: Context, summary: InvoiceMonthSummary, isCurrent: Boolean, code: String?) {
    val text = invoiceShareText(summary, isCurrent, code)
    val file = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = InvoiceShareImage.render(summary, isCurrent, code)
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            File(dir, "MonAvi-resumen-${summary.month}.png").also { out ->
                out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }.getOrNull()
    }
    val send = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, text)
    if (file != null) {
        val uri = FileProvider.getUriForFile(context, csvAuthority(context), file)
        send.setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } else {
        send.setType("text/plain")
    }
    runCatching { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * La imagen para compartir (InvoiceShareCard forExport: 360x450 pt a escala 3), dibujada con
 * Canvas para no depender de una vista en pantalla.
 */
internal object InvoiceShareImage {
    private const val SCALE = 3f
    private const val W = 360f
    private const val H = 450f

    fun render(summary: InvoiceMonthSummary, isCurrent: Boolean, code: String?): Bitmap {
        val bitmap = Bitmap.createBitmap((W * SCALE).toInt(), (H * SCALE).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(SCALE, SCALE)
        val bg = Paint().apply {
            shader = LinearGradient(0f, 0f, W, H, shareGradientStart.toArgb(), shareGradientEnd.toArgb(), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, W, H, bg)
        val pad = 24f
        val white = android.graphics.Color.WHITE

        fun paint(size: Float, weight: Int, alpha: Float = 1f, mono: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            color = white
            this.alpha = (alpha * 255).toInt()
            typeface = Typeface.create(if (mono) Typeface.MONOSPACE else Typeface.DEFAULT, weight, false)
        }

        // Encabezado: marca y mes.
        val brand = paint(20f, 700)
        canvas.drawText("MonAvi", pad, pad + 20f, brand)
        val monthText = InvoiceMonthSummaryText.monthName(summary.month).swiftCapitalized()
        val monthPaint = paint(13f, 600)
        val monthWidth = monthPaint.measureText(monthText) + 20f
        val pill = RectF(W - pad - monthWidth, pad + 2f, W - pad, pad + 26f)
        canvas.drawRoundRect(pill, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white; alpha = (0.18f * 255).toInt() })
        canvas.drawText(monthText, pill.left + 10f, pill.bottom - 7f, monthPaint)

        // Titular centrado verticalmente junto con las cifras.
        val headline = StaticLayout.Builder.obtain(
            InvoiceMonthSummaryText.headline(summary, isCurrent), 0, InvoiceMonthSummaryText.headline(summary, isCurrent).length,
            paint(30f, 900), (W - pad * 2).toInt(),
        ).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        val statsHeight = 58f
        val blockHeight = headline.height + 14f + statsHeight
        var y = (H - blockHeight) / 2f - 10f
        canvas.save()
        canvas.translate(pad, y)
        headline.draw(canvas)
        canvas.restore()
        y += headline.height + 14f

        val stats = listOf(
            "${summary.receipts}" to if (summary.receipts == 1) tr("factura") else tr("facturas"),
            InvoiceMonthSummaryText.money(cents = summary.cashbackCents) to tr("cashback"),
            "${summary.merchantCount}" to if (summary.merchantCount == 1) tr("comercio") else tr("comercios"),
        )
        val statWidth = (W - pad * 2 - 20f) / 3f
        stats.forEachIndexed { index, (value, label) ->
            val left = pad + index * (statWidth + 10f)
            canvas.drawRoundRect(RectF(left, y, left + statWidth, y + statsHeight), 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white; alpha = (0.14f * 255).toInt() })
            canvas.drawText(value, left + 10f, y + 30f, paint(20f, 700))
            canvas.drawText(label, left + 10f, y + 47f, paint(12f, 500, 0.85f))
        }

        // Pie: código de invitación o llamada, y la tienda.
        var bottom = H - pad
        canvas.drawText(tr("Descárgala en Google Play"), pad, bottom, paint(12f, 500, 0.8f))
        bottom -= 20f
        if (!code.isNullOrEmpty()) {
            val codePaint = paint(26f, 700, mono = true).apply { letterSpacing = 4f / 26f }
            canvas.drawText(code, pad, bottom, codePaint)
            canvas.drawText(tr("Únete con mi código"), pad, bottom - 32f, paint(13f, 500, 0.85f))
        } else {
            canvas.drawText(tr("Pide factura y gana cashback"), pad, bottom, paint(15f, 600))
        }
        return bitmap
    }
}
