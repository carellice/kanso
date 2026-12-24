package app.kanso.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest
import java.security.SecureRandom

/** Stile grafico: Kanso (piatto), skeuomorfismo, Modern UI (Windows Phone), Nothing, Dueffe. */
enum class Style { KANSO, SKEUO, METRO, NOTHING, DUEFFE }
enum class Theme { SYSTEM, LIGHT, DARK }
enum class AgendaView(val title: String) { LIST("Elenco"), WEEK("Settimana"), MONTH("Mese"), YEAR("Anno") }

/** Gli id salvati come "yyyyMMdd:id,id", solo se il giorno è [day]. */
fun parseHiddenBirthdays(raw: String, day: Int): Set<Long> =
    if (raw.substringBefore(':') == day.toString()) raw.substringAfter(':').split(',').mapNotNull { it.toLongOrNull() }.toSet() else emptySet()

/** Preferenze di Kanso, salvate in locale ed esposte come stato Compose. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("kanso", Context.MODE_PRIVATE)

    /** null finché l'utente non ha mai salvato una Home: allora si usano le app essenziali di sistema. */
    var tiles by mutableStateOf(sp.getString("tiles", null)?.split(',')?.filter { it.isNotBlank() })
        private set
    var hiddenApps by mutableStateOf(sp.getStringSet("hiddenApps", emptySet()).orEmpty().toSet())
        private set

    fun setHidden(pkg: String, hidden: Boolean) {
        hiddenApps = if (hidden) hiddenApps + pkg else hiddenApps - pkg
        sp.edit().putStringSet("hiddenApps", hiddenApps).apply()
    }

    var monochrome by mutableStateOf(sp.getBoolean("monochrome", true)); private set
    var showClock by mutableStateOf(sp.getBoolean("showClock", false)); private set
    var showTorch by mutableStateOf(sp.getBoolean("showTorch", true)); private set
    var showRinger by mutableStateOf(sp.getBoolean("showRinger", true)); private set
    var showRotation by mutableStateOf(sp.getBoolean("showRotation", true)); private set
    /** Pulsante di Money in Home: compare solo se l'app è installata. */
    var showMoney by mutableStateOf(sp.getBoolean("showMoney", true)); private set
    /** App scelte dall'utente come pulsanti rapidi in Home, in ordine, con la loro icona monocromatica. */
    var quickApps by mutableStateOf(sp.getString("quickApps", "")!!.split(',').filter { it.isNotBlank() }); private set
    /** Link scelti dall'utente come pulsanti rapidi in Home (siti e PWA installate), dopo le app: JSON [{name, url}]. */
    var quickLinks by mutableStateOf(parseLinks(sp.getString("quickLinks", "")!!)); private set
    /** Ordine scelto per i pulsanti rapidi: le loro chiavi (team, torch, ringer, rotation, money, pacchetto o indirizzo). I nuovi vanno in fondo. */
    var quickOrder by mutableStateOf(sp.getString("quickOrder", "")!!.split('\n').filter { it.isNotBlank() }); private set
    /** Dimensione delle icone nei pulsanti rapidi: 0 piccole, 1 normali, 2 grandi, 3 enormi. */
    var quickIconSize by mutableStateOf(sp.getInt("quickIconSize", 1)); private set
    /** Squadra del cuore (TheSportsDB): la prossima partita nell'agenda, se acceso. */
    var showTeam by mutableStateOf(sp.getBoolean("showTeam", false)); private set
    /** La partita tra gli impegni del suo giorno, invece che in cima all'agenda. */
    var teamInDay by mutableStateOf(sp.getBoolean("teamInDay", false)); private set
    var teamId by mutableStateOf(sp.getString("teamId", "")!!); private set
    var teamName by mutableStateOf(sp.getString("teamName", "")!!); private set
    var teamBadge by mutableStateOf(sp.getString("teamBadge", "")!!); private set
    /** Meteo accanto all'ora: dalla posizione del telefono ([weatherAuto]) o da una città fissa. */
    var showWeather by mutableStateOf(sp.getBoolean("showWeather", false)); private set
    var weatherAuto by mutableStateOf(sp.getBoolean("weatherAuto", true)); private set
    var weatherPlace by mutableStateOf(sp.getString("weatherPlace", "")!!); private set
    var weatherLat by mutableStateOf(sp.getString("weatherLat", "")!!.toDoubleOrNull()); private set
    var weatherLon by mutableStateOf(sp.getString("weatherLon", "")!!.toDoubleOrNull()); private set
    var showDueffeHome by mutableStateOf(sp.getBoolean("showDueffeHome", true)); private set
    /** Compleanni dei contatti in Home: spenti finché non li si accende. */
    var showBirthdays by mutableStateOf(sp.getBoolean("showBirthdays", false)); private set
    /** Compleanni nascosti dalla Home per un giorno solo, come "yyyyMMdd:id,id" (id dei contatti). */
    private var hiddenBirthdaysRaw by mutableStateOf(sp.getString("hiddenBirthdays", "")!!)
    /** Agenda illustrata: icone e filtri per tipo di impegno, scelti con l'AI. Spenta finché non la si accende. */
    var smartAgenda by mutableStateOf(sp.getBoolean("smartAgenda", false)); private set
    /** Impegni di oggi in Home, in un carosello: spenti finché non li si accende. */
    var showTodayEvents by mutableStateOf(sp.getBoolean("showTodayEvents", false)); private set
    /** Tasto «Rispondi» nel riassunto delle notifiche, con le frasi preimpostate: spento finché non lo si accende. */
    var quickReplies by mutableStateOf(sp.getBoolean("quickReplies", false)); private set
    /** Con l'AI collegata, solo le risposte scritte sul momento, senza le frasi preimpostate. */
    var aiRepliesOnly by mutableStateOf(sp.getBoolean("aiRepliesOnly", false)); private set
    var replyPhrases by mutableStateOf(sp.getString("replyPhrases", null)?.split('\n')?.filter { it.isNotBlank() } ?: DEFAULT_PHRASES); private set
    /** Vista dell'agenda: elenco, settimana, mese o anno. */
    var agendaView by mutableStateOf(runCatching { AgendaView.valueOf(sp.getString("agendaView", "")!!) }.getOrDefault(AgendaView.LIST)); private set
    var landscape by mutableStateOf(sp.getBoolean("landscape", false)); private set
    /** Widget della pagina Widget, in ordine: id di Android (positivi) o widget di Kanso (negativi, vedi [KansoWidget]). */
    var widgets by mutableStateOf(loadWidgets()); private set
    /** Widget a metà larghezza: due di fila stanno affiancati. */
    var halfWidgets by mutableStateOf(sp.getString("halfWidgets", "")!!.split(',').mapNotNull { it.toIntOrNull() }.toSet()); private set
    /** Altezza scelta dall'utente per ogni widget, in dp. */
    var widgetHeights by mutableStateOf(
        sp.getString("widgetHeights", "")!!.split(',').mapNotNull { e ->
            val (id, h) = e.split('=').takeIf { it.size == 2 }?.map { it.toIntOrNull() ?: return@mapNotNull null } ?: return@mapNotNull null
            id to h
        }.toMap(),
    ); private set
    /** Widget che non scorrono: il trascinamento muove la pagina. */
    var fixedWidgets by mutableStateOf(sp.getString("fixedWidgets", "")!!.split(',').mapNotNull { it.toIntOrNull() }.toSet()); private set
    var doubleTapLock by mutableStateOf(sp.getBoolean("doubleTapLock", false)); private set
    /** App scelte a mano per gli slot della Home; gli slot assenti usano le app predefinite. */
    var slotApps by mutableStateOf(
        sp.getString("slotApps", "")!!.split(';').mapNotNull { e ->
            val (key, pkgs) = e.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            val slot = Slot.entries.firstOrNull { it.key == key } ?: return@mapNotNull null
            slot to pkgs.split('|').filter { it.isNotBlank() }
        }.toMap(),
    ); private set
    // Prima c'era solo l'interruttore "skeuo": chi lo aveva acceso resta sullo skeuomorfismo.
    var style by mutableStateOf(
        sp.getString("style", null)?.let { runCatching { Style.valueOf(it) }.getOrNull() }
            ?: if (sp.getBoolean("skeuo", false)) Style.SKEUO else Style.KANSO,
    ); private set
    // Di default scuro, com'era prima che si potesse scegliere.
    var theme by mutableStateOf(sp.getString("theme", null)?.let { runCatching { Theme.valueOf(it) }.getOrNull() } ?: Theme.DARK); private set
    /** Blocco app: le app scelte si aprono da Kanso solo col PIN di Kanso o con impronta/volto. */
    var appLock by mutableStateOf(sp.getBoolean("appLock", false)); private set
    var lockedApps by mutableStateOf(sp.getString("lockedApps", "")!!.split(',').filter { it.isNotBlank() }); private set
    var appLockBiometric by mutableStateOf(sp.getBoolean("appLockBiometric", true)); private set
    // Chi aggiorna da una versione precedente ha già delle preferenze: niente presentazione.
    var onboarded by mutableStateOf(sp.getBoolean("onboarded", sp.all.isNotEmpty())); private set
    var cfAccount by mutableStateOf(sp.getString("cfAccount", "")!!); private set
    var cfToken by mutableStateOf(sp.getString("cfToken", "")!!); private set
    /** Categorie scelte a mano dall'utente, per package. Vincono su quelle indovinate. */
    var categories by mutableStateOf(
        sp.getString("categories", "")!!.split(',').mapNotNull { e ->
            val (pkg, cat) = e.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            runCatching { pkg to Category.valueOf(cat) }.getOrNull()
        }.toMap(),
    ); private set

    /** App della scheda Lavoro in Home. */
    var workTiles by mutableStateOf(sp.getString("workTiles", "")!!.split(',').filter { it.isNotBlank() }); private set
    var workMode by mutableStateOf(runCatching { WorkMode.valueOf(sp.getString("workMode", "")!!) }.getOrDefault(WorkMode.NONE)); private set
    /** Giorni dell'orario fisso: bit 0 = lunedì … bit 6 = domenica. Di default dal lunedì al venerdì. */
    var workDays by mutableStateOf(sp.getInt("workDays", 0b0011111)); private set
    var workFixed by mutableStateOf(Shift(sp.getInt("workStart", 9 * 60), sp.getInt("workEnd", 18 * 60))); private set
    /** Turni per giorno (epochDay). Si tengono solo da una settimana fa in avanti. */
    var shifts by mutableStateOf(
        sp.getString("shifts", "")!!.split(',').mapNotNull { e ->
            val (day, start, end) = e.split('=', '-').takeIf { it.size == 3 }?.map { it.toLongOrNull() ?: return@mapNotNull null } ?: return@mapNotNull null
            day to Shift(start.toInt(), end.toInt())
        }.toMap(),
    ); private set
    /** Permesso o ferie: tra questi due istanti la scheda Lavoro non compare. */
    var pauseFrom by mutableStateOf(sp.getLong("pauseFrom", 0)); private set
    var pauseTo by mutableStateOf(sp.getLong("pauseTo", 0)); private set
    /** Ferie di più giorni: primo e ultimo giorno compresi (epochDay), 0 se non ce ne sono. */
    var holidayFrom by mutableStateOf(sp.getLong("holidayFrom", 0)); private set
    var holidayTo by mutableStateOf(sp.getLong("holidayTo", 0)); private set

    fun saveTiles(list: List<String>) { tiles = list; sp.edit().putString("tiles", list.joinToString(",")).apply() }
    fun saveWorkTiles(list: List<String>) { workTiles = list; sp.edit().putString("workTiles", list.joinToString(",")).apply() }
    fun saveWorkMode(v: WorkMode) { workMode = v; sp.edit().putString("workMode", v.name).apply() }
    fun saveWorkDays(v: Int) { workDays = v; sp.edit().putInt("workDays", v).apply() }
    fun saveWorkFixed(v: Shift) { workFixed = v; sp.edit().putInt("workStart", v.start).putInt("workEnd", v.end).apply() }
    fun saveShift(day: Long, shift: Shift?) {
        val oldest = java.time.LocalDate.now().toEpochDay() - 7
        shifts = (if (shift == null) shifts - day else shifts + (day to shift)).filterKeys { it >= oldest }
        sp.edit().putString("shifts", shifts.entries.joinToString(",") { "${it.key}=${it.value.start}-${it.value.end}" }).apply()
    }
    fun saveHoliday(from: Long, to: Long) { holidayFrom = from; holidayTo = to; sp.edit().putLong("holidayFrom", from).putLong("holidayTo", to).apply() }
    fun savePause(from: Long, to: Long) { pauseFrom = from; pauseTo = to; sp.edit().putLong("pauseFrom", from).putLong("pauseTo", to).apply() }
    fun saveCategory(pkg: String, category: Category) {
        categories = categories + (pkg to category)
        sp.edit().putString("categories", categories.entries.joinToString(",") { "${it.key}=${it.value.name}" }).apply()
    }
    fun saveMonochrome(v: Boolean) { monochrome = v; sp.edit().putBoolean("monochrome", v).apply() }
    fun saveStyle(v: Style) { style = v; sp.edit().putString("style", v.name).apply() }
    fun saveTheme(v: Theme) { theme = v; sp.edit().putString("theme", v.name).apply() }
    fun saveShowClock(v: Boolean) { showClock = v; sp.edit().putBoolean("showClock", v).apply() }
    fun saveShowTorch(v: Boolean) { showTorch = v; sp.edit().putBoolean("showTorch", v).apply() }
    fun saveShowRinger(v: Boolean) { showRinger = v; sp.edit().putBoolean("showRinger", v).apply() }
    fun saveShowMoney(v: Boolean) { showMoney = v; sp.edit().putBoolean("showMoney", v).apply() }
    fun saveQuickLinks(list: List<QuickLink>) {
        quickLinks = list
        sp.edit().putString("quickLinks", org.json.JSONArray(list.map { l -> org.json.JSONObject().put("name", l.name).put("url", l.url).apply { if (l.icon.isNotBlank()) put("icon", l.icon) } }).toString()).apply()
    }
    fun saveQuickApps(list: List<String>) { quickApps = list.distinct(); sp.edit().putString("quickApps", quickApps.joinToString(",")).apply() }
    fun saveQuickOrder(list: List<String>) { quickOrder = list.distinct(); sp.edit().putString("quickOrder", quickOrder.joinToString("\n")).apply() }
    fun saveQuickIconSize(v: Int) { quickIconSize = v; sp.edit().putInt("quickIconSize", v).apply() }
    fun saveShowTeam(v: Boolean) { showTeam = v; sp.edit().putBoolean("showTeam", v).apply() }
    fun saveTeamInDay(v: Boolean) { teamInDay = v; sp.edit().putBoolean("teamInDay", v).apply() }
    fun saveTeam(t: Team?) {
        teamId = t?.id.orEmpty(); teamName = t?.name.orEmpty(); teamBadge = t?.badge.orEmpty()
        sp.edit().putString("teamId", teamId).putString("teamName", teamName).putString("teamBadge", teamBadge).apply()
    }
    /** Le ultime partite trovate per la squadra [matchesTeam], e quando: le altre squadre non contano. */
    val matchesTeam: String get() = sp.getString("matchesTeam", "")!!
    val matchesAt: Long get() = sp.getLong("matchesAt", 0L)
    fun savedMatches(): List<Match> = if (matchesTeam == teamId) Football.fromJson(sp.getString("matches", "[]")!!) else emptyList()
    fun saveMatches(list: List<Match>, at: Long) {
        sp.edit().putString("matches", Football.toJson(list)).putString("matchesTeam", teamId).putLong("matchesAt", at).apply()
    }
    fun saveShowWeather(v: Boolean) { showWeather = v; sp.edit().putBoolean("showWeather", v).apply() }
    fun saveWeatherAuto(v: Boolean) { weatherAuto = v; sp.edit().putBoolean("weatherAuto", v).apply() }
    fun saveWeatherPlace(p: Place) {
        weatherPlace = p.name; weatherLat = p.lat; weatherLon = p.lon
        sp.edit().putString("weatherPlace", p.name).putString("weatherLat", p.lat.toString()).putString("weatherLon", p.lon.toString()).apply()
    }
    fun saveShowDueffeHome(v: Boolean) { showDueffeHome = v; sp.edit().putBoolean("showDueffeHome", v).apply() }
    fun saveShowBirthdays(v: Boolean) { showBirthdays = v; sp.edit().putBoolean("showBirthdays", v).apply() }
    /** I contatti nascosti dai compleanni del giorno [day] (yyyyMMdd); quelli di un altro giorno non contano più. */
    fun hiddenBirthdays(day: Int): Set<Long> = parseHiddenBirthdays(hiddenBirthdaysRaw, day)
    fun saveHiddenBirthdays(day: Int, ids: Set<Long>) {
        hiddenBirthdaysRaw = if (ids.isEmpty()) "" else "$day:${ids.joinToString(",")}"
        sp.edit().putString("hiddenBirthdays", hiddenBirthdaysRaw).apply()
    }
    fun saveShowRotation(v: Boolean) { showRotation = v; sp.edit().putBoolean("showRotation", v).apply() }
    fun saveSmartAgenda(v: Boolean) { smartAgenda = v; sp.edit().putBoolean("smartAgenda", v).apply() }
    fun saveShowTodayEvents(v: Boolean) { showTodayEvents = v; sp.edit().putBoolean("showTodayEvents", v).apply() }
    fun saveQuickReplies(v: Boolean) { quickReplies = v; sp.edit().putBoolean("quickReplies", v).apply() }
    fun saveAiRepliesOnly(v: Boolean) { aiRepliesOnly = v; sp.edit().putBoolean("aiRepliesOnly", v).apply() }
    fun saveReplyPhrases(list: List<String>) {
        replyPhrases = list.map { it.trim() }.filter { it.isNotEmpty() }
        sp.edit().putString("replyPhrases", replyPhrases.joinToString("\n")).apply()
    }
    fun saveAgendaView(v: AgendaView) { agendaView = v; sp.edit().putString("agendaView", v.name).apply() }
    fun saveLandscape(v: Boolean) { landscape = v; sp.edit().putBoolean("landscape", v).apply() }
    private fun loadWidgets(): List<Int> {
        val saved = sp.getString("widgets", "")!!.split(',').mapNotNull { it.toIntOrNull() }
        if (sp.getBoolean("kansoWidgets", false)) return saved
        // Prima tempo schermo e app più usate stavano fissi in cima: ora sono widget come gli altri, e partono lì.
        return (listOf(KansoWidget.SCREEN_TIME.id, KansoWidget.TOP_APPS.id) + saved).also {
            sp.edit().putString("widgets", it.joinToString(",")).putBoolean("kansoWidgets", true).apply()
        }
    }
    fun saveWidgets(list: List<Int>) {
        widgets = list
        widgetHeights = widgetHeights.filterKeys { it in list }
        fixedWidgets = fixedWidgets.filter { it in list }.toSet()
        halfWidgets = halfWidgets.filter { it in list }.toSet()
        sp.edit().putString("widgets", list.joinToString(",")).putString("widgetHeights", widgetHeights.entries.joinToString(",") { "${it.key}=${it.value}" })
            .putString("fixedWidgets", fixedWidgets.joinToString(",")).putString("halfWidgets", halfWidgets.joinToString(",")).apply()
    }
    fun saveWidgetHalf(id: Int, half: Boolean) {
        halfWidgets = if (half) halfWidgets + id else halfWidgets - id
        sp.edit().putString("halfWidgets", halfWidgets.joinToString(",")).apply()
    }
    fun saveWidgetFixed(id: Int, fixed: Boolean) {
        fixedWidgets = if (fixed) fixedWidgets + id else fixedWidgets - id
        sp.edit().putString("fixedWidgets", fixedWidgets.joinToString(",")).apply()
    }
    fun saveWidgetHeight(id: Int, dp: Int) {
        widgetHeights = widgetHeights + (id to dp)
        sp.edit().putString("widgetHeights", widgetHeights.entries.joinToString(",") { "${it.key}=${it.value}" }).apply()
    }
    /** [pkgs] null: lo slot torna alle app predefinite. */
    fun saveSlotApps(slot: Slot, pkgs: List<String>?) {
        slotApps = if (pkgs == null) slotApps - slot else slotApps + (slot to pkgs)
        sp.edit().putString("slotApps", slotApps.entries.joinToString(";") { "${it.key.key}=${it.value.joinToString("|")}" }).apply()
    }
    fun saveDoubleTapLock(v: Boolean) { doubleTapLock = v; sp.edit().putBoolean("doubleTapLock", v).apply() }
    fun saveOnboarded(v: Boolean = true) { onboarded = v; sp.edit().putBoolean("onboarded", v).apply() }
    fun saveAppLock(v: Boolean) { appLock = v; sp.edit().putBoolean("appLock", v).apply() }
    fun saveLockedApps(list: List<String>) { lockedApps = list.distinct(); sp.edit().putString("lockedApps", lockedApps.joinToString(",")).apply() }
    fun saveAppLockBiometric(v: Boolean) { appLockBiometric = v; sp.edit().putBoolean("appLockBiometric", v).apply() }
    fun saveCloudflare(account: String, token: String) {
        cfAccount = account.trim(); cfToken = token.trim()
        sp.edit().putString("cfAccount", cfAccount).putString("cfToken", cfToken).apply()
    }

    val hasPin get() = sp.contains("pinHash")

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()
        sp.edit().putString("pinSalt", salt).putString("pinHash", hash(salt, pin)).apply()
    }

    fun checkPin(pin: String): Boolean {
        val salt = sp.getString("pinSalt", null) ?: return false
        return MessageDigest.isEqual(hash(salt, pin).toByteArray(), sp.getString("pinHash", "")!!.toByteArray())
    }

    private fun hash(salt: String, pin: String) =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).toHex()

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

    companion object {
        val DEFAULT_PHRASES = listOf("Ok", "Arrivo", "Ora non posso, ti scrivo dopo", "Ti richiamo più tardi", "Grazie!")
    }
}

/** Un pulsante rapido che apre un indirizzo: se è di una PWA installata, Android apre la PWA. [icon]: PNG in base64 del sito, o vuoto per l'iniziale. */
data class QuickLink(val name: String, val url: String, val icon: String = "")

private fun parseLinks(text: String): List<QuickLink> = runCatching {
    val a = org.json.JSONArray(text)
    (0 until a.length()).map { a.getJSONObject(it) }.map { QuickLink(it.getString("name"), it.getString("url"), it.optString("icon")) }
}.getOrDefault(emptyList())
