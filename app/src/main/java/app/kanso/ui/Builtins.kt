package app.kanso.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.LaunchedEffect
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
import app.kanso.data.CalcEntry
import app.kanso.data.CalcGuide
import app.kanso.data.displayExpression
import app.kanso.data.pressKey
import app.kanso.data.spokenToExpression
import app.kanso.data.Memo
import app.kanso.data.calculate
import app.kanso.data.formatNumber
import app.kanso.data.groupThousands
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
    Column(Modifier.fillMaxSize().blockTouches().backdrop(cloth = true).statusBarsPadding().sideInsetsPadding()) {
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

/** I tasti di sempre, riga per riga. */
private val MainKeys = listOf(
    listOf("AC", "()", "%", "÷"),
    listOf("7", "8", "9", "×"),
    listOf("4", "5", "6", "−"),
    listOf("1", "2", "3", "+"),
    listOf("0", ",", "⌫", "="),
)

/** I tasti scientifici, come (etichetta, tasto): con Inv attivo alcuni diventano il loro inverso. */
private fun scientificKeys(inv: Boolean, degrees: Boolean) = listOf(
    listOf(if (inv) "x²" to "x²" else "√" to "√", "π" to "π", "^" to "^", "!" to "!"),
    listOf(
        (if (degrees) "Deg" else "Rad") to "mode",
        if (inv) "sin⁻¹" to "asin" else "sin" to "sin",
        if (inv) "cos⁻¹" to "acos" else "cos" to "cos",
        if (inv) "tan⁻¹" to "atan" else "tan" to "tan",
    ),
    listOf("Inv" to "inv", "e" to "e", if (inv) "eˣ" to "eˣ" else "ln" to "ln", if (inv) "10ˣ" to "10ˣ" else "log" to "log"),
)

internal enum class KeyKind { DIGIT, OPERATOR, ACCENT, CLEAR, FUNCTION, ON }

@Composable
private fun CalculatorApp(vm: KansoViewModel) {
    // Il conto riparte da dove era rimasto, anche dopo aver chiuso la calcolatrice o Kanso.
    var expression by rememberSaveable { mutableStateOf(vm.calcHistory.expression) }
    var done by rememberSaveable { mutableStateOf(vm.calcHistory.done) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var inv by rememberSaveable { mutableStateOf(false) }
    var degrees by rememberSaveable { mutableStateOf(vm.calcHistory.degrees) }
    var history by rememberSaveable { mutableStateOf(false) }
    var guide by rememberSaveable { mutableStateOf(false) }
    var cash by rememberSaveable { mutableStateOf(false) }
    var tables by rememberSaveable { mutableStateOf(false) }
    var formulas by rememberSaveable { mutableStateOf(false) }
    // La voce della guida tenuta a vista sopra il display, per titolo.
    var pinned by rememberSaveable { mutableStateOf<String?>(null) }
    val pinnedTopic = remember(pinned) { pinned?.let { t -> CalcGuide.flatMap { it.topics }.firstOrNull { it.title == t } } }
    LaunchedEffect(expression, done, degrees) { vm.calcHistory.saveCurrent(expression, done, degrees) }
    val preview = remember(expression, degrees) {
        if (expression.any { !it.isDigit() && it != '.' } && expression != "−") calculate(expression, degrees)?.let { groupThousands(formatNumber(it)) } else null
    }

    val context = LocalContext.current
    // Il calcolo dettato: il riconoscimento vocale di Android, in italiano; si tiene la prima trascrizione che torna un numero.
    val listen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty().mapNotNull(::spokenToExpression)
        val spoken = heard.firstOrNull { calculate(it, degrees) != null } ?: heard.firstOrNull()
        if (spoken != null) { expression = spoken; done = false; history = false }
        else if (result.resultCode == Activity.RESULT_OK) Toast.makeText(context, "Non ho capito il calcolo, riprova", Toast.LENGTH_SHORT).show()
    }

    fun press(key: String) {
        when (key) {
            "inv" -> { inv = !inv; return }
            "mode" -> { degrees = !degrees; return }
            "=" -> calculate(expression, degrees)?.let { result ->
                if (preview != null) vm.calcHistory.add(CalcEntry(displayExpression(expression), formatNumber(result)))
            }
        }
        expression = pressKey(expression, key, done, degrees)
        done = key == "="
        // Come nelle calcolatrici scientifiche: Inv vale per un solo tasto.
        if (inv && key != "x²" && key != "^") inv = false
    }

    // Il fondo ferma i tocchi: negli spazi vuoti non si apre ciò che sta sotto nella Home.
    CalcSheet {
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().sideInsetsPadding().navigationBarsPadding()) {
        val gap = if (K.metro) 6.dp else 10.dp
        val pinnedOn = pinnedTopic != null
        // In orizzontale display e tasti scientifici a sinistra, tasti di sempre a destra, alti quanto lo schermo permette.
        val landscape = maxWidth > maxHeight
        // Con una voce fissata la sua parte scorrevole si accorcia se servono anche i tasti scientifici,
        // e i tasti si abbassano quanto basta perché display e ultima riga restino sempre sullo schermo.
        val cardBody = if (landscape) 56.dp else if (expanded) 72.dp else 120.dp
        val sciHeight = if (pinnedOn || landscape) 44.dp else 54.dp
        val normalHeight = if (expanded) 66.dp else 84.dp
        val fitHeight = (maxHeight - 60.dp - (cardBody + 76.dp) - 88.dp - 52.dp - 16.dp - gap * (MainKeys.size - 1) -
            (if (expanded) (sciHeight + gap) * 3 else 0.dp)) / MainKeys.size
        val sideHeight = (maxHeight - 60.dp - 28.dp - gap * (MainKeys.size - 1)) / MainKeys.size
        val keyHeight by animateDpAsState(
            when {
                landscape -> sideHeight.coerceIn(36.dp, 84.dp)
                pinnedOn -> fitHeight.coerceIn(44.dp, normalHeight)
                else -> normalHeight
            },
            Motion.soft(), label = "keyHeight",
        )
        val header = @Composable {
            val button = Modifier.size(((maxWidth - 48.dp) / 7).coerceIn(28.dp, 44.dp))
            Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                // A sinistra gli aiuti (guida, tabelline, formule pronte), a destra microfono, cronologia e chiusura.
                IconCircle(Icons.Rounded.AccountBalanceWallet, "Conta contanti", modifier = button) { cash = true }
                IconCircle(Icons.AutoMirrored.Rounded.MenuBook, "Guida", modifier = button) { guide = true }
                IconCircle(Icons.Rounded.GridOn, "Tabelline", modifier = button) { tables = true }
                IconCircle(Icons.Rounded.Functions, "Formule", modifier = button) { formulas = true }
                Spacer(Modifier.weight(1f))
                IconCircle(Icons.Rounded.Mic, "Detta un calcolo", modifier = button) {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT")
                        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Detta il calcolo, per esempio: 12 per 3 più 5")
                    runCatching { listen.launch(intent) }.onFailure {
                        Toast.makeText(context, "Riconoscimento vocale non disponibile su questo telefono", Toast.LENGTH_SHORT).show()
                    }
                }
                IconCircle(Icons.Rounded.History, "Cronologia", modifier = button, active = history) { history = !history }
                IconCircle(Icons.Rounded.Close, "Chiudi", modifier = button) { vm.builtinOpen = null }
            }
        }
        val pinnedCard = @Composable {
            AnimatedVisibility(pinnedTopic != null, enter = expandVertically(Motion.soft()) + fadeIn(), exit = shrinkVertically(Motion.soft()) + fadeOut()) {
                // Tiene l'ultima voce durante l'animazione d'uscita.
                var shown by remember { mutableStateOf(pinnedTopic) }
                pinnedTopic?.let { shown = it }
                shown?.let { PinnedTopicCard(it, cardBody, { guide = true }, { pinned = null }, Modifier.padding(horizontal = 16.dp).padding(top = 12.dp)) }
            }
        }
        val display = @Composable { modifier: Modifier ->
            Box(modifier) {
                AnimatedContent(history, Modifier.fillMaxSize(), label = "display", transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }) { showHistory ->
                    if (showHistory) CalcHistoryList(vm) { entry ->
                        expression = entry.result.replace(',', '.'); done = true; history = false
                    } else CalcDisplay(expression, preview, expanded || pinnedOn || landscape)
                }
            }
        }
        val scientific = @Composable {
            AnimatedVisibility(expanded, enter = expandVertically(Motion.soft()) + fadeIn(), exit = shrinkVertically(Motion.soft()) + fadeOut()) {
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    scientificKeys(inv, degrees).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            row.forEach { (label, key) ->
                                val on = key == "inv" && inv
                                CalcKey(label, if (on) KeyKind.ON else KeyKind.FUNCTION, sciHeight, Modifier.weight(1f)) { press(key) }
                            }
                        }
                    }
                }
            }
        }
        val main = @Composable {
            MainKeys.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { key ->
                        val kind = when (key) {
                            "=" -> KeyKind.ACCENT
                            "AC" -> KeyKind.CLEAR
                            "÷", "×", "−", "+", "%", "()" -> KeyKind.OPERATOR
                            else -> KeyKind.DIGIT
                        }
                        CalcKey(key, kind, keyHeight, Modifier.weight(1f)) { press(key) }
                    }
                }
            }
        }
        BackHandler(history) { history = false }
        Column(Modifier.fillMaxSize()) {
            header()
            if (landscape) Row(Modifier.weight(1f)) {
                Column(Modifier.weight(1f)) {
                    pinnedCard()
                    display(Modifier.weight(1f).fillMaxWidth())
                    ExpandHandle(expanded, degrees) { expanded = it }
                    Column(Modifier.padding(start = 16.dp, bottom = 12.dp)) { scientific() }
                }
                Column(Modifier.weight(1.2f).padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(gap, Alignment.Bottom)) { main() }
            } else {
                pinnedCard()
                display(Modifier.weight(1f).fillMaxWidth())
                ExpandHandle(expanded, degrees) { expanded = it }
                Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
                    scientific()
                    main()
                }
            }
        }
        }
        AnimatedVisibility(cash, enter = fadeIn(tween(240)), exit = fadeOut(tween(200))) {
            CashScreen { cash = false }
        }
        AnimatedVisibility(tables, enter = fadeIn(tween(240)), exit = fadeOut(tween(200))) {
            TimesTablesScreen { tables = false }
        }
        AnimatedVisibility(formulas, enter = fadeIn(tween(240)), exit = fadeOut(tween(200))) {
            CalcFormulasScreen({ formulas = false }) { formula ->
                expression = formula; done = false; history = false; formulas = false
            }
        }
        AnimatedVisibility(guide, enter = fadeIn(tween(240)), exit = fadeOut(tween(200))) {
            CalcGuideScreen({ guide = false }, { pinned = it.title; guide = false }) { example ->
                expression = example; done = false; history = false; guide = false
            }
        }
    }
}

