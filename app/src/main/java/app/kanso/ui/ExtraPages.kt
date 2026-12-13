package app.kanso.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kanso.KansoViewModel
import app.kanso.data.DayForecast
import app.kanso.data.Football
import app.kanso.data.Match
import app.kanso.data.Player
import app.kanso.data.Standing
import app.kanso.data.Team
import app.kanso.data.skyOf
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Una pagina a tutto schermo sopra le tre pagine, come le impostazioni: intestazione con «Fine» e contenuto che scorre. */
@Composable
private fun FullPage(eyebrow: String, title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().backdrop(cloth = true)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()
                .sideInsetsPadding().padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.padding(horizontal = 4.dp)) { PageHeader(eyebrow, title) { PillButton("Fine", filled = false, onClick = onClose) } }
            content()
        }
    }
}

@Composable
private fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = K.Muted, modifier = Modifier.padding(horizontal = 4.dp))

// --- Meteo ----------------------------------------------------------------------------------------

private val weekday = DateTimeFormatter.ofPattern("EEE d", Locale.ITALIAN)

private fun dayName(d: DayForecast, index: Int) = when (index) {
    0 -> "Oggi"
    1 -> "Domani"
    else -> runCatching { LocalDate.parse(d.date).format(weekday).replaceFirstChar { it.uppercase() } }.getOrDefault(d.date)
}

private fun deg(v: Double) = "${v.roundToInt()}°"

/** Il meteo nel dettaglio: adesso, le prossime 24 ore e i prossimi 7 giorni. */
@Composable
fun WeatherPage(vm: KansoViewModel) {
    val close = { vm.weatherOpen = false }
    val p = vm.prefs
    FullPage(if (p.weatherAuto || p.weatherPlace.isBlank()) "Posizione attuale" else p.weatherPlace, "Meteo", close) {
        val w = vm.weather ?: return@FullPage Note("Meteo non disponibile: controlla la connessione o la posizione.")
        val sky = skyOf(w.code)
        val today = w.days.firstOrNull()
        // Adesso: icona e gradi in grande, poi il cielo e la giornata.
        KCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(skyIcon(sky, w.day), null, Modifier.size(64.dp), tint = K.Shu)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(deg(w.temperature), style = MaterialTheme.typography.displayMedium, color = K.Paper, maxLines = 1)
                    Text(skyName(sky), style = MaterialTheme.typography.titleMedium, color = K.Paper)
                    today?.let { Text("Max ${deg(it.max)} · Min ${deg(it.min)}", style = MaterialTheme.typography.bodyMedium, color = K.Muted) }
                }
            }
        }
        // KCard è un Box: le righe vanno in una Column, se no si disegnano una sopra l'altra.
        KCard { Column {
            // Due per riga, ognuno nella sua metà: con caratteri grandi o valori lunghi non si accavallano.
            Row(Modifier.fillMaxWidth()) {
                Fact("Percepita", w.feels?.let(::deg) ?: "–")
                Fact("Umidità", w.humidity?.let { "$it%" } ?: "–")
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                Fact("Vento", w.wind?.let { "${it.roundToInt()} km/h" } ?: "–")
                Fact("Pioggia", today?.rain?.let { "$it%" } ?: "–")
            }
            today?.takeIf { it.sunrise.isNotBlank() }?.let {
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth()) {
                    Fact("Alba", it.sunrise)
                    Fact("Tramonto", it.sunset)
                }
            }
        } }
        if (w.hours.isNotEmpty()) {
            Eyebrow("Prossime ore", Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            KCard {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    w.hours.forEachIndexed { i, h ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (i == 0) "Ora" else h.time.substringAfter('T'), style = MaterialTheme.typography.labelMedium, color = K.Muted)
                            Spacer(Modifier.height(8.dp))
                            Icon(skyIcon(skyOf(h.code), h.day), skyName(skyOf(h.code)), Modifier.size(24.dp), tint = if (K.skeuo || K.dueffe) K.Shu else K.Paper)
                            Spacer(Modifier.height(8.dp))
                            Text(deg(h.temperature), style = MaterialTheme.typography.titleMedium, color = K.Paper)
                            Text(h.rain?.takeIf { it > 0 }?.let { "$it%" } ?: " ", style = MaterialTheme.typography.labelSmall, color = K.Muted)
                        }
                    }
                }
            }
        }
        if (w.days.isNotEmpty()) {
            Eyebrow("Prossimi giorni", Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            KCard {
                val low = w.days.minOf { it.min }
                val high = w.days.maxOf { it.max }
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    w.days.forEachIndexed { i, d -> DayRow(dayName(d, i), d, low, high) }
                }
            }
        }
        Text("Dati di Open-Meteo.", style = MaterialTheme.typography.labelMedium, color = K.Faint, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun RowScope.Fact(label: String, value: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = K.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.labelMedium, color = K.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Un giorno: nome, cielo, pioggia e la barra tra minima e massima, sulla scala di tutta la settimana. */
@Composable
private fun DayRow(name: String, d: DayForecast, low: Double, high: Double) {
    val sky = skyOf(d.code)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.titleSmall, color = K.Paper, modifier = Modifier.width(72.dp), maxLines = 1)
        Icon(skyIcon(sky, true), skyName(sky), Modifier.size(22.dp), tint = if (K.skeuo || K.dueffe) K.Shu else K.Paper)
        Text(d.rain?.takeIf { it >= 10 }?.let { "$it%" }.orEmpty(), style = MaterialTheme.typography.labelSmall, color = K.Muted, modifier = Modifier.width(40.dp).padding(start = 6.dp))
        Text(deg(d.min), style = MaterialTheme.typography.bodyMedium, color = K.Muted, modifier = Modifier.width(36.dp), textAlign = TextAlign.End)
        // La parte colorata va dalla minima alla massima del giorno.
        val span = (high - low).takeIf { it > 0 } ?: 1.0
        val from = ((d.min - low) / span).toFloat().coerceIn(0f, 0.95f)
        val to = ((d.max - low) / span).toFloat().coerceIn(from + 0.05f, 1f)
        Row(Modifier.weight(1f).padding(horizontal = 10.dp).height(6.dp).clip(CircleShape).background(K.Line)) {
            if (from > 0f) Spacer(Modifier.weight(from))
            Box(Modifier.weight(to - from).fillMaxSize().clip(CircleShape).background(K.Shu))
            if (to < 1f) Spacer(Modifier.weight(1f - to))
        }
        Text(deg(d.max), style = MaterialTheme.typography.bodyMedium, color = K.Paper, modifier = Modifier.width(36.dp))
    }
}

