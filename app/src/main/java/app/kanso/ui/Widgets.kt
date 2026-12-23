package app.kanso.ui

import android.appwidget.AppWidgetProviderInfo
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.kanso.KansoViewModel
import app.kanso.MainActivity
import app.kanso.data.KansoWidget
import app.kanso.data.Widgets
import app.kanso.data.widgetRows

/**
 * La pagina dei widget: quelli di Kanso e quelli di Android, nell'ordine scelto. In modifica ogni widget è coperto
 * da un velo: un tocco apre le sue opzioni (posizione, larghezza, scorrimento, togli), la barra in basso ne cambia l'altezza.
 */
@Composable
fun WidgetBoard(vm: KansoViewModel, editing: Boolean, setEditing: (Boolean) -> Unit) {
    val activity = LocalActivity.current as? MainActivity
    var picking by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf<Int?>(null) }
    val ids = vm.prefs.widgets
    val half = vm.prefs.halfWidgets

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (ids.isEmpty()) KCard {
            Column {
                Text("La tua pagina, a modo tuo", style = MaterialTheme.typography.titleLarge, color = K.Paper)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Tocca «Aggiungi widget» per mettere qui i widget di D Launcher (tempo schermo, app più usate, riassunto delle notifiche) " +
                        "e quelli delle tue app: poi li sposti, li affianchi e ne cambi l'altezza. Finché è vuota, questa pagina resta nascosta.",
                    style = MaterialTheme.typography.bodyMedium, color = K.Muted,
                )
            }
        }
        widgetRows(ids, half).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { id ->
                    key(id) { Box(Modifier.weight(1f)) { WidgetTile(vm, id, editing, compact = id in half) { options = id } } }
                }
                // Una metà rimasta sola resta metà: si vede che può affiancarsi a quella dopo.
                if (row.size == 1 && row[0] in half) Spacer(Modifier.weight(1f))
            }
        }
        if (editing && ids.isNotEmpty()) Text(
            "Tocca un widget per spostarlo, affiancarlo o toglierlo; trascina la barra in basso per cambiarne l'altezza.",
            style = MaterialTheme.typography.labelMedium, color = K.Faint,
        )
        // Aggiungi compare solo con la matita: fuori dalla modifica la pagina resta pulita.
        if (editing) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Aggiungi widget", filled = true, icon = Icons.Rounded.Add) { picking = true }
            PillButton("Fine", filled = false) { setEditing(false) }
        }
    }

    if (picking) WidgetPicker(
        vm, onDismiss = { picking = false },
        onPickKanso = { w -> picking = false; vm.prefs.saveWidgets(vm.prefs.widgets + w.id) },
    ) { info ->
        picking = false
        activity?.addWidget(info)
    }
    options?.let { id -> WidgetOptions(vm, id) { options = null } }
}

