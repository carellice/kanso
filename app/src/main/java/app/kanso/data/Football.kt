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
    /** Il campionato, per la classifica, e tutte le competizioni a cui partecipa (campionato, coppe). */
    val leagueId: String = "", val competitions: List<String> = emptyList(),
)

/** Una riga della classifica. */
data class Standing(val rank: Int, val teamId: String, val team: String, val badge: String, val played: String, val points: String, val goalDiff: String, val form: String)

/** Un giocatore della rosa: [photo] il ritaglio o la foto, se ci sono. */
data class Player(val name: String, val position: String, val number: String, val nationality: String, val photo: String)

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

    /** La classifica attuale del campionato (con la chiave gratuita, solo le prime posizioni). */
    suspend fun table(leagueId: String): List<Standing> {
        val rows = getJson("$API/lookuptable.php?l=${enc(leagueId)}").optJSONArray("table") ?: return emptyList()
        return (0 until rows.length()).map { rows.getJSONObject(it) }.map { o ->
            Standing(o.text("intRank").toIntOrNull() ?: 0, o.text("idTeam"), o.text("strTeam"), o.text("strBadge"),
                o.text("intPlayed"), o.text("intPoints"), o.text("intGoalDifference"), o.text("strForm"))
        }.sortedBy { it.rank }
    }

    /** La rosa (con la chiave gratuita, una parte). */
    suspend fun players(id: String): List<Player> {
        val list = getJson("$API/lookup_all_players.php?id=${enc(id)}").optJSONArray("player") ?: return emptyList()
        return (0 until list.length()).map { list.getJSONObject(it) }.filter { it.text("strPosition") != "Manager" }.map { o ->
            Player(o.text("strPlayer"), o.text("strPosition"), o.text("strNumber"), o.text("strNationality"), o.text("strCutout").ifBlank { o.text("strThumb") })
        }
    }

    private fun JSONObject.text(key: String) = optString(key).takeUnless { it == "null" }.orEmpty()

    private fun team(o: JSONObject) = Team(
        o.text("idTeam"), o.text("strTeam"), o.text("strLeague"), o.text("strBadge"),
        o.text("strStadium"), o.text("strLocation"), o.text("intFormedYear"),
        // La descrizione in italiano se c'è, altrimenti in inglese; solo il primo paragrafo.
        o.text("strDescriptionIT").ifBlank { o.text("strDescriptionEN") }.trim().substringBefore("\n").trim(),
        o.text("idLeague"),
        (listOf("strLeague") + (2..7).map { "strLeague$it" }).map { o.text(it) }.filter { it.isNotBlank() }.distinct(),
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
