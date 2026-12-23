package app.kanso.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kanso.BuildConfig
import app.kanso.KansoViewModel
import android.widget.Toast
import app.kanso.data.Backup
import app.kanso.data.SettingsSearch
import app.kanso.data.Sync
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun SettingsSheet(vm: KansoViewModel) {
    val context = LocalContext.current
    // I compleanni vengono dai contatti: il permesso si chiede accendendoli.
    val askContacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val askCalendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshAgenda() }
    val p = vm.prefs
    var settingPin by remember { mutableStateOf(false) }
    var aiSetup by remember { mutableStateOf(false) }
    var addingLink by remember { mutableStateOf(false) }
    /** Il PIN si sta impostando per accendere il blocco app, non solo per cambiarlo. */
    var pinForApps by remember { mutableStateOf(false) }
    val isHome = rememberIsHome(vm)
    val requestHome = rememberHomeRequest(vm)
    // Come in hommaterial: sezioni chiuse all'arrivo; cercando restano solo quelle trovate, aperte.
    var open by rememberSaveable { mutableStateOf(setOf<String>()) }
    var query by rememberSaveable { mutableStateOf("") }
    val searching = query.isNotBlank()
    fun section(title: String, keys: String, content: @Composable () -> Unit): (@Composable () -> Unit)? =
        if (searching && !SettingsSearch.matches(query, "$title $keys")) null
        else ({ Section(title, searching || title in open, { open = if (title in open) open - title else open + title }, content) })

    Box(Modifier.fillMaxSize().backdrop(cloth = true)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().sideInsetsPadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.padding(horizontal = 4.dp)) {
                PageHeader("D Launcher", "Impostazioni") { PillButton("Fine", filled = false) { vm.settingsOpen = false } }
            }

            FieldBox(query, { query = it }, "Cerca nelle impostazioni")

            // Le sezioni vanno dalla più usata alla più tecnica; in orizzontale si dividono su due colonne.
            val shown = listOfNotNull(
                section("Aspetto", "stile tema chiaro scuro sistema kanso skeuo modern ui metro nothing dueffe icone bianco nero monocromatiche colori rotazione orizzontale") {
                    Label("Stile")
                    Segmented(listOf("Kanso", "Skeuo", "Modern UI", "Nothing", "Dueffe"), p.style.ordinal) { p.saveStyle(app.kanso.data.Style.entries[it]) }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        when (p.style) {
                            app.kanso.data.Style.KANSO -> "Inchiostro, carta e un solo accento: essenziale."
                            app.kanso.data.Style.SKEUO -> "Cuoio cucito, ottone e rilievi, come gli oggetti veri."
                            app.kanso.data.Style.METRO -> "Nero pieno, riquadri vivi e testo sottile, come Windows Phone."
                            app.kanso.data.Style.NOTHING -> "Nero OLED, griglia di punti, cifre a matrice e un solo rosso segnale."
                            app.kanso.data.Style.DUEFFE -> "Fondo quasi nero, superfici calde, testo avorio e un solo accento oro."
                        },
                        style = MaterialTheme.typography.bodyMedium, color = K.Muted,
                    )
                    Spacer(Modifier.height(18.dp))
                    Label("Tema")
                    Segmented(listOf("Sistema", "Chiaro", "Scuro"), p.theme.ordinal) { p.saveTheme(app.kanso.data.Theme.entries[it]) }
                    Spacer(Modifier.height(8.dp))
                    Toggle("Icone in bianco e nero", "Nella Libreria: meno colore, meno richiamo", p.monochrome, p::saveMonochrome)
                    Divider()
                    Toggle("Rotazione orizzontale", "D Launcher ruota con il telefono, anche in orizzontale", p.landscape, p::saveLandscape)
                },
                section("Home", "widget riquadri app orologio ora data compleanni contatti auguri impegni oggi calendario doppio tocco bloccare spegnere schermo accessibilità") {
                    Row_("Modifica riquadri", "Scegli le app di ogni riquadro della Home") {
                        vm.settingsOpen = false; vm.editing = true
                    }
                    Divider()
                    Row_("Pagina dei widget", "A sinistra della Home: aggiungi, sposta o togli i widget. Vuota, resta nascosta") {
                        vm.settingsOpen = false; vm.editing = false; vm.widgetsEditing = true
                    }
                    Divider()
                    Toggle("Mostra l'orologio", "Ora e data in alto nella Home", p.showClock, p::saveShowClock)
                    Divider()
                    Toggle("Compleanni", "Chi compie gli anni oggi, tra i tuoi contatti, con il promemoria per gli auguri", p.showBirthdays) { on ->
                        p.saveShowBirthdays(on)
                        if (on && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                            askContacts.launch(Manifest.permission.READ_CONTACTS)
                        }
                    }
                    Divider()
                    Toggle("Impegni di oggi", "Gli impegni del calendario di oggi, da scorrere; spariscono quando sono passati", p.showTodayEvents) { on ->
                        p.saveShowTodayEvents(on)
                        if (on && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
                            askCalendar.launch(Manifest.permission.READ_CALENDAR)
                        }
                    }
                    Divider()
                    Toggle("Doppio tocco per bloccare", "Tocca due volte la Home per spegnere lo schermo", p.doubleTapLock, p::saveDoubleTapLock)
                    AnimatedVisibility(p.doubleTapLock) {
                        // Spegnere lo schermo senza amministratore del dispositivo richiede il servizio di accessibilità.
                        val enabled = remember(vm.returnSignal) { app.kanso.data.LockService.enabled(context) }
                        Row_("Servizio di accessibilità", if (enabled) "Attivo" else "Attiva «D Launcher» per poter spegnere lo schermo", done = enabled) {
                            vm.start(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    }
                },
                section("Pulsanti rapidi", "torcia suoneria vibrazione rotazione money dueffe home app link siti pwa scorciatoie") {
                    Text("In alto nella Home, accanto all'orologio. Se sono tanti, scorrono di lato e dopo l'ultimo si ricomincia.", style = MaterialTheme.typography.bodyMedium, color = K.Muted)
                    Spacer(Modifier.height(6.dp))
                    Toggle("Torcia", "Accendi e spegni la torcia", p.showTorch, p::saveShowTorch)
                    Divider()
                    Toggle("Suoneria", "Suoneria o vibrazione con un tocco", p.showRinger, p::saveShowRinger)
                    Divider()
                    Toggle("Rotazione", "Blocca o sblocca la rotazione dello schermo", p.showRotation, p::saveShowRotation)
                    if (MONEY in vm.byPkg) {
                        Divider()
                        Toggle("Money", "Nuova spesa con un tocco; tieni premuto per aprirla", p.showMoney, p::saveShowMoney)
                    }
                    if (DUEFFE_HOME in vm.byPkg) {
                        Divider()
                        Toggle("Dueffe Home", "Il logo Dueffe in alto a destra: apri Dueffe Home con un tocco", p.showDueffeHome, p::saveShowDueffeHome)
                    }
                    // Le app scelte dall'utente, con l'icona monocromatica che avranno in Home.
                    p.quickApps.filter { vm.localApp(it) != null }.forEach { pkg ->
                        Divider()
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).skin(CircleShape, elevation = 2.dp), contentAlignment = Alignment.Center) { MonoAppIcon(vm, vm.localApp(pkg)?.pkg ?: pkg, 20.dp) }
                            Spacer(Modifier.width(14.dp))
                            Text(vm.localApp(pkg)?.label ?: pkg, style = MaterialTheme.typography.titleMedium, color = K.Paper, modifier = Modifier.weight(1f))
                            Text("Togli", style = MaterialTheme.typography.labelLarge, color = K.Alert,
                                modifier = Modifier.clip(CircleShape).pressable { p.saveQuickApps(p.quickApps - pkg) }.padding(10.dp))
                        }
                    }
                    p.quickLinks.forEach { link ->
                        Divider()
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).skin(CircleShape, elevation = 2.dp), contentAlignment = Alignment.Center) { LinkIcon(link, 24.dp) }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(link.name, style = MaterialTheme.typography.titleMedium, color = K.Paper)
                                Text(link.url, style = MaterialTheme.typography.labelMedium, color = K.Muted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                            Text("Togli", style = MaterialTheme.typography.labelLarge, color = K.Alert,
                                modifier = Modifier.clip(CircleShape).pressable { p.saveQuickLinks(p.quickLinks - link) }.padding(10.dp))
                        }
                    }
                    Divider()
                    Row_("Aggiungi un'app", "Un pulsante con l'icona monocromatica dell'app, come nelle notifiche") { vm.quickPickerOpen = true }
                    Divider()
                    Row_("Aggiungi un link", "Un sito o una PWA installata: si apre con un tocco") { addingLink = true }
                    if (addingLink) LinkDialog({ addingLink = false }) { p.saveQuickLinks(p.quickLinks.filterNot { l -> l.url == it.url } + it); addingLink = false }
                    Divider()
                    Text("Dimensione delle icone", style = MaterialTheme.typography.titleMedium, color = K.Paper, modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
                    Segmented(listOf("Piccole", "Normali", "Grandi", "Enormi"), p.quickIconSize.coerceIn(0, 3), p::saveQuickIconSize)
                    // L'ordine in Home: le frecce spostano un pulsante prima o dopo gli altri.
                    val order = quickButtons(vm, p.showMoney && MONEY in vm.byPkg, true)
                    if (order.size > 1) {
                        Text("Ordine", style = MaterialTheme.typography.titleMedium, color = K.Paper, modifier = Modifier.padding(top = 16.dp, bottom = 2.dp))
                        val move = { i: Int, j: Int ->
                            val keys = order.map { it.first }.toMutableList()
                            java.util.Collections.swap(keys, i, j)
                            // Restano anche le posizioni dei pulsanti spenti, per quando si riaccendono.
                            p.saveQuickOrder(keys + p.quickOrder.filter { it !in keys })
                        }
                        order.forEachIndexed { i, (_, name) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(name, style = MaterialTheme.typography.bodyLarge, color = K.Paper, modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Icon(Icons.Rounded.KeyboardArrowUp, "Sposta $name prima", Modifier.clip(CircleShape).pressable { if (i > 0) move(i, i - 1) }.padding(10.dp),
                                    tint = if (i > 0) K.Paper else K.Muted.copy(alpha = 0.3f))
                                Icon(Icons.Rounded.KeyboardArrowDown, "Sposta $name dopo", Modifier.clip(CircleShape).pressable { if (i < order.lastIndex) move(i, i + 1) }.padding(10.dp),
                                    tint = if (i < order.lastIndex) K.Paper else K.Muted.copy(alpha = 0.3f))
                            }
                        }
                    }
                },
                section("Squadra del cuore", "calcio squadra partita stemmi classifica campionato") { TeamSettings(vm) { t, s, v, c -> Toggle(t, s, v, c) } },
                section("Meteo", "tempo gradi temperatura posizione città previsioni pioggia") { WeatherSettings(vm) { t, s, v, c -> Toggle(t, s, v, c) } },
                section("Intelligenza artificiale", "ai cloudflare workers chiave token account riassunto notifiche agenda illustrata icone tipi") {
                    val keys = p.cfAccount.isNotBlank() && p.cfToken.isNotBlank()
                    Text(
                        "Il riassunto delle notifiche (swipe in basso nella Home), le risposte rapide e l'agenda illustrata usano Cloudflare Workers AI " +
                            "con la tua chiave personale. Il testo delle notifiche lascia il telefono solo quando premi «Riassumi»; dell'agenda partono solo i titoli degli impegni nuovi.",
                        style = MaterialTheme.typography.bodyMedium, color = K.Muted,
                    )
                    Spacer(Modifier.height(8.dp))
                    if (!keys) Row_("Configura l'intelligenza artificiale", "Ti guido passo per passo: pochi minuti, gratis") { aiSetup = true }
                    else {
                        Row_("Collegata a Cloudflare", "Account ${p.cfAccount.take(6)}… · tocca per rifare la configurazione", done = true) { aiSetup = true }
                        Divider()
                        Row_("Scollega", "Toglie Account ID e token da questo telefono") { p.saveCloudflare("", "") }
                    }
                    Divider()
                    Toggle(
                        "Agenda illustrata",
                        if (keys) "Un'icona per ogni tipo di impegno (compleanni, lavoro, sport…) e i filtri per tipo. Spenta: l'agenda classica"
                        else "Un'icona per ogni tipo di impegno e i filtri per tipo. Prima configura l'intelligenza artificiale qui sopra",
                        p.smartAgenda,
                    ) { on -> p.saveSmartAgenda(on); if (on) vm.refreshAgenda() }
                },
                section("Lavoro", "orario turni ferie permesso app personale lavoro") { WorkSettings(vm) },
                section("Risposte rapide", "rispondi frasi messaggi notifiche chat ai") {
                    Toggle(
                        "Tasto Rispondi",
                        "Nel riassunto delle notifiche (swipe in basso nella Home): rispondi ai messaggi con una frase pronta, senza aprire l'app. Con le chiavi dell'AI, prima ci sono risposte adatte al messaggio",
                        p.quickReplies, p::saveQuickReplies,
                    )
                    AnimatedVisibility(p.quickReplies && vm.aiReady) {
                        Column {
                            Divider()
                            Toggle(
                                "Solo risposte dell'AI",
                                "Niente frasi preimpostate: solo le risposte scritte sul momento per quel messaggio. Se l'AI non risponde, tornano le frasi",
                                p.aiRepliesOnly, p::saveAiRepliesOnly,
                            )
                        }
                    }
                    AnimatedVisibility(p.quickReplies && !(vm.aiReady && p.aiRepliesOnly)) {
                        Column {
                            var text by remember { mutableStateOf(p.replyPhrases.joinToString("\n")) }
                            val dirty = text.lines().map { it.trim() }.filter { it.isNotEmpty() } != p.replyPhrases
                            Spacer(Modifier.height(8.dp))
                            Label("Frasi, una per riga")
                            PhrasesBox(text) { text = it }
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PillButton(if (dirty) "Salva" else "Salvate", enabled = dirty, icon = if (dirty) null else Icons.Rounded.Check) {
                                    p.saveReplyPhrases(text.lines())
                                    if (p.replyPhrases.isEmpty()) p.saveReplyPhrases(app.kanso.data.Prefs.DEFAULT_PHRASES)
                                    text = p.replyPhrases.joinToString("\n")
                                }
                                PillButton("Predefinite", filled = false) { text = app.kanso.data.Prefs.DEFAULT_PHRASES.joinToString("\n") }
                            }
                        }
                    }
                },
                section("App nascoste", "nascondi nascondere mostra ripristina visibilità privacy ricerca elenco home") {
                    val count = vm.installedApps.count { it.pkg in p.hiddenApps }
                    Row_("Gestisci app nascoste", when (count) {
                        0 -> "Scegli quali app nascondere dalla Home e dalla ricerca"
                        1 -> "1 app nascosta"
                        else -> "$count app nascoste"
                    }) { vm.hiddenPickerOpen = true }
                },
                section("Blocco app", "pin impronta volto biometria sicurezza sblocco") {
                    Toggle(
                        "Blocco app",
                        "Le app scelte qui sotto si aprono da D Launcher solo col PIN di D Launcher o con impronta o volto",
                        p.appLock,
                    ) { on -> if (on && !p.hasPin) { pinForApps = true; settingPin = true } else p.saveAppLock(on) }
                    if (p.appLock) {
                        Divider()
                        Toggle("Impronta o volto", "Sblocca con la biometria del telefono; il PIN resta sempre valido", p.appLockBiometric, p::saveAppLockBiometric)
                        p.lockedApps.filter { it in vm.byPkg }.forEach { pkg ->
                            Divider()
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                AppIcon(vm.appsRepo, pkg, 40.dp)
                                Spacer(Modifier.width(14.dp))
                                Text(vm.localApp(pkg)?.label ?: pkg, style = MaterialTheme.typography.titleMedium, color = K.Paper, modifier = Modifier.weight(1f))
                                Text("Togli", style = MaterialTheme.typography.labelLarge, color = K.Alert,
                                    modifier = Modifier.clip(CircleShape).pressable { p.saveLockedApps(p.lockedApps - pkg) }.padding(10.dp))
                            }
                        }
                        Divider()
                        Row_("Blocca un'app", "Si apre da Home, ricerca e pulsanti rapidi solo dopo lo sblocco") { vm.lockPickerOpen = true }
                        Row_("Cambia PIN", "Il PIN di D Launcher che sblocca le app bloccate") { settingPin = true }
                    }
                },
                section("Backup e server di casa", "esporta importa file json casaos server sincronizzazione collega scollega link") { BackupSettings() },
                section("Launcher e permessi", "home predefinito launcher dati utilizzo tempo schermo sblocchi lettura notifiche presentazione permessi") {
                    Row_(
                        "D Launcher come Home", if (isHome) "Attivo" else "Tocca per impostarlo come launcher predefinito", done = isHome,
                        onClick = requestHome,
                    )
                    Divider()
                    Row_("Dati di utilizzo", "Tempo schermo e sblocchi", done = vm.hasUsageAccess) {
                        vm.start(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }
                    Divider()
                    // I numeri sui riquadri, il riassunto e timer e cronometro vengono tutti dalle notifiche nel pannello.
                    Row_("Lettura notifiche", "Numeri dei non letti, riassunto, timer e cronometro in Home", done = vm.hasNotificationAccess) {
                        vm.start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                    Divider()
                    Row_("Rivedi la presentazione", "Le schede del primo avvio") {
                        vm.settingsOpen = false; p.saveOnboarded(false)
                    }
                },
            )
            if (shown.isEmpty()) Text(
                "Nessuna impostazione per «${query.trim()}»", style = MaterialTheme.typography.bodyMedium, color = K.Muted,
                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            TwoColumns(shown)

            Text(
                "D Launcher ${BuildConfig.VERSION_NAME} · open source · nessun tracciamento",
                style = MaterialTheme.typography.labelMedium, color = K.Faint,
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp).navigationBarsPadding(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }

        if (aiSetup) AiSetup(vm) { aiSetup = false }

        AnimatedVisibility(settingPin, enter = fadeIn(tween(240)) + scaleIn(tween(400, easing = Motion.Calm), 0.96f), exit = fadeOut(tween(200))) {
            PinSetup(onCancel = { settingPin = false; pinForApps = false }) { pin ->
                p.setPin(pin)
                if (pinForApps) p.saveAppLock(true)
                settingPin = false; pinForApps = false
            }
        }
    }
}

