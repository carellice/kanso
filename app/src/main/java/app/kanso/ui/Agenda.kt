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
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Church
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EmojiPeople
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.text.style.TextAlign
import app.kanso.data.AgendaView
import app.kanso.data.fromKey
import app.kanso.data.key
import app.kanso.data.loadRange
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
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
 * La pagina a destra della Home: l'agenda. Elenco dei prossimi giorni, uno per gruppo col numero grande e anche quelli
 * liberi; oppure la settimana, il mese o l'anno, scorrendo avanti e indietro. Un tocco apre l'impegno; tenendolo premuto
 * se ne sceglie l'icona.
 */
@Composable
fun AgendaPage(vm: KansoViewModel, active: Boolean) {
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshAgenda() }
    val list = rememberLazyListState()
    var filter by remember { mutableStateOf<EventKind?>(null) }
    /** Periodi di distanza da quello di oggi, nelle viste settimana, mese e anno. */
    var offset by remember { mutableIntStateOf(0) }
    /** Il giorno toccato nella vista mese. */
    var picked by remember { mutableStateOf<Int?>(null) }
    /** Gli impegni passati del periodo, nella loro sezione: si vedono solo se richiesti. */
    var showPast by remember { mutableStateOf(false) }
    /** Il promemoria da rimandare: la sua chiave e l'impegno. */
    var snoozing by remember { mutableStateOf<Pair<String, AgendaEvent>?>(null) }
    val view = vm.prefs.agendaView
    // Arrivando sulla pagina gli impegni si rileggono; uscendo si torna in cima, a oggi e senza filtro.
    LaunchedEffect(active) { if (active) vm.refreshAgenda() else { list.scrollToItem(0); filter = null; offset = 0; picked = null; showPast = false } }
    val now = System.currentTimeMillis()
    val today = dayKey(now, false)
    val tomorrow = dayKey(now + 86_400_000L, false)
    val (from, to) = remember(view, offset, today) { period(view, offset, fromKey(today)) }
    val ranged by produceState(emptyList<AgendaEvent>(), view, from, vm.agenda, vm.hasCalendarAccess) {
        if (view == AgendaView.LIST || !vm.hasCalendarAccess) { value = emptyList(); return@produceState }
        value = loadRange(vm.appContext, from, to)
        vm.classify(value.map { it.title }.distinct())
    }
    val events = if (view == AgendaView.LIST) vm.agenda else ranged
    // Il tipo di ogni impegno: scelto a mano o, con l'agenda illustrata, dall'AI.
    val kinds = remember(events, vm.eventKinds, vm.kindChoices, vm.smartAgenda) { events.mapNotNull { e -> vm.kindOf(e)?.let { e to it } }.toMap() }
    val counts = remember(kinds) { kinds.values.groupingBy { it }.eachCount().toList().sortedByDescending { it.second } }
    val shown = filter?.takeIf { f -> counts.any { it.first == f } }
    val visible = remember(events, kinds, shown) { events.filter { shown == null || kinds[it] == shown } }
    val byDay = remember(visible) { visible.groupBy { it.day } }
    // Settimana, mese e anno: i passati del periodo vanno nella loro sezione, dal più recente.
    val pastByDay = remember(visible, view, now / 60_000) {
        if (view == AgendaView.LIST) emptyMap()
        else visible.filter { isPast(it, now) }.groupBy { it.day }.toSortedMap(compareByDescending { it })
    }
    val pastCount = pastByDay.values.sumOf { it.size }
    // Tutti i giorni del periodo, anche quelli liberi; col filtro solo quelli che hanno impegni di quel tipo.
    val days = remember(from, to, byDay, shown) {
        generateSequence(from) { it.plusDays(1) }.takeWhile { it < to }.map(::key).filter { shown == null || it in byDay }.toList()
    }
    // Le partite della squadra del cuore (quelle finite spariscono): ogni minuto si aggiorna il risultato di quella in corso.
    LaunchedEffect(active) { while (active) { vm.tickMatches(); delay(60_000) } }
    val matches = vm.matches.filterNot { it.over(now) }
    // Nel loro giorno, se scelto e se quel giorno è tra quelli mostrati.
    val matchesByDay = if (vm.prefs.teamInDay) matches.filter { it.time != null }.groupBy { dayKey(it.time!!, false) } else emptyMap()
    val dayItems: androidx.compose.foundation.lazy.LazyListScope.(List<Int>, Map<Int, List<AgendaEvent>>, String) -> Unit = { ds, map, tag ->
        ds.forEachIndexed { d, day ->
            val es = map[day].orEmpty()
            val dayMatches = if (tag == "past") emptyList() else matchesByDay[day].orEmpty()
            item(key = "$tag$day") { DayHeader(day, today, tomorrow, es.size + dayMatches.size, first = d == 0, es.mapNotNull { e -> kinds[e]?.let { it to Color(e.color).readable() } }.distinctBy { it.first }, frozen = tag == "past") { vm.start(newEvent(day)) } }
            // Gli impegni e le partite in ordine d'orario: prima gli impegni che iniziano prima della partita.
            var done = 0
            dayMatches.forEach { m ->
                val split = es.count { it.allDay || it.begin <= (m.time ?: 0L) }
                if (split > done) es.subList(done, split).let { part -> items(part, key = { "$tag${it.id}-${it.begin}-${it.day}" }) { e -> EventRow(vm, e, es.indexOf(e), kinds[e]) } }
                done = maxOf(done, split)
                item(key = "match${m.id}${m.time}$day") { MatchCard(m) { vm.teamOpen = true } }
            }
            items(es.drop(done), key = { "$tag${it.id}-${it.begin}-${it.day}" }) { e -> EventRow(vm, e, es.indexOf(e), kinds[e]) }
        }
    }
    // In cima le prime due, se non vanno nel giorno. Nel giorno, quelle dei giorni non mostrati non compaiono affatto.
    val matchesOnTop = if (vm.prefs.teamInDay) emptyList() else matches.take(2)

    val side = readableSide()
    LazyColumn(
        Modifier.fillMaxSize().sideInsetsPadding(),
        state = list,
        contentPadding = PaddingValues(start = side, end = side, bottom = 100.dp),
    ) {
        item {
            Box(Modifier.statusBarsPadding()) {
                PageHeader(if (view == AgendaView.LIST) "Prossimi $AGENDA_DAYS giorni" else view.title, "Agenda") {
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
        // I promemoria passati e non fatti restano qui finché non si segnano fatti o si rimandano.
        val pending = vm.pendingReminders(now)
        if (vm.hasCalendarAccess && pending.isNotEmpty()) item(key = "todo") { TodoCard(vm, pending) { snoozing = it } }
        items(matchesOnTop, key = { "match${it.id}${it.time}" }) { m -> MatchCard(m) { vm.teamOpen = true } }
        if (vm.hasCalendarAccess) item(key = "views") {
            Box(Modifier.padding(bottom = 8.dp)) {
                Segmented(AgendaView.entries.map { it.title }, view.ordinal) {
                    vm.prefs.saveAgendaView(AgendaView.entries[it]); offset = 0; picked = null
                }
            }
        }
        if (counts.size > 1) item { KindFilters(counts, shown) { filter = if (filter == it) null else it } }
        if (!vm.hasCalendarAccess) item {
            PermissionCard(
                "I tuoi impegni, qui",
                "Per mostrarti l'agenda, D Launcher ha bisogno di leggere il calendario. Solo lettura, resta sul telefono.",
                "Consenti",
            ) { ask.launch(Manifest.permission.READ_CALENDAR) }
        } else {
            if (view != AgendaView.LIST) item(key = "period") {
                PeriodBar(periodLabel(view, from), offset != 0, { offset--; picked = null }, { offset++; picked = null }) { offset = 0; picked = null }
            }
            when (view) {
                AgendaView.LIST, AgendaView.WEEK -> {
                    val gone = key(to) <= today
                    val upcoming = byDay.mapValues { (_, es) -> es.filterNot { isPast(it, now) } }
                    // Anche i giorni senza impegni; nella settimana quelli già passati stanno tra i passati, non qui.
                    val ahead = days.filter { it >= today }
                    if (ahead.isEmpty()) item {
                        KCard {
                            Column {
                                Text(if (gone) "Settimana passata" else "Nessun impegno", style = MaterialTheme.typography.titleLarge, color = K.Paper)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    if (gone) "Gli impegni di questa settimana sono tra i passati, qui sotto."
                                    else "Nessun impegno di questo tipo nel periodo.",
                                    style = MaterialTheme.typography.bodyMedium, color = K.Muted,
                                )
                            }
                        }
                    } else dayItems(ahead, upcoming, "day")
                }
                AgendaView.MONTH -> {
                    val sel = picked?.takeIf { it / 100 == key(from) / 100 } ?: if (today / 100 == key(from) / 100) today else key(from)
                    item(key = "month") { MonthGrid(from, byDay, kinds, today, sel) { picked = it } }
                    dayItems(listOf(sel), byDay, "day")
                }
                AgendaView.YEAR -> item(key = "year") {
                    YearGrid(from.year, byDay, kinds, today) { month ->
                        val current = fromKey(today)
                        vm.prefs.saveAgendaView(AgendaView.MONTH)
                        offset = (from.year - current.year) * 12 + month - current.monthValue
                        picked = null
                    }
                }
            }
            if (pastCount > 0) {
                item(key = "pastToggle") { PastToggle(pastCount, showPast) { showPast = !showPast } }
                if (showPast) dayItems(pastByDay.keys.toList(), pastByDay, "past")
            }
        }
    }
    snoozing?.let { (key, e) -> SnoozeSheet(e, { snoozing = null }) { due -> vm.snoozeReminder(key, e, due); snoozing = null } }
}

/** I promemoria scaduti e non fatti: per ognuno «Fatto» o «Rimanda». */
@Composable
private fun TodoCard(vm: KansoViewModel, pending: List<Pair<String, AgendaEvent>>, onSnooze: (Pair<String, AgendaEvent>) -> Unit) {
    KCard(Modifier.padding(bottom = 12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NotificationsActive, null, Modifier.size(20.dp), tint = K.Shu)
                Spacer(Modifier.width(10.dp))
                Text("Da fare", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = K.Paper)
                Text(if (pending.size == 1) "1 promemoria" else "${pending.size} promemoria", style = MaterialTheme.typography.labelMedium, color = K.Faint)
            }
            pending.forEach { item ->
                val (key, e) = item
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(e.title, style = MaterialTheme.typography.titleMedium, color = K.Paper, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(dueLabel(e), style = MaterialTheme.typography.labelMedium, color = K.Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton("Fatto", icon = Icons.Rounded.Check) { vm.reminderDone(key) }
                        PillButton("Rimanda", filled = false, icon = Icons.Rounded.Snooze) { onSnooze(item) }
                    }
                }
            }
        }
    }
}

