package app.kanso.data

import android.content.Context
import android.content.Intent
import app.kanso.MainActivity
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tutta la configurazione di Kanso in un JSON: preferenze (chiavi AI e hash del PIN compresi), cronologia
 * della calcolatrice, note e tipi degli impegni. Restano fuori solo le copie delle notifiche, che valgono 24 ore.
 */
object Backup {
    private val PREFS = listOf("kanso", "kanso_calc")
    private val FILES = listOf("memos.json", "event_kinds.json", "event_kind_choices.json", "reminders.json")

    fun snapshot(c: Context): JSONObject {
        val prefs = JSONObject()
        for (name in PREFS) {
            val out = JSONObject()
            // In ordine di chiave: lo stesso contenuto dà lo stesso testo, e la sync confronta il testo.
            c.getSharedPreferences(name, Context.MODE_PRIVATE).all.toSortedMap().forEach { (k, v) ->
                out.put(k, when (v) {
                    is Boolean -> JSONArray().put("b").put(v)
                    is Int -> JSONArray().put("i").put(v)
                    is Long -> JSONArray().put("l").put(v)
                    is Float -> JSONArray().put("f").put(v.toDouble())
                    is Set<*> -> JSONArray().put("s").put(JSONArray(v.map { it.toString() }.sorted()))
                    else -> JSONArray().put("t").put(v.toString())
                })
            }
            prefs.put(name, out)
        }
        val files = JSONObject()
        for (name in FILES) File(c.filesDir, name).takeIf { it.exists() }?.let { files.put(name, it.readText()) }
        return JSONObject().put("app", "kanso").put("version", 1).put("prefs", prefs).put("files", files)
    }

    /** Sostituisce la configurazione con [data]. Kanso va riavviato per rileggerla: vedi [restart]. */
    fun restore(c: Context, data: JSONObject) {
        require(data.optString("app") == "kanso") { "Non è una configurazione di D Launcher" }
        val prefs = data.getJSONObject("prefs")
        for (name in PREFS) {
            val src = prefs.optJSONObject(name) ?: JSONObject()
            val e = c.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            for (k in src.keys()) {
                val a = src.getJSONArray(k)
                when (a.getString(0)) {
                    "b" -> e.putBoolean(k, a.getBoolean(1))
                    "i" -> e.putInt(k, a.getInt(1))
                    "l" -> e.putLong(k, a.getLong(1))
                    "f" -> e.putFloat(k, a.getDouble(1).toFloat())
                    "s" -> e.putStringSet(k, a.getJSONArray(1).let { s -> (0 until s.length()).map(s::getString).toSet() })
                    else -> e.putString(k, a.getString(1))
                }
            }
            check(e.commit()) { "Scrittura delle preferenze non riuscita" }
        }
        val files = data.optJSONObject("files") ?: JSONObject()
        for (name in FILES) {
            val f = File(c.filesDir, name)
            if (files.has(name)) f.writeText(files.getString(name)) else f.delete()
        }
    }

    /** Riapre Kanso da capo, così ogni schermata legge la configurazione appena scritta. */
    fun restart(c: Context) {
        c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Runtime.getRuntime().exit(0)
    }
}

/**
 * Sincronizzazione con il server di casa (CasaOS), spenta finché non si incolla il link nelle impostazioni.
 * Il server tiene una configurazione per account, con un numero di revisione: Kanso la invia quando si esce
 * dal launcher, se è cambiata, e la scarica quando ci si torna, se un altro telefono o il pannello web
 * l'hanno cambiata. Se le modifiche si accavallano vince l'ultima inviata.
 */
object Sync {
    private fun sp(c: Context) = c.getSharedPreferences("kanso_sync", Context.MODE_PRIVATE)

    /** Un filo solo per invii e scaricamenti: restano in ordine e non si accavallano. */
    val worker: java.util.concurrent.ExecutorService = java.util.concurrent.Executors.newSingleThreadExecutor()

    fun url(c: Context): String = sp(c).getString("url", "")!!
    fun lastSync(c: Context): Long = sp(c).getLong("at", 0)
    fun lastError(c: Context): String? = sp(c).getString("error", null)