@Composable
private fun PinSetup(onCancel: () -> Unit, onDone: (String) -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    Scrim(onCancel) {
        Box(Modifier.background(K.Ink.copy(alpha = 0f))) {
            val f = first
            if (f == null) PinPad("Nuovo PIN", "Scegli 4 cifre", check = { true }, onDone = { first = it })
            else PinPad("Conferma PIN", "Ripeti le stesse cifre", check = { it == f }, onDone = onDone)
        }
    }
}

/** Una sezione che si apre e si chiude toccandone il titolo. */
@Composable
private fun Section(title: String, expanded: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    KCard {
        Column {
            Row(
                Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).pressable(pressedScale = 0.98f, onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    when { K.metro -> title.lowercase(); K.nothing -> title.uppercase(); else -> title },
                    style = MaterialTheme.typography.titleMedium, color = K.Paper, modifier = Modifier.weight(1f),
                )
                Icon(Icons.Rounded.KeyboardArrowDown, if (expanded) "Chiudi" else "Apri", Modifier.rotate(turn), tint = K.Muted)
            }
            AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column {
                    Spacer(Modifier.height(14.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = K.Paper)
    Spacer(Modifier.height(10.dp))
}

/** Vero se Kanso è il launcher predefinito; si ricontrolla a ogni ritorno nell'app. */
@Composable
fun rememberIsHome(vm: KansoViewModel): Boolean {
    val context = LocalContext.current
    return remember(vm.apps, vm.returnSignal) {
        context.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            ?.activityInfo?.packageName == context.packageName
    }
}

/** Chiede di diventare la Home: il dialogo di sistema dove c'è, altrimenti le impostazioni. */
@Composable
fun rememberHomeRequest(vm: KansoViewModel): () -> Unit {
    val context = LocalContext.current
    val homeRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    return {
        val rm = if (Build.VERSION.SDK_INT >= 29) context.getSystemService(RoleManager::class.java) else null
        if (Build.VERSION.SDK_INT >= 29 && rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
            homeRole.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
        } else vm.start(Intent(Settings.ACTION_HOME_SETTINGS))
    }
}

@Composable
private fun Divider() = Groove()

@Composable
internal fun Row_(title: String, subtitle: String, done: Boolean? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).pressable(pressedScale = 0.98f, onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = K.Paper)
            if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = K.Muted)
        }
        when (done) {
            true -> Box(Modifier.size(26.dp).clip(CircleShape).background(K.Matcha.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, "Fatto", Modifier.size(16.dp), tint = K.Matcha)
            }
            else -> Icon(Icons.Rounded.ChevronRight, null, tint = K.Muted)
        }
    }
}