@Composable
private fun WidgetTile(vm: KansoViewModel, id: Int, editing: Boolean, compact: Boolean, onOptions: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val builtin = KansoWidget.of(id)
    val info = remember(id) { if (builtin == null) Widgets.manager(context).getAppWidgetInfo(id) else null }
    // App disinstallata: il widget non c'è più, si vede solo in modifica per poterlo togliere.
    if (builtin == null && info == null && !editing) return
    val fixed = id in vm.prefs.fixedWidgets
    val minDp = info?.let { with(density) { maxOf(it.minResizeHeight.toDp(), 48.dp).value } } ?: 48f
    var height by remember(id) { mutableFloatStateOf(vm.prefs.widgetHeights[id]?.toFloat() ?: info?.let { with(density) { maxOf(it.minHeight.toDp(), 72.dp).value } } ?: 72f) }
    // Stesso raggio delle card di Kanso (KCard), così i widget delle app hanno gli stessi angoli.
    val radius = when { K.metro -> 0.dp; K.nothing -> 16.dp; K.dueffe -> 26.dp; else -> 28.dp }
    val shape = RoundedCornerShape(radius)
    val radiusPx = with(density) { radius.toPx() }
    Box {
        when {
            builtin != null -> KansoWidgetContent(vm, builtin, compact)
            info != null -> AndroidView(
                factory = { ctx -> Widgets.host(ctx).createView(ctx, id, info) },
                update = {
                    (it as? Widgets.HostView)?.scrollable = !fixed
                    // Il widget ha un suo layer hardware: il clip di Compose non lo arrotonda, serve quello della View.
                    it.outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                    }
                    it.clipToOutline = true
                    // Android aggiunge un margine ai widget delle app vecchie: il loro fondo squadrato resterebbe dentro gli angoli.
                    it.setPadding(0, 0, 0, 0)
                },
                // Sotto il widget la stessa superficie delle card di Kanso: i widget trasparenti o rientrati
                // altrimenti non mostrano nessun angolo, e quello che si vede resta squadrato.
                modifier = Modifier.fillMaxWidth().height(height.dp).skin(shape, color = if (K.dueffe) K.SurfaceHigh else K.Surface).clip(shape),
            )
            else -> KCard { Text("Widget non disponibile: l'app è stata disinstallata.", style = MaterialTheme.typography.bodyMedium, color = K.Muted) }
        }
        if (editing) {
            // Il velo prende i tocchi: in modifica il widget non si apre per sbaglio.
            Box(
                Modifier.matchParentSize().clip(shape).background(K.Ink.copy(alpha = 0.45f)).border(1.5.dp, K.Shu, shape)
                    .pressable(pressedScale = 0.98f, onClick = onOptions),
                contentAlignment = Alignment.Center,
            ) { IconCircle(Icons.Rounded.Tune, "Opzioni del widget", onClick = onOptions) }
            // Maniglia in basso: si trascina su e giù per cambiare l'altezza.
            if (info != null) Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(36.dp)
                    .draggable(
                        rememberDraggableState { delta -> height = (height + delta / density.density).coerceIn(minDp, 640f) },
                        Orientation.Vertical,
                        onDragStopped = { vm.prefs.saveWidgetHeight(id, height.toInt()) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.width(48.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(K.Paper))
            }
        }
    }
}

/** Le opzioni di un widget: resta aperta mentre lo si sposta, così si vedono i cambi. */
@Composable
private fun WidgetOptions(vm: KansoViewModel, id: Int, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val ids = vm.prefs.widgets
    val index = ids.indexOf(id)
    if (index < 0) { androidx.compose.runtime.LaunchedEffect(Unit) { onDismiss() }; return }
    val builtin = KansoWidget.of(id)
    val info = remember(id) { if (builtin == null) Widgets.manager(context).getAppWidgetInfo(id) else null }
    val title = builtin?.title ?: info?.loadLabel(context.packageManager) ?: "Widget"
    fun move(to: Int) = vm.prefs.saveWidgets(ids.toMutableList().apply { add(to, removeAt(index)) })
    ModalCard(onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Eyebrow(title)
            Text("Larghezza", style = MaterialTheme.typography.titleMedium, color = K.Paper)
            Segmented(listOf("Intera", "Metà"), if (id in vm.prefs.halfWidgets) 1 else 0) { vm.prefs.saveWidgetHalf(id, it == 1) }
            Text("Due widget a metà, uno dopo l'altro, stanno affiancati.", style = MaterialTheme.typography.labelMedium, color = K.Faint)
            if (info != null) {
                Text("Scorrimento", style = MaterialTheme.typography.titleMedium, color = K.Paper)
                Segmented(listOf("Scorre", "Fisso"), if (id in vm.prefs.fixedWidgets) 1 else 0) { vm.prefs.saveWidgetFixed(id, it == 1) }
                Text("Fisso: trascinando si muove la pagina, non il contenuto del widget.", style = MaterialTheme.typography.labelMedium, color = K.Faint)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Prima", filled = false, enabled = index > 0, icon = Icons.Rounded.KeyboardArrowUp) { if (index > 0) move(index - 1) }
                PillButton("Dopo", filled = false, enabled = index < ids.lastIndex, icon = Icons.Rounded.KeyboardArrowDown) { if (index < ids.lastIndex) move(index + 1) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Togli", filled = false, icon = Icons.Rounded.Close) {
                    if (builtin == null) Widgets.host(context).deleteAppWidgetId(id)
                    vm.prefs.saveWidgets(vm.prefs.widgets - id)
                    onDismiss()
                }
                PillButton("Fatto", onClick = onDismiss)
            }
        }
    }
}

