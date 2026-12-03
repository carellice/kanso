package app.kanso.data

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/** Un dispositivo della domotica di Hommaterial; [room] è già quella scelta dall'utente nell'app. */
data class HomeDevice(
    val id: String, val name: String, val category: String, val room: String?,
    val hasPower: Boolean, val isSensor: Boolean,
)

data class DeviceState(val power: Boolean?, val temperature: Double?, val humidity: Double?, val reachable: Boolean)

/** La squadra del cuore scelta in Hommaterial: lega di ESPN (ita.1, ita.2) e id della squadra. */
data class FavoriteTeam(val league: String, val id: String, val name: String, val logo: String)

/** Quello che la pagina Oggi mostra della casa: i dispositivi visibili, i loro stati, la squadra. */
data class HomeSnapshot(val devices: List<HomeDevice>, val states: Map<String, DeviceState>, val team: FavoriteTeam?)

data class MatchSide(val id: String, val name: String, val logo: String, val score: String?)
data class Match(val date: Long, val timeValid: Boolean, val competition: String, val state: String, val detail: String, val home: MatchSide, val away: MatchSide)
data class TeamInfo(val rank: Int?, val points: Int?, val played: Int?, val next: Match?, val recent: List<Match>)

class HommaterialException(message: String, val expired: Boolean = false) : Exception(message)

/**
 * Il server di casa di Hommaterial (la versione web su CasaOS), con le stesse API dell'app Android di Hommaterial:
 * accesso con nome e password una volta sola, poi solo il token di sessione nell'intestazione X-Session.
 */
object Hommaterial {
    private const val SESSION = "hommaterial_session"

    /** Accede e restituisce il token di sessione; la password non si salva. */
    suspend fun login(url: String, username: String, password: String): String = withContext(Dispatchers.IO) {
        val body = JSONObject().put("username", username).put("password", password)
        val c = open(url, "/api/login", "POST", null)
        try {
            c.setRequestProperty("Content-Type", "application/json")
            c.doOutput = true
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            if (c.responseCode !in 200..299) throw failure(c)
            c.headerFields.filterKeys { it.equals("Set-Cookie", ignoreCase = true) }.values.flatten()
                .firstNotNullOfOrNull { Regex("$SESSION=([^;]+)").find(it)?.groupValues?.get(1) }
                ?: throw HommaterialException("Questo indirizzo non è un server di Hommaterial")
        } catch (e: IOException) {
            throw HommaterialException("Server non raggiungibile")
        } finally {
            c.disconnect()
        }
    }

    /** Dispositivi visibili (non nascosti) nelle stanze scelte in Hommaterial, con gli ultimi stati noti e la squadra. */
    suspend fun snapshot(url: String, token: String): HomeSnapshot {
        val data = request(url, token, "GET", "/api/state").getJSONObject("data")
        val hidden = data.optJSONArray("hidden").strings().toSet()
        val rooms = data.optJSONObject("rooms") ?: JSONObject()
        val devices = data.optJSONArray("devices").objects().map { d ->
            val id = d.getString("applianceId")
            HomeDevice(
                id, d.optString("name"), d.optString("category"),
                (if (rooms.has(id)) rooms.optString(id) else d.optString("room")).takeIf { it.isNotBlank() && it != "null" },
                d.optBoolean("hasPower"), d.optBoolean("isSensor"),
            )
        }.filter { it.id !in hidden && (it.hasPower || it.isSensor) }
        val team = data.optJSONObject("team")?.let { FavoriteTeam(it.optString("league"), it.optString("id"), it.optString("name"), it.optString("logo")) }
            ?.takeIf { it.id.isNotBlank() }
        return HomeSnapshot(devices, parseStates(data.optJSONObject("states")), team)
    }

    /** Gli stati letti adesso dai servizi dei dispositivi. */
    suspend fun states(url: String, token: String, ids: List<String>): Map<String, DeviceState> =
        parseStates(request(url, token, "POST", "/api/devices/states", JSONObject().put("ids", JSONArray(ids))).optJSONObject("states"))

