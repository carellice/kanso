package app.kanso.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.kanso.data.TimesQuestion
import app.kanso.data.TimesTables
import app.kanso.data.nextQuestion
import app.kanso.data.spokenNumber
import kotlinx.coroutines.delay

/**
 * Le tabelline, dall'icona accanto a quella della calcolatrice: dall'1 al 10 da guardare,
 * oppure il gioco che le allena, rispondendo coi tasti o al microfono.
 */
@Composable
fun TimesTablesScreen(onClose: () -> Unit) {
    var game by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().backdrop(cloth = true).statusBarsPadding().sideInsetsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(start = 24.dp, end = 16.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow("Calcolatrice")
                Text("Tabelline", style = MaterialTheme.typography.headlineMedium, color = K.Paper)
            }
            IconCircle(Icons.Rounded.Close, "Chiudi le tabelline", onClick = onClose)
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Tabelline", Modifier.weight(1f), filled = !game, icon = Icons.Rounded.GridOn) { game = false }
            PillButton("Gioco", Modifier.weight(1f), filled = game, icon = Icons.Rounded.SportsEsports) { game = true }
        }
        AnimatedContent(game, Modifier.weight(1f), transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) }, label = "tables") {
            if (it) TimesGame() else TimesList()
        }
    }
}

private val cardShape @Composable get() = RoundedCornerShape(if (K.metro) 0.dp else 22.dp)

/** I numeri da 1 a 10 in due righe da cinque: [on] dice quali sono scelti. */
@Composable
private fun NumberPicker(on: (Int) -> Boolean, onPick: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TimesTables.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { n ->
                    val selected = on(n)
                    Box(
                        Modifier.weight(1f).height(44.dp).then(
                            when {
                                selected && K.skeuo -> Modifier.brass(CircleShape)
                                selected && K.dueffe -> Modifier.gold(CircleShape)
                                selected -> Modifier.skin(CircleShape, K.Shu, elevation = 3.dp)
                                else -> Modifier.skin(CircleShape, elevation = 3.dp)
                            },
                        ).pressable { onPick(n) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "$n", style = MaterialTheme.typography.titleMedium,
                            color = when {
                                selected && K.dueffe -> DF.OnPrimary
                                selected -> if (K.metro) K.Paper else K.Ink
                                else -> K.Paper
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Una tabellina alla volta, scelta in alto: le dieci moltiplicazioni col risultato. */
@Composable
private fun TimesList() {
    var table by rememberSaveable { mutableIntStateOf(1) }
    Column(Modifier.fillMaxSize()) {
        NumberPicker({ it == table }) { table = it }
        Column(
            Modifier.padding(16.dp).fillMaxWidth().skin(cardShape, elevation = 3.dp).verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 14.dp),
        ) {
            Eyebrow("Tabellina del $table")
            Spacer(Modifier.height(6.dp))
            TimesTables.forEach { i ->
                Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("$table × $i", style = MaterialTheme.typography.titleLarge, color = K.Paper, modifier = Modifier.weight(1f))
                    Text("${table * i}", style = MaterialTheme.typography.titleLarge, color = K.Shu)
                }
            }
        }
    }
}

private val GameKeys = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "="))

/**
 * Il gioco: una moltiplicazione alla volta dalle tabelline scelte. Si risponde coi tasti e "=", oppure al microfono.
 * Giusta o sbagliata, dopo un attimo arriva la prossima; in alto le risposte giuste e quante di fila.
 */
@Composable
private fun TimesGame() {
    var picked by rememberSaveable { mutableStateOf(TimesTables.toList()) }
    var a by rememberSaveable { mutableIntStateOf(0) }
    var b by rememberSaveable { mutableIntStateOf(0) }
    var answer by rememberSaveable { mutableStateOf("") }
    // null mentre si risponde, poi se la risposta era giusta, finché non arriva la prossima domanda.
    var right by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var correct by rememberSaveable { mutableIntStateOf(0) }
    var total by rememberSaveable { mutableIntStateOf(0) }
    var streak by rememberSaveable { mutableIntStateOf(0) }

    fun next() {
        val q = nextQuestion(picked.toSet(), TimesQuestion(a, b).takeIf { a > 0 })
        a = q.a; b = q.b; answer = ""; right = null
    }
    LaunchedEffect(Unit) { if (a == 0) next() }
    LaunchedEffect(right) {
        right?.let { delay(if (it) 900 else 2000); next() }
    }
    fun check(value: Int) {
        if (right != null || a == 0) return
        answer = "$value"
        val ok = value == a * b
        total++
        if (ok) { correct++; streak++ } else streak = 0
        right = ok
    }
    fun press(key: String) {
        if (right != null) return
        when (key) {
            "⌫" -> answer = answer.dropLast(1)
            "=" -> answer.toIntOrNull()?.let(::check)
            else -> if (answer.length < 3) answer += key
        }
    }

    val context = LocalContext.current
    val listen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
        val value = heard.firstNotNullOfOrNull(::spokenNumber)
        if (value != null) check(value)
        else if (result.resultCode == Activity.RESULT_OK) Toast.makeText(context, "Non ho capito il numero, riprova", Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize()) {
        NumberPicker({ it in picked }) { n ->
            // Almeno una tabellina resta sempre scelta.
            picked = if (n in picked) (picked - n).ifEmpty { picked } else (picked + n).sorted()
            if (a !in picked) next()
        }
        Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp)) {
            Text("Giuste $correct su $total", style = MaterialTheme.typography.labelLarge, color = K.Muted, modifier = Modifier.weight(1f))
            Text("Di fila $streak", style = MaterialTheme.typography.labelLarge, color = if (streak >= 3) K.Shu else K.Muted)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(16.dp).skin(cardShape, elevation = 3.dp).padding(16.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "$a × $b", style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Light),
                color = K.Paper, maxLines = 1,
            )
            Text("= ${answer.ifEmpty { "?" }}", style = MaterialTheme.typography.displaySmall, color = if (answer.isEmpty()) K.Faint else K.Paper, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                right?.let { ok ->
                    Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel, null, Modifier.size(22.dp), tint = if (ok) K.Shu else K.Alert)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (ok) "Giusto!" else "No: $a × $b fa ${a * b}",
                        style = MaterialTheme.typography.titleMedium, color = if (ok) K.Shu else K.Alert,
                    )
                }
            }
        }
        val gap = if (K.metro) 6.dp else 10.dp
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
            PillButton("Rispondi a voce", Modifier.fillMaxWidth(), filled = false, icon = Icons.Rounded.Mic) {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT")
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Quanto fa $a per $b?")
                if (right == null) runCatching { listen.launch(intent) }.onFailure {
                    Toast.makeText(context, "Riconoscimento vocale non disponibile su questo telefono", Toast.LENGTH_SHORT).show()
                }
            }
            GameKeys.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { key ->
                        val kind = when (key) { "=" -> KeyKind.ACCENT; "⌫" -> KeyKind.OPERATOR; else -> KeyKind.DIGIT }
                        CalcKey(key, kind, 60.dp, Modifier.weight(1f)) { press(key) }
                    }
                }
            }
        }
    }
}