@Composable
private fun Toggle(title: String, subtitle: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val knob by animateDpAsState(if (value) (if (K.skeuo) 24.dp else 22.dp) else 2.dp, Motion.press(), label = "knob")
    val track by animateColorAsState(if (value) (if (K.dueffe) K.Shu else K.Paper) else K.SurfaceHigher, tween(250), label = "track")
    val dot by animateColorAsState(if (value) (if (K.dueffe) DF.OnPrimary else K.Ink) else K.Muted, tween(250), label = "dot")
    Row(
        Modifier.fillMaxWidth().pressable(pressedScale = 0.98f) { onChange(!value) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = K.Paper)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = K.Muted)
        }
        Spacer(Modifier.width(12.dp))
        if (K.metro) {
            // Metro: l'interruttore di Windows Phone. Binario rettangolare bordato, riempito d'accento, e un cursore bianco.
            val fill by animateColorAsState(if (value) K.Shu else K.Ink, tween(200), label = "fill")
            val x by animateDpAsState(if (value) 42.dp else 0.dp, Motion.press(), label = "thumb")
            Box(Modifier.width(54.dp).height(26.dp)) {
                Box(Modifier.matchParentSize().border(2.dp, K.Paper).padding(5.dp).background(fill))
                Box(Modifier.offset(x = x).width(12.dp).fillMaxHeight().background(K.Paper))
            }
        } else if (K.skeuo) {
            // Levetta: binario incassato che si colora, pomello di metallo che scorre.
            val lit by animateColorAsState(if (value) K.Matcha else K.Ink, tween(250), label = "lit")
            Box(Modifier.width(52.dp).height(30.dp).skin(CircleShape, lit, inset = true)) {
                Box(Modifier.offset(x = knob, y = 2.dp).size(26.dp).knob())
            }
        } else Box(Modifier.width(48.dp).height(28.dp).clip(CircleShape).background(track)) {
            Box(Modifier.offset(x = knob, y = 2.dp).size(24.dp).clip(CircleShape).background(dot))
        }
    }
}

