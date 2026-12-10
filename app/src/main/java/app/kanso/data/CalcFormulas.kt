package app.kanso.data

/**
 * Una formula pronta della calcolatrice: si riempiono i campi e [build] scrive il calcolo come lo vuole [calculate],
 * così «Usa» lo porta sul display e si vede come si arriva al risultato.
 */
class CalcFormula(val title: String, val text: String, val fields: List<String>, val build: (List<String>) -> String)

/** Un numero scritto da chi usa la calcolatrice (virgola o punto) come lo vuole [calculate]; null se non è un numero. */
fun formulaNumber(input: String): String? {
    val n = input.trim().replace(',', '.').toBigDecimalOrNull() ?: return null
    val plain = n.abs().stripTrailingZeros().toPlainString()
    return if (n.signum() < 0) "(−$plain)" else plain
}

/** Il calcolo della formula con i valori scritti, o null se manca un campo o uno non è un numero. */
fun CalcFormula.expression(values: List<String>): String? {
    val nums = values.map { formulaNumber(it) ?: return null }
    return if (nums.size == fields.size) build(nums) else null
}

val CalcFormulas = listOf(
    CalcFormula("Percentuale di un numero", "Quanto fa il X% di un numero: per esempio il 20% di 150 è 30.",
        listOf("Percentuale (%)", "Numero")) { (p, n) -> "$n×$p÷100" },
    CalcFormula("Che percentuale è", "Quanto vale una parte rispetto al totale: 30 su 150 è il 20%.",
        listOf("Parte", "Totale")) { (a, b) -> "$a÷$b×100" },
    CalcFormula("Prezzo scontato", "Il prezzo dopo lo sconto: 80 € scontati del 25% diventano 60 €.",
        listOf("Prezzo", "Sconto (%)")) { (n, p) -> "$n×(100−$p)÷100" },
    CalcFormula("Aumento percentuale", "Il valore dopo un aumento: 200 aumentato del 10% diventa 220.",
        listOf("Valore", "Aumento (%)")) { (n, p) -> "$n×(100+$p)÷100" },
    CalcFormula("Variazione percentuale", "Di quanto è cambiato un valore, in percentuale: da 50 a 65 è +30%.",
        listOf("Prima", "Dopo")) { (a, b) -> "($b−$a)÷$a×100" },
    CalcFormula("Aggiungi l'IVA", "L'importo con l'IVA: 100 € più IVA al 22% fanno 122 €.",
        listOf("Importo senza IVA", "IVA (%)")) { (n, p) -> "$n×(100+$p)÷100" },
    CalcFormula("Scorpora l'IVA", "L'importo senza IVA partendo dal prezzo finale: 122 € con IVA al 22% sono 100 €.",
        listOf("Importo con IVA", "IVA (%)")) { (n, p) -> "$n×100÷(100+$p)" },
    CalcFormula("Dividi il conto", "Quanto paga ognuno, con la mancia: 90 € in 4 con il 10% di mancia fanno 24,75 € a testa.",
        listOf("Totale", "Persone", "Mancia (%)")) { (n, k, p) -> "$n×(100+$p)÷100÷$k" },
    CalcFormula("Proporzione", "Il termine mancante di A : B = C : x, cioè x = B × C ÷ A.",
        listOf("A", "B", "C")) { (a, b, c) -> "$b×$c÷$a" },
)