/**
 * Fondo delle schermate della calcolatrice (calcolatrice, guida, tabelline, formule): lo stesso sfondo,
 * con le nebulose e il pulviscolo della Home nello stile Dueffe. Ferma i tocchi a ciò che sta sotto.
 */
@Composable
internal fun CalcSheet(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().blockTouches().backdrop(cloth = true)) {
        if (K.dueffe) Aurora()
        content()
    }
}

/**
 * Il display: l'espressione grande, che rimpicciolisce quando si allunga, e sotto il risultato mentre si scrive.
 * [compact] quando lo spazio è poco (tasti scientifici aperti o voce della guida fissata).
 */
@Composable
private fun CalcDisplay(expression: String, preview: String?, compact: Boolean) {
    val text = displayExpression(expression).ifEmpty { "0" }
    val size = when {
        text.length > 18 -> 30.sp
        text.length > 11 || compact -> 40.sp
        else -> 56.sp
    }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.End,
    ) {
        Text(
            text, style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Light, fontSize = size, lineHeight = size * 1.15f),
            color = K.Paper, textAlign = TextAlign.End, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        Text(preview?.let { "= $it" } ?: " ", style = MaterialTheme.typography.titleLarge, color = K.Muted, maxLines = 1)
    }
}

/** La cronologia al posto del display: il conto più recente in basso, vicino ai tasti. Un tocco riprende il risultato. */
@Composable
private fun CalcHistoryList(vm: KansoViewModel, onPick: (CalcEntry) -> Unit) {
    val entries = vm.calcHistory.entries
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Eyebrow("Cronologia", Modifier.weight(1f))
            if (entries.isNotEmpty()) Text("Cancella", style = MaterialTheme.typography.labelLarge, color = K.Alert,
                modifier = Modifier.clip(CircleShape).pressable { vm.calcHistory.clear() }.padding(10.dp))
        }
        if (entries.isEmpty()) Text(
            "Nessun conto ancora. Quelli che chiudi con = compaiono qui.",
            style = MaterialTheme.typography.bodyLarge, color = K.Muted, modifier = Modifier.padding(12.dp),
        ) else LazyColumn(Modifier.weight(1f), reverseLayout = true, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)) {
            items(entries) { entry ->
                Column(
                    Modifier.fillMaxWidth().skin(RoundedCornerShape(if (K.metro) 0.dp else 20.dp), elevation = 2.dp)
                        .pressable(pressedScale = 0.98f) { onPick(entry) }.padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(groupThousands(entry.expression), style = MaterialTheme.typography.bodyMedium, color = K.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("= ${groupThousands(entry.result)}", style = MaterialTheme.typography.titleLarge, color = K.Paper, maxLines = 1)
                }
            }
        }
    }
}

