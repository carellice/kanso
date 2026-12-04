package app.kanso.ui

import android.Manifest
import android.content.Intent
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Work
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import app.kanso.data.EventKind
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kanso.AGENDA_DAYS
import app.kanso.KansoViewModel
import app.kanso.data.AgendaEvent
import app.kanso.data.dayKey
import app.kanso.data.eventUri
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * La pagina a destra della Home: l'agenda dei prossimi giorni a tutto schermo. Un giorno per gruppo, col numero grande;
 * sotto, un impegno per riga con l'orario a sinistra, il colore del calendario e il luogo. Un tocco apre l'impegno.
 */
@Composable
fun AgendaPage(vm: KansoViewModel, active: Boolean) {
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshAgenda() }
    val list = rememberLazyListState()
    var filter by remember { mutableStateOf<EventKind?>(null) }
    // Arrivando sulla pagina gli impegni si rileggono; uscendo si torna in cima, senza filtro.
    LaunchedEffect(active) { if (active) vm.refreshAgenda() else { list.scrollToItem(0); filter = null } }
    val now = System.currentTimeMillis()
    val today = dayKey(now, false)
    val tomorrow = dayKey(now + 86_400_000L, false)
    // Agenda illustrata: il tipo di ogni impegno; vuota nell'agenda classica.
    val kinds = remember(vm.agenda, vm.eventKinds, vm.smartAgenda) { vm.agenda.mapNotNull { e -> vm.kindOf(e)?.let { e to it } }.toMap() }
    val counts = remember(kinds) { kinds.values.groupingBy { it }.eachCount().toList().sortedByDescending { it.second } }
    val shown = filter?.takeIf { f -> counts.any { it.first == f } }
    val days = remember(vm.agenda, kinds, shown) { vm.agenda.filter { shown == null || kinds[it] == shown }.groupBy { it.day }.toList() }

    LazyColumn(
        Modifier.fillMaxSize().sideInsetsPadding(),
        state = list,
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 100.dp),
    ) {
        item {
            Box(Modifier.statusBarsPadding()) {
                PageHeader("Prossimi $AGENDA_DAYS giorni", "Agenda") {
                    if (vm.hasCalendarAccess) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RefreshButton(vm)
                        IconCircle(Icons.Rounded.Add, "Nuovo impegno") {
                            vm.start(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI))
                        }
                    }
                }
            }
        }
        item { NavigateButtons(vm) }
        if (counts.size > 1) item { KindFilters(counts, shown) { filter = if (filter == it) null else it } }
        when {
            !vm.hasCalendarAccess -> item {
                PermissionCard(
                    "I tuoi impegni, qui",
                    "Per mostrarti l'agenda, Kanso ha bisogno di leggere il calendario. Solo lettura, resta sul telefono.",
                    "Consenti",
                ) { ask.launch(Manifest.permission.READ_CALENDAR) }
            }
            days.isEmpty() -> item {
                KCard {
                    Column {
                        Text("Nessun impegno", style = MaterialTheme.typography.titleLarge, color = K.Paper)
                        Spacer(Modifier.height(4.dp))
                        Text("Nei prossimi $AGENDA_DAYS giorni hai spazio libero, per te.", style = MaterialTheme.typography.bodyMedium, color = K.Muted)
                    }
                }
            }
            else -> days.forEachIndexed { d, (day, events) ->
                item(key = "day$day") { DayHeader(day, today, tomorrow, events.size, first = d == 0, events.mapNotNull { kinds[it] }.distinct()) }
                items(events, key = { "${it.id}-${it.begin}" }) { e -> EventRow(vm, e, vm.agenda.indexOf(e), kinds[e]) }
            }
        }
    }
}

/** Il tasto Aggiorna: mentre i calendari si sincronizzano l'icona gira, accesa; alla fine un messaggio dice com'è andata. */
@Composable
private fun RefreshButton(vm: KansoViewModel) {
    val turn = remember { Animatable(0f) }
    LaunchedEffect(vm.agendaSyncing) {
        if (vm.agendaSyncing) while (true) { turn.animateTo(turn.value + 360f, tween(900, easing = LinearEasing)) }
        else { turn.animateTo(kotlin.math.ceil(turn.value / 360f) * 360f, tween(400, easing = Motion.Calm)); turn.snapTo(0f) }
    }
    IconCircle(
        Icons.Rounded.Refresh, if (vm.agendaSyncing) "Aggiornamento in corso" else "Aggiorna gli impegni",
        Modifier.graphicsLayer { rotationZ = turn.value }, active = vm.agendaSyncing,
    ) { vm.forceRefreshAgenda() }
}

