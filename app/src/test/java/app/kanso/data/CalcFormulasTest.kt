package app.kanso.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalcFormulasTest {
    private fun result(title: String, vararg values: String) =
        formatNumber(calculate(CalcFormulas.first { it.title == title }.expression(values.toList())!!)!!)

    @Test fun examplesInTheText() {
        // Gli esempi scritti nelle spiegazioni devono tornare.
        assertEquals("30", result("Percentuale di un numero", "20", "150"))
        assertEquals("20", result("Che percentuale è", "30", "150"))
        assertEquals("60", result("Prezzo scontato", "80", "25"))
        assertEquals("220", result("Aumento percentuale", "200", "10"))
        assertEquals("30", result("Variazione percentuale", "50", "65"))
        assertEquals("122", result("Aggiungi l'IVA", "100", "22"))
        assertEquals("100", result("Scorpora l'IVA", "122", "22"))
        assertEquals("24,75", result("Dividi il conto", "90", "4", "10"))
        assertEquals("6", result("Proporzione", "2", "3", "4"))
    }

    @Test fun inputs() {
        assertEquals("2.5", formulaNumber(" 2,5 "))
        assertEquals("(−3)", formulaNumber("-3"))
        assertNull(formulaNumber("abc"))
        assertEquals("-20", result("Variazione percentuale", "50", "40").replace('−', '-'))
        assertNull(CalcFormulas.first().expression(listOf("20", "")))
    }
}
