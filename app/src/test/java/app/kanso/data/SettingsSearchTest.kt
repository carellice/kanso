package app.kanso.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {
    @Test fun findsByPrefixAccentsAndTypos() {
        assertTrue(SettingsSearch.matches("", "Meteo"))
        assertTrue(SettingsSearch.matches("tor", "Pulsanti rapidi torcia suoneria"))
        assertTrue(SettingsSearch.matches("citta", "Meteo città posizione"))
        assertTrue(SettingsSearch.matches("impronta pin", "Blocco app pin impronta volto"))
        assertTrue(SettingsSearch.matches("suonera", "Pulsanti rapidi suoneria"))
        assertTrue(SettingsSearch.matches("tema di", "Aspetto stile tema"))
        assertFalse(SettingsSearch.matches("meteo", "Blocco app pin impronta"))
        assertFalse(SettingsSearch.matches("torcia meteo", "Pulsanti rapidi torcia"))
    }
}
