package app.kanso.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kanso.KansoViewModel
import app.kanso.data.Builtin
import app.kanso.data.Memo
import app.kanso.data.calculate
import app.kanso.data.formatNumber
import java.text.DateFormat
import java.util.Date

/** Un'app di Kanso a tutto schermo sopra la Home, con lo sfondo e le icone dello stile in uso. */
@Composable
fun BuiltinApp(vm: KansoViewModel, app: Builtin) {
    when (app) {
        Builtin.NOTES -> NotesApp(vm)
        Builtin.CALCULATOR -> CalculatorApp(vm)
    }
}

/** Intestazione come quella degli slot: icona dello stile, titolo e un'azione a destra. */
@Composable
private fun AppHeader(app: Builtin, action: String, onAction: () -> Unit) {
    Row(Modifier.padding(start = 24.dp, end = 16.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        SlotIcon(app.slot, 36.dp)
        Spacer(Modifier.width(14.dp))
        Text(app.slot.title, style = MaterialTheme.typography.headlineMedium, color = K.Paper, modifier = Modifier.weight(1f))
        Text(action, style = MaterialTheme.typography.labelLarge, color = K.Paper,
            modifier = Modifier.clip(CircleShape).pressable(onClick = onAction).padding(12.dp))
    }
}

// --- Note ------------------------------------------------------------------------------------------

@Composable
private fun NotesApp(vm: KansoViewModel) {
    // L'id della nota aperta; un id nuovo è una nota non ancora salvata.
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    Column(Modifier.fillMaxSize().backdrop(cloth = true).statusBarsPadding().sideInsetsPadding()) {
        val id = open
        if (id != null) {
            NoteEditor(vm, id) { open = null }
            return@Column
        }
        AppHeader(Builtin.NOTES, "Chiudi") { vm.builtinOpen = null }
        val memos = vm.memos.memos
        if (memos.isEmpty()) {
            Text(
                "Nessuna nota. Scrivi la prima: resta solo su questo telefono.",
                style = MaterialTheme.typography.bodyLarge, color = K.Muted,
                modifier = Modifier.weight(1f).padding(horizontal = 24.dp, vertical = 24.dp),
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(memos, key = { it.id }) { memo -> MemoRow(memo) { open = memo.id } }
            }
        }
        PillButton(
            "Nuova nota",
            Modifier.align(Alignment.CenterHorizontally).navigationBarsPadding().padding(bottom = 24.dp, top = 8.dp),
        ) { open = System.currentTimeMillis() }
    }
}

@Composable
private fun MemoRow(memo: Memo, onClick: () -> Unit) {
    val lines = memo.text.trim().lines()
    Column(
        Modifier.fillMaxWidth().skin(RoundedCornerShape(if (K.metro) 0.dp else 22.dp), elevation = 3.dp)
            .pressable(pressedScale = 0.98f, onClick = onClick).padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(lines.first(), style = MaterialTheme.typography.titleMedium, color = K.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
        lines.drop(1).joinToString(" ").trim().takeIf { it.isNotEmpty() }?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = K.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(memo.time)),
            style = MaterialTheme.typography.labelSmall, color = K.Faint,
        )
    }
}

@Composable
private fun NoteEditor(vm: KansoViewModel, id: Long, close: () -> Unit) {
    var text by rememberSaveable(id) { mutableStateOf(vm.memos.memos.firstOrNull { it.id == id }?.text ?: "") }
    val latest by rememberUpdatedState(text)
    // Salvata uscendo dalla nota, in qualunque modo (Indietro, tasto Home, chiusura dell'app di Kanso).
    DisposableEffect(id) { onDispose { vm.memos.save(id, latest) } }
    BackHandler(onBack = close)
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.padding(start = 12.dp, end = 16.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Note", style = MaterialTheme.typography.labelLarge, color = K.Paper,
                modifier = Modifier.clip(CircleShape).pressable(onClick = close).padding(12.dp))
            Spacer(Modifier.weight(1f))
            Text("Elimina", style = MaterialTheme.typography.labelLarge, color = K.Shu,
                modifier = Modifier.clip(CircleShape).pressable { text = ""; vm.memos.delete(id); close() }.padding(12.dp))
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(16.dp).navigationBarsPadding()
                .skin(RoundedCornerShape(if (K.metro) 0.dp else 24.dp), K.SurfaceHigh, inset = true).padding(20.dp),
        ) {
            if (text.isEmpty()) Text("Scrivi qui…", style = MaterialTheme.typography.bodyLarge, color = K.Faint)
            BasicTextField(
                text, { text = it }, Modifier.fillMaxSize(),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = K.Paper),
                cursorBrush = SolidColor(K.Shu),
            )
        }
    }
}

