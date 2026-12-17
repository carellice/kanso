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

    val title get() = "${slot.title} di D Launcher"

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

/** Le funzioni della calcolatrice scientifica, come compaiono nell'espressione (sempre seguite da "("). */
val CalcFunctions = listOf("asin", "acos", "atan", "sin", "cos", "tan", "ln", "log")

/**
 * Il risultato di un'espressione della Calcolatrice di Kanso: + − × ÷ con la precedenza solita, ^ (a destra),
 * % e ! dopo un numero, parentesi (quelle lasciate aperte si chiudono alla fine), π, e, √ e le [CalcFunctions].
 * Tra due termini vicini vale la moltiplicazione (2π, 3(1+1)). Angoli in gradi se [degrees].
 * Null se l'espressione non è finita, divide per zero o esce dal dominio.
 */
fun calculate(expression: String, degrees: Boolean = false): BigDecimal? =
    runCatching { CalcParser(expression.filter { !it.isWhitespace() }, degrees).parse() }.getOrNull()

private class CalcParser(val s: String, val degrees: Boolean) {
    var i = 0

    fun parse(): BigDecimal {
        require(s.isNotEmpty())
        val r = sum()
        require(i == s.length)
        return r
    }

    private fun peek() = s.getOrNull(i)
    private fun eat(c: Char) = (peek() == c).also { if (it) i++ }

    private fun sum(): BigDecimal {
        var r = product()
        while (true) r = when {
            eat('+') -> r.add(product(), Precision)
            eat('−') || eat('-') -> r.subtract(product(), Precision)
            else -> return r
        }
    }

    private fun product(): BigDecimal {
        var r = unary()
        while (true) {
            val c = peek()
            r = when {
                eat('×') || eat('*') -> r.multiply(unary(), Precision)
                eat('÷') || eat('/') -> unary().let { require(it.signum() != 0); r.divide(it, Precision) }
                // Moltiplicazione sottintesa: 2π, 2(3), (1)(2), 2√4, 2sin(30).
                c != null && (c.isDigit() || c == '.' || c == '(' || c == 'π' || c == 'e' || c == '√' || c.isLetter()) -> r.multiply(power(), Precision)
                else -> return r
            }
        }
    }

    // Il meno davanti vale dopo la potenza: −3^2 = −9.
    private fun unary(): BigDecimal = if (eat('−') || eat('-')) unary().negate() else power()

    private fun power(): BigDecimal {
        val base = postfix()
        if (!eat('^')) return base
        val exp = unary()
        val whole = runCatching { exp.intValueExact() }.getOrNull()
        return if (whole != null && whole in 0..999) base.pow(whole, Precision) else real(Math.pow(base.toDouble(), exp.toDouble()))
    }

    private fun postfix(): BigDecimal {
        var r = primary()
        while (true) r = when {
            eat('%') -> r.movePointLeft(2)
            eat('!') -> factorial(r)
            else -> return r
        }
    }

    private fun primary(): BigDecimal {
        val c = peek() ?: throw IllegalArgumentException()
        return when {
            eat('(') -> sum().also { if (peek() != null) require(eat(')')) }
            eat('π') -> BigDecimal(Math.PI)
            eat('e') -> BigDecimal(Math.E)
            eat('√') -> unary().let { require(it.signum() >= 0); real(Math.sqrt(it.toDouble())) }
            c.isDigit() || c == '.' -> number()
            else -> {
                // La parentesi dopo la funzione si può omettere (sin30): così funzionano anche i calcoli dettati.
                val name = CalcFunctions.first { s.startsWith(it, i) }
                i += name.length
                function(name, power())
            }
        }
    }

    private fun number(): BigDecimal {
        val start = i
        while (peek()?.let { it.isDigit() || it == '.' } == true) i++
        // La notazione scientifica che la calcolatrice stessa mostra per i numeri enormi (1E+15).
        if (peek() == 'E') { i++; if (peek() == '+' || peek() == '-') i++; while (peek()?.isDigit() == true) i++ }
        return BigDecimal(s.substring(start, i))
    }

