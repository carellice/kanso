package app.kanso.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** Il tipo di un impegno, per l'icona e il colore nell'agenda illustrata. */
enum class EventKind(val label: String) {
    COMPLEANNO("Compleanni"), LAVORO("Lavoro"), SALUTE("Salute"), SPORT("Sport"), VIAGGIO("Viaggi"),
    CIBO("Pranzi e cene"), FESTA("Feste"), STUDIO("Studio"), SPESA("Acquisti"), SCADENZA("Scadenze"),
    CHIAMATA("Chiamate"), CASA("Casa"), ALTRO("Altro"),
}

/**
 * Il tipo di ogni impegno, scelto da Cloudflare Workers AI dal solo titolo. Le risposte restano sul telefono:
 * un titolo già visto non si invia più.
 */
object EventKinds {
    private const val MAX_CACHE = 500
    private const val BATCH = 60
    private fun file(c: Context) = File(c.filesDir, "event_kinds.json")

    fun key(title: String) = title.trim().lowercase()

    private val SYSTEM = "Classifica gli impegni di un'agenda personale in italiano. Per ogni titolo scegli una sola categoria tra: " +
        EventKind.entries.joinToString(", ") { it.name } + ". COMPLEANNO per compleanni e onomastici, LAVORO per riunioni e " +
        "turni, SALUTE per medici, esami e farmaci, CIBO per pranzi, cene e aperitivi, FESTA per feste, matrimoni e concerti, " +
        "SCADENZA per bollette, pagamenti e scadenze, CASA per pulizie, lavori e manutenzioni. Se nessuna va bene, ALTRO. " +
        "Rispondi solo con una riga per impegno nel formato numero=CATEGORIA, ad esempio 1=LAVORO, senza altro testo."

    @Synchronized
    fun read(c: Context): Map<String, EventKind> = runCatching {
        val o = JSONObject(file(c).readText())
        o.keys().asSequence().mapNotNull { k -> runCatching { k to EventKind.valueOf(o.getString(k)) }.getOrNull() }.toMap()
    }.getOrDefault(emptyMap())

    @Synchronized
    private fun write(c: Context, map: Map<String, EventKind>) =
        file(c).writeText(JSONObject(map.entries.toList().takeLast(MAX_CACHE).associate { it.key to it.value.name }).toString())

    /** Tutti i tipi noti, dopo aver chiesto all'AI quelli dei [titles] mai visti. Senza rete restano i noti. */
    suspend fun classify(c: Context, account: String, token: String, titles: List<String>): Map<String, EventKind> = withContext(Dispatchers.IO) {
        val known = read(c)
        val missing = titles.map(::key).filter { it.isNotBlank() && it !in known }.distinct()
        if (missing.isEmpty()) return@withContext known
        val found = missing.chunked(BATCH).flatMap { batch ->
            val list = batch.withIndex().joinToString("\n") { (i, t) -> "${i + 1}. ${t.take(120)}" }
            runCatching { Summarizer.run(account, token, SYSTEM, list, maxTokens = 12 * batch.size + 40, temperature = 0.0) }
                .map { parseKinds(it, batch) }.getOrNull()?.entries.orEmpty()
        }.associate { it.key to it.value }
        if (found.isEmpty()) return@withContext known
        (known + found).also { write(c, it) }
    }
}

private val KindLine = Regex("""(\d+)\s*[=:.)\-]\s*([A-Za-z]+)""")

/** Legge le righe «numero=CATEGORIA»: i titoli senza una risposta valida diventano ALTRO, per non richiederli ogni volta. */
fun parseKinds(text: String, titles: List<String>): Map<String, EventKind> {
    val byIndex = KindLine.findAll(text).mapNotNull { m ->
        val i = m.groupValues[1].toInt() - 1
        val kind = EventKind.entries.firstOrNull { it.name == m.groupValues[2].uppercase() } ?: return@mapNotNull null
        i to kind
    }.toMap()
    return titles.withIndex().associate { (i, t) -> t to (byIndex[i] ?: EventKind.ALTRO) }
}
