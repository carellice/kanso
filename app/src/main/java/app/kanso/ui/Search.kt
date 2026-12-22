package app.kanso.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.kanso.KansoViewModel
import app.kanso.data.AppEntry
import app.kanso.data.Contact
import app.kanso.data.isAppListQuery
import app.kanso.data.looksLikeAddress
import app.kanso.data.looksLikeUrl
import app.kanso.data.mapsUri
import app.kanso.data.matchApps
import app.kanso.data.matchesTeam
import app.kanso.data.searchContacts
import app.kanso.data.siteUri
import app.kanso.data.webUri
import kotlinx.coroutines.delay

private sealed interface Result {
    val key: String
    data class App(val app: AppEntry) : Result { override val key = "a:" + app.pkg }
    data class Person(val contact: Contact) : Result { override val key = "c:" + contact.id }
    data class Place(val query: String) : Result { override val key = "maps" }
    data class Site(val query: String) : Result { override val key = "site" }
    data class Web(val query: String) : Result { override val key = "web" }
    data object Team : Result { override val key = "team" }
}

@Composable
fun SearchOverlay(vm: KansoViewModel) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    // «Elenco App» e Invio: tutte le app, in ordine alfabetico o per categoria. Cambiando il testo si torna ai risultati.
    var listing by remember { mutableStateOf(false) }
    var byCategory by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    var contactsGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    val askContacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { contactsGranted = it }
    /** L'app tenuta premuta: si può disinstallare. */
    var removing by remember { mutableStateOf<AppEntry?>(null) }

    LaunchedEffect(Unit) { delay(120); focus.requestFocus() }

    val contacts by produceState(emptyList<Contact>(), query, contactsGranted) {
        value = emptyList()
        if (!contactsGranted || query.trim().length < 2) return@produceState
        delay(120) // aspetta che l'utente smetta di scrivere
        value = searchContacts(context, query)
    }
    val q = query.trim()
    val showAll = listing && isAppListQuery(q)
    val results = buildList {
        if (q.isNotEmpty() && !showAll) {
            if (looksLikeUrl(q)) add(Result.Site(q))
            matchApps(vm.apps, q).forEach { add(Result.App(it)) }
            if (vm.prefs.showTeam && vm.prefs.teamId.isNotBlank() && matchesTeam(vm.prefs.teamName, q)) add(Result.Team)
            contacts.forEach { add(Result.Person(it)) }
            // Tra web e Google Maps viene prima il web, anche quando il testo sembra un indirizzo.
            add(Result.Web(q))
            if (looksLikeAddress(q) || q.length >= 4) add(Result.Place(q))
        }
    }

    fun run(r: Result) = when (r) {
        is Result.App -> vm.open(r.app)
        is Result.Person -> vm.start(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.getLookupUri(r.contact.id, r.contact.lookup)))
        is Result.Place -> vm.view(mapsUri(r.query))
        is Result.Site -> vm.view(siteUri(r.query))
        is Result.Web -> vm.view(webUri(r.query))
        Result.Team -> { vm.searchOpen = false; vm.teamOpen = true }
    }

    Column(Modifier.fillMaxSize().background(K.Ink.copy(alpha = 0.82f)).statusBarsPadding().sideInsetsPadding().imePadding()) {
        Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .height(58.dp)
                    .skin(CircleShape, K.SurfaceHigh, inset = true, border = K.Paper.copy(alpha = 0.16f))
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, Modifier.size(22.dp), tint = K.Paper)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Cerca app, persone, luoghi, web", style = MaterialTheme.typography.bodyLarge, color = K.Muted)
                    BasicTextField(
                        query, { query = it },
                        Modifier.fillMaxWidth().focusRequester(focus),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = K.Paper),
                        cursorBrush = SolidColor(K.Shu),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { if (isAppListQuery(q)) listing = true else results.firstOrNull()?.let(::run) }),
                    )
                }
                if (query.isNotEmpty()) Icon(Icons.Rounded.Close, "Cancella", Modifier.size(20.dp).clip(CircleShape).pressable { query = "" }, tint = K.Muted)
            }
            Text(
                "Annulla", style = MaterialTheme.typography.labelLarge, color = K.Paper,
                modifier = Modifier.clip(CircleShape).pressable { vm.searchOpen = false }.padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp)) {
            if (q.isEmpty()) item(key = "hint") { Hint(Modifier.animateItem()) }
            if (showAll) {
                item(key = "order") {
                    Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp)) {
                        Eyebrow("${vm.apps.size} app")
                        Spacer(Modifier.height(10.dp))
                        Segmented(listOf("A-Z", "Per categoria"), if (byCategory) 1 else 0) { byCategory = it == 1 }
                    }
                }
                if (!byCategory) items(vm.apps, key = { "all:" + it.pkg }) { AppRow(vm, it, Modifier.animateItem()) { removing = it } }
                else vm.apps.groupBy { it.category }.toSortedMap().forEach { (category, apps) ->
                    item(key = "cat:" + category.name) { Eyebrow(category.title, Modifier.animateItem().padding(start = 8.dp, top = 16.dp, bottom = 4.dp)) }
                    items(apps, key = { "all:" + it.pkg }) { AppRow(vm, it, Modifier.animateItem()) { removing = it } }
                }
            }
            items(results, key = { it.key }) { r ->
                // Il primo risultato è quello che apre Invio: lo si evidenzia.
                val m = Modifier.animateItem(fadeInSpec = tween(220), placementSpec = Motion.soft(), fadeOutSpec = tween(120))
                    .then(if (r == results.first()) Modifier.background(K.SurfaceHigh, RoundedCornerShape(20.dp)) else Modifier)
                when (r) {
                    is Result.App -> AppRow(vm, r.app, m) { removing = r.app }
                    is Result.Person -> ContactRow(r.contact, m, open = { run(r) }) { number ->
                        vm.start(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
                    }
                    is Result.Place -> ResultRow(Icons.Rounded.Place, r.query, "Apri in Google Maps", m, accent = true) { run(r) }
                    is Result.Site -> ResultRow(Icons.Rounded.Language, r.query, "Apri il sito", m) { run(r) }
                    is Result.Web -> ResultRow(Icons.Rounded.Search, "Cerca «${r.query}»", "Sul web", m) { run(r) }
                    Result.Team -> TeamRow(vm, m) { run(r) }
                }
            }
            if (q.isNotEmpty() && !contactsGranted) item(key = "perm") {
                ResultRow(Icons.Rounded.Person, "Cerca anche nei contatti", "Tocca per consentire l'accesso", Modifier.animateItem()) {
                    askContacts.launch(Manifest.permission.READ_CONTACTS)
                }
            }
        }
    }
    removing?.let { app -> UninstallCard(vm, app) { removing = null } }
}

