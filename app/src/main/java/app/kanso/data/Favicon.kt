package app.kanso.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * L'icona di un sito per i pulsanti rapidi, presa al momento dell'aggiunta: prima le icone del manifest (le PWA),
 * poi apple-touch-icon e le icone della pagina, infine /favicon.ico. Le SVG si saltano: Android non le decodifica.
 */
object Favicon {
    private const val SIZE = 96

    /** L'icona come PNG in base64, pronta da salvare nel link; null se il sito non ne ha una leggibile. */
    suspend fun fetch(pageUrl: String): String? = withContext(Dispatchers.IO) {
        val page = runCatching { URL(pageUrl) }.getOrNull() ?: return@withContext null
        val html = runCatching { String(read(page, 512 * 1024)) }.getOrDefault("")
        val candidates = mutableListOf<URL>()
        manifestUrl(html, page)?.let { candidates += manifestIcons(it) }
        candidates += pageIcons(html, page)
        runCatching { candidates += URL(page, "/favicon.ico") }
        candidates.distinct().firstNotNullOfOrNull { url -> runCatching { encode(read(url, 1024 * 1024)) }.getOrNull() }
    }

    /** Decodifica l'icona salvata nel link; null se manca o è rovinata. */
    fun decode(base64: String): Bitmap? = base64.takeIf { it.isNotBlank() }?.let {
        runCatching { Base64.decode(it, Base64.DEFAULT).let { b -> BitmapFactory.decodeByteArray(b, 0, b.size) } }.getOrNull()
    }

    private fun read(url: URL, max: Int): ByteArray {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000; readTimeout = 6_000; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Kanso")
        }
        try {
            check(conn.responseCode in 200..299)
            return conn.inputStream.use { it.readUpTo(max) }
        } finally { conn.disconnect() }
    }

    private fun java.io.InputStream.readUpTo(max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < max) { val n = read(buf); if (n < 0) break; out.write(buf, 0, n) }
        return out.toByteArray()
    }

    /** Ridotta a [SIZE] px e salvata in PNG; null se non è un'immagine che Android sa leggere. */
    private fun encode(bytes: ByteArray): String? {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        if (bmp.width < 16 || bmp.height < 16) return null
        val scaled = if (bmp.width > SIZE || bmp.height > SIZE) Bitmap.createScaledBitmap(bmp, SIZE, SIZE * bmp.height / bmp.width, true) else bmp
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private val linkTag = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
    private fun attr(tag: String, name: String) =
        Regex("\\b$name\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.drop(2)?.firstOrNull { it.isNotEmpty() }

    /** La dimensione più grande dichiarata ("192x192 512x512"); 0 se non c'è o è "any". */
    internal fun bestSize(sizes: String?): Int =
        sizes.orEmpty().split(' ').mapNotNull { it.lowercase().substringBefore('x').toIntOrNull() }.maxOrNull() ?: 0

    private fun manifestUrl(html: String, page: URL): URL? = linkTag.findAll(html).map { it.value }
        .firstOrNull { attr(it, "rel")?.lowercase() == "manifest" }
        ?.let { attr(it, "href") }?.let { runCatching { URL(page, it) }.getOrNull() }

    private fun manifestIcons(manifest: URL): List<URL> = runCatching {
        val icons = org.json.JSONObject(String(read(manifest, 256 * 1024))).optJSONArray("icons") ?: return emptyList()
        (0 until icons.length()).map { icons.getJSONObject(it) }
            .filter { !it.optString("type").contains("svg") && !it.optString("src").endsWith(".svg") }
            .sortedByDescending { bestSize(it.optString("sizes")) }
            .mapNotNull { runCatching { URL(manifest, it.getString("src")) }.getOrNull() }
    }.getOrDefault(emptyList())

    private fun pageIcons(html: String, page: URL): List<URL> = linkTag.findAll(html).map { it.value }
        .filter { attr(it, "rel")?.lowercase()?.split(' ')?.any { r -> r == "icon" || r == "apple-touch-icon" } == true }
        .filterNot { attr(it, "href").orEmpty().endsWith(".svg") || attr(it, "type").orEmpty().contains("svg") }
        .sortedWith(compareByDescending<String> { attr(it, "rel")!!.contains("apple-touch-icon", true) }.thenByDescending { bestSize(attr(it, "sizes")) })
        .mapNotNull { tag -> attr(tag, "href")?.let { runCatching { URL(page, it) }.getOrNull() } }
        .toList()
}
