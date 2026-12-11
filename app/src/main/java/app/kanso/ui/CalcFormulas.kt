package app.kanso.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kanso.data.CalcFormula
import app.kanso.data.CalcFormulas
import app.kanso.data.calculate
import app.kanso.data.expression
import app.kanso.data.formatNumber
import app.kanso.data.groupThousands

/**
 * Le formule pronte della calcolatrice, dal tasto Formule: percentuali, sconti, IVA, conto diviso e proporzioni.
 * Si riempiono i campi e il risultato compare subito; «Usa» porta il calcolo sul display.
 */
@Composable
fun CalcFormulasScreen(onClose: () -> Unit, onUse: (String) -> Unit) {
    BackHandler(onBack = onClose)
    CalcSheet {
        Column(Modifier.fillMaxSize().statusBarsPadding().sideInsetsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.padding(start = 24.dp, end = 16.dp, top = 16.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Eyebrow("Calcolatrice")
                    Text("Formule", style = MaterialTheme.typography.headlineMedium, color = K.Paper)
                }
                IconCircle(Icons.Rounded.Close, "Chiudi le formule", onClick = onClose)
            }
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(CalcFormulas, key = { it.title }) { FormulaCard(it, onUse) }
            }
        }
    }
}

@Composable
private fun FormulaCard(formula: CalcFormula, onUse: (String) -> Unit) {
    val values = remember { mutableStateListOf(*Array(formula.fields.size) { "" }) }
    val expression = formula.expression(values)
    val result = expression?.let { calculate(it) }?.let { groupThousands(formatNumber(it)) + if (formula.resultUnit.isEmpty()) "" else " " + formula.resultUnit }
    // Nella proporzione il risultato dice quale termine si è trovato: «D = 6».
    val unknown = if (formula.solvesBlank) formula.fields.getOrNull(values.indexOfFirst { it.isBlank() }) else null
    Column(Modifier.fillMaxWidth().skin(RoundedCornerShape(if (K.metro) 0.dp else 22.dp), elevation = 3.dp).padding(horizontal = 20.dp, vertical = 18.dp)) {
        Text(formula.title, style = MaterialTheme.typography.titleLarge, color = K.Paper)
        Spacer(Modifier.height(6.dp))
        Text(formula.text, style = MaterialTheme.typography.bodyMedium, color = K.Muted)
        Spacer(Modifier.height(12.dp))
        if (formula.solvesBlank) ProportionFields(formula, values)
        else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            formula.fields.forEachIndexed { i, label -> FieldBox(values[i], { values[i] = it }, label, numeric = true, suffix = formula.units[i]) }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(result?.let { if (unknown != null) "$unknown = $it" else "= $it" } ?: if (formula.solvesBlank) "Lascia vuoto un solo termine" else "Riempi i campi", style = MaterialTheme.typography.titleLarge,
                color = if (result != null) K.Paper else K.Faint, modifier = Modifier.weight(1f))
            if (expression != null && result != null) PillButton("Usa") { onUse(expression) }
        }
    }
}

/** I quattro termini di A : B = C : D scritti come la proporzione stessa, due per riga: quello lasciato vuoto è l'incognita. */
@Composable
private fun ProportionFields(formula: CalcFormula, values: MutableList<String>) {
    @Composable fun Terms(i: Int) = Row(verticalAlignment = Alignment.CenterVertically) {
        FieldBox(values[i], { values[i] = it }, formula.fields[i], Modifier.weight(1f), numeric = true)
        Text(":", style = MaterialTheme.typography.titleLarge, color = K.Muted, modifier = Modifier.padding(horizontal = 12.dp))
        FieldBox(values[i + 1], { values[i + 1] = it }, formula.fields[i + 1], Modifier.weight(1f), numeric = true)
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Terms(0)
        Text("=", style = MaterialTheme.typography.titleLarge, color = K.Muted, modifier = Modifier.padding(vertical = 4.dp))
        Terms(2)
    }
}