    suspend fun power(url: String, token: String, id: String, on: Boolean) {
        request(url, token, "POST", "/api/devices/control", JSONObject().put("applianceId", id).put("action", "power").put("on", on))
    }

    /** Posizione in classifica, prossima partita e ultimi risultati, letti da ESPN dal server. */
    suspend fun team(url: String, token: String, team: FavoriteTeam): TeamInfo {
        val o = request(url, token, "GET", "/api/football/team/${team.league}/${team.id}")
        val standing = o.optJSONObject("standing")
        return TeamInfo(
            standing?.optInt("rank"), standing?.optInt("points"), standing?.optInt("played"),
            o.optJSONObject("next")?.let(::match), o.optJSONArray("recent").objects().map(::match),
        )
    }

    // ESPN scrive le date senza secondi ("2026-12-05T17:00Z"), che Instant.parse non accetta.
    private val EspnDate = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm[:ss][.SSS]XXX")

    private val logos = ConcurrentHashMap<String, ImageBitmap>()

    /** Lo stemma di una squadra, tenuto in memoria; null se non si scarica. */
    suspend fun logo(url: String): ImageBitmap? {
        if (url.isBlank()) return null
        logos[url]?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching { URL(url).openStream().use { BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull()?.also { logos[url] = it }
        }
    }

    private fun match(m: JSONObject): Match {
        fun side(s: JSONObject?) = MatchSide(
            s?.optString("id").orEmpty(), s?.optString("name").orEmpty(), s?.optString("logo").orEmpty(),
            s?.optString("score")?.takeIf { s.has("score") && !s.isNull("score") },
        )
        return Match(
            runCatching { java.time.OffsetDateTime.parse(m.optString("date"), EspnDate).toInstant().toEpochMilli() }.getOrDefault(0L),
            m.optBoolean("timeValid", true), m.optString("competition"), m.optString("state"), m.optString("detail"),
            side(m.optJSONObject("home")), side(m.optJSONObject("away")),
        )
    }

    private fun parseStates(o: JSONObject?): Map<String, DeviceState> = o?.keys()?.asSequence()?.associateWith { id ->
        val s = o.getJSONObject(id)
        fun num(k: String) = if (s.isNull(k)) null else s.optDouble(k).takeIf { !it.isNaN() }
        DeviceState(if (s.isNull("power")) null else s.optBoolean("power"), num("temperature"), num("humidity"), s.optBoolean("reachable", true))
    }.orEmpty()

    private suspend fun request(url: String, token: String, method: String, path: String, body: JSONObject? = null): JSONObject =
        withContext(Dispatchers.IO) {
            val c = open(url, path, method, token)
            try {
                if (body != null) {
                    c.setRequestProperty("Content-Type", "application/json")
                    c.doOutput = true
                    c.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                if (c.responseCode !in 200..299) throw failure(c)
                val text = c.inputStream.bufferedReader().use { it.readText() }
                if (text.isBlank()) JSONObject() else JSONObject(text)
            } catch (e: IOException) {
                throw HommaterialException("Server non raggiungibile")
            } finally {
                c.disconnect()
            }
        }

    private fun open(base: String, path: String, method: String, token: String?) =
        (URL(base.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8_000
            readTimeout = 20_000
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            if (token != null) setRequestProperty("X-Session", token)
        }

    /** L'errore come lo dice il server; 401 vuol dire sessione scaduta o account cancellato. */
    private fun failure(c: HttpURLConnection): HommaterialException {
        val msg = runCatching { JSONObject(c.errorStream.bufferedReader().use { it.readText() }).optString("error") }.getOrNull()
        return HommaterialException(msg?.takeIf { it.isNotBlank() } ?: "Errore del server (${c.responseCode})", expired = c.responseCode == 401 && !c.url.path.endsWith("/login"))
    }

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else List(length()) { getJSONObject(it) }
    private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else List(length()) { getString(it) }
}
