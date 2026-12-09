package app.monavi.core.dgi

import app.monavi.core.KeyValueStore
import app.monavi.core.MonAviStores
import app.monavi.core.isSwiftNumber
import java.net.URI
import java.time.Duration
import java.time.Instant

// Port de la parte pura de MonAvi/Features/DgiReceipts/InvoiceFileReader.swift
// (leer PDF/imagen y el QR dibujado usa PDFKit/Vision de Apple: en Android
// lo hace la capa de UI; aqui queda la busqueda en el texto).

object InvoiceFileReader {
    /** Maximo de paginas a revisar (una factura casi siempre es 1-2). */
    const val MAX_PAGES = 4

    private val linkRegex = Regex("https://${Regex.escape(CufeParser.DGI_HOST)}/Consultas/[^\\s\"<>]+")
    private val cufeRegex = Regex("FE[0-9][0-9\\- ]{63,100}")

    /**
     * Busca en el texto un enlace de consulta de la DGI o, si no hay, un
     * CUFE (FE + 64 cifras, a veces con guiones o espacios) y arma el enlace
     * corto de consulta por CUFE.
     */
    fun payload(fromText: String): String? {
        linkRegex.find(fromText)?.let { return it.value }
        val match = cufeRegex.find(fromText) ?: return null
        val digits = StringBuilder()
        for (character in match.value.drop(2)) {
            if (character.isSwiftNumber()) digits.append(character)
            else if (character == '-' || character == ' ') continue
            else break
            if (digits.length == 64) break
        }
        if (digits.length != 64) return null
        return "https://${CufeParser.DGI_HOST}${CufeParser.CUFE_PATH_PREFIX}FE$digits"
    }

    fun isDgiLink(link: String): Boolean {
        val url = runCatching { URI(link) }.getOrNull() ?: return false
        return url.host == CufeParser.DGI_HOST && (url.path ?: "").startsWith("/Consultas/")
    }
}

// Port de MonAvi/Shared/InvoiceScanRequest.swift (el pedido de "abrir la
// camara" desde un widget/atajo/enlace monavi://scan).
object InvoiceScanRequest {
    const val URL = "monavi://scan"
    private const val KEY = "monavi.invoiceScanRequestedAt"

    /** Si la pantalla principal no aparece en este rato, el pedido se descarta. */
    val TTL: Duration = Duration.ofSeconds(120)

    fun request(at: Instant = Instant.now(), store: KeyValueStore = MonAviStores.shared) {
        store.putDouble(KEY, at.toEpochMilli() / 1000.0)
    }

    /** true (y borra la marca) si hay un pedido vigente. */
    fun consume(now: Instant = Instant.now(), store: KeyValueStore = MonAviStores.shared): Boolean {
        val stamp = store.getDouble(KEY) ?: return false
        store.remove(KEY)
        return isFresh(Instant.ofEpochMilli((stamp * 1000).toLong()), now)
    }

    fun isFresh(requestedAt: Instant, now: Instant): Boolean {
        val age = Duration.between(requestedAt, now).toMillis() / 1000.0
        return age >= -5 && age <= TTL.seconds
    }

    /** monavi://scan (widget, enlaces). */
    fun isScanURL(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.scheme?.lowercase() == "monavi" && (uri.host?.lowercase() == "scan" || uri.path == "/scan")
    }
}

/** Pedido de "abrir Anotar movimiento" desde un control/atajo (mismo mecanismo). */
object QuickAddRequest {
    private const val KEY = "monavi.quickAddRequestedAt"

    fun request(at: Instant = Instant.now(), store: KeyValueStore = MonAviStores.shared) {
        store.putDouble(KEY, at.toEpochMilli() / 1000.0)
    }

    fun consume(now: Instant = Instant.now(), store: KeyValueStore = MonAviStores.shared): Boolean {
        val stamp = store.getDouble(KEY) ?: return false
        store.remove(KEY)
        return InvoiceScanRequest.isFresh(Instant.ofEpochMilli((stamp * 1000).toLong()), now)
    }
}
