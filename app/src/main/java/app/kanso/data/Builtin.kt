package app.kanso.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.math.BigDecimal
import java.math.MathContext

/**
 * Le app fatte da Kanso per la Home: si scelgono negli slot come le altre app,
 * con un id che non è un pacchetto. Usano le icone e i colori dello stile in uso.
 */
enum class Builtin(val id: String, val slot: Slot) {
    NOTES("kanso:notes", Slot.NOTES),
    CALCULATOR("kanso:calculator", Slot.CALCULATOR);

    val title get() = "${slot.title} di Kanso"

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id }
    }
}

/** Una nota dell'app Note di Kanso. */
data class Memo(val id: Long, val text: String, val time: Long)

/** Le note di Kanso, in un file JSON nella memoria privata dell'app; le più recenti in cima. */
class MemoStore(context: Context) {
    private val file = File(context.filesDir, "memos.json")

    var memos by mutableStateOf(load()); private set

    private fun load(): List<Memo> = runCatching {
        val array = JSONArray(file.readText())
        (0 until array.length()).map { i ->
            array.getJSONObject(i).let { Memo(it.getLong("id"), it.getString("text"), it.getLong("time")) }
        }
    }.getOrDefault(emptyList())

    /** Salva il testo della nota [id] (nuova se non c'è); una nota vuota viene tolta. */
    fun save(id: Long, text: String) {
        val old = memos.firstOrNull { it.id == id }
        if (old?.text == text) return
        val rest = memos.filter { it.id != id }
        memos = if (text.isBlank()) rest else listOf(Memo(id, text, System.currentTimeMillis())) + rest
        write()
    }

    fun delete(id: Long) { memos = memos.filter { it.id != id }; write() }

    private fun write() {
        val array = JSONArray()
        memos.forEach { array.put(JSONObject().put("id", it.id).put("text", it.text).put("time", it.time)) }
        // Prima in un file a parte, poi lo scambio: se il telefono si spegne a metà le note restano intere.
        val tmp = File(file.parentFile, "memos.json.tmp")
        tmp.writeText(array.toString())
        tmp.renameTo(file)
    }
}

private val Precision = MathContext.DECIMAL64

/**
 * Il risultato di un'espressione della Calcolatrice di Kanso (cifre, punto, + − × ÷ e % dopo un numero),
 * con × e ÷ prima di + e −; null se l'espressione non è finita o divide per zero.
 */
fun calculate(expression: String): BigDecimal? {
    val numbers = mutableListOf<BigDecimal>()
    val ops = mutableListOf<Char>()
    var negative = false
    var i = 0
    val s = expression.filter { !it.isWhitespace() }
    while (i < s.length) {
        if (numbers.size == ops.size) {
            // Si aspetta un numero, eventualmente col meno davanti.
            if (s[i] == '−' || s[i] == '-') { negative = !negative; i++; continue }
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            var n = s.substring(start, i).toBigDecimalOrNull() ?: return null
            while (i < s.length && s[i] == '%') { n = n.movePointLeft(2); i++ }
            numbers += if (negative) n.negate() else n
            negative = false
        } else {
            if (s[i] !in "+−×÷") return null
            ops += s[i++]
        }
    }
    if (numbers.isEmpty() || numbers.size == ops.size) return null
    // Prima moltiplicazioni e divisioni, poi somme e sottrazioni.
    val terms = mutableListOf(numbers[0])
    val sums = mutableListOf<Char>()
    ops.forEachIndexed { k, op ->
        val n = numbers[k + 1]
        when (op) {
            '×' -> terms[terms.lastIndex] = terms.last().multiply(n, Precision)
            '÷' -> { if (n.signum() == 0) return null; terms[terms.lastIndex] = terms.last().divide(n, Precision) }
            else -> { sums += op; terms += n }
        }
    }
    var result = terms[0]
    sums.forEachIndexed { k, op -> result = if (op == '+') result.add(terms[k + 1], Precision) else result.subtract(terms[k + 1], Precision) }
    return result
}

/** Un numero come lo mostra la calcolatrice: al massimo 12 cifre significative, virgola italiana. */
fun formatNumber(n: BigDecimal): String {
    val r = n.round(MathContext(12)).stripTrailingZeros()
    val text = when {
        r.signum() == 0 -> "0"
        r.abs() >= BigDecimal("1e15") || r.abs() < BigDecimal("1e-9") -> r.toString()
        else -> r.toPlainString()
    }
    return text.replace('.', ',')
}
