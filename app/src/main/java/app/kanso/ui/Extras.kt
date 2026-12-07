package app.kanso.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Dehaze
import androidx.compose.material.icons.rounded.FilterDrama
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kanso.KansoViewModel
import app.kanso.data.Football
import app.kanso.data.Match
import app.kanso.data.Place
import app.kanso.data.Sky
import app.kanso.data.Team
import app.kanso.data.WeatherApi
import app.kanso.data.skyOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// --- Meteo ----------------------------------------------------------------------------------------

private fun skyIcon(sky: Sky, day: Boolean): ImageVector = when (sky) {
    Sky.CLEAR -> if (day) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay
    Sky.PARTLY -> if (day) Icons.Rounded.FilterDrama else Icons.Rounded.NightsStay
    Sky.CLOUDY -> Icons.Rounded.Cloud
    Sky.FOG -> Icons.Rounded.Dehaze
    Sky.RAIN -> Icons.Rounded.Umbrella
    Sky.SNOW -> Icons.Rounded.AcUnit
    Sky.STORM -> Icons.Rounded.Thunderstorm
}

private fun skyName(sky: Sky) = when (sky) {
    Sky.CLEAR -> "Sereno"; Sky.PARTLY -> "Poco nuvoloso"; Sky.CLOUDY -> "Nuvoloso"; Sky.FOG -> "Nebbia"
    Sky.RAIN -> "Pioggia"; Sky.SNOW -> "Neve"; Sky.STORM -> "Temporale"
}

/** Il meteo piccolo accanto all'ora: icona e gradi. Niente finché non c'è un dato. */
@Composable
fun WeatherBadge(vm: KansoViewModel, modifier: Modifier = Modifier) {
    val w = vm.weather ?: return
    val sky = skyOf(w.code)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(skyIcon(sky, w.day), skyName(sky), Modifier.size(20.dp), tint = if (K.skeuo || K.dueffe) K.Shu else K.Paper)
        Spacer(Modifier.width(6.dp))
        Text("${w.temperature.roundToInt()}°", style = MaterialTheme.typography.titleMedium, color = K.Paper)
    }
}

// --- Squadra del cuore ----------------------------------------------------------------------------

private val matchDay = SimpleDateFormat("EEE d MMM · HH:mm", Locale.ITALIAN)

private fun whenText(m: Match): String {
    val t = m.time ?: return ""
    val today = app.kanso.data.dayKey(System.currentTimeMillis(), false)
    val day = app.kanso.data.dayKey(t, false)
    val hour = SimpleDateFormat("HH:mm", Locale.ITALIAN).format(Date(t))
    return when (day) {
        today -> "Oggi · $hour"
        app.kanso.data.dayKey(System.currentTimeMillis() + 86_400_000L, false) -> "Domani · $hour"
        else -> matchDay.format(Date(t)).replaceFirstChar { it.uppercase() }
    }
}

/** Lo stemma di una squadra, scaricato da TheSportsDB nella misura piccola. */
@Composable
fun TeamBadge(url: String, size: Dp) {
    val src = url.takeIf { it.isNotBlank() }?.let { "$it/small" }.orEmpty()
    val bmp by produceState(app.kanso.data.WebImages.cached(src), src) { value = app.kanso.data.WebImages.load(src) }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.size(size)) }
            ?: Icon(Icons.Rounded.SportsSoccer, null, Modifier.size(size * 0.7f), tint = K.Muted)
    }
}

