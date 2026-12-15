package app.kanso.ui

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.Uri
import android.media.AudioManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import app.kanso.KansoViewModel
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.ScreenLockRotation
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Euro
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.KeyboardVoice
import androidx.compose.material.icons.rounded.Spa
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.kanso.R

/** Id della fotocamera col flash, o null se il telefono non ha la torcia. */
fun torchCamera(ctx: Context): String? = runCatching {
    val cm = ctx.getSystemService(CameraManager::class.java)
    cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
}.getOrNull()

/** Accende e spegne la torcia; segue anche i cambi fatti dalle impostazioni rapide. */
@Composable
fun TorchButton() {
    val ctx = LocalContext.current
    val id = remember { torchCamera(ctx) } ?: return
    val cm = remember { ctx.getSystemService(CameraManager::class.java) }
    var on by remember { mutableStateOf(false) }
    DisposableEffect(id) {
        val cb = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { if (cameraId == id) on = enabled }
        }
        cm.registerTorchCallback(cb, Handler(Looper.getMainLooper()))
        onDispose { cm.unregisterTorchCallback(cb) }
    }
    IconCircle(
        if (on) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
        if (on) "Spegni la torcia" else "Accendi la torcia",
        active = on,
    ) { runCatching { cm.setTorchMode(id, !on) } }
}

/** Suoneria e vibrazione: ogni tocco passa all'altra. Dal silenzioso si torna alla suoneria. */
@Composable
fun RingerButton(vm: KansoViewModel) {
    val ctx = LocalContext.current
    val am = remember { ctx.getSystemService(AudioManager::class.java) }
    var mode by remember { mutableStateOf(am.ringerMode) }
    DisposableEffect(Unit) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { mode = am.ringerMode }
        }
        ContextCompat.registerReceiver(ctx, r, IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { ctx.unregisterReceiver(r) }
    }
    val (icon, label) = when (mode) {
        AudioManager.RINGER_MODE_VIBRATE -> Icons.Rounded.Vibration to "Vibrazione"
        AudioManager.RINGER_MODE_SILENT -> Icons.Rounded.NotificationsOff to "Silenzioso"
        else -> Icons.Rounded.NotificationsActive to "Suoneria"
    }
    IconCircle(icon, "$label: tocca per cambiare", active = mode != AudioManager.RINGER_MODE_NORMAL) {
        // Niente silenzioso: chiesto da un'app, Android accende sempre anche il "Non disturbare".
        // Il silenzioso vero si sceglie dal pannello del volume di sistema.
        val next = if (mode == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL
        // Uscire dal silenzioso tocca il "Non disturbare": Android chiede un permesso apposito.
        val dnd = mode == AudioManager.RINGER_MODE_SILENT
        val allowed = ctx.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
        if (dnd && !allowed) {
            vm.toast("Consenti a Kanso l'accesso a \"Non disturbare\"")
            vm.start(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        } else runCatching { am.ringerMode = next; mode = next }
    }
}

/** Rotazione automatica dello schermo: un tocco la blocca o la sblocca. Segue anche le impostazioni rapide. */
@Composable
fun RotationButton(vm: KansoViewModel) {
    val ctx = LocalContext.current
    val cr = ctx.contentResolver
    fun read() = Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
    var auto by remember { mutableStateOf(read()) }
    DisposableEffect(Unit) {
        val o = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { auto = read() }
        }
        cr.registerContentObserver(Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION), false, o)
        onDispose { cr.unregisterContentObserver(o) }
    }
    IconCircle(
        if (auto) Icons.Rounded.ScreenRotation else Icons.Rounded.ScreenLockRotation,
        if (auto) "Blocca la rotazione" else "Sblocca la rotazione",
        active = !auto,
    ) {
        // Cambiare un'impostazione di sistema richiede un permesso speciale, concesso dalle impostazioni.
        if (!Settings.System.canWrite(ctx)) {
            vm.toast("Consenti a Kanso di modificare le impostazioni di sistema")
            vm.start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        } else runCatching { Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, if (auto) 0 else 1) }
    }
}

