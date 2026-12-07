package app.kanso.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Una GET che torna JSON, con tempi brevi: sono dati di contorno, se la rete non c'è si lascia perdere. */
internal suspend fun getJson(url: String): JSONObject = withContext(Dispatchers.IO) {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 8_000; readTimeout = 8_000 }
    try {
        check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
        JSONObject(conn.inputStream.bufferedReader().readText())
    } finally { conn.disconnect() }
}

internal fun enc(s: String): String = URLEncoder.encode(s.trim(), "UTF-8")

/** Una squadra di calcio di TheSportsDB. */
data class Team(
    val id: String, val name: String, val league: String, val badge: String,
    val stadium: String = "", val city: String = "", val founded: String = "", val about: String = "",
)

/** Una partita: [time] in millisecondi, null se l'orario non è noto. I gol sono null finché non si gioca. */
data class Match(
    val home: String, val away: String, val homeBadge: String, val awayBadge: String,
    val league: String, val time: Long?, val venue: String, val homeGoals: Int?, val awayGoals: Int?,
)

/**
 * La squadra del cuore, da TheSportsDB con la chiave pubblica gratuita: cerca le squadre, la prossima partita,
 * l'ultimo risultato e la scheda della squadra. Nessun account e nessun dato dell'utente: solo il nome cercato.
 */
object Football {
    private const val API = "https://www.thesportsdb.com/api/v1/json/123"

    suspend fun search(name: String): List<Team> {
        val teams = getJson("$API/searchteams.php?t=${enc(name)}").optJSONArray("teams") ?: return emptyList()
        return (0 until teams.length()).map { teams.getJSONObject(it) }.filter { it.optString("strSport") == "Soccer" }.map(::team)
    }

    suspend fun team(id: String): Team? = getJson("$API/lookupteam.php?id=${enc(id)}").optJSONArray("teams")?.optJSONObject(0)?.let(::team)

    suspend fun next(id: String): Match? = getJson("$API/eventsnext.php?id=${enc(id)}").optJSONArray("events")?.optJSONObject(0)?.let(::match)

    suspend fun last(id: String): Match? = getJson("$API/eventslast.php?id=${enc(id)}").optJSONArray("results")?.optJSONObject(0)?.let(::match)

    private fun JSONObject.text(key: String) = optString(key).takeUnless { it == "null" }.orEmpty()

    private fun team(o: JSONObject) = Team(
        o.text("idTeam"), o.text("strTeam"), o.text("strLeague"), o.text("strBadge"),
        o.text("strStadium"), o.text("strLocation"), o.text("intFormedYear"),
        // La descrizione in italiano se c'è, altrimenti in inglese; solo il primo paragrafo.
        o.text("strDescriptionIT").ifBlank { o.text("strDescriptionEN") }.trim().substringBefore("\n").trim(),
    )

    internal fun match(o: JSONObject) = Match(
        o.text("strHomeTeam"), o.text("strAwayTeam"), o.text("strHomeTeamBadge"), o.text("strAwayTeamBadge"),
        o.text("strLeague"), matchTime(o.text("strTimestamp"), o.text("dateEvent")), o.text("strVenue"),
        o.text("intHomeScore").toIntOrNull(), o.text("intAwayScore").toIntOrNull(),
    )

    /** L'orario arriva in UTC ("2026-12-10T17:45:00"); senza orario vale la mezzanotte UTC del giorno, o null. */
    internal fun matchTime(timestamp: String, date: String): Long? = runCatching {
        LocalDateTime.parse(timestamp.removeSuffix("Z").substringBefore('+')).toInstant(ZoneOffset.UTC).toEpochMilli()
    }.getOrNull() ?: runCatching { Instant.parse("${date}T00:00:00Z").toEpochMilli() }.getOrNull()
}

/** Stemmi e immagini piccole dal web, tenuti in memoria. */
object WebImages {
    private val cache = LruCache<String, Bitmap>(40)

    fun cached(url: String): Bitmap? = cache.get(url)

    suspend fun load(url: String): Bitmap? {
        if (url.isBlank()) return null
        cache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 8_000; readTimeout = 8_000 }
                try { conn.inputStream.use { BitmapFactory.decodeStream(it) } } finally { conn.disconnect() }
            }.getOrNull()?.also { cache.put(url, it) }
        }
    }
}