/** In cima all'agenda: la prossima partita della squadra del cuore. Un tocco apre la scheda della squadra. */
@Composable
fun MatchCard(vm: KansoViewModel, onClick: () -> Unit) {
    val m = vm.nextMatch ?: return
    val shape = RoundedCornerShape(if (K.metro) 0.dp else 20.dp)
    Row(
        Modifier.padding(bottom = 10.dp).fillMaxWidth().skin(shape, elevation = 3.dp)
            .pressable(pressedScale = 0.98f, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeamBadge(m.homeBadge, 34.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${m.home} – ${m.away}", style = MaterialTheme.typography.titleSmall, color = K.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text(listOf(whenText(m), m.league).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = K.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TeamBadge(m.awayBadge, 34.dp)
    }
}

/** La scheda della squadra del cuore: stemma, campionato, stadio, prossima partita, ultimo risultato e due righe di storia. */
@Composable
fun TeamSheet(vm: KansoViewModel, onDismiss: () -> Unit) {
    val id = vm.prefs.teamId
    val team by produceState<Team?>(null, id) { value = runCatching { Football.team(id) }.getOrNull() }
    val last by produceState<Match?>(null, id) { value = runCatching { Football.last(id) }.getOrNull() }
    val next = vm.nextMatch
    ModalCard(onDismiss) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            TeamBadge(team?.badge ?: vm.prefs.teamBadge, 72.dp)
            Spacer(Modifier.height(12.dp))
            Text(vm.prefs.teamName, style = MaterialTheme.typography.headlineMedium, color = K.Paper, textAlign = TextAlign.Center)
            team?.let { t ->
                val facts = listOfNotNull(t.league.ifBlank { null }, t.founded.ifBlank { null }?.let { "dal $it" })
                if (facts.isNotEmpty()) Text(facts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = K.Muted, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(18.dp))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                next?.let { m ->
                    InfoBlock("Prossima partita", "${m.home} – ${m.away}", listOf(whenText(m), m.league, m.venue).filter { it.isNotBlank() }.joinToString("\n"))
                }
                last?.let { m ->
                    val score = if (m.homeGoals != null && m.awayGoals != null) "${m.home} ${m.homeGoals} – ${m.awayGoals} ${m.away}" else "${m.home} – ${m.away}"
                    InfoBlock("Ultimo risultato", score, listOf(m.time?.let { SimpleDateFormat("EEEE d MMMM", Locale.ITALIAN).format(Date(it)) }.orEmpty(), m.league).filter { it.isNotBlank() }.joinToString(" · "))
                }
                team?.let { t ->
                    if (t.stadium.isNotBlank()) InfoBlock("Stadio", t.stadium, t.city)
                    if (t.about.isNotBlank()) InfoBlock("La squadra", "", t.about)
                }
                if (team == null && last == null && next == null) Text("Dati non disponibili: controlla la connessione.", style = MaterialTheme.typography.bodyMedium, color = K.Muted)
            }
            Spacer(Modifier.height(20.dp))
            PillButton("Chiudi", filled = false, onClick = onDismiss)
        }
    }
}

@Composable
private fun InfoBlock(label: String, title: String, detail: String) {
    Column(Modifier.fillMaxWidth()) {
        Eyebrow(label)
        if (title.isNotBlank()) { Spacer(Modifier.height(4.dp)); Text(title, style = MaterialTheme.typography.titleMedium, color = K.Paper) }
        if (detail.isNotBlank()) { Spacer(Modifier.height(2.dp)); Text(detail, style = MaterialTheme.typography.bodyMedium, color = K.Muted) }
    }
}

// --- Impostazioni ---------------------------------------------------------------------------------

/** Una riga di risultato: icona o stemma, nome e dettaglio; un tocco la sceglie. */
@Composable
private fun PickRow(title: String, detail: String, leading: @Composable () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pressable(pressedScale = 0.98f, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = K.Paper)
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = K.Muted)
        }
    }
}

/** Cerca per nome con un campo e il tasto Cerca; mostra i risultati da scegliere, o un messaggio. */
@Composable
private fun <T> SearchPick(placeholder: String, search: suspend (String) -> List<T>, row: @Composable (T, () -> Unit) -> Unit, onPick: (T) -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<T>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { FieldBox(query, { query = it }, placeholder) }
        Spacer(Modifier.width(10.dp))
        PillButton(if (busy) "…" else "Cerca", enabled = query.isNotBlank() && !busy) {
            busy = true
            scope.launch {
                runCatching { search(query) }.onSuccess { results = it; failed = false }.onFailure { results = null; failed = true }
                busy = false
            }
        }
    }
    if (failed) Text("Ricerca non riuscita: controlla la connessione.", style = MaterialTheme.typography.bodyMedium, color = K.Alert, modifier = Modifier.padding(top = 8.dp))
    results?.let { list ->
        Spacer(Modifier.height(6.dp))
        if (list.isEmpty()) Text("Nessun risultato. Prova a scrivere il nome per intero.", style = MaterialTheme.typography.bodyMedium, color = K.Muted)
        list.forEach { item -> row(item) { onPick(item); results = null; query = "" } }
    }
}