/** Elenco dei widget installati, raggruppati per app. */
@Composable
private fun WidgetPicker(vm: KansoViewModel, onDismiss: () -> Unit, onPickKanso: (KansoWidget) -> Unit, onPick: (AppWidgetProviderInfo) -> Unit) {
    val context = LocalContext.current
    // App (nome) -> widget (info, nome), in ordine alfabetico.
    val groups = remember {
        val pm = context.packageManager
        Widgets.manager(context).installedProviders
            .groupBy { it.provider.packageName }
            .map { (pkg, list) -> Triple(pkg, vm.byPkg[pkg]?.label ?: pkg, list.map { it to it.loadLabel(pm) }.sortedBy { it.second.lowercase() }) }
            .sortedBy { it.second.lowercase() }
    }
    var query by remember { mutableStateOf("") }
    val q = query.trim().lowercase()
    // Cerca per nome dell'app; se il testo è nel nome del widget, mostra solo quei widget.
    val shown = groups.mapNotNull { (pkg, app, widgets) ->
        when {
            q.isEmpty() || q in app.lowercase() -> Triple(pkg, app, widgets)
            else -> widgets.filter { q in it.second.lowercase() }.takeIf { it.isNotEmpty() }?.let { Triple(pkg, app, it) }
        }
    }
    ModalCard(onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow("Aggiungi widget")
            Spacer(Modifier.height(8.dp))
            if (groups.isNotEmpty()) FieldBox(query, { query = it }, "Cerca un'app")
            // Prima i widget di Kanso non ancora in pagina.
            val kanso = KansoWidget.entries.filter { it.id !in vm.prefs.widgets && (q.isEmpty() || q in it.title.lowercase() || q in "kanso") }
            if (kanso.isNotEmpty()) {
                Text("D Launcher", style = MaterialTheme.typography.labelMedium, color = K.Muted, modifier = Modifier.padding(top = 14.dp, bottom = 2.dp))
                kanso.forEach { w ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pressable(pressedScale = 0.98f) { onPickKanso(w) }.padding(start = 40.dp, top = 8.dp, bottom = 8.dp)) {
                        Text(w.title, style = MaterialTheme.typography.titleMedium, color = K.Paper, maxLines = 1)
                        Text(w.hint, style = MaterialTheme.typography.labelMedium, color = K.Muted)
                    }
                }
            }
            if (shown.isEmpty() && kanso.isEmpty()) Text(
                if (groups.isEmpty()) "Nessun widget disponibile" else "Nessun risultato",
                style = MaterialTheme.typography.bodyMedium, color = K.Muted,
            )
            shown.forEach { (pkg, app, widgets) ->
                Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(vm.appsRepo, pkg, 28.dp, monochrome = vm.prefs.monochrome)
                    Spacer(Modifier.width(12.dp))
                    Text(app, style = MaterialTheme.typography.labelMedium, color = K.Muted, maxLines = 1)
                }
                widgets.forEach { (info, label) ->
                    Text(
                        label, style = MaterialTheme.typography.titleMedium, color = K.Paper, maxLines = 1,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pressable(pressedScale = 0.98f) { onPick(info) }
                            .padding(start = 40.dp, top = 8.dp, bottom = 8.dp),
                    )
                }
            }
        }
    }
}