/** Controllo a segmenti con un indicatore che scivola sotto la scelta. */
@Composable
internal fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(46.dp).skin(CircleShape, K.SurfaceHigh, inset = true).padding(4.dp),
    ) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * selected, Motion.soft(), label = "seg")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().then(
            when {
                K.metro -> Modifier.background(K.Shu)
                K.skeuo -> Modifier.brass()
                K.dueffe -> Modifier.gold()
                else -> Modifier.clip(CircleShape).background(K.Paper)
            },
        ))
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, o ->
                val color by animateColorAsState(if (i == selected && !K.metro) (if (K.dueffe) DF.OnPrimary else K.Ink) else K.Paper, tween(250), label = "segText")
                Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).pressable(pressedScale = 0.96f) { onSelect(i) }, contentAlignment = Alignment.Center) {
                    Text(
                        when { K.metro -> o.lowercase(); K.nothing -> o.uppercase(); else -> o },
                        // Con quattro voci il testo pieno non ci sta: si passa alla misura delle etichette.
                        style = if (options.size > 3) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                        color = color, maxLines = 1, softWrap = false,
                        // Con cinque voci una può non entrare: si rimpicciolisce invece di essere tagliata.
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize, stepSize = 0.5.sp),
                    )
                }
            }
        }
    }
}

