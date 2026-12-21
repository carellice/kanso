package app.kanso.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kanso.data.*

@Composable
internal fun CashScreen(close: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val prefs = remember { context.getSharedPreferences("kanso_calc", 0) }
    val local = remember { context.getSharedPreferences("local_cash", 0) }
    val counts = remember {
        mutableStateMapOf<Int, String>().apply {
            for (cut in euroCuts) put(cut, local.getString("$cut", "").orEmpty().takeIf(::validPieces).orEmpty())
        }
    }
    var hidden by remember {
        val saved = prefs.getString("hiddenEuroCuts", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }.toSet()
        mutableStateOf(if (saved.containsAll(euroCuts)) emptySet() else saved)
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    var reset by rememberSaveable { mutableStateOf(false) }
    val visible = euroCuts.filterNot { it in hidden }
    val total = cashTotal(counts, hidden)
    val scroll = rememberScrollState()
    LaunchedEffect(editing) { scroll.scrollTo(0) }
    BackHandler { if (editing) editing = false else close() }

    CalcSheet {
        Box(Modifier.fillMaxSize().statusBarsPadding().sideInsetsPadding().navigationBarsPadding().imePadding(),
            contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 610.dp).fillMaxSize().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (editing) "Tagli visibili" else "Totale cassa", color = K.Muted, fontSize = 14.sp)
                        Text(euroAmount(total), color = K.Paper, fontSize = if (total >= 100000000) 20.sp else 27.sp)
                    }
                    if (!editing) {
                        IconCircle(Icons.Rounded.RestartAlt, "Azzera conteggio") {
                            focus.clearFocus()
                            reset = true
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    IconCircle(if (editing) Icons.Rounded.Done else Icons.Rounded.Tune,
                        if (editing) "Fine" else "Scegli tagli", active = editing) {
                        focus.clearFocus()
                        editing = !editing
                    }
                    if (!editing) {
                        Spacer(Modifier.width(6.dp))
                        IconCircle(Icons.Rounded.Close, "Torna alla calcolatrice", onClick = close)
                    }
                }
                Column(Modifier.weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (editing) Text("I tagli nascosti non contano nel totale. Le quantità restano salvate su questo dispositivo.",
                        color = K.Muted, modifier = Modifier.padding(vertical = 10.dp))
                    else Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text("Taglio", color = K.Muted, modifier = Modifier.weight(1f))
                        Text("Pezzi", color = K.Muted, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        Text("Totale", color = K.Muted, modifier = Modifier.weight(1.45f), textAlign = TextAlign.End)
                    }
                    for (cut in if (editing) euroCuts else visible) key(cut) {
                        val label = cutLabel(cut)
                        val pieces = counts[cut].orEmpty()
                        val checked = cut !in hidden
                        val shape = RoundedCornerShape(if (K.metro) 0.dp else 16.dp)
                        Row(Modifier.fillMaxWidth().skin(shape, elevation = 2.dp)
                            .then(if (!editing) Modifier else Modifier.clickable(enabled = !checked || visible.size > 1) {
                                hidden = if (checked) hidden + cut else hidden - cut
                                prefs.edit().putString("hiddenEuroCuts", hidden.sorted().joinToString(",")).apply()
                            }).padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(label, color = if (checked) K.Paper else K.Muted,
                                modifier = Modifier.weight(1f), fontSize = 16.sp)
                            if (editing) {
                                Checkbox(checked, null, Modifier.size(44.dp),
                                    colors = CheckboxDefaults.colors(checkedColor = K.Shu, uncheckedColor = K.Muted))
                            } else {
                                val last = cut == visible.last()
                                BasicTextField(pieces, { value ->
                                    if (validPieces(value)) {
                                        counts[cut] = value
                                        local.edit().putString("$cut", value).apply()
                                    }
                                }, modifier = Modifier.weight(1f).semantics { contentDescription = "Pezzi da $label" },
                                    singleLine = true, cursorBrush = SolidColor(K.Shu),
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = K.Paper, textAlign = TextAlign.Center),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number,
                                        imeAction = if (last) ImeAction.Done else ImeAction.Next),
                                    keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) },
                                        onDone = { focus.clearFocus() }),
                                    decorationBox = { inner ->
                                        Box(Modifier.fillMaxWidth().heightIn(min = 46.dp).background(K.Line, RoundedCornerShape(10.dp)),
                                            contentAlignment = Alignment.Center) {
                                            if (pieces.isBlank()) Text("0", color = K.Muted)
                                            inner()
                                        }
                                    })
                                val sum = subtotal(cut, pieces)
                                Text(euroAmount(sum), color = if (sum == 0L) K.Muted else K.Paper,
                                    modifier = Modifier.weight(1.45f), textAlign = TextAlign.End,
                                    fontSize = if (sum >= 10000000) 13.sp else 16.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
        if (reset) AlertDialog(onDismissRequest = { reset = false },
            title = { Text("Azzerare la cassa?") },
            text = { Text("Verranno cancellate tutte le quantità, anche quelle dei tagli nascosti.") },
            confirmButton = { TextButton({
                counts.clear()
                local.edit().clear().apply()
                reset = false
            }) { Text("Azzera") } },
            dismissButton = { TextButton({ reset = false }) { Text("Annulla") } })
    }
}
