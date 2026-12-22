package app.kanso.data

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer

data class ContactPhone(val number: String, val label: String)
data class Contact(val id: Long, val lookup: String, val name: String, val phones: List<ContactPhone>)

internal data class PhoneRow(val id: Long, val lookup: String, val name: String, val phone: ContactPhone, val preferred: Boolean)

internal fun groupedContacts(ids: Collection<Long>, rows: List<PhoneRow>, query: String): List<Contact> {
    val digits = query.filter(Char::isDigit)
    val byId = rows.filter { it.phone.number.isNotBlank() }.groupBy { it.id }
    return ids.mapNotNull { id ->
        val entries = byId[id] ?: return@mapNotNull null
        val first = entries.first()
        val phones = entries.sortedWith(compareBy<PhoneRow> {
            val number = it.phone.number.filter(Char::isDigit)
            when {
                digits.isEmpty() -> 0
                number == digits -> 0
                number.contains(digits) -> 1
                else -> 2
            }
        }.thenByDescending { it.preferred }).map { it.phone }
            .distinctBy { it.number.filterNot { c -> c.isWhitespace() || c in "().-" } to it.label }
        Contact(id, first.lookup, first.name.ifBlank { phones.first().number }, phones)
    }
}

private val streetWords = listOf(
    "via", "viale", "v.le", "piazza", "p.za", "p.zza", "piazzale", "corso", "c.so", "largo", "vicolo", "strada",
    "lungomare", "lungotevere", "contrada", "località", "loc.", "borgo", "salita", "galleria", "rotonda",
    "street", "st.", "avenue", "ave", "road", "rd.", "boulevard", "blvd", "lane", "rue", "calle", "platz", "straße", "strasse",
)

/**
 * true se il testo sembra un indirizzo: "via Roma 12", "Piazza Duomo, Milano", "10 Downing Street",
 * oppure un CAP italiano seguito da una città.
 */
fun looksLikeAddress(query: String): Boolean {
    val q = query.trim().lowercase()
    if (q.length < 6) return false
    val words = q.split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
    if (words.size < 2) return false
    // Il tipo di strada all'inizio, oppure dopo un numero civico ("10 downing street").
    if (words.first() in streetWords) return true
    if (words.first().any(Char::isDigit) && words.drop(1).any { it in streetWords }) return true
    if (words.size >= 3 && words.last() in streetWords) return true
    return Regex("\\b\\d{5}\\s+[a-zà-ù]{3,}").containsMatchIn(q)
}

/** true per "example.com" o "https://...": apre il sito invece di cercarlo. */
fun looksLikeUrl(query: String): Boolean {
    val q = query.trim()
    if (q.contains(' ')) return false
    return q.startsWith("http://") || q.startsWith("https://") ||
        Regex("^[a-z0-9-]+(\\.[a-z0-9-]+)*\\.[a-z]{2,}(/\\S*)?$", RegexOption.IGNORE_CASE).matches(q)
}

fun normalize(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

/** App che corrispondono alla ricerca: prima quelle che iniziano con il testo, poi le altre parole. */
fun matchApps(apps: List<AppEntry>, query: String): List<AppEntry> {
    val q = normalize(query.trim())
    if (q.isEmpty()) return emptyList()
    return apps.mapNotNull { app ->
        val label = normalize(app.label)
        when {
            label.startsWith(q) -> 0 to app
            label.split(' ').any { it.startsWith(q) } -> 1 to app
            q.length >= 3 && label.contains(q) -> 2 to app
            else -> null
        }
    }.sortedBy { it.first }.map { it.second }.take(6)
}

/** «Elenco App» scritto nella ricerca: con Invio mostra tutte le app. Maiuscole e spazi in più non contano. */
fun isAppListQuery(query: String) = normalize(query).split(Regex("\\s+")).filter { it.isNotEmpty() } == listOf("elenco", "app")

fun mapsUri(query: String): Uri = Uri.parse("geo:0,0?q=" + Uri.encode(query.trim()))

fun webUri(query: String): Uri = Uri.parse("https://www.google.com/search?q=" + Uri.encode(query.trim()))

fun siteUri(query: String): Uri = Uri.parse(query.trim().let { if (it.startsWith("http")) it else "https://$it" })

suspend fun searchContacts(context: Context, query: String): List<Contact> = withContext(Dispatchers.IO) {
    if (query.isBlank()) return@withContext emptyList()
    try {
        val resolver = context.contentResolver
        // Il filtro per numero può restituire un solo recapito. Limitiamo le persone, poi
        // leggiamo tutti i loro numeri con una sola seconda interrogazione.
        val ids = linkedSetOf<Long>()
        resolver.query(Phone.CONTENT_FILTER_URI.buildUpon().appendPath(query.trim()).build(),
            arrayOf(Phone.CONTACT_ID), null, null, null)?.use { c ->
            while (ids.size < 4 && c.moveToNext()) ids.add(c.getLong(0))
        }
        if (ids.isEmpty()) return@withContext emptyList()
        val rows = mutableListOf<PhoneRow>()
        resolver.query(Phone.CONTENT_URI,
            arrayOf(Phone.CONTACT_ID, Phone.LOOKUP_KEY, Phone.DISPLAY_NAME, Phone.NUMBER,
                Phone.TYPE, Phone.LABEL, Phone.IS_SUPER_PRIMARY),
            "${Phone.CONTACT_ID} IN (${ids.joinToString { "?" }})", ids.map { it.toString() }.toTypedArray(),
            Phone._ID + " ASC")?.use { c ->
            while (c.moveToNext()) {
                val type = if (c.isNull(4)) Phone.TYPE_OTHER else c.getInt(4)
                val label = Phone.getTypeLabel(context.resources, type, c.getString(5)?.trim()).toString()
                rows.add(PhoneRow(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(),
                    ContactPhone(c.getString(3).orEmpty().trim(), label), c.getInt(6) == 1))
            }
        }
        groupedContacts(ids, rows, query)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
}

private val teamWords = listOf("squadra del cuore", "squadra", "mia squadra", "calcio", "partita", "partite", "classifica")

/**
 * true se la ricerca porta alla squadra del cuore: il suo nome ("juve" per Juventus)
 * oppure parole come «squadra del cuore», «calcio», «partite».
 */
fun matchesTeam(teamName: String, query: String): Boolean {
    val q = normalize(query.trim()).replace(Regex("\\s+"), " ")
    if (q.length < 3 || teamName.isBlank()) return false
    val name = normalize(teamName)
    return name.startsWith(q) || name.split(' ').any { it.startsWith(q) } || name.contains(q) ||
        // Le parole a metà solo da cinque lettere: «cal» o «par» sono anche Calcolatrice, Paramount…
        teamWords.any { q.length >= 5 && it.startsWith(q) || q.contains(it) }
}