    private fun function(name: String, x: BigDecimal): BigDecimal {
        val d = x.toDouble()
        val angle = if (degrees) Math.toRadians(d) else d
        fun back(r: Double) = if (degrees) Math.toDegrees(r) else r
        return real(when (name) {
            "sin" -> Math.sin(angle).snap()
            "cos" -> Math.cos(angle).snap()
            "tan" -> { require(Math.abs(Math.cos(angle)) > 1e-12); Math.tan(angle).snap() }
            "asin" -> back(Math.asin(d))
            "acos" -> back(Math.acos(d))
            "atan" -> back(Math.atan(d))
            "ln" -> { require(d > 0); Math.log(d) }
            else -> { require(d > 0); Math.log10(d) }
        })
    }

    // sin(180°) dà 1,2e-16 in virgola mobile: quel che è zero a meno di un soffio diventa zero.
    private fun Double.snap() = if (Math.abs(this) < 1e-12) 0.0 else this

    private fun real(d: Double): BigDecimal { require(d.isFinite()); return BigDecimal(d, Precision) }

    private fun factorial(n: BigDecimal): BigDecimal {
        val k = n.intValueExact()
        require(k in 0..500)
        var r = BigDecimal.ONE
        for (j in 2..k) r = r.multiply(BigDecimal(j))
        return r
    }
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

/** Le parole di un calcolo dettato e cosa diventano; prima le frasi più lunghe, così "diviso per" non diventa "÷×". */
private val SpokenWords = listOf(
    "aperta parentesi" to "(", "apri parentesi" to "(", "parentesi aperta" to "(",
    "chiusa parentesi" to ")", "chiudi parentesi" to ")", "parentesi chiusa" to ")",
    "radice quadrata di" to "√", "radice quadrata" to "√", "radice di" to "√", "radice" to "√",
    "pi greco" to "π", "per cento" to "%", "percento" to "%",
    "elevato alla" to "^", "elevato al" to "^", "elevato a" to "^", "alla" to "^",
    "al quadrato" to "^2", "al cubo" to "^3", "fattoriale" to "!",
    "seno di" to "sin", "seno" to "sin", "coseno di" to "cos", "coseno" to "cos", "tangente di" to "tan", "tangente" to "tan",
    "logaritmo naturale di" to "ln", "logaritmo naturale" to "ln", "logaritmo di" to "log", "logaritmo" to "log",
    "diviso per" to "÷", "diviso" to "÷", "fratto" to "÷", "moltiplicato per" to "×", "per" to "×", "x" to "×", "di" to "×",
    "più" to "+", "meno" to "−", "virgola" to ".",
    "zero" to "0", "uno" to "1", "due" to "2", "tre" to "3", "quattro" to "4", "cinque" to "5",
    "sei" to "6", "sette" to "7", "otto" to "8", "nove" to "9", "dieci" to "10",
)

/**
 * Un calcolo dettato al microfono ("3 per 4 più 1.500", "radice di 16") come espressione della calcolatrice;
 * null se non resta niente da calcolare. I numeri all'italiana: punto per le migliaia, virgola per i decimali.
 */
fun spokenToExpression(spoken: String): String? {
    var s = spoken.lowercase()
        .replace(Regex("(?<=\\d)\\.(?=\\d{3}(\\D|$))"), "")
        .replace(Regex("(?<=\\d),(?=\\d)"), ".")
        .replace('*', '×').replace('/', '÷').replace(':', '÷').replace('-', '−')
    SpokenWords.forEach { (words, symbol) -> s = s.replace(Regex("(?<!\\p{L})${Regex.escape(words)}(?!\\p{L})"), " $symbol ") }
    // Restano solo i simboli e i nomi delle funzioni: via le parole che non c'entrano ("quanto fa", "e").
    s = Regex("\\p{L}+").replace(s) { if (it.value in CalcFunctions || it.value == "π") it.value else "" }
    return s.filter { !it.isWhitespace() }.ifEmpty { null }
}

/** I pezzi che "⌫" toglie in una volta sola. */
private val Tokens = CalcFunctions.map { "$it(" } + "√("

/** Tasti che dopo "=" cominciano un conto nuovo invece di continuare col risultato. */
private val Starters = setOf(",", "()", "π", "e", "√", "eˣ", "10ˣ") + CalcFunctions

/**
 * L'espressione della Calcolatrice di Kanso dopo un tasto premuto; [done] dice se si è appena premuto "=".
 * Le funzioni entrano con la loro parentesi aperta ("sin("), √ come "√(", x² come "^2", eˣ e 10ˣ come "e^(" e "10^(".
 */
fun pressKey(expression: String, key: String, done: Boolean, degrees: Boolean = false): String {
    val e = if (done && (key[0].isDigit() || key in Starters)) "" else expression
    val last = e.lastOrNull()
    val afterValue = last != null && (last.isDigit() || last in ")πe%!")
    return when (key) {
        "AC" -> ""
        "⌫" -> if (done) "" else Tokens.firstOrNull { e.endsWith(it) }?.let { e.dropLast(it.length) } ?: e.dropLast(1)
        "=" -> calculate(e, degrees)?.let { formatNumber(it).replace(',', '.') } ?: e
        "," -> {
            val number = e.takeLastWhile { it.isDigit() || it == '.' }
            if ('.' in number) e else e + (if (number.isEmpty()) "0." else ".")
        }
        // Una sola chiave per le parentesi: chiude se ce n'è una aperta e prima c'è un valore, altrimenti apre.
        "()" -> if (afterValue && e.count { it == '(' } > e.count { it == ')' }) "$e)" else "$e("
        "%", "!" -> if (afterValue) e + key else e
        "x²" -> if (afterValue) "$e^2" else e
        // Il meno va bene anche all'inizio, dopo "(" e dopo × ÷ ^ (numero negativo).
        "−" -> when {
            last == null || last in "(×÷^" -> e + key
            last in "+−." -> e.dropLast(1) + key
            else -> e + key
        }
        // Gli altri operatori sostituiscono quello prima; all'inizio o dopo "(" non vanno.
        "+", "×", "÷", "^" -> {
            val trimmed = e.trimEnd { it in "+−×÷^." }
            if (trimmed.isEmpty() || trimmed.last() == '(') trimmed else trimmed + key
        }
        "√" -> "$e√("
        "eˣ" -> "${e}e^("
        "10ˣ" -> "${e}10^("
        in CalcFunctions -> "$e$key("
        else -> e + key // cifre, π, e
    }
}

/** Come si mostra un'espressione: virgola italiana, punto delle migliaia e funzioni inverse come sin⁻¹. */
fun displayExpression(expression: String): String =
    groupThousands(listOf("asin" to "sin⁻¹", "acos" to "cos⁻¹", "atan" to "tan⁻¹")
        .fold(expression) { s, (from, to) -> s.replace(from, to) }.replace('.', ','))

/** Il punto delle migliaia nei numeri già con la virgola italiana: 1000000 diventa 1.000.000, i decimali restano attaccati. */
fun groupThousands(text: String): String =
    Regex("(?<![\\d,])\\d{4,}").replace(text) { it.value.reversed().chunked(3).joinToString(".").reversed() }

/** Un conto fatto: l'espressione e il suo risultato, come li mostra la calcolatrice. */
data class CalcEntry(val expression: String, val result: String)

/** La cronologia della Calcolatrice di Kanso, sul telefono: gli ultimi 50 conti, il più recente in cima. */
class CalcHistory(context: Context) {
    private val sp = context.getSharedPreferences("kanso_calc", Context.MODE_PRIVATE)

    var entries by mutableStateOf(load()); private set

    /** Il conto sul display, salvato a ogni tasto: uscendo e rientrando nella calcolatrice si riparte da lì. */
    val expression: String get() = sp.getString("expression", "")!!
    val done: Boolean get() = sp.getBoolean("done", false)
    val degrees: Boolean get() = sp.getBoolean("degrees", true)

    fun saveCurrent(expression: String, done: Boolean, degrees: Boolean) {
        sp.edit().putString("expression", expression).putBoolean("done", done).putBoolean("degrees", degrees).apply()
    }

    private fun load(): List<CalcEntry> = runCatching {
        val array = JSONArray(sp.getString("history", "[]"))
        (0 until array.length()).map { i -> array.getJSONObject(i).let { CalcEntry(it.getString("e"), it.getString("r")) } }
    }.getOrDefault(emptyList())

    fun add(entry: CalcEntry) {
        if (entries.firstOrNull() == entry) return
        entries = (listOf(entry) + entries).take(50)
        save()
    }

    fun clear() { entries = emptyList(); save() }

    private fun save() {
        val array = JSONArray()
        entries.forEach { array.put(JSONObject().put("e", it.expression).put("r", it.result)) }
        sp.edit().putString("history", array.toString()).apply()
    }
}