/** Il numero del giorno grande, accanto «Oggi», «Domani» o il nome del giorno, e sotto il mese. */
@Composable
private fun DayHeader(day: Int, today: Int, tomorrow: Int, count: Int, first: Boolean, kinds: List<EventKind> = emptyList()) {
    val date = remember(day) { Calendar.getInstance().apply { set(day / 10000, day / 100 % 100 - 1, day % 100) }.time }
    val weekday = remember(day) { SimpleDateFormat("EEEE", Locale.ITALIAN).format(date).replaceFirstChar { it.uppercase() } }
    val month = remember(day) { SimpleDateFormat("MMMM", Locale.ITALIAN).format(date) }
    val isToday = day == today
    Row(
        Modifier.fillMaxWidth().padding(top = if (first) 8.dp else 28.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${day % 100}", style = MaterialTheme.typography.displaySmall, color = if (isToday) K.Shu else K.Paper,
            modifier = Modifier.width(64.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                when (day) { today -> "Oggi"; tomorrow -> "Domani"; else -> weekday },
                style = MaterialTheme.typography.titleLarge, color = K.Paper,
            )
            Text(
                if (day == today || day == tomorrow) "$weekday · $month" else month,
                style = MaterialTheme.typography.labelMedium, color = K.Muted,
            )
        }
        // Agenda illustrata: al posto del conteggio, le icone dei tipi di impegno della giornata.
        if (kinds.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(-6.dp)) { kinds.take(4).forEach { KindBadge(it, 26.dp) } }
        else Text(if (count == 1) "1 impegno" else "$count impegni", style = MaterialTheme.typography.labelMedium, color = K.Faint)
    }
}