const val CHIARELLA = "it.chiarella.app"
const val MONEY = "com.money.app"
const val GEMINI = "com.google.android.apps.bard"
const val CLAUDE = "com.anthropic.claude"
const val DUEFFE_HOME = "it.dueffe.home"
const val HOMMATERIAL = "app.hommaterial"

/** Chiarella: un tocco avvia o mette in pausa l'ultimo mix, tenendo premuto si apre l'app. Acceso mentre suona. */
@Composable
fun ChiarellaButton(vm: KansoViewModel) {
    val ctx = LocalContext.current
    val playing = CHIARELLA in app.kanso.data.NotificationCollector.playing
    IconCircle(
        Icons.Rounded.Spa, if (playing) "Metti in pausa Chiarella" else "Avvia Chiarella",
        active = playing, onLongClick = { vm.launch(CHIARELLA) },
    ) {
        // Le versioni di Chiarella senza play/pausa da fuori si aprono e basta.
        val toggle = Intent("it.chiarella.app.TOGGLE").setPackage(CHIARELLA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = android.app.ActivityOptions.makeCustomAnimation(ctx, 0, 0).toBundle()
        runCatching { ctx.startActivity(toggle, options) }.onFailure { vm.launch(CHIARELLA) }
    }
}

/** Money: un tocco apre il tastierino di una nuova spesa, tenendo premuto si apre l'app. */
@Composable
fun MoneyButton(vm: KansoViewModel) {
    IconCircle(Icons.Rounded.Euro, "Nuova spesa su Money", onLongClick = { vm.launch(MONEY) }) {
        // Le versioni di Money senza la rotta "add" aprono la Home: va bene lo stesso.
        val intent = vm.appsRepo.launchIntent(MONEY) ?: return@IconCircle vm.toast("App non disponibile")
        // CLEAR_TOP e SINGLE_TOP: se Money è già aperta la richiesta arriva lo stesso, invece di riportarla com'era.
        vm.start(intent.putExtra("route", "add").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }
}

/** Gemini: un tocco apre l'app. */
@Composable
fun GeminiButton(vm: KansoViewModel) {
    IconCircle(Icons.Rounded.AutoAwesome, "Apri Gemini") { vm.launch(GEMINI) }
}

/** Claude: un tocco apre l'app. */
@Composable
fun ClaudeButton(vm: KansoViewModel) {
    IconCircle(Icons.Rounded.Flare, "Apri Claude") { vm.launch(CLAUDE) }
}

/**
 * hommaterial: un tocco apre il suo pannello vocale in basso, già in ascolto, lo stesso del gesto dell'assistente
 * quando hommaterial è quello predefinito. Così l'assistente di sistema può restare un altro.
 */
@Composable
fun HommaterialButton(vm: KansoViewModel) {
    val ctx = LocalContext.current
    IconCircle(Icons.Rounded.KeyboardVoice, "Assistente hommaterial", onLongClick = { vm.launch(HOMMATERIAL) }) {
        val assist = Intent(Intent.ACTION_ASSIST).setClassName(HOMMATERIAL, "$HOMMATERIAL.AssistActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Il pannello si apre sopra la Home senza animazione, come col gesto; le versioni senza pannello aprono l'app.
        val options = android.app.ActivityOptions.makeCustomAnimation(ctx, 0, 0).toBundle()
        runCatching { ctx.startActivity(assist, options) }.onFailure { vm.launch(HOMMATERIAL) }
    }
}

/** Dueffe Home: il logo Dueffe da solo, senza cerchio, perché si riconosca; un tocco apre l'app. */
@Composable
fun DueffeHomeButton(vm: KansoViewModel, modifier: Modifier = Modifier) {
    Image(
        painterResource(R.drawable.dueffe_mark), "Apri Dueffe Home",
        modifier.size(52.dp).pressable(pressedScale = 0.9f) { vm.launch(DUEFFE_HOME) },
        colorFilter = if (K.light()) LightMark else null,
    )
}

/**
 * Il logo è avorio con l'ombra d'oro: sul fondo avorio del tema chiaro non si vede. Il blu distingue le due tinte
 * (avorio ~238, oro ~70), quindi lo si usa per riportare l'avorio all'inchiostro (#1A1508) e l'oro all'oro scuro (#B98500).
 */
private val LightMark = androidx.compose.ui.graphics.ColorFilter.colorMatrix(
    androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
        0f, 0f, -0.9464f, 0f, 251.25f,
        0f, 0f, -0.6667f, 0f, 179.67f,
        0f, 0f, 0.0476f, 0f, -3.33f,
        0f, 0f, 0f, 1f, 0f,
    )),
)

/** L'icona monocromatica di un'app, colorata col tema; senza, l'iniziale del nome. */
@Composable
fun MonoAppIcon(vm: KansoViewModel, pkg: String, size: androidx.compose.ui.unit.Dp, tint: androidx.compose.ui.graphics.Color = K.Paper) {
    // L'iniziale solo dopo aver cercato l'icona: niente lettera che lampeggia mentre si carica.
    val icon by androidx.compose.runtime.produceState(vm.appsRepo.cachedMonoIcon(pkg)?.let { true to it } ?: (false to null), pkg) {
        value = true to vm.appsRepo.monoIcon(pkg)
    }
    val label = vm.byPkg[pkg]?.label ?: pkg
    val (loaded, bitmap) = icon
    if (bitmap != null) Image(bitmap, label, Modifier.size(size), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tint))
    else if (loaded) androidx.compose.material3.Text(
            label.take(1).uppercase(), style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = tint,
        )
}