// --- Squadra del cuore ----------------------------------------------------------------------------

/** Tutto sulla squadra del cuore: competizioni, partite, classifica, rosa e storia. */
@Composable
fun TeamPage(vm: KansoViewModel) {
    val id = vm.prefs.teamId
    // null finché si carica; poi il risultato, o vuoto se la rete non risponde.
    val team by produceState<Result<Team?>?>(null, id) { value = runCatching { Football.team(id) } }
    val last by produceState<Match?>(null, id) { value = runCatching { Football.last(id) }.getOrNull() }
    val leagueId = team?.getOrNull()?.leagueId.orEmpty()
    val table by produceState<List<Standing>?>(null, leagueId) { if (leagueId.isNotBlank()) value = runCatching { Football.table(leagueId) }.getOrDefault(emptyList()) }
    val players by produceState<List<Player>?>(null, id) { value = runCatching { Football.players(id) }.getOrDefault(emptyList()) }
    // Ogni minuto il risultato della partita in corso; quelle finite spariscono.
    LaunchedEffect(id) { while (true) { vm.tickMatches(); kotlinx.coroutines.delay(60_000) } }
    val now = System.currentTimeMillis()
    val matches = vm.matches.filterNot { it.over(now) }
    val playing = matches.firstOrNull { it.live(now) }
    val next = matches.firstOrNull()
    val t = team?.getOrNull()
    FullPage("Squadra del cuore", vm.prefs.teamName, { vm.teamOpen = false }) {
        KCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TeamBadge(t?.badge ?: vm.prefs.teamBadge, 96.dp)
                Spacer(Modifier.height(12.dp))
                val facts = listOfNotNull(t?.league?.ifBlank { null }, t?.founded?.ifBlank { null }?.let { "dal $it" })
                if (facts.isNotEmpty()) Text(facts.joinToString(" · "), style = MaterialTheme.typography.titleMedium, color = K.Paper, textAlign = TextAlign.Center)
                if (!t?.stadium.isNullOrBlank()) Text(listOf(t!!.stadium, t.city).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = K.Muted, textAlign = TextAlign.Center)
                if (team == null) Text("Caricamento…", style = MaterialTheme.typography.bodyMedium, color = K.Muted)
            }
        }
        if (team != null && t == null && last == null && next == null) Note("Dati non disponibili: controlla la connessione.")

        t?.competitions?.takeIf { it.isNotEmpty() }?.let { list ->
            Eyebrow("Competizioni", Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            KCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    list.forEach { Text(it, style = MaterialTheme.typography.titleMedium, color = K.Paper) }
                }
            }
        }

        playing?.let { m ->
            Eyebrow(if (m.status == "HT") "Intervallo" else "In corso", Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            MatchBox(m, listOf(m.league, m.venue).filter { it.isNotBlank() }.joinToString(" · "), score = true)
        }
        (matches - setOfNotNull(playing)).takeIf { it.isNotEmpty() }?.let { list ->
            Eyebrow(if (list.size == 1) "Prossima partita" else "Prossime partite", Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                list.forEach { m -> MatchBox(m, listOf(whenText(m), m.league, m.venue).filter { it.isNotBlank() }.joinToString(" · ")) }
            }
        }
        last?.let { m ->
            Eyebrow("Ultimo risultato", Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            val day = m.time?.let { SimpleDateFormat("EEEE d MMMM", Locale.ITALIAN).format(Date(it)) }.orEmpty()
            MatchBox(m, listOf(day, m.league).filter { it.isNotBlank() }.joinToString(" · "), score = true)
        }

        table?.takeIf { it.isNotEmpty() }?.let { rows ->
            Eyebrow("Classifica · ${t?.league.orEmpty()}", Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            KCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row {
                        Spacer(Modifier.weight(1f))
                        Text("G", style = MaterialTheme.typography.labelMedium, color = K.Muted, modifier = Modifier.width(32.dp), textAlign = TextAlign.End)
                        Text("Pt", style = MaterialTheme.typography.labelMedium, color = K.Muted, modifier = Modifier.width(40.dp), textAlign = TextAlign.End)
                    }
                    rows.forEach { StandingRow(it, mine = it.teamId == id) }
                    // Con la chiave gratuita arrivano solo le prime posizioni.
                    if (rows.none { it.teamId == id }) Text("La tua squadra non è tra le prime ${rows.size}.", style = MaterialTheme.typography.bodyMedium, color = K.Muted)
                }
            }
        }

        players?.takeIf { it.isNotEmpty() }?.let { list ->
            Eyebrow("Giocatori", Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            KCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { list.forEach { PlayerRow(it) } }
            }
        }

        t?.about?.takeIf { it.isNotBlank() }?.let {
            Eyebrow("La squadra", Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            KCard { Text(it, style = MaterialTheme.typography.bodyMedium, color = K.Paper) }
        }
        Text("Dati di TheSportsDB: parte solo l'identificativo della squadra.", style = MaterialTheme.typography.labelMedium, color = K.Faint, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

/** Una partita: i due stemmi ai lati, al centro le squadre (o il risultato) e il dettaglio. */
@Composable
private fun MatchBox(m: Match, detail: String, score: Boolean = false) {
    KCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TeamBadge(m.homeBadge, 44.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${m.home} – ${m.away}", style = MaterialTheme.typography.titleSmall, color = K.Paper, textAlign = TextAlign.Center)
                if (score && m.homeGoals != null && m.awayGoals != null) Text("${m.homeGoals} – ${m.awayGoals}", style = MaterialTheme.typography.headlineMedium, color = K.Shu)
                if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.labelMedium, color = K.Muted, textAlign = TextAlign.Center)
            }
            TeamBadge(m.awayBadge, 44.dp)
        }
    }
}