// --- Calcolatrice ----------------------------------------------------------------------------------

private val Operators = "+−×÷"

/** I tasti, riga per riga; "0" occupa due posti. */
private val Keys = listOf(
    listOf("C", "⌫", "%", "÷"),
    listOf("7", "8", "9", "×"),
    listOf("4", "5", "6", "−"),
    listOf("1", "2", "3", "+"),
    listOf("0", ",", "="),
)

/** L'espressione dopo un tasto premuto; [done] dice se si è appena premuto "=". */
private fun press(expression: String, key: String, done: Boolean): String {
    val last = expression.lastOrNull()
    return when {
        key == "C" -> ""
        key == "⌫" -> if (done) "" else expression.dropLast(1)
        key == "=" -> calculate(expression)?.let { formatNumber(it).replace(',', '.') } ?: expression
        // Dopo "=" una cifra comincia un conto nuovo, un operatore continua col risultato.
        key[0].isDigit() -> (if (done) "" else expression) + key
        key == "," -> {
            val number = (if (done) "" else expression).takeLastWhile { it.isDigit() || it == '.' }
            if ('.' in number) expression else (if (done) "" else expression) + (if (number.isEmpty()) "0." else ".")
        }
        key == "%" -> if (last != null && (last.isDigit() || last == '%')) expression + "%" else expression
        // Il meno va bene anche all'inizio o dopo × e ÷ (numero negativo); gli altri operatori sostituiscono l'ultimo.
        key == "−" && (last == null || last == '×' || last == '÷') -> expression + key
        last == null -> expression
        last in Operators || last == '.' -> expression.trimEnd { it in Operators || it == '.' }.let { if (it.isEmpty()) it else it + key }
        else -> expression + key
    }
}

@Composable
private fun CalculatorApp(vm: KansoViewModel) {
    var expression by rememberSaveable { mutableStateOf("") }
    var done by rememberSaveable { mutableStateOf(false) }
    val preview = remember(expression) { if (expression.any { it in Operators || it == '%' }) calculate(expression)?.let(::formatNumber) else null }
    Column(Modifier.fillMaxSize().backdrop(cloth = true).statusBarsPadding().sideInsetsPadding().navigationBarsPadding()) {
        AppHeader(Builtin.CALCULATOR, "Chiudi") { vm.builtinOpen = null }
        // Il display: l'espressione grande, sotto il risultato mentre si scrive.
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 28.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.End,
        ) {
            Text(
                expression.ifEmpty { "0" }.replace('.', ','),
                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Light, fontSize = if (expression.length > 12) 36.sp else 52.sp),
                color = K.Paper, textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(preview?.let { "= $it" } ?: " ", style = MaterialTheme.typography.titleLarge, color = K.Muted, maxLines = 1)
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(if (K.metro) 6.dp else 12.dp)) {
            Keys.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(if (K.metro) 6.dp else 12.dp)) {
                    row.forEach { key ->
                        CalcKey(key, Modifier.weight(if (key == "0") 2f else 1f)) {
                            expression = press(expression, key, done)
                            done = key == "="
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalcKey(key: String, modifier: Modifier, onClick: () -> Unit) {
    val accent = key == "="
    val operator = key in Operators || key == "%"
    val shape = when {
        K.metro -> RoundedCornerShape(0.dp)
        K.nothing || K.skeuo -> CircleShape
        else -> RoundedCornerShape(30)
    }
    Box(
        modifier.height(68.dp)
            .then(
                when {
                    accent && K.skeuo -> Modifier.brass()
                    accent && K.dueffe -> Modifier.gold(shape)
                    accent -> Modifier.skin(shape, K.Shu, elevation = 3.dp)
                    operator || key == "C" || key == "⌫" -> Modifier.skin(shape, K.SurfaceHigh, elevation = 3.dp)
                    else -> Modifier.skin(shape, elevation = 3.dp)
                },
            )
            .pressable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            key, style = MaterialTheme.typography.headlineSmall,
            color = when {
                accent && K.dueffe -> DF.OnPrimary
                accent -> if (K.metro) K.Paper else K.Ink
                operator -> K.Shu
                else -> K.Paper
            },
        )
    }
}
