package app.kanso.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kanso.KansoViewModel
import app.kanso.data.DeviceState
import app.kanso.data.HomeDevice
import app.kanso.data.Hommaterial
import app.kanso.data.Match
import app.kanso.data.TeamInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val HOMMATERIAL = "app.hommaterial"

/**
 * La pagina a destra della Home: quello che serve sapere oggi. L'agenda dei prossimi giorni e, dal server di casa
 * di Hommaterial, la domotica da comandare e la squadra del cuore.
 */
@Composable
fun TodayPage(vm: KansoViewModel, active: Boolean) {
    // Gli stati della casa cambiano anche da fuori: finché la pagina si guarda, si rileggono ogni mezzo minuto.
    LaunchedEffect(active, vm.homeLinked) {
        while (active && vm.homeLinked) { vm.refreshHome(); delay(30_000) }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().sideInsetsPadding().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val date = remember { SimpleDateFormat("EEEE d MMMM", Locale.ITALIAN).format(Date()) }
        PageHeader(date, "Oggi") {
            if (vm.homeLinked) IconCircle(Icons.Rounded.Refresh, "Aggiorna") { vm.refreshHome() }
        }
        Eyebrow("Agenda")
        AgendaPeek(vm)
        val team = vm.home?.team
        if (team != null) {
            Eyebrow("Squadra del cuore", Modifier.padding(top = 8.dp))
            TeamCard(vm, team.name, team.logo, team.id, vm.teamInfo)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Eyebrow("Casa", Modifier.weight(1f))
            if (vm.homeLinked && HOMMATERIAL in vm.byPkg) Text(
                "Apri Hommaterial", style = MaterialTheme.typography.labelMedium, color = K.Shu,
                modifier = Modifier.clip(CircleShape).pressable { vm.launch(HOMMATERIAL) }.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        if (!vm.homeLinked) LinkCard(vm) else HomeDevices(vm)
        Spacer(Modifier.navigationBarsPadding().height(60.dp))
    }
}

/** Collegamento al server di casa: indirizzo, nome e password, come nell'app Hommaterial. La password non si salva. */
@Composable
private fun LinkCard(vm: KansoViewModel) {
    var url by remember { mutableStateOf(vm.prefs.hmUrl) }
    var user by remember { mutableStateOf(vm.prefs.hmUser) }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(vm.homeError) }
    val scope = rememberCoroutineScope()
    KCard(Modifier.animateContentSize(Motion.soft())) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("La tua casa, qui", style = MaterialTheme.typography.titleLarge, color = K.Paper)
            Text(
                "Collega il server di casa di Hommaterial per vedere e comandare i dispositivi e seguire la squadra del cuore.",
                style = MaterialTheme.typography.bodyMedium, color = K.Muted,
            )
            Spacer(Modifier.height(4.dp))
            FieldBox(url, { url = it }, "Indirizzo, es. 192.168.1.10:3000")
            FieldBox(user, { user = it }, "Nome utente")
            FieldBox(password, { password = it }, "Password", password = true)
            error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = K.Shu) }
            PillButton(if (busy) "Collego…" else "Collega", Modifier.fillMaxWidth(), enabled = !busy && url.isNotBlank() && user.isNotBlank() && password.isNotEmpty()) {
                busy = true; error = null
                scope.launch { error = vm.linkHommaterial(url, user, password); busy = false; if (error == null) password = "" }
            }
        }
    }
}