/** Esporta e importa tutta la configurazione in un file, e la tiene sincronizzata col server di casa (CasaOS). */
/** Campo su più righe per le frasi delle risposte rapide, con l'aspetto di [FieldBox]. */
@Composable
private fun LinkDialog(onDismiss: () -> Unit, onAdd: (app.kanso.data.QuickLink) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    val full = linkUrl(url)
    // L'icona del sito, cercata poco dopo che si smette di scrivere l'indirizzo: null = cerco, "" = non c'è.
    var icon by remember { mutableStateOf<String?>("") }
    var useIcon by remember { mutableStateOf(true) }
    androidx.compose.runtime.LaunchedEffect(full) {
        icon = ""
        if (full == null) return@LaunchedEffect
        kotlinx.coroutines.delay(700)
        icon = null
        icon = app.kanso.data.Favicon.fetch(full).orEmpty()
    }
    ModalCard(onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Nuovo link", style = MaterialTheme.typography.headlineSmall, color = K.Paper)
            Text("Se l'indirizzo è di una PWA installata, si apre la PWA; altrimenti il browser.", style = MaterialTheme.typography.bodyMedium, color = K.Muted)
            FieldBox(name, { name = it }, "Nome")
            FieldBox(url, { url = it.trim() }, "Indirizzo, ad esempio money.casa.lan")
            if (full != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val found = icon?.takeIf { it.isNotEmpty() }
                // Le due scelte: l'icona del sito (se trovata) o l'iniziale del nome. Quella scelta è bordata.
                @Composable fun Choice(selected: Boolean, label: String, onClick: () -> Unit, content: @Composable () -> Unit) =
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).pressable(onClick = onClick).padding(6.dp)) {
                        Box(
                            Modifier.size(44.dp).skin(CircleShape, elevation = 2.dp).then(if (selected) Modifier.border(2.dp, K.Paper, CircleShape) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) { content() }
                        Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) K.Paper else K.Muted)
                    }
                if (found != null) Choice(useIcon, "Icona del sito", { useIcon = true }) { LinkIcon(app.kanso.data.QuickLink(name, full, found), 26.dp) }
                Choice(found == null || !useIcon, "Iniziale", { useIcon = false }) { LinkInitial(name.ifBlank { full.substringAfter("://") }) }
                if (icon == null) Text("Cerco l'icona del sito…", style = MaterialTheme.typography.bodyMedium, color = K.Muted)
                else if (found == null) Text("Il sito non ha un'icona da usare", style = MaterialTheme.typography.bodyMedium, color = K.Muted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Aggiungi", enabled = name.isNotBlank() && full != null) {
                    full?.let { onAdd(app.kanso.data.QuickLink(name.trim(), it, if (useIcon) icon.orEmpty() else "")) }
                }
                PillButton("Annulla", filled = false, onClick = onDismiss)
            }
        }
    }
}

