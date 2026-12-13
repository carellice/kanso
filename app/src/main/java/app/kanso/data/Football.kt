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
    /** Per ritrovarla e aggiornarla: l'evento, la competizione, la stagione e la giornata. */
    val id: String = "", val leagueId: String = "", val season: String = "", val round: String = "",
    /** Lo stato di TheSportsDB: NS non iniziata, 1H, HT, 2H… in corso, FT finita. */
    val status: String = "", val homeId: String = "", val awayId: String = "",
) {
    /** Finita (o rinviata): dallo stato, oppure tre ore dopo il calcio d'inizio se i dati non si aggiornano. */
    fun over(now: Long) = status in ENDED || (time != null && now > time + 3 * 3_600_000L)

    /** In corso: iniziata e non ancora finita. */
    fun live(now: Long) = time != null && now >= time && !over(now)

    private companion object {
        val ENDED = setOf("FT", "AET", "PEN", "AP", "FT_PEN", "Match Finished", "AWD", "WO", "PST", "CANC", "ABD", "Postponed", "Cancelled")
    }
}

/**
 * La squadra del cuore, da TheSportsDB con la chiave pubblica gratuita: cerca le squadre, la prossima partita,
 * l'ultimo risultato e la scheda della squadra. Nessun account e nessun dato dell'utente: solo il nome cercato.
 */
object Football {
    private const val API = "https://www.thesportsdb.com/api/v1/json/123"

    /** Risposte già avute, per mezz'ora: riaprire la scheda non rifà le richieste (la chiave gratuita ne regge 30 al minuto). */
    private val answers = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Any>>()

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> memo(key: String, load: suspend () -> T): T {
        val now = System.currentTimeMillis()
        answers[key]?.let { (at, v) -> if (now - at < 30 * 60_000L) return v as T }
        // Si tengono solo le risposte piene: una vuota può essere la rete giù o «troppe richieste».
        return load().also { if (it != null && (it as? List<*>)?.isEmpty() != true) answers[key] = now to (it as Any) }
    }

    suspend fun search(name: String): List<Team> {
        val teams = getJson("$API/searchteams.php?t=${enc(name)}").optJSONArray("teams") ?: return emptyList()
        return (0 until teams.length()).map { teams.getJSONObject(it) }.filter { it.optString("strSport") == "Soccer" }.map(::team)
    }

    suspend fun team(id: String): Team? = memo("team$id") { team0(id) }

    private suspend fun team0(id: String): Team? = getJson("$API/lookupteam.php?id=${enc(id)}").optJSONArray("teams")?.optJSONObject(0)?.let(::team)

    suspend fun next(id: String): Match? = getJson("$API/eventsnext.php?id=${enc(id)}").optJSONArray("events")?.optJSONObject(0)?.let(::match)

    /** Tutte le partite di una giornata di una competizione. */
    suspend fun round(leagueId: String, round: String, season: String): List<Match> {
        val events = getJson("$API/eventsround.php?id=${enc(leagueId)}&r=${enc(round)}&s=${enc(season)}").optJSONArray("events") ?: return emptyList()
        return (0 until events.length()).map { match(events.getJSONObject(it)) }
    }

    /**
     * Le partite della squadra non ancora finite, dalla prima in corso fino a [until], e comunque almeno due.
     * Con la chiave gratuita «prossime partite» ne dà una sola: il campionato si legge giornata per giornata
     * (dalla precedente, che può avere la partita in corso); la prossima di qualsiasi competizione aggiunge le coppe.
     */
    suspend fun upcoming(id: String, until: Long): List<Match> {
        val now = System.currentTimeMillis()
        val found = mutableListOf<Match>()
        runCatching { next(id) }.getOrNull()?.let(found::add)
        val leagueId = runCatching { team(id)?.leagueId }.getOrNull().orEmpty()
        val ref = if (leagueId.isBlank()) null else runCatching {
            getJson("$API/eventsnextleague.php?id=${enc(leagueId)}").optJSONArray("events")?.optJSONObject(0)?.let(::match)
        }.getOrNull()
        val first = ref?.round?.toIntOrNull()
        if (ref != null && first != null) {
            for (r in (first - 1).coerceAtLeast(1)..first + 12) {
                // Una giornata ogni quattro secondi: a raffica la chiave gratuita risponde «troppe richieste»,
                // blocca per un po' tutte le risposte e lascerebbe senza dati anche la scheda della squadra.
                if (r > first - 1) kotlinx.coroutines.delay(4_000)
                // Stagione finita, o troppe richieste (la chiave gratuita ne regge 30 al minuto): si tiene quanto trovato.
                val all = runCatching { round(leagueId, r.toString(), ref.season) }.getOrNull()
                if (all.isNullOrEmpty()) break
                found += all.filter { it.homeId == id || it.awayId == id }
                val ahead = found.filter { !it.over(now) }
                if (ahead.size >= 2 && ahead.any { (it.time ?: 0L) > until }) break
            }
        }
        val ahead = found.distinctBy { it.id.ifBlank { "${it.home}${it.away}${it.time}" } }.filter { !it.over(now) }.sortedBy { it.time ?: Long.MAX_VALUE }
        return ahead.filterIndexed { i, m -> i < 2 || (m.time ?: Long.MAX_VALUE) <= until }
    }