    /**
     * Collega il server. Server vuoto: riceve la configurazione di questo telefono (false).
     * Server già usato: la sua configurazione sostituisce quella del telefono (true, Kanso va riavviato).
     */
    fun link(c: Context, link: String): Boolean {
        val url = normalize(link)
        val remote = get(url)
        sp(c).edit().putString("url", url).putLong("rev", 0).putString("hash", "").remove("error").commit()
        if (remote.optInt("rev") == 0) { push(c); return false }
        apply(c, remote)
        return true
    }

    fun unlink(c: Context) { sp(c).edit().clear().commit() }

    /**
     * Uscendo dal launcher: invia la configurazione se è cambiata dall'ultima volta, oppure se sono cambiate
     * le app installate. Le app (nome, pacchetto, categoria) servono al pannello del server per sceglierle per nome.
     */
    fun push(c: Context) {
        val url = url(c).ifBlank { return }
        runCatching {
            val text = Backup.snapshot(c).toString()
            val apps = installedApps(c)
            if (hash(text) == sp(c).getString("hash", "") && hash(apps.toString()) == sp(c).getString("appsHash", "")) return
            val rev = request(url, "PUT", text, apps).getInt("rev")
            sp(c).edit().putLong("rev", rev.toLong()).putString("hash", hash(text)).putString("appsHash", hash(apps.toString()))
                .putLong("at", System.currentTimeMillis()).remove("error").commit()
        }.onFailure { sp(c).edit().putString("error", it.message ?: it.javaClass.simpleName).commit() }
    }

    /** Le app del launcher, con le categorie scelte a mano che vincono su quelle indovinate, come in Kanso. */
    private fun installedApps(c: Context): JSONArray {
        val chosen = c.getSharedPreferences("kanso", Context.MODE_PRIVATE).getString("categories", "")!!.split(',').mapNotNull { e ->
            val (pkg, cat) = e.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            runCatching { pkg to Category.valueOf(cat) }.getOrNull()
        }.toMap()
        val out = JSONArray()
        // Sul filo della sync: aspettare l'elenco qui non blocca l'interfaccia.
        kotlinx.coroutines.runBlocking { AppsRepository(c).load() }.forEach { a ->
            out.put(JSONObject().put("pkg", a.pkg).put("label", a.label).put("category", (chosen[a.pkg] ?: a.category).title))
        }
        return out
    }

    /** Tornando nel launcher: true se è arrivata una configurazione nuova (Kanso va riavviato). */
    fun pull(c: Context): Boolean {
        val url = url(c).ifBlank { return false }
        return runCatching {
            // Modifiche locali non ancora inviate (es. senza rete): vincono loro.
            if (hash(Backup.snapshot(c).toString()) != sp(c).getString("hash", "")) { push(c); return false }
            val remote = get(url)
            if (remote.optLong("rev") <= sp(c).getLong("rev", 0)) {
                sp(c).edit().putLong("at", System.currentTimeMillis()).remove("error").commit()
                return false
            }
            apply(c, remote)
            true
        }.getOrElse { sp(c).edit().putString("error", it.message ?: it.javaClass.simpleName).commit(); false }
    }

    private fun apply(c: Context, remote: JSONObject) {
        Backup.restore(c, remote.getJSONObject("data"))
        sp(c).edit().putLong("rev", remote.getLong("rev")).putString("hash", hash(Backup.snapshot(c).toString()))
            .putLong("at", System.currentTimeMillis()).remove("error").commit()
    }

    /** Il link copiato dal pannello, https://server:porta/<codice>: diventa l'indirizzo della configurazione. */
    internal fun normalize(link: String): String {
        val u = URI(link.trim().let { if ("://" in it) it else "http://$it" })
        val code = u.path.trim('/').substringAfterLast('/')
        require(u.host != null && code.isNotBlank()) { "Incolla il link completo copiato dal pannello di D Launcher" }
        return "${u.scheme}://${u.rawAuthority}/api/$code/config"
    }

    private fun get(url: String) = request(url, "GET", null)

    private fun request(url: String, method: String, body: String?, apps: JSONArray? = null): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 5000
            conn.readTimeout = 15000
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(JSONObject().put("data", JSONObject(body)).put("apps", apps ?: JSONArray()).toString().toByteArray()) }
            }
            val code = conn.responseCode
            if (code == 401 || code == 404) error("Link non valido: controlla il codice")
            if (code !in 200..299) error("Il server ha risposto $code")
            return JSONObject(conn.inputStream.bufferedReader().readText())
        } finally { conn.disconnect() }
    }

    private fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