/** Un pulsante rapido scelto dall'utente: l'icona monocromatica dell'app, come nelle notifiche; un tocco la apre. */
@Composable
fun LinkQuickButton(vm: KansoViewModel, link: app.kanso.data.QuickLink) {
    androidx.compose.foundation.layout.Box(
        Modifier.size(44.dp).then(
            if (K.metro) Modifier.border(2.dp, K.Paper, androidx.compose.foundation.shape.CircleShape)
            else Modifier.skin(androidx.compose.foundation.shape.CircleShape, elevation = 3.dp),
        ).pressable { vm.view(android.net.Uri.parse(link.url)) },
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) { LinkIcon(link, 26.dp) }
}

/** L'icona del sito presa all'aggiunta del link, a colori e rotonda; senza, l'iniziale del nome. */
@Composable
fun LinkIcon(link: app.kanso.data.QuickLink, size: androidx.compose.ui.unit.Dp) {
    val bmp = remember(link.icon) { app.kanso.data.Favicon.decode(link.icon)?.asImageBitmap() }
    if (bmp != null) Image(bmp, link.name, Modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape))
    else LinkInitial(link.name)
}

/** L'iniziale del nome di un link, al posto dell'icona monocromatica delle app. */
@Composable
fun LinkInitial(name: String) = androidx.compose.material3.Text(
    name.trim().take(1).uppercase(), style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = K.Paper,
)

@Composable
fun AppQuickButton(vm: KansoViewModel, pkg: String) {
    androidx.compose.foundation.layout.Box(
        Modifier.size(44.dp).then(
            if (K.metro) Modifier.border(2.dp, K.Paper, androidx.compose.foundation.shape.CircleShape)
            else Modifier.skin(androidx.compose.foundation.shape.CircleShape, elevation = 3.dp),
        ).pressable { vm.launch(pkg) },
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) { MonoAppIcon(vm, pkg, 22.dp) }
}

/** Lo stemma della squadra del cuore, a colori; un tocco apre la sua pagina a tutto schermo. */
@Composable
fun TeamQuickButton(vm: KansoViewModel) {
    val id = vm.prefs.teamId
    // Lo stemma salvato con la squadra; se manca, quello delle sue partite.
    val badge = vm.prefs.teamBadge.ifBlank {
        vm.matches.firstNotNullOfOrNull { m -> if (m.homeId == id) m.homeBadge else if (m.awayId == id) m.awayBadge else null }.orEmpty()
    }
    androidx.compose.foundation.layout.Box(
        Modifier.size(44.dp).then(
            if (K.metro) Modifier.border(2.dp, K.Paper, androidx.compose.foundation.shape.CircleShape)
            else Modifier.skin(androidx.compose.foundation.shape.CircleShape, elevation = 3.dp),
        ).pressable { vm.teamOpen = true }.semantics { contentDescription = "Squadra del cuore: ${vm.prefs.teamName}" },
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) { TeamBadge(badge, 28.dp) }
}