/** L'indirizzo completo, con https:// se manca lo schema; null se non sembra un indirizzo. */
internal fun linkUrl(text: String): String? {
    val t = text.trim()
    if (t.isEmpty() || t.any { it.isWhitespace() }) return null
    val full = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(t)) t else "https://$t"
    return full.takeIf { android.net.Uri.parse(it).host?.isNotBlank() == true }
}

@Composable
private fun PhrasesBox(value: String, onChange: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().skin(androidx.compose.foundation.shape.RoundedCornerShape(18.dp), K.SurfaceHigh, inset = true).padding(horizontal = 18.dp, vertical = 16.dp)) {
        androidx.compose.foundation.text.BasicTextField(
            value, onChange, Modifier.fillMaxWidth(), minLines = 4,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = K.Paper),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(K.Shu),
        )
    }
}

@Composable
private fun BackupSettings() {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var linked by remember { mutableStateOf(Sync.url(app)) }
    var link by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(syncStatus(app)) }
    // Il lavoro su file e rete va sul filo della sync, così non si accavalla con invii e scaricamenti.
    fun work(block: () -> String?) {
        busy = true
        scope.launch {
            val msg = runCatching { kotlinx.coroutines.withContext(Sync.worker.asCoroutineDispatcher()) { block() } }
                .getOrElse { it.message ?: "Operazione non riuscita" }
            busy = false; linked = Sync.url(app); status = syncStatus(app)
            msg?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        work {
            app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Backup.snapshot(app).toString(2).toByteArray()) }
            "Configurazione esportata"
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        work {
            val text = app.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            Backup.restore(app, JSONObject(text))
            Backup.restart(app)
            null
        }
    }

    Text(
        "Il file contiene tutta la configurazione, chiavi dell'AI e PIN compresi: tienilo al sicuro. " +
            "Importarlo su un altro telefono sostituisce la sua configurazione e riavvia D Launcher.",
        style = MaterialTheme.typography.bodyMedium, color = K.Muted,
    )
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PillButton("Esporta", enabled = !busy) { export.launch("kanso-${java.time.LocalDate.now()}.json") }
        PillButton("Importa", filled = false, enabled = !busy) { import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
    }
    Spacer(Modifier.height(18.dp))
    Groove()
    Spacer(Modifier.height(14.dp))
    Label("Server di casa")
    if (linked.isBlank()) {
        Text(
            "Incolla il link del pannello di D Launcher (Telefoni e backup → Copia il link): la configurazione resta sincronizzata da sola, " +
                "e si può cambiare anche dal pannello. Se l'account ne ha già una, sostituisce quella di questo telefono.",
            style = MaterialTheme.typography.bodyMedium, color = K.Muted,
        )
        Spacer(Modifier.height(14.dp))
        FieldBox(link, { link = it }, "https://casaos.tail1234.ts.net/codice")
        Spacer(Modifier.height(14.dp))
        PillButton(if (busy) "Collego…" else "Collega", enabled = !busy && link.isNotBlank()) {
            work { if (Sync.link(app, link)) { Backup.restart(app); null } else "Collegato: configurazione inviata al server" }
        }
    } else {
        Text(status, style = MaterialTheme.typography.bodyMedium, color = K.Muted)
        Spacer(Modifier.height(14.dp))
        PillButton("Scollega", filled = false, enabled = !busy) { work { Sync.unlink(app); "Scollegato: la configurazione resta sul telefono" } }
    }
}

private fun syncStatus(c: android.content.Context): String {
    val err = Sync.lastError(c)
    val at = Sync.lastSync(c)
    val host = runCatching { java.net.URI(Sync.url(c)).rawAuthority.orEmpty() }.getOrDefault("")
    return when {
        err != null -> "$host · ultimo tentativo non riuscito: $err"
        at > 0 -> "$host · sincronizzato " + java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.ITALIAN).format(java.util.Date(at))
        else -> host
    }
}
