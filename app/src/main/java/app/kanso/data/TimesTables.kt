package app.kanso.data

import java.text.Normalizer
import kotlin.random.Random

/** Le tabelline della calcolatrice: dall'1 al 10, ognuna moltiplicata da 1 a 10. */
val TimesTables = 1..10

/** Una domanda del gioco: [a] × [b]. */
data class TimesQuestion(val a: Int, val b: Int) {
    val answer get() = a * b
}

/** La prossima domanda da una delle tabelline scelte, mai uguale alla precedente. */
fun nextQuestion(tables: Set<Int>, previous: TimesQuestion?, random: Random = Random): TimesQuestion {
    val from = tables.ifEmpty { TimesTables.toSet() }.toList()
    while (true) {
        val q = TimesQuestion(from.random(random), TimesTables.random(random))
        if (q != previous || from.size * TimesTables.count() == 1) return q
    }
}

private val Units = listOf(
    "zero", "uno", "due", "tre", "quattro", "cinque", "sei", "sette", "otto", "nove", "dieci",
    "undici", "dodici", "tredici", "quattordici", "quindici", "sedici", "diciassette", "diciotto", "diciannove",
)
private val Tens = listOf("venti", "trenta", "quaranta", "cinquanta", "sessanta", "settanta", "ottanta", "novanta")

/** I numeri da 0 a 100 scritti in lettere, senza accenti: "ventotto", "cinquantatre". */
private val NumberWords: Map<String, Int> = buildMap {
    Units.forEachIndexed { n, w -> put(w, n) }
    Tens.forEachIndexed { i, ten ->
        val tens = (i + 2) * 10
        put(ten, tens)
        // Davanti a uno e otto la decina perde la vocale: ventuno, trentotto.
        for (u in 1..9) put((if (u == 1 || u == 8) ten.dropLast(1) else ten) + Units[u], tens + u)
    }
    put("cento", 100)
}

/**
 * La risposta detta al microfono come numero: cifre ("56", "fa 56") o lettere ("cinquantasei", "ventitré").
 * Vale l'ultimo numero detto; null se non c'è.
 */
fun spokenNumber(spoken: String): Int? {
    Regex("\\d+").findAll(spoken).lastOrNull()?.let { return it.value.toIntOrNull() }
    val plain = Normalizer.normalize(spoken.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
    return Regex("\\p{L}+").findAll(plain).mapNotNull { NumberWords[it.value] }.lastOrNull()
}
