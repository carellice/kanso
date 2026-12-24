package app.kanso

import android.app.ActivityOptions
import android.app.Application
import android.os.Bundle
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.UserHandle
import app.kanso.data.PrivateApp
import app.kanso.data.PrivateSpace
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.kanso.data.AppEntry
import app.kanso.data.AppsRepository
import app.kanso.data.Category
import app.kanso.data.DayUsage
import app.kanso.data.EventKind
import app.kanso.data.EventKinds
import app.kanso.data.NoteStore
import app.kanso.data.Reminders
import app.kanso.data.NotificationCollector
import app.kanso.data.Chrono
import app.kanso.data.Prefs
import app.kanso.data.Summarizer
import app.kanso.data.UsageRepository
import app.kanso.data.WorkMode
import app.kanso.data.shiftEnd
import app.kanso.data.shiftOn
import app.kanso.data.Slot
import app.kanso.data.Builtin
import app.kanso.data.CalcHistory
import app.kanso.data.MemoStore
import app.kanso.data.visibleApps
import app.kanso.data.keepHidden
import app.kanso.data.slotDefaults
import app.kanso.data.packageRole
import app.kanso.data.resolveSlot
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

sealed interface SummaryState {
    data object Idle : SummaryState
    data object Loading : SummaryState
    /** [apps]: nome dell'app in minuscolo -> pacchetto, per mostrare le icone accanto alle righe. */
    data class Done(val text: String, val count: Int, val apps: Map<String, String> = emptyMap()) : SummaryState
    data class Failed(val message: String) : SummaryState
}

const val AGENDA_DAYS = 30
private val Tag = Regex("""^[•\-*\s]*\[([^\]]+)]""")
private val EmptyLine = Regex(
    """(non ci sono|non c'è|nessuna?|nessun'|niente|nient'|nulla)\s*(altr[aeio]|nuov[aeio]|di)?\s*(notifich|messagg|novit|important|altro|da (leggere|segnalare))""",
    RegexOption.IGNORE_CASE,
)

class KansoViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    val appContext: android.content.Context get() = ctx
    val prefs = Prefs(app)
    val appsRepo = AppsRepository(app)
    val usageRepo = UsageRepository(app)

    var installedApps by mutableStateOf<List<AppEntry>>(emptyList()); private set
    val apps by androidx.compose.runtime.derivedStateOf {
        visibleApps(installedApps, prefs.hiddenApps)
    }
    var hiddenPickerOpen by mutableStateOf(false)
    var usage by mutableStateOf<DayUsage?>(null); private set
    var hasUsageAccess by mutableStateOf(false); private set
    var hasNotificationAccess by mutableStateOf(false); private set
    var noteCount by mutableIntStateOf(0); private set
    var agenda by mutableStateOf<List<app.kanso.data.AgendaEvent>>(emptyList()); private set
    var hasCalendarAccess by mutableStateOf(false); private set
    var summary by mutableStateOf<SummaryState>(SummaryState.Idle); private set
    private var defaultTiles by mutableStateOf<List<String>>(emptyList())
    private var systemRoles by mutableStateOf<Map<Slot, String>>(emptyMap())
    private var slotDefaults by mutableStateOf<Map<Slot, List<String>>>(emptyMap())

    // Sovrapposizioni aperte sopra le tre pagine.
    var searchOpen by mutableStateOf(false)
    var settingsOpen by mutableStateOf(false)
    var editing by mutableStateOf(false)
    var widgetsEditing by mutableStateOf(false)
    var pickerOpen by mutableStateOf(false)
    /** L'elenco delle app per aggiungerne una ai pulsanti rapidi, dalle impostazioni. */
    var quickPickerOpen by mutableStateOf(false)
    /** L'elenco delle app per sceglierne una da bloccare, dalle impostazioni. */
    var lockPickerOpen by mutableStateOf(false)
    /** L'app bloccata che si sta aprendo, in attesa del PIN o dell'impronta, con l'animazione di apertura. */
    var appUnlock by mutableStateOf<Pair<String, Bundle?>?>(null); private set
    var notesOpen by mutableStateOf(false)
    /** Lo slot con più app di cui si mostra l'elenco, e quello di cui si scelgono le app. */
    var hubOpen by mutableStateOf<Slot?>(null)
    var slotPicker by mutableStateOf<Slot?>(null)
    /** L'app di Kanso aperta sopra la Home (Note, Calcolatrice). */
    var builtinOpen by mutableStateOf<Builtin?>(null)
    /** Il meteo nel dettaglio e la pagina della squadra del cuore, a tutto schermo. */
    var weatherOpen by mutableStateOf(false)
    var teamOpen by mutableStateOf(false)
    val memos = MemoStore(app)
    val calcHistory = CalcHistory(app)
    /** Aumenta a ogni pressione del tasto Home, per tornare alla pagina centrale. */
    var homeSignal by mutableIntStateOf(0); private set
    /** Aumenta quando si torna in Kanso da un'app aperta da qui, per l'animazione di ritorno. */
    var returnSignal by mutableIntStateOf(0); private set
    private var away = false
    /** Aumenta quando si apre un'app: la Home si allontana mentre l'app cresce. */
    var departSignal by mutableIntStateOf(0); private set
    /** La vista della Home, per far partire l'animazione di apertura dal centro. */
    var rootView: java.lang.ref.WeakReference<android.view.View>? = null

    private val privateSpace = PrivateSpace(app)
    /** Profilo dello spazio privato, null se non c'è o se Kanso non è l'app Home. */
    var privateUser by mutableStateOf<UserHandle?>(null); private set
    var privateLocked by mutableStateOf(true); private set
    var privateApps by mutableStateOf<List<PrivateApp>>(emptyList()); private set

    // Android avvisa quando lo spazio privato si sblocca o si blocca, anche da fuori Kanso.
    private val profileReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { refreshPrivate() }
    }

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PROFILE_AVAILABLE); addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
                addAction(Intent.ACTION_PROFILE_ADDED); addAction(Intent.ACTION_PROFILE_REMOVED)
            }
            ctx.registerReceiver(profileReceiver, filter, Context.RECEIVER_EXPORTED)
        }
    }

    override fun onCleared() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) runCatching { ctx.unregisterReceiver(profileReceiver) }
    }

    fun refreshPrivate() = viewModelScope.launch {
        val user = privateSpace.profile()
        privateUser = user
        privateLocked = user == null || privateSpace.isLocked(user)
        privateApps = if (user != null && !privateLocked) privateSpace.apps(user) else emptyList()
    }

    fun togglePrivate() {
        val user = privateUser ?: return
        if (!privateSpace.setLocked(user, !privateLocked)) toast("Spazio privato non disponibile")
    }

    fun launchPrivate(app: PrivateApp) { if (privateSpace.launch(app)) away = true else toast("App non disponibile") }

    val tiles: List<String> get() = (prefs.tiles ?: defaultTiles).filter { pkg -> pkg !in prefs.hiddenApps && (installedApps.isEmpty() || localApp(pkg) != null) }
    val workTiles: List<String> get() = prefs.workTiles.filter { pkg -> pkg !in prefs.hiddenApps && (installedApps.isEmpty() || localApp(pkg) != null) }

    var now by mutableLongStateOf(System.currentTimeMillis()); private set
    // Allo scoccare di ogni minuto: la scheda Lavoro compare e scompare da sola.
    init { viewModelScope.launch { while (true) { kotlinx.coroutines.delay(60_000 - System.currentTimeMillis() % 60_000); now = System.currentTimeMillis() } } }
    private fun local(millis: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
    fun millisOf(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun minutesOf(millis: Long) = local(millis).let { it.hour * 60 + it.minute }
    fun clock(millis: Long) = app.kanso.data.hhmm(minutesOf(millis))
    /** Fine del turno in corso, null se ora non è orario di lavoro. */
    val shiftEndsAt: LocalDateTime? get() = with(prefs) { shiftEnd(local(now)) { shiftOn(it, workMode, workDays, workFixed, shifts) } }
    /** Il turno in corso è di un giorno di ferie: quello di notte vale per il giorno in cui comincia. */
    val onHoliday: Boolean get() = shiftEndsAt != null && with(prefs) {
        shiftEnd(local(now)) { day -> shiftOn(day, workMode, workDays, workFixed, shifts).takeIf { day.toEpochDay() !in holidayFrom..holidayTo } }
    } == null
    /** In permesso o in ferie in questo momento. */
    val paused get() = now in prefs.pauseFrom until prefs.pauseTo || onHoliday
    val atWork get() = shiftEndsAt != null && !paused
    /** La scheda scelta nel controllo Personale | Lavoro. */
    var workTab by mutableStateOf(false)
    // L'ultimo inizio o fine turno seguito: girando il telefono la Home si ricompone, ma la scheda scelta resta.
    private var followedAtWork: Boolean? = null
    /** A inizio e fine turno riparte da Personale: su Lavoro non passa mai da sola, solo col controllo. */
    fun followShift() { if (atWork != followedAtWork) { followedAtWork = atWork; workTab = false } }
    /** Il controllo compare in orario di lavoro, e mentre si modifica la Home per scegliere le app di lavoro. */
    val workSwitch get() = atWork || (editing && prefs.workMode != WorkMode.NONE)
    val showingWork get() = workTab && workSwitch

    /** Ferie: la scheda Lavoro sparisce fino alla fine del turno di oggi. */
    fun takeDayOff() { shiftEndsAt?.let { prefs.savePause(now, millisOf(it)) } }
    /** Permesso di oggi da [from] a [to] (minuti dalla mezzanotte); se [to] viene prima, finisce domani. */
    fun takeLeave(from: Int, to: Int) {
        val day = local(now).toLocalDate().atStartOfDay()
        prefs.savePause(millisOf(day.plusMinutes(from.toLong())), millisOf(day.plusMinutes(to.toLong() + if (to <= from) 1440 else 0)))
    }
    fun cancelPause() = prefs.savePause(0, 0)
    fun cancelHoliday() = prefs.saveHoliday(0, 0)
    /** Le ferie di più giorni in corso o in programma, null se non ce ne sono o sono finite. */
    val holiday: Pair<LocalDate, LocalDate>? get() = with(prefs) {
        if (holidayTo < local(now).toLocalDate().toEpochDay()) null else LocalDate.ofEpochDay(holidayFrom) to LocalDate.ofEpochDay(holidayTo)
    }
    /** Permesso già fissato per più tardi, da mostrare e annullare. */
    val pauseLater get() = prefs.pauseFrom > now
    val byPkg: Map<String, AppEntry> get() = apps.associateBy { it.pkg }

    fun refresh() = viewModelScope.launch {
        now = System.currentTimeMillis()
        installedApps = appsRepo.load().map { a -> prefs.categories[a.pkg]?.let { a.copy(category = it) } ?: a }
        if (defaultTiles.isEmpty()) defaultTiles = appsRepo.essentials()
        // Ogni volta: l'utente può aver cambiato le app predefinite nelle impostazioni di Android.
        systemRoles = appsRepo.systemRoles(installedApps)
        slotDefaults = appsRepo.slotDefaults(installedApps.map { it.pkg }.toSet())
        refreshPrivate()
        hasUsageAccess = usageRepo.hasAccess()
        hasNotificationAccess = NoteStore.hasAccess(ctx)
        if (hasNotificationAccess) {
            // Se Android ha staccato il servizio delle notifiche (succede dopo gli aggiornamenti) lo si ricollega.
            val active = NotificationCollector.active()
            if (active == null) NotificationCollector.rebind(ctx)
            else { Chrono.sync(ctx, active); NoteStore.keep(ctx, active.map { it.key }.toSet()) }
        }
        noteCount = currentNotes().size
        usage = usageRepo.today()
        refreshAgenda()
        refreshExtras()
    }

    /** Le partite della squadra del cuore, se accesa: quella in corso, poi le prossime fino alla fine del mese prossimo. */
    /** Salvate sul telefono: dopo un riavvio, o se TheSportsDB risponde «troppe richieste», restano quelle già trovate. */
    var matches by mutableStateOf(prefs.savedMatches().filterNot { it.over(System.currentTimeMillis()) }); private set
    /** La prima partita da mostrare: quella in corso o la prossima. */
    val nextMatch get() = matches.firstOrNull()
    /** Il tempo adesso, per il meteo accanto all'ora. */
    var weather by mutableStateOf<app.kanso.data.Weather?>(null); private set
    private var matchAt = prefs.matchesAt
    private var weatherAt = 0L

    private fun keepMatches(list: List<app.kanso.data.Match>, at: Long = matchAt) { matches = list; matchAt = at; prefs.saveMatches(list, at) }

    /** Partite e meteo dalla rete, al massimo ogni mezz'ora; [force] rilegge subito il meteo dopo un cambio nelle impostazioni (la squadra si rilegge da sola quando cambia). */
    fun refreshExtras(force: Boolean = false) = viewModelScope.launch {
        val t = System.currentTimeMillis()
        val stale = 30 * 60_000L
        if (!prefs.showTeam || prefs.teamId.isBlank()) { if (matches.isNotEmpty() || matchAt != 0L) keepMatches(emptyList(), 0L) }
        else {
            // Squadra cambiata: le partite salvate erano dell'altra.
            if (prefs.matchesTeam != prefs.teamId) keepMatches(emptyList(), 0L)
            // Senza partite si riprova dopo cinque minuti: ogni lettura sono una ventina di richieste,
            // e la chiave gratuita, se se ne fanno troppe, blocca per un po' tutte le risposte.
            val wait = if (matches.isEmpty()) 5 * 60_000L else stale
            if (t - matchAt > wait || matches.any { it.over(t) }) {
                matchAt = t
                val until = java.time.LocalDate.now().withDayOfMonth(1).plusMonths(2).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                // Vuota di solito vuol dire rete giù o troppe richieste: si tengono quelle che c'erano (le finite spariscono da sole).
                val found = runCatching { app.kanso.data.Football.upcoming(prefs.teamId, until) }.getOrDefault(emptyList())
                keepMatches(found.ifEmpty { matches.filterNot { it.over(t) } })
            }
        }
        if (!prefs.showWeather) weather = null
        else if (force || t - weatherAt > stale) {
            weatherAt = t
            val here = if (prefs.weatherAuto) app.kanso.data.WeatherApi.location(ctx)?.let { it.latitude to it.longitude }
                else prefs.weatherLat?.let { lat -> prefs.weatherLon?.let { lat to it } }
            if (here == null) weather = null
            else runCatching { app.kanso.data.WeatherApi.now(here.first, here.second) }.onSuccess { weather = it }
        }
    }

    /**
     * Da chiamare ogni minuto mentre si guardano le partite: aggiorna il risultato di quella in corso
     * e toglie quelle finite (se ne restano meno di due, rilegge le prossime, al massimo ogni mezz'ora).
     */
    suspend fun tickMatches() {
        val t = System.currentTimeMillis()
        matches.firstOrNull { it.live(t) }?.let { m ->
            runCatching { app.kanso.data.Football.refresh(m) }.getOrNull()?.let { fresh -> keepMatches(matches.map { if (it.id == m.id) fresh else it }) }
        }
        if (matches.any { it.over(t) }) {
            keepMatches(matches.filterNot { it.over(t) })
            if (matches.size < 2) refreshExtras()
        }
    }

    fun refreshAgenda() = viewModelScope.launch {
        hasCalendarAccess = ctx.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) == android.content.pm.PackageManager.PERMISSION_GRANTED
        reminders = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Reminders.read(ctx) }
        calendarAgenda = if (hasCalendarAccess) app.kanso.data.loadAgenda(ctx, AGENDA_DAYS) else emptyList()
        val today = java.time.LocalDate.now()
        recentEvents = if (hasCalendarAccess) app.kanso.data.loadRange(ctx, today.minusDays(Reminders.LOOKBACK_DAYS), today.plusDays(1)) else emptyList()
        mergeAgenda()
        classify((agenda + recentEvents).map { it.title }.distinct())
    }

    /** Gli impegni del calendario più i promemoria rimandati che non sono ancora all'ora nuova. */
    private var calendarAgenda = emptyList<app.kanso.data.AgendaEvent>()
    private fun mergeAgenda() {
        val now = System.currentTimeMillis()
        val later = reminders.snoozed.filter { (key, e) -> key !in reminders.done && e.begin > now }.values
        agenda = (calendarAgenda + later).sortedWith(compareBy({ it.day }, { !it.allDay }, { it.begin }))
    }

    /** Promemoria: segni, fatti e rimandati (vedi [Reminders]). */
    var reminders by mutableStateOf(Reminders()); private set
    /** Impegni degli ultimi giorni, per trovare i promemoria passati e non fatti. */
    private var recentEvents by mutableStateOf<List<app.kanso.data.AgendaEvent>>(emptyList())
    fun pendingReminders(now: Long) = Reminders.pending(reminders, recentEvents, ::kindOf, now)
    fun isReminder(e: app.kanso.data.AgendaEvent) = reminders.isReminder(e.title, kindOf(e))
    /** Segna un impegno e i simili come promemoria (true) o impegno (false); null torna alla scelta automatica. */
    fun markReminder(title: String, reminder: Boolean?) = updateReminders { Reminders.mark(it, title, reminder) }
    fun reminderDone(key: String) = updateReminders { it.copy(done = it.done + (key to System.currentTimeMillis())) }
    fun snoozeReminder(key: String, e: app.kanso.data.AgendaEvent, due: Long) = updateReminders {
        it.copy(snoozed = it.snoozed + (key to e.copy(begin = due, end = due, allDay = false, day = app.kanso.data.dayKey(due, false))))
    }
    private fun updateReminders(change: (Reminders) -> Reminders) = viewModelScope.launch {
        reminders = change(reminders)
        mergeAgenda()
        val r = reminders
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Reminders.write(ctx, r) }
    }

    /** Chiede all'AI il tipo dei titoli mai visti (agenda illustrata); uno alla volta, per non mandarli due volte. */
    suspend fun classify(titles: List<String>) {
        if (kindChoices == null) kindChoices = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { EventKinds.readChoices(ctx) }
        if (!smartAgenda) return
        classifying.withLock {
            if (eventKinds.isEmpty()) eventKinds = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { EventKinds.read(ctx) }
            eventKinds = EventKinds.classify(ctx, prefs.cfAccount, prefs.cfToken, titles)
        }
    }

    /** Aggiornamento forzato dal tasto dell'agenda: sincronizza i calendari col server e rilegge gli impegni man mano che arrivano. */
    var agendaSyncing by mutableStateOf(false); private set
    fun forceRefreshAgenda() {
        if (agendaSyncing) return
        agendaSyncing = true
        viewModelScope.launch {
            val before = agenda
            // La sincronizzazione è asincrona: finché dura si rilegge ogni volta che il calendario cambia.
            var changed = false
            val observer = object : android.database.ContentObserver(null) { override fun onChange(self: Boolean) { changed = true } }
            ctx.contentResolver.registerContentObserver(android.provider.CalendarContract.CONTENT_URI, true, observer)
            try {
                app.kanso.data.requestCalendarSync(ctx)
                refreshAgenda().join()
                repeat(8) {
                    kotlinx.coroutines.delay(1_000)
                    if (changed) { changed = false; refreshAgenda().join() }
                }
                refreshAgenda().join()
            } finally {
                ctx.contentResolver.unregisterContentObserver(observer)
                agendaSyncing = false
            }
            toast(when {
                !hasCalendarAccess -> "Serve l'accesso al calendario"
                agenda != before -> "Agenda aggiornata"
                else -> "Agenda già aggiornata"
            })
        }
    }

    /** Agenda illustrata: accesa nelle impostazioni e con le chiavi di Cloudflare. */
    val smartAgenda get() = prefs.smartAgenda && prefs.cfAccount.isNotBlank() && prefs.cfToken.isNotBlank()
    /** Tipo di ogni impegno, per titolo (vedi [EventKinds.key]). */
    var eventKinds by mutableStateOf<Map<String, EventKind>>(emptyMap()); private set
    private val classifying = kotlinx.coroutines.sync.Mutex()
    /** Le icone scelte a mano, che valgono anche per gli impegni simili; null finché non lette. */
    var kindChoices by mutableStateOf<Map<String, EventKind>?>(null); private set
    fun kindOf(e: app.kanso.data.AgendaEvent): EventKind? = EventKinds.resolve(e.title, kindChoices.orEmpty(), eventKinds.takeIf { smartAgenda })
    /** L'impegno di cui si sceglie l'icona. */
    var kindPicker by mutableStateOf<app.kanso.data.AgendaEvent?>(null)
    /** Sceglie l'icona di un impegno e dei simili; null torna a quella automatica. */
    fun chooseKind(title: String, kind: EventKind?) = viewModelScope.launch {
        kindChoices = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { EventKinds.choose(ctx, title, kind) }
    }

    /** Mostra il percorso verso il luogo di un impegno (si avvia a mano): Google Maps se c'è, altrimenti l'app di mappe. */
    fun navigate(place: String) {
        // Senza dir_action=navigate Maps si ferma all'anteprima del percorso, col tasto «Avvia».
        val route = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(place)))
            .setPackage("com.google.android.apps.maps")
        if (route.resolveActivity(ctx.packageManager) != null) start(route) else view(Uri.parse("geo:0,0?q=" + Uri.encode(place)))
    }

    fun onHomePressed() {
        searchOpen = false; settingsOpen = false; pickerOpen = false; quickPickerOpen = false; editing = false
        lockPickerOpen = false; hiddenPickerOpen = false; appUnlock = null
        notesOpen = false; hubOpen = null; slotPicker = null; builtinOpen = null; kindPicker = null
        weatherOpen = false; teamOpen = false
        homeSignal++
    }

    /** Le app di uno slot: quelle scelte dall'utente, altrimenti le predefinite; solo se ancora installate. */
    private fun localDefault(slot: Slot): String? {
        val defaults = slotDefaults[slot].orEmpty()
        if (slot == Slot.CALCULATOR || slot == Slot.NOTES) return systemRoles[slot]
        return defaults.firstOrNull() ?: systemRoles[slot]
    }

    fun localApp(pkg: String): AppEntry? {
        if (pkg in prefs.hiddenApps) return null
        apps.firstOrNull { it.pkg == pkg }?.let { return it }
        val fallback = packageRole(pkg)?.let(::localDefault) ?: return null
        return apps.firstOrNull { it.pkg == fallback }
    }

    private fun configuredSlot(slot: Slot) = resolveSlot(
        prefs.slotApps[slot], slotDefaults[slot].orEmpty(), installedApps.mapTo(hashSetOf()) { it.pkg }, localDefault(slot)
    )

    fun slotApps(slot: Slot) = configuredSlot(slot).filterNot { it in prefs.hiddenApps }

    fun saveSlot(slot: Slot, chosen: List<String>) {
        prefs.saveSlotApps(slot, keepHidden(configuredSlot(slot), chosen, prefs.hiddenApps))
    }

    /** Uno slot apre la sua app; con più app mostra l'elenco; senza app fa sceglierne una. */
    fun openSlot(slot: Slot, options: Bundle? = null) {
        val list = slotApps(slot)
        when (list.size) {
            0 -> slotPicker = slot
            1 -> launch(list[0], options)
            else -> hubOpen = slot
        }
    }

    fun open(app: AppEntry, options: Bundle? = null) = launch(app.pkg, options)

    /** [options]: animazione che parte dall'icona; senza, l'app cresce dal centro. */
    fun launch(pkg: String, options: Bundle? = null) {
        // Blocco app: senza PIN impostato non si blocca nulla, se no non si aprirebbe più.
        if (pkg in prefs.hiddenApps) return
        val target = localApp(pkg)?.pkg ?: pkg
        if (prefs.appLock && prefs.hasPin && prefs.lockedApps.any { it == target || localApp(it)?.pkg == target }) {
            appUnlock = target to options
            return
        }
        launchNow(target, options)
    }

    fun appUnlocked() { val (pkg, options) = appUnlock ?: return; appUnlock = null; launchNow(pkg, options) }
    fun cancelAppUnlock() { appUnlock = null }

    private fun launchNow(pkg: String, options: Bundle?) {
        Builtin.of(pkg)?.let { builtinOpen = it; return }
        val intent = appsRepo.launchIntent(pkg) ?: return toast("App non disponibile")
        start(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED), options)
    }

    fun resumed() { if (away) { away = false; returnSignal++ } }

    fun view(uri: Uri) = start(Intent(Intent.ACTION_VIEW, uri))

    /** Doppio tocco in Home: spegne lo schermo, o porta alle impostazioni di accessibilità se il servizio è spento. */
    fun lockScreen() {
        if (app.kanso.data.LockService.lock()) return
        toast("Attiva «D Launcher» tra i servizi di accessibilità")
        start(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun start(intent: Intent, options: Bundle? = null) {
        try {
            // Android ignora le animazioni personalizzate tra app diverse (e mette lo scorrimento laterale):
            // quella che cresce da un rettangolo invece la rispetta. Senza icona di partenza, cresce dal centro.
            val anim = options ?: rootView?.get()?.let { v ->
                ActivityOptions.makeScaleUpAnimation(v, v.width / 2 - v.width / 8, v.height / 2 - v.height / 8, v.width / 4, v.height / 4).toBundle()
            }
            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), anim)
            away = true
            departSignal++
            searchOpen = false
        } catch (_: ActivityNotFoundException) {
            toast("Nessuna app può aprirlo")
        }
    }


    fun setCategory(pkg: String, category: Category) {
        prefs.saveCategory(pkg, category)
        installedApps = installedApps.map { if (it.pkg == pkg) it.copy(category = category) else it }
    }

    /** Riassunto pronto all'uso: accesso alle notifiche e chiavi Cloudflare presenti. */
    val summaryReady get() = hasNotificationAccess && prefs.cfAccount.isNotBlank() && prefs.cfToken.isNotBlank()

    /** Swipe verso il basso in Home: il riassunto se configurato, altrimenti la tendina di Android. */
    fun pullDown() {
        // Senza notifiche da riassumere non c'è niente da mostrare: si apre direttamente la tendina.
        // Con le risposte rapide il pannello serve anche senza le chiavi dell'AI.
        if ((summaryReady || prefs.quickReplies && hasNotificationAccess) && currentNotes().isNotEmpty()) {
            notesOpen = true
            // Si rifà se nel frattempo sono arrivate o sono state tolte notifiche.
            if (summaryReady && summary !is SummaryState.Loading && (summary !is SummaryState.Done || summarizedNotes != currentNotes())) summarize()
        } else expandNotifications()
    }

    // API nascosta ma stabile, usata da molti launcher; serve EXPAND_STATUS_BAR.
    @android.annotation.SuppressLint("WrongConstant")
    fun expandNotifications() {
        runCatching {
            val sb = ctx.getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb)
        }.onFailure { toast("Apri le notifiche dall'alto dello schermo") }
    }

    fun addTile(pkg: String, work: Boolean = false) {
        val current = if (work) workTiles else tiles
        if (pkg !in current) saveOrder(current + pkg, work)
    }
    fun removeTile(pkg: String, work: Boolean = false) = saveOrder((if (work) workTiles else tiles) - pkg, work)
    fun saveOrder(list: List<String>, work: Boolean) {
        val previous = if (work) prefs.workTiles else prefs.tiles ?: defaultTiles
        val filtered = previous.filterTo(hashSetOf()) { pkg ->
            pkg in prefs.hiddenApps || packageRole(pkg)?.let(::localDefault) in prefs.hiddenApps && installedApps.none { it.pkg == pkg }
        }
        val merged = keepHidden(previous, list, filtered)
        if (work) prefs.saveWorkTiles(merged) else prefs.saveTiles(merged)
    }
    fun moveTile(pkg: String, by: Int) {
        val list = tiles.toMutableList()
        val i = list.indexOf(pkg)
        val j = (i + by).coerceIn(0, list.lastIndex)
        if (i < 0 || i == j) return
        list.add(j, list.removeAt(i))
        saveOrder(list, false)
    }

    private var summarizedNotes: List<app.kanso.data.Note>? = null

    /** Le notifiche ora nel pannello; se il servizio non è collegato, la copia locale. */
    private fun currentNotes(): List<app.kanso.data.Note> =
        NotificationCollector.activeNotes(ctx) ?: NoteStore.read(ctx)

    /** Chiavi dell'AI impostate: le risposte rapide si adattano al messaggio. */
    val aiReady get() = prefs.cfAccount.isNotBlank() && prefs.cfToken.isNotBlank()

    /** Risposte dell'AI per la conversazione di [n], diverse da [avoid]; vuote se l'AI non risponde. */
    suspend fun aiReplies(n: app.kanso.data.Note, avoid: List<String> = emptyList()): List<String> {
        val chat = currentNotes().filter { it.pkg == n.pkg && it.title == n.title }.sortedBy { it.time }.ifEmpty { listOf(n) }
        return runCatching { Summarizer.suggestReplies(prefs.cfAccount, prefs.cfToken, chat, avoid) }.getOrDefault(emptyList())
    }

    fun summarize() {
        val notes = currentNotes()
        summarizedNotes = notes
        when {
            prefs.cfAccount.isBlank() || prefs.cfToken.isBlank() ->
                summary = SummaryState.Failed("Inserisci Account ID e chiave API di Cloudflare nelle impostazioni.")
            // «Aggiorna» dopo aver tolto tutto dal pannello: il riassunto si chiude.
            notes.isEmpty() -> { summary = SummaryState.Idle; notesOpen = false }
            else -> {
                summary = SummaryState.Loading
                viewModelScope.launch {
                    val apps = notes.associate { n -> n.app.lowercase() to n.pkg }
                    summary = runCatching { Summarizer.summarize(prefs.cfAccount, prefs.cfToken, notes) }
                        .map { onlyRealApps(it, apps.keys) }
                        .fold({ SummaryState.Done(it, notes.size, apps.filterValues { p -> p.isNotEmpty() }) }, { SummaryState.Failed(it.message ?: "Connessione non riuscita.") })
                }
            }
        }
    }

    /**
     * Il modello a volte inventa app (Instagram senza Instagram) o scrive «nessun'altra notifica»: restano solo le righe
     * che iniziano con un'app presente davvero tra le notifiche del pannello e che dicono qualcosa.
     */
    private fun onlyRealApps(text: String, apps: Set<String>): String = text.lines().map { it.trim() }.filter { line ->
        val app = Tag.find(line)?.groupValues?.get(1)?.trim()?.lowercase() ?: return@filter false
        apps.any { it == app } && !EmptyLine.containsMatchIn(line)
    }.joinToString("\n")

    fun dismissSummary() { summary = SummaryState.Idle }

    fun toast(text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()
}