    /** La stessa partita con i dati di adesso (risultato e stato), o null se non si trova. */
    suspend fun refresh(m: Match): Match? =
        if (m.leagueId.isNotBlank() && m.round.isNotBlank() && m.season.isNotBlank()) round(m.leagueId, m.round, m.season).firstOrNull { it.id == m.id }
        else null

    suspend fun last(id: String): Match? = memo("last$id") { last0(id) }

    private suspend fun last0(id: String): Match? = getJson("$API/eventslast.php?id=${enc(id)}").optJSONArray("results")?.optJSONObject(0)?.let(::match)

    /** La classifica attuale del campionato (con la chiave gratuita, solo le prime posizioni). */
    suspend fun table(leagueId: String): List<Standing> = memo("table$leagueId") { table0(leagueId) }

    private suspend fun table0(leagueId: String): List<Standing> {
        val rows = getJson("$API/lookuptable.php?l=${enc(leagueId)}").optJSONArray("table") ?: return emptyList()
        return (0 until rows.length()).map { rows.getJSONObject(it) }.map { o ->
            Standing(o.text("intRank").toIntOrNull() ?: 0, o.text("idTeam"), o.text("strTeam"), o.text("strBadge"),
                o.text("intPlayed"), o.text("intPoints"), o.text("intGoalDifference"), o.text("strForm"))
        }.sortedBy { it.rank }
    }

    /** La rosa (con la chiave gratuita, una parte). */
    suspend fun players(id: String): List<Player> = memo("players$id") { players0(id) }

    private suspend fun players0(id: String): List<Player> {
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
        o.text("idEvent"), o.text("idLeague"), o.text("strSeason"), o.text("intRound"),
        o.text("strStatus"), o.text("idHomeTeam"), o.text("idAwayTeam"),
    )

    /** Le partite trovate, da salvare sul telefono: restano anche se Kanso si riavvia o la rete non risponde. */
    fun toJson(list: List<Match>): String = org.json.JSONArray(list.map { m ->
        JSONObject().put("home", m.home).put("away", m.away).put("homeBadge", m.homeBadge).put("awayBadge", m.awayBadge)
            .put("league", m.league).put("time", m.time ?: JSONObject.NULL).put("venue", m.venue)
            .put("homeGoals", m.homeGoals ?: JSONObject.NULL).put("awayGoals", m.awayGoals ?: JSONObject.NULL)
            .put("id", m.id).put("leagueId", m.leagueId).put("season", m.season).put("round", m.round)
            .put("status", m.status).put("homeId", m.homeId).put("awayId", m.awayId)
    }).toString()

    fun fromJson(raw: String): List<Match> = runCatching {
        val a = org.json.JSONArray(raw)
        (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
            fun num(k: String) = if (o.isNull(k)) null else o.optLong(k)
            Match(
                o.text("home"), o.text("away"), o.text("homeBadge"), o.text("awayBadge"), o.text("league"), num("time"), o.text("venue"),
                num("homeGoals")?.toInt(), num("awayGoals")?.toInt(), o.text("id"), o.text("leagueId"), o.text("season"), o.text("round"),
                o.text("status"), o.text("homeId"), o.text("awayId"),
            )
        }
    }.getOrDefault(emptyList())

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
