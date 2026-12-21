package app.kanso.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.kanso.KansoViewModel
import app.kanso.data.normalize

@Composable
internal fun HiddenApps(vm: KansoViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var onlyHidden by rememberSaveable { mutableStateOf(false) }
    val hidden = vm.prefs.hiddenApps
    val installed = vm.installedApps
    val count = installed.count { it.pkg in hidden }
    val list = remember(installed, hidden, query, onlyHidden) {
        val q = normalize(query.trim())
        installed.filter { (!onlyHidden || it.pkg in hidden) &&
            (normalize(it.label).contains(q) || it.pkg.contains(q, ignoreCase = true)) }
    }
    val state = rememberLazyGridState()
    LaunchedEffect(query, onlyHidden) { state.scrollToItem(0) }
    Column(Modifier.fillMaxSize().backdrop(cloth = true).statusBarsPadding().sideInsetsPadding()
        .navigationBarsPadding().imePadding().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("App nascoste", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, color = K.Paper)
            PillButton("Fine", filled = false) { vm.hiddenPickerOpen = false }
        }
        FieldBox(query, { query = it }, "Cerca tra le app installate")
        Spacer(Modifier.height(10.dp))
        Segmented(listOf("Tutte", "Nascoste ($count)"), if (onlyHidden) 1 else 0) { onlyHidden = it == 1 }
        LazyVerticalGrid(GridCells.Fixed(if (isLandscape()) 2 else 1), state = state,
            contentPadding = PaddingValues(bottom = 26.dp), modifier = Modifier.weight(1f)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Attiva l’interruttore per nascondere un’app dalla Home, dalla ricerca e dall’elenco. Disattivalo per mostrarla di nuovo.",
                    Modifier.padding(vertical = 14.dp), style = MaterialTheme.typography.bodyMedium, color = K.Muted)
            }
            if (list.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(if (onlyHidden && count == 0) "Nessuna app nascosta" else "Nessuna app trovata",
                    Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.titleMedium, color = K.Paper)
            }
            items(list, key = { it.pkg }) { app ->
                val on = app.pkg in hidden
                Row(Modifier.animateItem().fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .toggleable(on, role = Role.Switch) { vm.prefs.setHidden(app.pkg, it) }
                    .padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(vm.appsRepo, app.pkg, 40.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.titleMedium, color = K.Paper)
                        Text(if (on) "Nascosta" else "Visibile", style = MaterialTheme.typography.labelMedium, color = K.Muted)
                    }
                    Switch(on, onCheckedChange = null, colors = SwitchDefaults.colors(
                        checkedTrackColor = K.Shu, checkedThumbColor = K.Ink,
                        uncheckedTrackColor = K.SurfaceHigher, uncheckedThumbColor = K.Muted,
                        uncheckedBorderColor = K.Muted))
                }
            }
        }
    }
}
