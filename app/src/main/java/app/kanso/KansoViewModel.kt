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
import app.kanso.data.LockMode
import app.kanso.data.NoteStore
import app.kanso.data.NotificationCollector
import app.kanso.data.Chrono
import app.kanso.data.Prefs
import app.kanso.data.Summarizer
import app.kanso.data.UsageRepository
import app.kanso.data.WorkMode
import app.kanso.data.shiftEnd
import app.kanso.data.shiftOn
import app.kanso.data.Slot
import app.kanso.data.slotDefaults
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.launch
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
private const val AGENDA_SUMMARY_EVERY = 5 * 3_600_000L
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

    var apps by mutableStateOf<List<AppEntry>>(emptyList()); private set
    var usage by mutableStateOf<DayUsage?>(null); private set
    var hasUsageAccess by mutableStateOf(false); private set
    var hasNotificationAccess by mutableStateOf(false); private set
    var noteCount by mutableIntStateOf(0); private set
    var agenda by mutableStateOf<List<app.kanso.data.AgendaEvent>>(emptyList()); private set
    var hasCalendarAccess by mutableStateOf(false); private set
    var summary by mutableStateOf<SummaryState>(SummaryState.Idle); private set
    /** Riassunto AI dell'agenda per la Home; null se l'AI non è configurata o non ha ancora risposto. */
    var agendaSummary by mutableStateOf<String?>(null); private set
    var agendaSummarizing by mutableStateOf(false); private set
    private var defaultTiles by mutableStateOf<List<String>>(emptyList())
    private var slotDefaults by mutableStateOf<Map<Slot, List<String>>>(emptyMap())

    // Sovrapposizioni aperte sopra le tre pagine.
    var searchOpen by mutableStateOf(false)
    var settingsOpen by mutableStateOf(false)
    var editing by mutableStateOf(false)
    var pickerOpen by mutableStateOf(false)
    var agendaOpen by mutableStateOf(false)
    var notesOpen by mutableStateOf(false)
    /** Lo slot con più app di cui si mostra l'elenco, e quello di cui si scelgono le app. */
    var hubOpen by mutableStateOf<Slot?>(null)
    var slotPicker by mutableStateOf<Slot?>(null)
    var unlock by mutableStateOf<(() -> Unit)?>(null); private set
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

    val tiles: List<String> get() = (prefs.tiles ?: defaultTiles).filter { pkg -> apps.isEmpty() || apps.any { it.pkg == pkg } }
    val workTiles: List<String> get() = prefs.workTiles.filter { pkg -> apps.isEmpty() || apps.any { it.pkg == pkg } }

    var now by mutableLongStateOf(System.currentTimeMillis()); private set
    // Allo scoccare di ogni minuto: la scheda Lavoro compare e scompare da sola.
    init { viewModelScope.launch { while (true) { kotlinx.coroutines.delay(60_000 - System.currentTimeMillis() % 60_000); now = System.currentTimeMillis() } } }
    private fun local(millis: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
    fun millisOf(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun minutesOf(millis: Long) = local(millis).let { it.hour * 60 + it.minute }
    fun clock(millis: Long) = app.kanso.data.hhmm(minutesOf(millis))
    /** Fine del turno in corso, null se ora non è orario di lavoro. */
    val shiftEndsAt: LocalDateTime? get() = with(prefs) { shiftEnd(local(now)) { shiftOn(it, workMode, workDays, workFixed, shifts) } }
    /** In permesso o in ferie in questo momento. */
    val paused get() = now in prefs.pauseFrom until prefs.pauseTo
    val atWork get() = shiftEndsAt != null && !paused
    /** La scheda scelta nel controllo Personale | Lavoro. */
    var workTab by mutableStateOf(false)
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
    /** Permesso già fissato per più tardi, da mostrare e annullare. */
    val pauseLater get() = prefs.pauseFrom > now
    val byPkg: Map<String, AppEntry> get() = apps.associateBy { it.pkg }

    fun refresh() = viewModelScope.launch {
        now = System.currentTimeMillis()
        apps = appsRepo.load().map { a -> prefs.categories[a.pkg]?.let { a.copy(category = it) } ?: a }
        if (defaultTiles.isEmpty()) defaultTiles = appsRepo.essentials()
        // Ogni volta: l'utente può aver cambiato le app predefinite nelle impostazioni di Android.
        slotDefaults = appsRepo.slotDefaults(apps.map { it.pkg }.toSet())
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
    }

    fun refreshAgenda() = viewModelScope.launch {
        hasCalendarAccess = ctx.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) == android.content.pm.PackageManager.PERMISSION_GRANTED
        agenda = if (hasCalendarAccess) app.kanso.data.loadAgenda(ctx, AGENDA_DAYS) else emptyList()
        summarizeAgenda(force = false)
    }

    /** Il tasto in Home: rifà subito il riassunto dell'agenda. */
    fun regenerateAgenda() = viewModelScope.launch { summarizeAgenda(force = true) }

    /**
     * Con Cloudflare configurato la Home mostra il riassunto dei prossimi 7 giorni. Si rifà da solo al massimo
     * ogni 5 ore o quando cambia il giorno (Oggi e Domani non sarebbero più giusti); altrimenti con il tasto.
     */
    private suspend fun summarizeAgenda(force: Boolean) {
        if (prefs.cfAccount.isBlank() || prefs.cfToken.isBlank() || agenda.isEmpty()) {
            agendaSummary = null; return
        }
        val now = System.currentTimeMillis()
        val todayKey = app.kanso.data.dayKey(now, false)
        // Il vecchio formato (righe «Oggi: …») non inizia con la data: si rifà.
        val cached = prefs.agendaSummary?.takeIf { prefs.agendaSummaryDay == todayKey && it.firstOrNull()?.isDigit() == true }
        agendaSummary = cached
        if (!force && cached != null && now - prefs.agendaSummaryAt < AGENDA_SUMMARY_EVERY) return
        if (agendaSummarizing) return
        val until = app.kanso.data.dayKey(now + 7 * 86_400_000L, false)
        val day = SimpleDateFormat("EEEE d MMMM", Locale.ITALIAN)
        val time = SimpleDateFormat("HH:mm", Locale.ITALIAN)
        // Lo stesso impegno su più calendari (o invitato più volte) va nel riassunto una volta sola.
        val events = agenda.filter { it.day < until }
            .distinctBy { listOf(it.day, if (it.allDay) 0L else it.begin, it.title.trim().lowercase()) }
            .take(40)
        // Impegni numerati: il giorno di ogni riga lo decide l'app dal numero, non l'AI (che a volte li spostava).
        val digest = events.withIndex().joinToString("\n") { (i, e) ->
            val date = Calendar.getInstance().apply { set(e.day / 10000, e.day / 100 % 100 - 1, e.day % 100) }.time
            val d = SimpleDateFormat("EEEE d MMMM", Locale.ITALIAN).format(date)
            val t = if (e.allDay) "tutto il giorno" else "${time.format(Date(e.begin))}-${time.format(Date(e.end))}"
            "${i + 1}. $d, $t: ${e.title}" + if (e.location.isNotBlank()) " (${e.location})" else ""
        }
        val today = day.format(Date(now))
        if (digest.isBlank()) return
        agendaSummarizing = true
        // In caso di errore resta il riassunto precedente (o gli impegni); si riprova al prossimo ritorno in Home.
        runCatching { agendaLines(Summarizer.summarizeAgenda(prefs.cfAccount, prefs.cfToken, today, digest), events) }
            .onSuccess { agendaSummary = it; prefs.saveAgendaSummary(it, now, todayKey) }
            .onFailure { if (force) toast("Riassunto non riuscito: ${it.message}") }
        agendaSummarizing = false
    }

    /** Mostra il percorso verso il luogo di un impegno (si avvia a mano): Google Maps se c'è, altrimenti l'app di mappe. */
    fun navigate(place: String) {
        // Senza dir_action=navigate Maps si ferma all'anteprima del percorso, col tasto «Avvia».
        val route = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(place)))
            .setPackage("com.google.android.apps.maps")
        if (route.resolveActivity(ctx.packageManager) != null) start(route) else view(Uri.parse("geo:0,0?q=" + Uri.encode(place)))
    }

    fun onHomePressed() {
        searchOpen = false; settingsOpen = false; pickerOpen = false; editing = false
        agendaOpen = false; notesOpen = false; hubOpen = null; slotPicker = null
        unlock = null
        homeSignal++
    }

    /** Le app di uno slot: quelle scelte dall'utente, altrimenti le predefinite; solo se ancora installate. */
    fun slotApps(slot: Slot): List<String> =
        (prefs.slotApps[slot] ?: slotDefaults[slot].orEmpty()).filter { pkg -> apps.isEmpty() || apps.any { it.pkg == pkg } }

    /** Uno slot apre la sua app; con più app mostra l'elenco; senza app fa sceglierne una. */
    fun openSlot(slot: Slot, options: Bundle? = null) {
        val list = slotApps(slot)
        when (list.size) {
            0 -> guarded { slotPicker = slot }
            1 -> launch(list[0], options)
            else -> hubOpen = slot
        }
    }

    fun open(app: AppEntry, options: Bundle? = null) = launch(app.pkg, options)

    /** [options]: animazione che parte dall'icona; senza, l'app cresce dal centro. */
    fun launch(pkg: String, options: Bundle? = null) {
        val intent = appsRepo.launchIntent(pkg) ?: return toast("App non disponibile")
        start(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED), options)
    }

    fun resumed() { if (away) { away = false; returnSignal++ } }

    fun view(uri: Uri) = start(Intent(Intent.ACTION_VIEW, uri))

    /** Doppio tocco in Home: spegne lo schermo, o porta alle impostazioni di accessibilità se il servizio è spento. */
    fun lockScreen() {
        if (app.kanso.data.LockService.lock()) return
        toast("Attiva «Kanso» tra i servizi di accessibilità")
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

    /** Esegue [action] solo dopo PIN o gesto, se il blocco è attivo. */
    fun guarded(action: () -> Unit) {
        val locked = when (prefs.lockMode) {
            LockMode.NONE -> false
            LockMode.PIN -> prefs.hasPin
            LockMode.HOLD -> true
        }
        if (locked) unlock = action else action()
    }

    fun unlocked() { val a = unlock; unlock = null; a?.invoke() }
    fun cancelUnlock() { unlock = null }

    fun setCategory(pkg: String, category: Category) {
        prefs.saveCategory(pkg, category)
        apps = apps.map { if (it.pkg == pkg) it.copy(category = category) else it }
    }

    /** Riassunto pronto all'uso: accesso alle notifiche e chiavi Cloudflare presenti. */
    val summaryReady get() = hasNotificationAccess && prefs.cfAccount.isNotBlank() && prefs.cfToken.isNotBlank()

    /** Swipe verso il basso in Home: il riassunto se configurato, altrimenti la tendina di Android. */
    fun pullDown() {
        // Senza notifiche da riassumere non c'è niente da mostrare: si apre direttamente la tendina.
        if (summaryReady && currentNotes().isNotEmpty()) {
            notesOpen = true
            // Si rifà se nel frattempo sono arrivate o sono state tolte notifiche.
            if (summary !is SummaryState.Loading && (summary !is SummaryState.Done || summarizedNotes != currentNotes())) summarize()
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
        if (work) { if (pkg !in workTiles) prefs.saveWorkTiles(workTiles + pkg) } else if (pkg !in tiles) prefs.saveTiles(tiles + pkg)
    }
    fun removeTile(pkg: String, work: Boolean = false) = if (work) prefs.saveWorkTiles(workTiles - pkg) else prefs.saveTiles(tiles - pkg)
    fun saveOrder(list: List<String>, work: Boolean) = if (work) prefs.saveWorkTiles(list) else prefs.saveTiles(list)
    fun moveTile(pkg: String, by: Int) {
        val list = tiles.toMutableList()
        val i = list.indexOf(pkg)
        val j = (i + by).coerceIn(0, list.lastIndex)
        if (i < 0 || i == j) return
        list.add(j, list.removeAt(i))
        prefs.saveTiles(list)
    }

    private var summarizedNotes: List<app.kanso.data.Note>? = null

    /** Le notifiche ora nel pannello; se il servizio non è collegato, la copia locale. */
    private fun currentNotes(): List<app.kanso.data.Note> =
        NotificationCollector.activeNotes(ctx) ?: NoteStore.read(ctx)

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

    // --- Pagina Oggi: la domotica e la squadra del cuore dal server di Hommaterial ---------------------------------

    var home by mutableStateOf<app.kanso.data.HomeSnapshot?>(null); private set
    var homeError by mutableStateOf<String?>(null); private set
    var teamInfo by mutableStateOf<app.kanso.data.TeamInfo?>(null); private set
    /** Dispositivi appena comandati: il loro stato resta quello scelto finché il server non risponde. */
    private val pending = mutableMapOf<String, Boolean>()

    val homeLinked get() = prefs.hmToken.isNotBlank()

    /** Accede al server; null se è andata bene, altrimenti il motivo. */
    suspend fun linkHommaterial(url: String, user: String, password: String): String? {
        val base = url.trim().trimEnd('/').let { if (it.startsWith("http")) it else "http://$it" }
        return try {
            prefs.saveHommaterial(base, user.trim(), app.kanso.data.Hommaterial.login(base, user.trim(), password))
            refreshHome()
            null
        } catch (e: app.kanso.data.HommaterialException) { e.message }
    }

    fun unlinkHommaterial() {
        prefs.saveHommaterial(prefs.hmUrl, prefs.hmUser, "")
        home = null; teamInfo = null; homeError = null
    }

    /** Dispositivi e squadra: prima gli ultimi stati noti al server, subito; poi quelli letti adesso. */
    fun refreshHome() = viewModelScope.launch {
        if (!homeLinked) return@launch
        val (url, token) = prefs.hmUrl to prefs.hmToken
        try {
            val snap = app.kanso.data.Hommaterial.snapshot(url, token)
            home = snap.withPending()
            homeError = null
            launch { snap.team?.let { t -> runCatching { app.kanso.data.Hommaterial.team(url, token, t) }.onSuccess { teamInfo = it } } }
            val fresh = app.kanso.data.Hommaterial.states(url, token, snap.devices.map { it.id })
            home = snap.copy(states = snap.states + fresh).withPending()
        } catch (e: app.kanso.data.HommaterialException) {
            if (e.expired) unlinkHommaterial()
            homeError = if (e.expired) "Sessione scaduta: accedi di nuovo" else e.message
        }
    }

    fun toggleDevice(id: String, on: Boolean) {
        pending[id] = on
        home = home?.withPending()
        viewModelScope.launch {
            try {
                app.kanso.data.Hommaterial.power(prefs.hmUrl, prefs.hmToken, id, on)
            } catch (e: app.kanso.data.HommaterialException) {
                toast(e.message ?: "Comando non riuscito")
                pending.remove(id); refreshHome(); return@launch
            }
            pending.remove(id)
        }
    }

    private fun app.kanso.data.HomeSnapshot.withPending() =
        copy(states = states + pending.mapValues { (id, on) -> (states[id] ?: app.kanso.data.DeviceState(on, null, null, true)).copy(power = on) })

    fun toast(text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()
}

private val AgendaLine = Regex("""^(\d+(?:\s*,\s*\d+)*)\s*[:.)\-]\s*(.+)$""")

/**
 * Dalle righe dell'AI («3: 10:30 dentista», «4,5: compleanni di …») alle righe salvate «giorno\tcolore\ttesto»:
 * giorno e colore vengono dall'impegno col primo numero. Gli impegni che l'AI ha saltato si aggiungono col titolo.
 */
internal fun agendaLines(ai: String, events: List<app.kanso.data.AgendaEvent>): String {
    val covered = mutableSetOf<Int>()
    val out = mutableListOf<Pair<Int, String>>()
    ai.lines().map { it.trim().trimStart('-', '•', '*', ' ') }.forEach { line ->
        val m = AgendaLine.find(line) ?: return@forEach
        val idx = m.groupValues[1].split(',').mapNotNull { it.trim().toIntOrNull()?.minus(1) }.filter { it in events.indices && it !in covered }
        // Righe che ripetono impegni già scritti: l'AI a volte li elenca due volte.
        if (idx.isEmpty()) return@forEach
        covered += idx
        out += idx.first() to m.groupValues[2].trim()
    }
    events.indices.filter { it !in covered }.forEach { i ->
        val e = events[i]
        val t = if (e.allDay) "" else SimpleDateFormat("HH:mm", Locale.ITALIAN).format(Date(e.begin)) + " "
        out += i to t + e.title + if (e.location.isNotBlank()) " (${e.location})" else ""
    }
    return out.sortedBy { it.first }.joinToString("\n") { (i, text) -> "${events[i].day}\t${events[i].color}\t$text" }
}
