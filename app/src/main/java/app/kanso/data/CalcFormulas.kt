package app.kanso.data

/**
 * Una formula pronta della calcolatrice: si riempiono i campi e [build] scrive il calcolo come lo vuole [calculate],
 * così «Usa» lo porta sul display e si vede come si arriva al risultato.
 * [units] è il simbolo di ogni campo (%, €) mostrato mentre si scrive, [resultUnit] quello del risultato.
 * Con [solvesBlank] va lasciato vuoto un campo, quello da trovare: a [build] arriva come "".
 */
class CalcFormula(
    val title: String, val text: String, val fields: List<String>,
    val units: List<String> = fields.map { "" }, val resultUnit: String = "", val solvesBlank: Boolean = false,
    val build: (List<String>) -> String,
)

/** Un numero scritto da chi usa la calcolatrice (virgola o punto) come lo vuole [calculate]; null se non è un numero. */
fun formulaNumber(input: String): String? {
    val n = input.trim().replace(',', '.').toBigDecimalOrNull() ?: return null
    val plain = n.abs().stripTrailingZeros().toPlainString()
    return if (n.signum() < 0) "(−$plain)" else plain
}

/** Il calcolo della formula con i valori scritti, o null se manca un campo (o, con [CalcFormula.solvesBlank], non ne manca esattamente uno) o uno non è un numero. */
fun CalcFormula.expression(values: List<String>): String? {
    if (values.size != fields.size || values.count { it.isBlank() } != (if (solvesBlank) 1 else 0)) return null
    val nums = values.map { if (it.isBlank()) "" else formulaNumber(it) ?: return null }
    return build(nums)
}

val CalcFormulas = listOf(
    CalcFormula("Percentuale di un numero", "Quanto fa il X% di un numero: per esempio il 20% di 150 è 30.",
        listOf("Percentuale (%)", "Numero"), listOf("%", "")) { (p, n) -> "$n×$p÷100" },
    CalcFormula("Che percentuale è", "Quanto vale una parte rispetto al totale: 30 su 150 è il 20%.",
        listOf("Parte", "Totale"), resultUnit = "%") { (a, b) -> "$a÷$b×100" },
    CalcFormula("Prezzo scontato", "Il prezzo dopo lo sconto: 80 € scontati del 25% diventano 60 €.",
        listOf("Prezzo (€)", "Sconto (%)"), listOf("€", "%"), "€") { (n, p) -> "$n×(100−$p)÷100" },
    CalcFormula("Aumento percentuale", "Il valore dopo un aumento: 200 aumentato del 10% diventa 220.",
        listOf("Valore", "Aumento (%)"), listOf("", "%")) { (n, p) -> "$n×(100+$p)÷100" },
    CalcFormula("Variazione percentuale", "Di quanto è cambiato un valore, in percentuale: da 50 a 65 è +30%.",
        listOf("Prima", "Dopo"), resultUnit = "%") { (a, b) -> "($b−$a)÷$a×100" },
    CalcFormula("Aggiungi l'IVA", "L'importo con l'IVA: 100 € più IVA al 22% fanno 122 €.",
        listOf("Importo senza IVA (€)", "IVA (%)"), listOf("€", "%"), "€") { (n, p) -> "$n×(100+$p)÷100" },
    CalcFormula("Scorpora l'IVA", "L'importo senza IVA partendo dal prezzo finale: 122 € con IVA al 22% sono 100 €.",
        listOf("Importo con IVA (€)", "IVA (%)"), listOf("€", "%"), "€") { (n, p) -> "$n×100÷(100+$p)" },
    CalcFormula("Dividi il conto", "Quanto paga ognuno, con la mancia: 90 € in 4 con il 10% di mancia fanno 24,75 € a testa.",
        listOf("Totale (€)", "Persone", "Mancia (%)"), listOf("€", "", "%"), "€") { (n, k, p) -> "$n×(100+$p)÷100÷$k" },
    CalcFormula("Proporzione", "In A : B = C : D scrivi tre termini e lascia vuoto quello da trovare, in qualsiasi posizione: con 2 : 3 = 4 : D, D è 6.",
        listOf("A", "B", "C", "D"), solvesBlank = true) { (a, b, c, d) ->
        // A × D = B × C: il termine vuoto è il prodotto degli altri due in croce diviso il suo opposto.
        when ("") { a -> "$b×$c÷$d"; b -> "$a×$d÷$c"; c -> "$a×$d÷$b"; else -> "$b×$c÷$a" }
    },
)