/** Impostazioni della squadra del cuore: interruttore, squadra scelta e ricerca di un'altra. */
@Composable
fun TeamSettings(vm: KansoViewModel, toggle: @Composable (String, String, Boolean, (Boolean) -> Unit) -> Unit) {
    val p = vm.prefs
    toggle(
        "Prossima partita nell'agenda",
        if (p.teamId.isBlank()) "Prima scegli la squadra qui sotto" else "In cima all'agenda; un tocco apre la scheda della squadra",
        p.showTeam,
    ) { p.saveShowTeam(it); vm.refreshExtras(force = true) }
    Spacer(Modifier.height(8.dp))
    if (p.teamId.isNotBlank()) {
        PickRow(p.teamName, "La tua squadra", { TeamBadge(p.teamBadge, 36.dp) }) { }
        Spacer(Modifier.height(6.dp))
    }
    SearchPick(
        if (p.teamId.isBlank()) "Nome della squadra" else "Cambia squadra", { Football.search(it) },
        { t, pick -> PickRow(t.name, t.league, { TeamBadge(t.badge, 36.dp) }, pick) },
    ) { t -> p.saveTeam(t); p.saveShowTeam(true); vm.refreshExtras(force = true) }
    Spacer(Modifier.height(8.dp))
    Text("Dati di TheSportsDB: parte solo il nome cercato.", style = MaterialTheme.typography.labelMedium, color = K.Faint)
}

/** Impostazioni del meteo: interruttore, posizione attuale o città fissa. */
@Composable
fun WeatherSettings(vm: KansoViewModel, toggle: @Composable (String, String, Boolean, (Boolean) -> Unit) -> Unit) {
    val p = vm.prefs
    val context = LocalContext.current
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshExtras(force = true) }
    fun ensureLocation() {
        if (p.weatherAuto && context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            askLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }
    toggle(
        "Meteo accanto all'ora",
        if (p.showClock) "Icona e gradi di adesso, piccoli, a destra dell'orologio" else "Icona e gradi a destra dell'orologio: accendi anche «Mostra l'orologio»",
        p.showWeather,
    ) { on -> p.saveShowWeather(on); if (on) ensureLocation(); vm.refreshExtras(force = true) }
    Spacer(Modifier.height(8.dp))
    Segmented(listOf("Posizione attuale", "Città fissa"), if (p.weatherAuto) 0 else 1) { i ->
        p.saveWeatherAuto(i == 0); if (i == 0 && p.showWeather) ensureLocation(); vm.refreshExtras(force = true)
    }
    Spacer(Modifier.height(10.dp))
    if (p.weatherAuto) Text(
        "Usa la posizione approssimata del telefono, chiesta solo per il meteo.",
        style = MaterialTheme.typography.bodyMedium, color = K.Muted,
    ) else {
        if (p.weatherPlace.isNotBlank()) Text("Città: ${p.weatherPlace}", style = MaterialTheme.typography.titleMedium, color = K.Paper, modifier = Modifier.padding(bottom = 8.dp))
        SearchPick<Place>(
            if (p.weatherPlace.isBlank()) "Nome della città" else "Cambia città", { WeatherApi.places(it) },
            { pl, pick -> PickRow(pl.name, pl.region, { Box(Modifier.size(36.dp).clip(CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.WbSunny, null, tint = K.Muted) } }, pick) },
        ) { pl -> p.saveWeatherPlace(pl); vm.refreshExtras(force = true) }
    }
    Spacer(Modifier.height(8.dp))
    Text("Dati di Open-Meteo: partono solo le coordinate, arrotondate.", style = MaterialTheme.typography.labelMedium, color = K.Faint)
}