/** «Era per oggi alle 9:00», «Era per ieri», «Era per lunedì 3 alle 18:30». */
private fun dueLabel(e: AgendaEvent): String {
    val today = dayKey(System.currentTimeMillis(), false)
    val day = if (e.allDay) dayKey(e.begin, true) else e.day
    val date = when (day) {
        today -> "oggi"
        key(fromKey(today).minusDays(1)) -> "ieri"
        else -> SimpleDateFormat("EEEE d MMMM", Locale.ITALIAN).format(Date(fromKey(day).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()))
    }
    return "Era per $date" + if (e.allDay) "" else " alle ${timeFormat.format(Date(e.begin))}"
}

/** Quando riproporre un promemoria: scelte pronte, oppure giorno e ora a piacere. */
@Composable
private fun SnoozeSheet(e: AgendaEvent, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val now = java.time.LocalDateTime.now()
    val zone = java.time.ZoneId.systemDefault()
    fun at(t: java.time.LocalDateTime) = t.atZone(zone).toInstant().toEpochMilli()
    val choices = buildList {
        add("Tra un'ora" to at(now.plusHours(1)))
        if (now.hour < 19) add("Stasera alle 20" to at(now.toLocalDate().atTime(20, 0)))
        add("Domani alle 9" to at(now.toLocalDate().plusDays(1).atTime(9, 0)))
        add("Tra una settimana" to at(now.toLocalDate().plusDays(7).atTime(9, 0)))
    }
    ModalCard(onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Rimanda", style = MaterialTheme.typography.headlineSmall, color = K.Paper)
            Text(e.title, style = MaterialTheme.typography.titleMedium, color = K.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            choices.forEach { (label, due) -> PillButton(label, Modifier.fillMaxWidth(), filled = false) { onPick(due) } }
            PillButton("Scegli giorno e ora", Modifier.fillMaxWidth(), filled = false, icon = Icons.Rounded.Event) {
                val start = now.plusDays(1)
                android.app.DatePickerDialog(context, { _, y, m, d ->
                    android.app.TimePickerDialog(context, { _, h, min ->
                        onPick(at(java.time.LocalDateTime.of(y, m + 1, d, h, min)))
                    }, 9, 0, true).show()
                }, start.year, start.monthValue - 1, start.dayOfMonth).apply { datePicker.minDate = System.currentTimeMillis() }.show()
            }
            PillButton("Annulla", Modifier.fillMaxWidth(), filled = false, onClick = onDismiss)
        }
    }
}

