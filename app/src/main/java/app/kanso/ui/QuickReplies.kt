package app.kanso.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kanso.KansoViewModel
import app.kanso.data.Note
import app.kanso.data.NotificationCollector

/**
 * Il tasto «Rispondi» del riassunto delle notifiche: apre una scheda a parte dove si sceglie prima la conversazione,
 * poi una frase (suggerita dall'AI se impostata, con «Altre risposte» per farne scrivere di nuove, oppure preimpostata),
 * oppure scritta a mano, che parte dalla notifica come dal pannello di Android.
 */
@Composable
fun QuickReplies(vm: KansoViewModel) {
    val ctx = vm.appContext
    var chats by remember { mutableStateOf<List<Note>?>(null) }
    var chosen by remember { mutableStateOf<Note?>(null) }
    PillButton("Rispondi", icon = Icons.AutoMirrored.Rounded.Reply) {
        val found = NotificationCollector.replyable(ctx)
        if (found.isEmpty()) vm.toast("Nessuna notifica a cui rispondere da qui")
        else { chats = found; chosen = null }
    }
    val list = chats ?: return
    fun close() { chats = null; chosen = null }
    ModalCard(::close) {
        Column(Modifier.animateContentSize(Motion.soft())) {
            val c = chosen
            Eyebrow(if (c == null) "A chi rispondi?" else "Risposte rapide")
            Spacer(Modifier.height(14.dp))
            if (c == null) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    list.forEach { n -> Chat(vm, n, Modifier.clip(RoundedCornerShape(12.dp)).pressable(pressedScale = 0.98f) { chosen = n }) }
                }
            } else {
                Chat(vm, c)
                Spacer(Modifier.height(16.dp))
                fun send(text: String) {
                    if (NotificationCollector.reply(ctx, c.key, text)) { vm.toast("Inviato a ${c.title.ifBlank { c.app }}"); close() }
                    else vm.toast("La notifica non c'è più: rispondi dall'app")
                }
                // Risposta scritta a mano, se nessuna frase va bene.
                var own by remember(c.key) { mutableStateOf("") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FieldBox(own, { own = it }, "Scrivi una risposta", Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    PillButton("Invia", enabled = own.isNotBlank(), icon = Icons.AutoMirrored.Rounded.Send) { send(own.trim()) }
                }
                Spacer(Modifier.height(16.dp))
                // Con l'AI impostata, prima le risposte adatte al messaggio; le frasi preimpostate restano sotto.
                var suggested by remember(c.key) { mutableStateOf<List<String>?>(if (vm.aiReady) null else emptyList()) }
                // Ogni giro di «Altre risposte» chiede frasi diverse da tutte quelle già viste per questa chat.
                var seen by remember(c.key) { mutableStateOf(emptyList<String>()) }
                var round by remember(c.key) { mutableStateOf(0) }
                if (vm.aiReady) LaunchedEffect(c.key, round) {
                    suggested = null
                    suggested = vm.aiReplies(c, seen).also { seen = seen + it }
                }
                val ai = suggested
                if (ai == null) {
                    Text("Preparo le risposte…", style = MaterialTheme.typography.bodyMedium, color = K.Muted)
                    Spacer(Modifier.height(8.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Solo AI: le frasi preimpostate tornano solo se l'AI non ha risposto, per non restare senza scelta.
                    val presets = if (vm.aiReady && vm.prefs.aiRepliesOnly && ai?.isNotEmpty() != false) emptyList() else vm.prefs.replyPhrases
                    (ai.orEmpty() + presets).distinct().forEach { phrase ->
                        PillButton(phrase, Modifier.fillMaxWidth(), filled = false) { send(phrase) }
                    }
                    if (vm.aiReady) PillButton("Altre risposte", Modifier.fillMaxWidth(), enabled = ai != null, icon = Icons.Rounded.Refresh) { round++ }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (c != null) PillButton("Indietro", filled = false) { chosen = null }
                PillButton("Annulla", filled = false) { close() }
            }
        }
    }
}

@Composable
private fun Chat(vm: KansoViewModel, n: Note, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        AppIcon(vm.appsRepo, n.pkg, 24.dp, modifier = Modifier.padding(top = 1.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(n.title.ifBlank { n.app }, style = MaterialTheme.typography.bodyLarge, color = K.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(n.text, style = MaterialTheme.typography.bodyMedium, color = K.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
