package app.kanso.ui

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kanso.KansoViewModel
import app.kanso.data.Summarizer
import app.kanso.data.isCloudflareAccountId
import kotlinx.coroutines.launch

private const val SIGN_UP_URL = "https://dash.cloudflare.com/sign-up"
private const val WORKERS_AI_URL = "https://dash.cloudflare.com/?to=/:account/ai/workers-ai"

private val steps = listOf(
    "Crea un account Cloudflare" to
        "D Launcher usa Cloudflare Workers AI per il riassunto delle notifiche, le risposte rapide e l'agenda illustrata. " +
        "Il piano gratuito basta per centinaia di richieste al giorno e non chiede la carta di credito. Se hai già un account, vai avanti.",
    "Copia l'Account ID" to
        "Nella dashboard di Cloudflare apri AI → Workers AI e scegli «Use REST API». In alto c'è l'Account ID: 32 lettere e cifre. Copialo e incollalo qui.",
    "Crea il token" to
        "Nella stessa pagina tocca «Create a Workers AI API Token», lascia i permessi proposti (Workers AI: Read e Edit) e conferma. " +
        "Copia il token che compare: Cloudflare lo mostra una volta sola.",
    "Prova e salva" to
        "Faccio una richiesta di prova a Cloudflare. Le chiavi restano su questo telefono e nei backup che esporti.",
)

/** La configurazione guidata dell'AI: account, Account ID, token e una richiesta di prova prima di salvare. */
@Composable
fun AiSetup(vm: KansoViewModel, onClose: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var account by rememberSaveable { mutableStateOf(vm.prefs.cfAccount) }
    var token by rememberSaveable { mutableStateOf("") }
    var testing by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val validAccount = isCloudflareAccountId(account)
    ModalCard(onClose) {
        Column(Modifier.padding(24.dp)) {
            Eyebrow("Passo ${step + 1} di ${steps.size}")
            Spacer(Modifier.height(4.dp))
            Text(steps[step].first, style = MaterialTheme.typography.headlineMedium, color = K.Paper)
            Spacer(Modifier.height(10.dp))
            Text(steps[step].second, style = MaterialTheme.typography.bodyMedium, color = K.Muted)
            Spacer(Modifier.height(16.dp))
            when (step) {
                0 -> PillButton("Apri Cloudflare", filled = false, icon = Icons.AutoMirrored.Rounded.OpenInNew) { vm.view(Uri.parse(SIGN_UP_URL)) }
                1, 2 -> {
                    PillButton("Apri Workers AI", filled = false, icon = Icons.AutoMirrored.Rounded.OpenInNew) { vm.view(Uri.parse(WORKERS_AI_URL)) }
                    Spacer(Modifier.height(12.dp))
                    if (step == 1) FieldBox(account, { account = it.trim() }, "Account ID")
                    else FieldBox(token, { token = it.trim() }, "Token API", password = true)
                    if (step == 1 && account.isNotEmpty() && !validAccount) {
                        Spacer(Modifier.height(6.dp))
                        Text("L'Account ID è fatto di 32 lettere e cifre.", style = MaterialTheme.typography.labelMedium, color = K.Alert)
                    }
                }
                else -> {
                    if (testing) Text("Provo la connessione…", style = MaterialTheme.typography.bodyMedium, color = K.Paper)
                    error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = K.Alert) }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(if (step == 0) "Annulla" else "Indietro", Modifier.weight(1f), filled = false, enabled = !testing) {
                    if (step == 0) onClose() else { step--; error = null }
                }
                if (step < steps.size - 1) PillButton("Avanti", Modifier.weight(1f), enabled = when (step) {
                    1 -> validAccount
                    2 -> token.isNotBlank()
                    else -> true
                }) { step++ }
                else PillButton("Prova e salva", Modifier.weight(1f), enabled = !testing) {
                    testing = true; error = null
                    scope.launch {
                        val result = runCatching { Summarizer.test(account, token) }
                        testing = false
                        result.onSuccess {
                            vm.prefs.saveCloudflare(account, token)
                            vm.toast("Intelligenza artificiale collegata")
                            onClose()
                        }.onFailure { error = if (it is java.io.IOException) "Nessuna connessione: controlla la rete e riprova." else it.message ?: "Prova non riuscita." }
                    }
                }
            }
        }
    }
}