@Composable
private fun StandingRow(s: Standing, mine: Boolean) {
    val color = if (mine) K.Shu else K.Paper
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${s.rank}", style = MaterialTheme.typography.titleSmall, color = color, modifier = Modifier.width(26.dp))
        TeamBadge(s.badge.removeSuffix("/tiny"), 24.dp)
        Spacer(Modifier.width(10.dp))
        Text(s.team, style = MaterialTheme.typography.titleSmall, color = color, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(s.played, style = MaterialTheme.typography.bodyMedium, color = K.Muted, modifier = Modifier.width(32.dp), textAlign = TextAlign.End)
        Text(s.points, style = MaterialTheme.typography.titleSmall, color = color, modifier = Modifier.width(40.dp), textAlign = TextAlign.End)
    }
}

@Composable
private fun PlayerRow(pl: Player) {
    val src = pl.photo.takeIf { it.isNotBlank() }?.let { "$it/small" }.orEmpty()
    val bmp by produceState(app.kanso.data.WebImages.cached(src), src) { value = app.kanso.data.WebImages.load(src) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(K.SurfaceHigher), contentAlignment = Alignment.Center) {
            bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                ?: Icon(Icons.Rounded.Person, null, Modifier.size(24.dp), tint = K.Muted)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(pl.name, style = MaterialTheme.typography.titleMedium, color = K.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(pl.position, pl.nationality).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = K.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (pl.number.isNotBlank()) Text(pl.number, style = MaterialTheme.typography.titleLarge, color = K.Shu)
    }
}