/**
 * La maniglia tra display e tasti: un tocco, o un trascinamento verso l'alto, apre i tasti scientifici.
 * A destra l'unità degli angoli in uso.
 */
@Composable
private fun ExpandHandle(expanded: Boolean, degrees: Boolean, onChange: (Boolean) -> Unit) {
    val turn by animateFloatAsState(if (expanded) 180f else 0f, Motion.soft(), label = "chevron")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)
            .pointerInput(expanded) {
                var drag = 0f
                detectVerticalDragGestures(onDragStart = { drag = 0f }, onDragEnd = {
                    if (drag < -40f && !expanded) onChange(true)
                    if (drag > 40f && expanded) onChange(false)
                }) { _, dy -> drag += dy }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.clip(CircleShape).skin(CircleShape, K.SurfaceHigh, elevation = 2.dp).pressable { onChange(!expanded) }
                .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.KeyboardArrowUp, null, Modifier.size(20.dp).rotate(turn), tint = K.Shu)
            Spacer(Modifier.width(6.dp))
            Text(if (expanded) "Meno funzioni" else "Funzioni", style = MaterialTheme.typography.labelLarge, color = K.Paper)
        }
        Spacer(Modifier.weight(1f))
        Text(if (degrees) "DEG" else "RAD", style = MaterialTheme.typography.labelSmall, color = K.Muted)
    }
}