/** Un impegno: inizio e fine a sinistra, il filo del colore del calendario, titolo e luogo; in corso si accende. */
@Composable
private fun EventRow(vm: KansoViewModel, e: AgendaEvent, index: Int, kind: EventKind?) {
    val a = remember(e.id, e.begin) { Animatable(0f) }
    LaunchedEffect(e.id, e.begin) { delay(40L * index.coerceIn(0, 10)); a.animateTo(1f, tween(500, easing = Motion.Calm)) }
    val live = isLive(e)
    Row(
        Modifier
            .padding(bottom = 10.dp)
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 12.dp.toPx() }
            .skin(
                RoundedCornerShape(20.dp), if (live) K.SurfaceHigh else K.Surface,
                border = if (live) K.Shu.copy(alpha = 0.5f) else kind?.let { kindColor(it).copy(alpha = 0.35f) } ?: K.Line, elevation = 3.dp,
            )
            .pressable(pressedScale = 0.98f) { vm.start(Intent(Intent.ACTION_VIEW, eventUri(e.id))) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(56.dp)) {
            if (e.allDay) Text("Tutto il\ngiorno", style = MaterialTheme.typography.labelMedium, color = K.Muted)
            else {
                Text(timeFormat.format(Date(e.begin)), style = MaterialTheme.typography.titleMedium, color = if (live) K.Shu else K.Paper)
                Text(timeFormat.format(Date(e.end)), style = MaterialTheme.typography.labelMedium, color = K.Muted)
            }
        }
        Box(Modifier.width(4.dp).fillMaxHeight().clip(CircleShape).background(Color(e.color)))
        Spacer(Modifier.width(14.dp))
        if (kind != null) { KindBadge(kind, 38.dp); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(e.title, style = MaterialTheme.typography.titleMedium, color = K.Paper, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (live) Text("In corso", style = MaterialTheme.typography.labelMedium, color = K.Shu)
            if (e.location.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Place, null, Modifier.size(14.dp), tint = K.Muted)
                Spacer(Modifier.width(4.dp))
                Text(e.location, style = MaterialTheme.typography.labelMedium, color = K.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Da 2 ore prima di ogni impegno con un luogo (e finché è in corso): un tocco mostra il percorso fin lì. */
@Composable
private fun NavigateButtons(vm: KansoViewModel) {
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(60_000); value = System.currentTimeMillis() } }
    val near = remember(vm.agenda, now / 60_000) {
        vm.agenda.filter { !it.allDay && it.location.isNotBlank() && now < it.end && it.begin - now <= 2 * 3_600_000L }
    }
    AnimatedVisibility(
        near.isNotEmpty(),
        enter = fadeIn(tween(300)) + expandVertically(Motion.soft()),
        exit = fadeOut(tween(150)) + shrinkVertically(Motion.soft()),
    ) {
        Column(Modifier.animateContentSize(Motion.soft()).padding(bottom = 4.dp)) { near.forEach { NavigateButton(vm, it, now) } }
    }
}

@Composable
private fun NavigateButton(vm: KansoViewModel, e: AgendaEvent, now: Long) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.padding(bottom = 10.dp).fillMaxWidth().clip(shape).background(K.Shu.copy(alpha = 0.14f))
            .border(1.dp, K.Shu.copy(alpha = 0.35f), shape)
            .pressable(pressedScale = 0.98f) { vm.navigate(e.location) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Directions, null, Modifier.size(22.dp), tint = K.Shu)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title, style = MaterialTheme.typography.titleSmall, color = K.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val at = if (e.begin <= now) "in corso" else "alle ${timeFormat.format(Date(e.begin))}"
            Text("${e.location} · $at", style = MaterialTheme.typography.labelMedium, color = K.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val timeFormat = SimpleDateFormat("HH:mm", Locale.ITALIAN)

/** I tipi di impegno dei prossimi giorni, dal più frequente: un tocco mostra solo quelli, un altro tocco li toglie. */
@Composable
private fun KindFilters(counts: List<Pair<EventKind, Int>>, selected: EventKind?, onPick: (EventKind) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        counts.forEach { (kind, n) ->
            val on = kind == selected
            val color = kindColor(kind)
            val bg by animateColorAsState(if (on) color.copy(alpha = 0.28f) else K.Surface, tween(250), label = "chip")
            Row(
                Modifier.clip(CircleShape).background(bg).border(1.dp, if (on) color else K.Line, CircleShape)
                    .pressable(pressedScale = 0.94f) { onPick(kind) }
                    .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KindBadge(kind, 26.dp)
                Spacer(Modifier.width(8.dp))
                Text("${kind.label} · $n", style = MaterialTheme.typography.labelMedium, color = if (on) K.Paper else K.Muted)
            }
        }
    }
}

/** L'icona del tipo di impegno in un cerchio del suo colore. */
@Composable
private fun KindBadge(kind: EventKind, size: Dp) {
    val color = kindColor(kind)
    Box(
        Modifier.size(size).clip(CircleShape).background(K.Surface).background(color.copy(alpha = 0.22f)).border(1.dp, color.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(kindIcon(kind), kind.label, Modifier.size(size * 0.55f), tint = color) }
}

private fun kindIcon(kind: EventKind): ImageVector = when (kind) {
    EventKind.COMPLEANNO -> Icons.Rounded.Cake
    EventKind.LAVORO -> Icons.Rounded.Work
    EventKind.SALUTE -> Icons.Rounded.MedicalServices
    EventKind.SPORT -> Icons.Rounded.FitnessCenter
    EventKind.VIAGGIO -> Icons.Rounded.Flight
    EventKind.CIBO -> Icons.Rounded.Restaurant
    EventKind.FESTA -> Icons.Rounded.Celebration
    EventKind.STUDIO -> Icons.Rounded.School
    EventKind.SPESA -> Icons.Rounded.ShoppingCart
    EventKind.SCADENZA -> Icons.Rounded.Payments
    EventKind.CHIAMATA -> Icons.Rounded.Call
    EventKind.CASA -> Icons.Rounded.Home
    EventKind.ALTRO -> Icons.Rounded.Event
}

/** Colori vivi ma non accesi, leggibili sia sul chiaro sia sullo scuro. */
private fun kindColor(kind: EventKind): Color = Color(when (kind) {
    EventKind.COMPLEANNO -> 0xFFE0609A
    EventKind.LAVORO -> 0xFF4F8FD9
    EventKind.SALUTE -> 0xFF3BAE8E
    EventKind.SPORT -> 0xFFE07B39
    EventKind.VIAGGIO -> 0xFF3FA7C9
    EventKind.CIBO -> 0xFFD9A03B
    EventKind.FESTA -> 0xFF9B6BD9
    EventKind.STUDIO -> 0xFF6E7BD9
    EventKind.SPESA -> 0xFF7BAF3F
    EventKind.SCADENZA -> 0xFFD9534F
    EventKind.CHIAMATA -> 0xFF4BB0A0
    EventKind.CASA -> 0xFFA6845C
    EventKind.ALTRO -> 0xFF8E8E8E
})

private fun isLive(e: AgendaEvent): Boolean {
    val now = System.currentTimeMillis()
    return !e.allDay && e.begin <= now && now < e.end
}

/** Il riassunto delle notifiche che scende dall'alto, con lo swipe verso il basso in Home. */
@Composable
fun NotesOverlay(vm: KansoViewModel) {
    Box(
        Modifier
            .fillMaxSize()
            .background(K.Ink.copy(alpha = 0.9f))
            .pointerInput(Unit) { detectTapGestures { vm.notesOpen = false } }
            // Su richiude il pannello, come la tendina di sistema; un altro swipe giù apre le notifiche di Android.
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (total < -24.dp.toPx()) vm.notesOpen = false
                        else if (total > 40.dp.toPx()) { vm.notesOpen = false; vm.expandNotifications() }
                    },
                ) { _, dy -> total += dy }
            },
    ) {
        Column(
            Modifier
                .statusBarsPadding()
                .sideInsetsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .pointerInput(Unit) { detectTapGestures { } },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SummaryCard(vm)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Notifiche di Android", filled = false) { vm.notesOpen = false; vm.expandNotifications() }
                PillButton("Chiudi", filled = false) { vm.notesOpen = false }
            }
        }
    }
}
