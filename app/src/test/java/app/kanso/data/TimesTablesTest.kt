package app.kanso.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TimesTablesTest {
    @Test fun spoken() {
        assertEquals(56, spokenNumber("56"))
        assertEquals(56, spokenNumber("7 per 8 fa 56"))
        assertEquals(56, spokenNumber("cinquantasei"))
        assertEquals(23, spokenNumber("Ventitré"))
        assertEquals(28, spokenNumber("fa ventotto"))
        assertEquals(21, spokenNumber("ventuno"))
        assertEquals(100, spokenNumber("cento"))
        assertEquals(6, spokenNumber("sei"))
        assertNull(spokenNumber("non lo so"))
    }

    @Test fun questions() {
        val random = Random(1)
        var q: TimesQuestion? = null
        repeat(200) {
            val next = nextQuestion(setOf(3, 7), q, random)
            assertTrue(next.a in setOf(3, 7) && next.b in 1..10)
            assertNotEquals(q, next)
            q = next
        }
        assertEquals(TimesQuestion(4, 1), nextQuestion(setOf(4), null, Random(0)).copy(b = 1))
        assertEquals(56, TimesQuestion(7, 8).answer)
    }
}