@Composable
internal fun CalcKey(label: String, kind: KeyKind, height: Dp, modifier: Modifier, onClick: () -> Unit) {
    val shape = when {
        K.metro -> RoundedCornerShape(0.dp)
        K.nothing || K.skeuo || kind == KeyKind.FUNCTION || kind == KeyKind.ON -> CircleShape
        else -> RoundedCornerShape(30)
    }
    val accent = kind == KeyKind.ACCENT || kind == KeyKind.ON
    Box(
        modifier.height(height)
            .then(
                when {
                    accent && K.skeuo -> Modifier.brass(shape)
                    accent && K.dueffe -> Modifier.gold(shape)
                    accent -> Modifier.skin(shape, K.Shu, elevation = 3.dp)
                    kind == KeyKind.DIGIT -> Modifier.skin(shape, elevation = 3.dp)
                    else -> Modifier.skin(shape, K.SurfaceHigh, elevation = 3.dp)
                },
            )
            .pressable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (label == "⌫") Icon(Icons.AutoMirrored.Rounded.Backspace, "Cancella", Modifier.size(30.dp), tint = K.Paper)
        else Text(
            if (label == "()") "( )" else label,
            style = if (kind == KeyKind.FUNCTION || kind == KeyKind.ON) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
            color = when {
                accent && K.dueffe -> DF.OnPrimary
                accent -> if (K.metro) K.Paper else K.Ink
                kind == KeyKind.OPERATOR || kind == KeyKind.CLEAR -> K.Shu
                else -> K.Paper
            },
        )
    }
}