/** Un impegno nuovo nel [day] scelto, dalle 9 alle 10: giorno e ora si cambiano nel calendario. */
private fun newEvent(day: Int): Intent {
    val begin = fromKey(day).atTime(9, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    return Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + 3_600_000)
}

/** Già passato: il giorno è prima di oggi, o l'impegno è finito. */
private fun isPast(e: AgendaEvent, now: Long): Boolean =
    e.day < dayKey(now, false) || if (e.allDay) dayKey(e.end - 1, true) < dayKey(now, false) else e.end <= now

/** Il tasto che apre e chiude la sezione dei passati, col loro numero. */
@Composable
private fun PastToggle(count: Int, open: Boolean, onClick: () -> Unit) {
    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, tween(300, easing = Motion.Calm), label = "past")
    Row(
        Modifier.padding(top = 28.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(K.Surface.copy(alpha = 0.6f)).border(1.dp, K.Line, RoundedCornerShape(20.dp))
            .pressable(pressedScale = 0.98f, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.AcUnit, null, Modifier.size(20.dp), tint = K.Muted)
        Spacer(Modifier.width(12.dp))
        Text(if (open) "Nascondi i passati" else "Mostra i passati", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = K.Paper)
        Text(if (count == 1) "1 impegno" else "$count impegni", style = MaterialTheme.typography.labelMedium, color = K.Faint)
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Rounded.ExpandMore, null, Modifier.size(20.dp).graphicsLayer { rotationZ = turn }, tint = K.Muted)
    }
}

