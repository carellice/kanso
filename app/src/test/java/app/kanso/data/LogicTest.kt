package app.kanso.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test fun widgetRows() {
        // Le metà si affiancano a coppie, nell'ordine; una metà sola resta da sola.
        assertEquals(listOf(listOf(1), listOf(2, 3), listOf(4), listOf(5)), widgetRows(listOf(1, 2, 3, 4, 5), setOf(2, 3, 5)))
        assertEquals(listOf(listOf(-1, -2), listOf(-3, 7)), widgetRows(listOf(-1, -2, -3, 7), setOf(-1, -2, -3, 7)))
        assertEquals(emptyList<List<Int>>(), widgetRows(emptyList(), emptySet()))
    }

    @Test fun widgetPageHiddenWhenEmpty() {
        assertFalse(anyWidget(emptyList()) { true })
        assertTrue(anyWidget(listOf(-1)) { false }) // quelli di D Launcher ci sono sempre
        assertFalse(anyWidget(listOf(40, 41)) { false }) // arrivati da un altro telefono: qui non esistono
        assertTrue(anyWidget(listOf(40, 41)) { it == 41 })
    }

    @Test fun addresses() {
        listOf("via Roma 12", "Piazza Duomo, Milano", "10 Downing Street", "corso Buenos Aires 5 Milano", "20121 Milano centro")
            .forEach { assertTrue(it, looksLikeAddress(it)) }
        listOf("instagram", "meteo domani", "via", "pizza margherita").forEach { assertFalse(it, looksLikeAddress(it)) }
    }

    @Test fun eventKinds() {
        val titles = listOf("compleanno di anna", "riunione", "boh")
        val k = parseKinds("1=COMPLEANNO\n2: lavoro\n3=INVENTATA", titles)
        assertEquals(EventKind.COMPLEANNO, k["compleanno di anna"])
        assertEquals(EventKind.LAVORO, k["riunione"])
        assertEquals(EventKind.ALTRO, k["boh"])
    }

    @Test fun eventKindChoices() {
        assertEquals("~cena", EventKinds.similarKey("Cena da Marco"))
        assertEquals("~turno", EventKinds.similarKey("Turno 2"))
        assertEquals("~visita", EventKinds.similarKey("Della visita"))
        // Una scelta a mano vale per il titolo e per i simili, e vince sull'AI; il titolo esatto vince sui simili.
        val choices = mapOf("~cena" to EventKind.AMICI, "cena di lavoro" to EventKind.LAVORO)
        val ai = mapOf("cena con giulia" to EventKind.CIBO, "palestra" to EventKind.SPORT)
        assertEquals(EventKind.AMICI, EventKinds.resolve("Cena con Giulia", choices, ai))
        assertEquals(EventKind.LAVORO, EventKinds.resolve("Cena di lavoro", choices, ai))
        assertEquals(EventKind.SPORT, EventKinds.resolve("Palestra", choices, ai))
        assertEquals(null, EventKinds.resolve("Palestra", choices, null))
    }

    @Test fun urls() {
        assertTrue(looksLikeUrl("github.com"))
        assertTrue(looksLikeUrl("https://example.org/x"))
        assertFalse(looksLikeUrl("ciao mondo"))
        assertFalse(looksLikeUrl("telegram"))
    }

    @Test fun appMatching() {
        val apps = listOf("WhatsApp", "Foto", "Google Maps", "Mappe").map { AppEntry(it, it, Category.ALTRO) }
        assertEquals(listOf("Mappe", "Google Maps"), matchApps(apps, "map").map { it.label })
        assertEquals(listOf("Foto"), matchApps(apps, "fo").map { it.label })
        assertTrue(matchApps(apps, " ").isEmpty())
        assertTrue(isAppListQuery("Elenco App") && isAppListQuery("  elenco   app "))
        assertTrue(isCloudflareAccountId(" 0123456789abcdefABCDEF0123456789 "))
        assertTrue(!isCloudflareAccountId("0123") && !isCloudflareAccountId("g123456789abcdef0123456789abcdef"))
        assertTrue(!isAppListQuery("elenco") && !isAppListQuery("elenco apps"))
    }

    @Test fun usageSplitsAcrossHours() {
        val h = 3_600_000L
        val u = summarize(listOf(Session("a", h / 2, h + h / 4), Session("b", 2 * h, 2 * h + 60_000), Session("a", 5, 5)), 0, 3)
        assertEquals(h * 3 / 4 + 60_000, u.screenMs)
        assertEquals(h / 2, u.hourly[0]); assertEquals(h / 4, u.hourly[1]); assertEquals(60_000L, u.hourly[2])
        assertEquals("a", u.top.first().first)
        assertEquals(3, u.unlocks)
    }

    @Test fun workShifts() {
        val mon = java.time.LocalDate.of(2026, 11, 16)
        val fixed = { d: java.time.LocalDate -> shiftOn(d, WorkMode.FIXED, 0b0011111, Shift(540, 1080), emptyMap()) }
        assertEquals(mon.atTime(18, 0), shiftEnd(mon.atTime(9, 0), fixed))
        assertEquals(null, shiftEnd(mon.atTime(18, 0), fixed))
        assertEquals(null, shiftEnd(mon.plusDays(5).atTime(10, 0), fixed)) // sabato
        // Turno di notte: 22-6 di lunedì vale ancora martedì alle 3.
        val night = mapOf(mon.toEpochDay() to Shift(22 * 60, 6 * 60))
        val shifts = { d: java.time.LocalDate -> shiftOn(d, WorkMode.SHIFTS, 0, Shift(0, 0), night) }
        assertEquals(mon.plusDays(1).atTime(6, 0), shiftEnd(mon.plusDays(1).atTime(3, 0), shifts))
        assertEquals(null, shiftEnd(mon.atTime(21, 59), shifts))
        // Ferie da martedì a mercoledì: la notte di lunedì si finisce comunque, poi si torna giovedì.
        val holiday = mon.toEpochDay() + 1..mon.toEpochDay() + 2
        val away = { d: java.time.LocalDate -> shiftOn(d, WorkMode.SHIFTS, 0, Shift(0, 0), (0L..3L).associate { mon.toEpochDay() + it to Shift(22 * 60, 6 * 60) }).takeIf { d.toEpochDay() !in holiday } }
        assertEquals(mon.plusDays(1).atTime(6, 0), shiftEnd(mon.plusDays(1).atTime(3, 0), away))
        assertEquals(null, shiftEnd(mon.plusDays(3).atTime(3, 0), away))
        assertEquals(mon.plusDays(4).atTime(6, 0), shiftEnd(mon.plusDays(3).atTime(23, 0), away))
        assertEquals(null, shiftEnd(mon.atTime(10, 0)) { shiftOn(it, WorkMode.NONE, 0b1111111, Shift(0, 1440), emptyMap()) })
    }

    @Test fun calculator() {
        fun calc(e: String) = calculate(e)?.let(::formatNumber)
        assertEquals("14", calc("2+3×4"))
        assertEquals("-1,5", calc("−3÷2"))
        assertEquals("0,333333333333", calc("1÷3"))
        assertEquals("25", calc("50%×50"))
        assertEquals("1", calc("0.1+0.2+0.7"))
        assertEquals("6", calc("2×−3+12"))
        assertEquals(null, calc("5÷0"))
        assertEquals(null, calc("5+"))
        assertEquals(null, calc(""))
    }

    @Test fun scientific() {
        fun calc(e: String, deg: Boolean = false) = calculate(e, deg)?.let(::formatNumber)
        assertEquals("20", calc("(2+3)×4"))
        assertEquals("20", calc("4(2+3"))
        assertEquals("-9", calc("−3^2"))
        assertEquals("512", calc("2^3^2"))
        assertEquals("120", calc("5!"))
        assertEquals("4", calc("√(16)"))
        assertEquals("1", calc("sin(90)", deg = true))
        assertEquals("0", calc("sin(180)", deg = true))
        assertEquals("90", calc("asin(1)", deg = true))
        assertEquals("2", calc("log(100)"))
        assertEquals("1", calc("ln(e)"))
        assertEquals("6,28318530718", calc("2π"))
        assertEquals("1E+15", calc("1E+15"))
        assertEquals(null, calc("ln(0)"))
        assertEquals(null, calc("tan(90)", deg = true))
        assertEquals(null, calc("2.5!"))
    }

    @Test fun calculatorKeys() {
        fun type(vararg keys: String) = keys.fold("" to false) { (e, done), k -> pressKey(e, k, done) to (k == "=") }.first
        assertEquals("(2+3)", type("()", "2", "+", "3", "()"))
        assertEquals("sin(", type("1", "=", "sin"))
        assertEquals("2×", type("2", "+", "×"))
        assertEquals("2×−", type("2", "×", "−"))
        assertEquals("", type("1", "sin", "⌫", "⌫"))
        assertEquals("5", type("2", "+", "3", "="))
        assertEquals("5×", type("2", "+", "3", "=", "×"))
        assertEquals("0.", type(","))
        assertEquals("sin⁻¹(0,5", displayExpression("asin(0.5"))
        assertEquals("1.000.000×2,12345", displayExpression("1000000×2.12345"))
        assertEquals("100.000", groupThousands("100000"))
        assertEquals("1.000", groupThousands("1.000"))
        assertEquals("1,5E+15", groupThousands("1,5E+15"))
    }

    @Test fun spokenCalculations() {
        assertEquals("3×4+2", spokenToExpression("3 per 4 più 2"))
        assertEquals("1500÷3", spokenToExpression("1.500 diviso per 3"))
        assertEquals("2.5×4", spokenToExpression("quanto fa 2,5 x 4"))
        assertEquals("√16", spokenToExpression("radice quadrata di 16"))
        assertEquals("2^3", spokenToExpression("due alla tre"))
        assertEquals("10%×200", spokenToExpression("10 per cento di 200"))
        assertEquals("sin30", spokenToExpression("seno di 30"))
        assertEquals("(2+3)×4", spokenToExpression("aperta parentesi 2 + 3 chiusa parentesi per 4"))
        assertEquals("5", calculate(spokenToExpression("seno di 30 per 10")!!, degrees = true)?.let(::formatNumber))
        assertEquals(null, spokenToExpression("ciao"))
    }

    @Test fun birthdays() {
        val (day, year) = parseBirthday("1990-05-12")!!
        assertEquals(java.time.MonthDay.of(5, 12), day); assertEquals(1990, year)
        assertEquals(java.time.MonthDay.of(5, 12) to null, parseBirthday("--05-12"))
        assertEquals(java.time.MonthDay.of(5, 12) to 1990, parseBirthday("19900512"))
        assertEquals(null, parseBirthday("domani"))
        val leap = java.time.MonthDay.of(2, 29)
        assertTrue(isBirthday(java.time.LocalDate.of(2027, 2, 28), leap))
        assertFalse(isBirthday(java.time.LocalDate.of(2028, 2, 28), leap))
        assertTrue(isBirthday(java.time.LocalDate.of(2028, 2, 29), leap))
        assertTrue(isBirthdayTitle("Compleanno di Anna")); assertTrue(isBirthdayTitle("Anna's Birthday"))
        assertFalse(isBirthdayTitle("Riunione"))
        assertEquals(setOf(3L, 7L), parseHiddenBirthdays("20261209:3,7", 20261209))
        assertEquals(emptySet<Long>(), parseHiddenBirthdays("20261208:3,7", 20261209))
        assertEquals(emptySet<Long>(), parseHiddenBirthdays("", 20261209))
    }
}