/** I dispositivi divisi per stanza, due per riga; un tocco accende o spegne. */
@Composable
private fun HomeDevices(vm: KansoViewModel) {
    val home = vm.home
    vm.homeError?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = K.Shu) }
    if (home == null) {
        if (vm.homeError == null) Text("Leggo la casa…", style = MaterialTheme.typography.bodyMedium, color = K.Muted)
        return
    }
    if (home.devices.isEmpty()) {
        KCard { Text("Nessun dispositivo collegato in Hommaterial.", style = MaterialTheme.typography.bodyMedium, color = K.Muted) }
        return
    }
    val rooms = remember(home.devices) {
        home.devices.groupBy { it.room ?: "Senza stanza" }.toList()
            .sortedWith(compareBy({ it.first == "Senza stanza" }, { it.first.lowercase() }))
    }
    rooms.forEach { (room, devices) ->
        Text(room, style = MaterialTheme.typography.titleMedium, color = K.Paper, modifier = Modifier.padding(top = 4.dp))
        devices.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { DeviceTile(vm, it, home.states[it.id], Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DeviceTile(vm: KansoViewModel, d: HomeDevice, s: DeviceState?, modifier: Modifier) {
    val on = s?.power == true
    val offline = s?.reachable == false
    val glow by animateFloatAsState(if (on) 1f else 0f, Motion.soft(), label = "device")
    val icon = when {
        d.isSensor -> Icons.Rounded.Thermostat
        d.category == "LIGHT" -> Icons.Rounded.Lightbulb
        d.category == "SMARTPLUG" -> Icons.Rounded.Power
        else -> Icons.Rounded.PowerSettingsNew
    }
    val status = when {
        offline -> "Non raggiungibile"
        d.isSensor -> listOfNotNull(
            s?.temperature?.let { String.format(Locale.ITALIAN, "%.1f°", it) },
            s?.humidity?.let { "${it.toInt()}%" },
        ).joinToString(" · ").ifEmpty { "—" }
        s?.power == null -> "—"
        on -> "Acceso"
        else -> "Spento"
    }
    val canToggle = d.hasPower && !offline
    Column(
        modifier.height(96.dp)
            .skin(RoundedCornerShape(22.dp), androidx.compose.ui.graphics.lerp(K.Surface, K.SurfaceHigher, glow), elevation = 3.dp)
            .then(if (canToggle) Modifier.pressable(pressedScale = 0.96f) { vm.toggleDevice(d.id, !on) } else Modifier)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = if (on) K.Shu else K.Muted)
        Column {
            Text(d.name, style = MaterialTheme.typography.titleMedium, color = if (offline) K.Muted else K.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(status, style = MaterialTheme.typography.labelMedium, color = if (on) K.Shu else K.Muted, maxLines = 1)
        }
    }
}

/** Classifica, prossima partita (o quella in corso) e ultimi risultati; un tocco apre Hommaterial. */
@Composable
private fun TeamCard(vm: KansoViewModel, name: String, logo: String, id: String, info: TeamInfo?) {
    KCard(Modifier.animateContentSize(Motion.soft()).then(if (HOMMATERIAL in vm.byPkg) Modifier.pressable(pressedScale = 0.98f) { vm.launch(HOMMATERIAL) } else Modifier)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Logo(logo, 40.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleLarge, color = K.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val rank = info?.rank?.takeIf { it > 0 }
                    Text(
                        if (rank != null) "$rank° posto · ${info.points} punti" else if (info == null) "Leggo la classifica…" else "Classifica non disponibile",
                        style = MaterialTheme.typography.labelMedium, color = K.Muted,
                    )
                }
            }
            info?.next?.let { m ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Eyebrow(if (m.state == "in") "In corso · ${m.detail}" else "Prossima · ${when_(m)}")
                    MatchRow(m)
                }
            }
            if (!info?.recent.isNullOrEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Ultime", style = MaterialTheme.typography.labelMedium, color = K.Muted, modifier = Modifier.weight(1f))
                info!!.recent.reversed().forEach { m ->
                    val o = outcome(m, id)
                    Box(
                        Modifier.padding(start = 6.dp).size(26.dp).clip(CircleShape)
                            .background(when (o) { 'V' -> K.Shu; 'S' -> K.SurfaceHigher; else -> K.SurfaceHigh }),
                        contentAlignment = Alignment.Center,
                    ) { Text(o.toString(), style = MaterialTheme.typography.labelMedium, color = if (o == 'V') K.Ink else K.Paper) }
                }
            }
        }
    }
}

@Composable
private fun MatchRow(m: Match) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Logo(m.home.logo, 22.dp)
        Spacer(Modifier.width(8.dp))
        Text(m.home.name, style = MaterialTheme.typography.titleMedium, color = K.Paper, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (m.state == "pre") "–" else "${m.home.score ?: ""} – ${m.away.score ?: ""}",
            style = MaterialTheme.typography.titleMedium, color = if (m.state == "in") K.Shu else K.Paper,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        Text(m.away.name, style = MaterialTheme.typography.titleMedium, color = K.Paper, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
        Spacer(Modifier.width(8.dp))
        Logo(m.away.logo, 22.dp)
    }
}

@Composable
private fun Logo(url: String, size: Dp) {
    val image by produceState<ImageBitmap?>(null, url) { value = Hommaterial.logo(url) }
    Box(Modifier.size(size)) { image?.let { Image(it, null, Modifier.size(size)) } }
}

/** Giorno e ora della partita; senza ora fissata, solo il giorno. */
private fun when_(m: Match): String =
    SimpleDateFormat(if (m.timeValid) "EEE d MMM · HH:mm" else "EEE d MMM", Locale.ITALIAN).format(Date(m.date))

/** V, P o S per la squadra [id]; ai rigori i punteggi sono pari e conta chi passa, che qui non c'è: resta P. */
private fun outcome(m: Match, id: String): Char {
    val mine = if (m.home.id == id) m.home else m.away
    val other = if (mine === m.home) m.away else m.home
    val a = mine.score?.toIntOrNull() ?: return 'P'
    val b = other.score?.toIntOrNull() ?: return 'P'
    return if (a > b) 'V' else if (a < b) 'S' else 'P'
}