/** Gli impegni passati: quasi senza colore e sbiaditi, come congelati. */
private fun Modifier.frozen() = drawWithCache {
    val paint = Paint().apply {
        colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.15f) })
        alpha = 0.5f
    }
    // Il livello sborda un poco, per non tagliare l'ombra della scheda.
    val bounds = Rect(Offset(-24f, -24f), androidx.compose.ui.geometry.Size(size.width + 48f, size.height + 48f))
    onDrawWithContent { drawIntoCanvas { it.saveLayer(bounds, paint); drawContent(); it.restore() } }
}

/** Il periodo mostrato: [offset] settimane, mesi o anni da quello di [today]; l'elenco va da oggi ai prossimi giorni. */
private fun period(view: AgendaView, offset: Int, today: LocalDate): Pair<LocalDate, LocalDate> = when (view) {
    AgendaView.LIST -> today to today.plusDays(AGENDA_DAYS.toLong())
    AgendaView.WEEK -> today.with(DayOfWeek.MONDAY).plusWeeks(offset.toLong()).let { it to it.plusWeeks(1) }
    AgendaView.MONTH -> today.withDayOfMonth(1).plusMonths(offset.toLong()).let { it to it.plusMonths(1) }
    AgendaView.YEAR -> today.withDayOfYear(1).plusYears(offset.toLong()).let { it to it.plusYears(1) }
}