/** Tenendo premuta un'app: il nome e «Disinstalla», che apre la richiesta di Android. */
@Composable
private fun UninstallCard(vm: KansoViewModel, app: AppEntry, onDismiss: () -> Unit) {
    ModalCard(onDismiss) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AppIcon(vm.appsRepo, app.pkg, 56.dp)
            Spacer(Modifier.height(12.dp))
            Text(app.label, style = MaterialTheme.typography.titleLarge, color = K.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(20.dp))
            PillButton("Disinstalla", Modifier.fillMaxWidth(), icon = Icons.Rounded.Delete) {
                onDismiss()
                // Android chiede conferma; tornati a Kanso l'elenco delle app si rilegge da solo.
                vm.start(Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.pkg)))
            }
            Spacer(Modifier.height(10.dp))
            PillButton("Annulla", Modifier.fillMaxWidth(), filled = false, onClick = onDismiss)
        }
    }
}

/** La squadra del cuore tra i risultati: stemma a colori e nome; un tocco apre la sua pagina. */
@Composable
private fun TeamRow(vm: KansoViewModel, modifier: Modifier, onClick: () -> Unit) {
    val id = vm.prefs.teamId
    val badge = vm.prefs.teamBadge.ifBlank {
        vm.matches.firstNotNullOfOrNull { m -> if (m.homeId == id) m.homeBadge else if (m.awayId == id) m.awayBadge else null }.orEmpty()
    }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).pressable(pressedScale = 0.98f, onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeamBadge(badge, 42.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(vm.prefs.teamName, style = MaterialTheme.typography.titleMedium, color = K.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Squadra del cuore", style = MaterialTheme.typography.labelMedium, color = K.Muted, maxLines = 1)
        }
    }
}

@Composable
private fun Hint(modifier: Modifier) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(700, 150, Motion.Calm)) }
    Column(modifier.padding(horizontal = 8.dp, vertical = 24.dp).graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 20f }) {
        Text("Cerca con intenzione.", style = MaterialTheme.typography.headlineMedium, color = K.Paper)
        Spacer(Modifier.height(10.dp))
        Text(
            "Un'app, il nome di una persona, un indirizzo come «via Roma 12, Milano» o qualsiasi domanda per il web. «Elenco App» e Invio mostrano tutte le app.",
            style = MaterialTheme.typography.bodyMedium, color = K.Muted,
        )
    }
}

@Composable
private fun AppRow(vm: KansoViewModel, app: AppEntry, modifier: Modifier, onLongClick: () -> Unit) {
    val from = rememberLaunchFrom()
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).pressable(onLongClick = onLongClick, pressedScale = 0.98f) { vm.open(app, from.options()) }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(vm.appsRepo, app.pkg, 42.dp, modifier = from.modifier)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, style = MaterialTheme.typography.titleMedium, color = K.Paper)
            Text(app.category.title, style = MaterialTheme.typography.labelMedium, color = K.Muted)
        }
    }
}

@Composable
private fun ContactRow(contact: Contact, modifier: Modifier, open: () -> Unit, dial: (String) -> Unit) {
    Column(modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth().clip(CircleShape).pressable(onClick = open).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(K.SurfaceHigh, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Person, null, Modifier.size(20.dp), tint = K.Paper)
            }
            Text(contact.name, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.titleMedium,
                color = K.Paper, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        contact.phones.forEach { phone ->
            Row(Modifier.fillMaxWidth().padding(start = 58.dp, end = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).pressable { dial(phone.number) }
                    .padding(horizontal = 8.dp, vertical = 5.dp)) {
                    Text(phone.label, style = MaterialTheme.typography.labelMedium, color = K.Muted)
                    Text(phone.number, style = MaterialTheme.typography.bodyMedium, color = K.Paper)
                }
                IconCircle(Icons.Rounded.Call, "Chiama ${contact.name}, ${phone.label}, ${phone.number}") {
                    dial(phone.number)
                }
            }
        }
    }
}

@Composable
private fun ResultRow(
    icon: ImageVector, title: String, subtitle: String, modifier: Modifier,
    accent: Boolean = false, onClick: () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).pressable(pressedScale = 0.98f, onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).skin(CircleShape, if (accent) K.Shu.copy(alpha = if (K.metro) 1f else if (K.skeuo) 0.5f else 0.18f) else K.SurfaceHigh, border = androidx.compose.ui.graphics.Color.Transparent, elevation = 3.dp),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(20.dp), tint = if (accent && !K.metro) K.Shu else K.Paper) }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = K.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = K.Muted, maxLines = 1)
        }
    }
}
