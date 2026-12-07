package app.kanso.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalcGuideTest {
    @Test fun examplesCalculate() {
        // Ogni "Prova" della guida deve dare un risultato nella calcolatrice, con gli angoli in gradi.
        CalcGuide.flatMap { it.topics }.mapNotNull { it.example }.forEach { assertNotNull(it, calculate(it, true)) }
        assertEquals("622614630", formatNumber(calculate("90!÷(6!×84!)", true)!!))
        assertEquals("30", formatNumber(calculate("asin(0.5)", true)!!))
    }

    @Test fun search() {
        assertTrue(searchGuide("area cerchio").first().second.title.startsWith("Cerchio"))
        assertTrue(searchGuide("unita misura").any { it.first.id == "units" })
        assertEquals("Temperatura", searchGuide("FAHRENHEIT").single().second.title)
        assertTrue(searchGuide("pollici").any { it.second.title == "Lunghezza" })
        assertTrue(searchGuide("   ").isEmpty())
    }
}