private fun periodLabel(view: AgendaView, from: LocalDate): String = when (view) {
    AgendaView.WEEK -> from.plusDays(6).let { to ->
        if (from.month == to.month) "${from.dayOfMonth} – ${to.dayOfMonth} ${monthName(to)}"
        else "${from.dayOfMonth} ${monthName(from)} – ${to.dayOfMonth} ${monthName(to)}"
    }
    AgendaView.MONTH -> monthName(from).replaceFirstChar { it.uppercase() } + " ${from.year}"
    else -> "${from.year}"
}

private fun monthName(d: LocalDate) = d.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.ITALIAN)

/** Le frecce per il periodo prima e dopo; tra le due il periodo, che riporta a oggi con un tocco. */
@Composable
private fun PeriodBar(label: String, away: Boolean, onPrev: () -> Unit, onNext: () -> Unit, onToday: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconCircle(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Prima", onClick = onPrev)
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).pressable(pressedScale = 0.97f, onClick = onToday).padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.titleMedium, color = K.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (away) Text("Torna a oggi", style = MaterialTheme.typography.labelMedium, color = K.Shu)
        }
        IconCircle(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Dopo", onClick = onNext)
    }
}

private val WeekLetters = listOf("L", "M", "M", "G", "V", "S", "D")

/** Il mese a griglia: sotto ogni giorno i puntini dei suoi impegni. Un tocco sceglie il giorno, mostrato sotto. */
@Composable
private fun MonthGrid(first: LocalDate, byDay: Map<Int, List<AgendaEvent>>, kinds: Map<AgendaEvent, EventKind>, today: Int, selected: Int, onPick: (Int) -> Unit) {
    val lead = first.dayOfWeek.value - 1
    val cells = List(lead) { null } + (1..first.lengthOfMonth()).map { key(first.withDayOfMonth(it)) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            WeekLetters.forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = K.Faint, textAlign = TextAlign.Center) }
        }
        Spacer(Modifier.height(6.dp))
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                (week + List(7 - week.size) { null }).forEach { day ->
                    Box(Modifier.weight(1f).height(52.dp).padding(2.dp), contentAlignment = Alignment.Center) {
                        if (day != null) {
                            val on = day == selected
                            Column(
                                Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                                    .background(if (on) K.Shu.copy(alpha = 0.22f) else Color.Transparent)
                                    .then(if (on) Modifier.border(1.dp, K.Shu.copy(alpha = 0.6f), RoundedCornerShape(14.dp)) else Modifier)
                                    .pressable(pressedScale = 0.92f) { onPick(day) },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                            ) {
                                Text("${day % 100}", style = MaterialTheme.typography.titleSmall, color = if (day == today) K.Shu else K.Paper)
                                Spacer(Modifier.height(3.dp))
                                Row(Modifier.height(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    byDay[day].orEmpty().take(3).forEach { e ->
                                        Box(Modifier.size(5.dp).clip(CircleShape).background(Color(e.color).readable()))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** L'anno: dodici mesi piccoli, coi giorni che hanno impegni accesi. Un tocco apre il mese. */
@Composable
private fun YearGrid(year: Int, byDay: Map<Int, List<AgendaEvent>>, kinds: Map<AgendaEvent, EventKind>, today: Int, onMonth: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        (1..12).chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { m ->
                    val first = LocalDate.of(year, m, 1)
                    val count = (1..first.lengthOfMonth()).sumOf { byDay[key(first.withDayOfMonth(it))]?.size ?: 0 }
                    Column(
                        Modifier.weight(1f).skin(RoundedCornerShape(18.dp), K.Surface, border = K.Line, elevation = 2.dp)
                            .pressable(pressedScale = 0.96f) { onMonth(m) }.padding(horizontal = 8.dp, vertical = 10.dp),
                    ) {
                        Text(monthName(first).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelLarge,
                            color = if (today / 100 == year * 100 + m) K.Shu else K.Paper, maxLines = 1)
                        Text(if (count == 1) "1 impegno" else "$count impegni", style = MaterialTheme.typography.labelSmall, color = K.Muted, maxLines = 1)
                        Spacer(Modifier.height(6.dp))
                        val cells = List(first.dayOfWeek.value - 1) { null } + (1..first.lengthOfMonth()).map { key(first.withDayOfMonth(it)) }
                        cells.chunked(7).forEach { week ->
                            Row(Modifier.fillMaxWidth()) {
                                (week + List(7 - week.size) { null }).forEach { day ->
                                    Box(Modifier.weight(1f).height(9.dp), contentAlignment = Alignment.Center) {
                                        if (day != null) {
                                            val e = byDay[day]?.firstOrNull()
                                            val color = when {
                                                day == today -> K.Shu
                                                e != null -> Color(e.color).readable()
                                                else -> K.Faint.copy(alpha = 0.35f)
                                            }
                                            Box(Modifier.size(if (e != null || day == today) 6.dp else 3.dp).clip(CircleShape).background(color))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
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
private fun DayHeader(day: Int, today: Int, tomorrow: Int, count: Int, first: Boolean, kinds: List<Pair<EventKind, Color>> = emptyList(), frozen: Boolean = false, onAdd: () -> Unit) {
    val date = remember(day) { Calendar.getInstance().apply { set(day / 10000, day / 100 % 100 - 1, day % 100) }.time }
    val weekday = remember(day) { SimpleDateFormat("EEEE", Locale.ITALIAN).format(date).replaceFirstChar { it.uppercase() } }
    val month = remember(day) { SimpleDateFormat("MMMM", Locale.ITALIAN).format(date) }
    val isToday = day == today
    Row(
        Modifier.fillMaxWidth().padding(top = if (first) 8.dp else 28.dp, bottom = 12.dp).then(if (frozen) Modifier.frozen() else Modifier),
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
        if (kinds.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(-6.dp)) { kinds.take(4).forEach { (k, c) -> KindBadge(k, 26.dp, color = c) } }
        else if (count > 0) Text(if (count == 1) "1 impegno" else "$count impegni", style = MaterialTheme.typography.labelMedium, color = K.Faint)
        else Row(Modifier.clip(CircleShape).pressable(onClick = onAdd).padding(start = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Libero", style = MaterialTheme.typography.labelMedium, color = K.Faint)
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.Add, "Aggiungi un impegno", Modifier.size(18.dp), tint = K.Muted)
        }
    }
}

/** Un impegno: inizio e fine a sinistra, il filo del colore del calendario, titolo e luogo; in corso si accende. */
@Composable
private fun EventRow(vm: KansoViewModel, e: AgendaEvent, index: Int, kind: EventKind?) {
    val a = remember(e.id, e.begin) { Animatable(0f) }
    LaunchedEffect(e.id, e.begin) { delay(40L * index.coerceIn(0, 10)); a.animateTo(1f, tween(500, easing = Motion.Calm)) }
    val live = isLive(e)
    val past = isPast(e, System.currentTimeMillis())
    Row(
        Modifier
            .padding(bottom = 10.dp)
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 12.dp.toPx() }
            .then(if (past) Modifier.frozen() else Modifier)
            .skin(
                RoundedCornerShape(20.dp), if (live) K.SurfaceHigh else K.Surface,
                border = if (live) K.Shu.copy(alpha = 0.5f) else if (kind != null) Color(e.color).readable().copy(alpha = 0.35f) else K.Line, elevation = 3.dp,
            )
            .pressable(pressedScale = 0.98f, onLongClick = { vm.kindPicker = e }) { vm.start(Intent(Intent.ACTION_VIEW, eventUri(e.id))) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(56.dp)) {
            if (e.allDay) Text("Tutto il\ngiorno", style = MaterialTheme.typography.labelMedium, color = K.Muted)
            else {
                Text(timeFormat.format(Date(e.begin)), style = MaterialTheme.typography.titleMedium, color = if (live) K.Shu else K.Paper)
                if (e.end > e.begin) Text(timeFormat.format(Date(e.end)), style = MaterialTheme.typography.labelMedium, color = K.Muted)
            }
        }
        Box(Modifier.width(4.dp).fillMaxHeight().clip(CircleShape).background(Color(e.color).readable()))
        Spacer(Modifier.width(14.dp))
        // L'icona si cambia tenendo premuto l'impegno; un tocco sull'icona apre l'impegno come il resto della riga.
        if (kind != null) { KindBadge(kind, 38.dp, color = Color(e.color).readable()); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(e.title, style = MaterialTheme.typography.titleMedium, color = K.Paper, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (live) Text("In corso", style = MaterialTheme.typography.labelMedium, color = K.Shu)
            if (vm.isReminder(e)) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NotificationsActive, null, Modifier.size(14.dp), tint = K.Muted)
                Spacer(Modifier.width(4.dp))
                Text("Promemoria", style = MaterialTheme.typography.labelMedium, color = K.Muted)
            }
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
            val color = kindColor(kind).readable()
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

/** L'icona del tipo di impegno in un cerchio colorato: per un impegno, il colore del suo calendario. */
@Composable
internal fun KindBadge(kind: EventKind, size: Dp, modifier: Modifier = Modifier, color: Color = kindColor(kind)) {
    val color = color.readable()
    Box(
        modifier.size(size).clip(CircleShape).background(K.Surface).background(color.copy(alpha = 0.22f)).border(1.dp, color.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(kindIcon(kind), kind.label, Modifier.size(size * 0.55f), tint = color) }
}

internal fun kindIcon(kind: EventKind): ImageVector = when (kind) {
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
    EventKind.MUSICA -> Icons.Rounded.MusicNote
    EventKind.SPETTACOLO -> Icons.Rounded.TheaterComedy
    EventKind.AUTO -> Icons.Rounded.DirectionsCar
    EventKind.ANIMALI -> Icons.Rounded.Pets
    EventKind.FAMIGLIA -> Icons.Rounded.FamilyRestroom
    EventKind.BAMBINI -> Icons.Rounded.ChildCare
    EventKind.BELLEZZA -> Icons.Rounded.ContentCut
    EventKind.AMICI -> Icons.Rounded.EmojiPeople
    EventKind.RIUNIONE -> Icons.Rounded.Groups
    EventKind.RELIGIONE -> Icons.Rounded.Church
    EventKind.VOLONTARIATO -> Icons.Rounded.VolunteerActivism
    EventKind.TECNOLOGIA -> Icons.Rounded.Computer
    EventKind.GIOCHI -> Icons.Rounded.SportsEsports
    EventKind.LETTURA -> Icons.Rounded.AutoStories
    EventKind.ARTE -> Icons.Rounded.Palette
    EventKind.NATURA -> Icons.Rounded.Park
    EventKind.MARE -> Icons.Rounded.BeachAccess
    EventKind.CALCIO -> Icons.Rounded.SportsSoccer
    EventKind.BANCA -> Icons.Rounded.AccountBalance
    EventKind.POSTA -> Icons.Rounded.LocalShipping
    EventKind.VIDEOCHIAMATA -> Icons.Rounded.VideoCall
    EventKind.FARMACI -> Icons.Rounded.Medication
    EventKind.ANNIVERSARIO -> Icons.Rounded.Favorite
    EventKind.GIARDINO -> Icons.Rounded.LocalFlorist
    EventKind.PROMEMORIA -> Icons.Rounded.NotificationsActive
    EventKind.ALTRO -> Icons.Rounded.Event
}

/** Colori vivi ma non accesi, leggibili sia sul chiaro sia sullo scuro. */
internal fun kindColor(kind: EventKind): Color = Color(when (kind) {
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
    EventKind.MUSICA -> 0xFFC85FB8
    EventKind.SPETTACOLO -> 0xFFB5577A
    EventKind.AUTO -> 0xFF5C7A99
    EventKind.ANIMALI -> 0xFFB98A4E
    EventKind.FAMIGLIA -> 0xFFE08A6B
    EventKind.BAMBINI -> 0xFF5FB8D9
    EventKind.BELLEZZA -> 0xFFD97BB3
    EventKind.AMICI -> 0xFFE0A33B
    EventKind.RIUNIONE -> 0xFF5A86C2
    EventKind.RELIGIONE -> 0xFF9C8BC4
    EventKind.VOLONTARIATO -> 0xFF66B37A
    EventKind.TECNOLOGIA -> 0xFF5B9BA8
    EventKind.GIOCHI -> 0xFF8C6BE0
    EventKind.LETTURA -> 0xFF9A7B5C
    EventKind.ARTE -> 0xFFD9714F
    EventKind.NATURA -> 0xFF4E9A5A
    EventKind.MARE -> 0xFF3B9BD9
    EventKind.CALCIO -> 0xFF4FA84F
    EventKind.BANCA -> 0xFF7A8C5C
    EventKind.POSTA -> 0xFFC9853B
    EventKind.VIDEOCHIAMATA -> 0xFF3FAFC0
    EventKind.FARMACI -> 0xFF4FB8A3
    EventKind.ANNIVERSARIO -> 0xFFD94F6E
    EventKind.GIARDINO -> 0xFF8BB84F
    EventKind.PROMEMORIA -> 0xFFD9B23B
    EventKind.ALTRO -> 0xFF8E8E8E
})

/** La scelta dell'icona di un impegno: vale anche per gli impegni simili (stessa prima parola del titolo). */
@Composable
fun KindPicker(vm: KansoViewModel, e: AgendaEvent) {
    val current = vm.kindOf(e)
    ModalCard({ vm.kindPicker = null }) {
        Column {
            Text(e.title, style = MaterialTheme.typography.titleMedium, color = K.Paper, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("Le scelte valgono anche per gli impegni simili.", style = MaterialTheme.typography.bodyMedium, color = K.Muted)
            Spacer(Modifier.height(16.dp))
            // Impegno: ci si partecipa e poi passa. Promemoria: finita l'ora resta tra i «Da fare» finché non è fatto.
            Segmented(listOf("Impegno", "Promemoria"), if (vm.isReminder(e)) 1 else 0) { vm.markReminder(e.title, it == 1) }
            Spacer(Modifier.height(6.dp))
            Text(
                if (vm.isReminder(e)) "Finita l'ora, resta in cima all'agenda tra i «Da fare» finché non lo segni fatto o lo rimandi."
                else "Un impegno a cui partecipare: finita l'ora, passa.",
                style = MaterialTheme.typography.bodySmall, color = K.Muted,
            )
            Spacer(Modifier.height(20.dp))
            Text("Icona", style = MaterialTheme.typography.headlineSmall, color = K.Paper)
            Spacer(Modifier.height(12.dp))
            EventKind.entries.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    (row + List(4 - row.size) { null }).forEach { kind ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                            if (kind != null) Column(
                                Modifier.clip(RoundedCornerShape(16.dp))
                                    .background(if (kind == current) kindColor(kind).copy(alpha = 0.2f) else Color.Transparent)
                                    .pressable(pressedScale = 0.92f) { vm.chooseKind(e.title, kind); vm.kindPicker = null }
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                KindBadge(kind, 40.dp)
                                Spacer(Modifier.height(4.dp))
                                Text(kind.label, style = MaterialTheme.typography.labelSmall, color = if (kind == current) K.Paper else K.Muted,
                                    textAlign = TextAlign.Center, maxLines = 2, minLines = 2)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Automatica", filled = false) { vm.chooseKind(e.title, null); vm.kindPicker = null }
                PillButton("Chiudi", filled = false) { vm.kindPicker = null }
            }
        }
    }
}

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
            if (vm.prefs.quickReplies) QuickReplies(vm)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Notifiche di Android", filled = false) { vm.notesOpen = false; vm.expandNotifications() }
                PillButton("Chiudi", filled = false) { vm.notesOpen = false }
            }
        }
    }
}
