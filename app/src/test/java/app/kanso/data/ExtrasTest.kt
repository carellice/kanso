package app.kanso.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtrasTest {
    @Test fun matchTime() {
        // TheSportsDB dà l'orario in UTC; senza orario vale la mezzanotte UTC del giorno.
        assertEquals(1_796_924_700_000L, Football.matchTime("2026-12-10T17:45:00", "2026-12-10"))
        assertEquals(1_796_860_800_000L, Football.matchTime("", "2026-12-10"))
        assertNull(Football.matchTime("", ""))
    }

    @Test fun matchState() {
        val kickoff = 1_796_924_700_000L
        val hour = 3_600_000L
        fun m(status: String) = Match("A", "B", "", "", "", kickoff, "", null, null, status = status)
        assertFalse(m("NS").live(kickoff - 1))
        assertTrue(m("NS").live(kickoff + hour)) // dati non ancora aggiornati: iniziata vuol dire in corso
        assertTrue(m("HT").live(kickoff + hour))
        assertTrue(m("FT").over(kickoff + 2 * hour))
        assertFalse(m("FT").live(kickoff + 2 * hour))
        assertTrue(m("2H").over(kickoff + 4 * hour)) // tre ore dopo è finita anche se lo stato non si aggiorna
        assertTrue(m("PST").over(kickoff - hour))
    }

    @Test fun sky() {
        assertEquals(Sky.CLEAR, skyOf(0))
        assertEquals(Sky.PARTLY, skyOf(2))
        assertEquals(Sky.FOG, skyOf(45))
        assertEquals(Sky.RAIN, skyOf(61))
        assertEquals(Sky.RAIN, skyOf(81))
        assertEquals(Sky.SNOW, skyOf(73))
        assertEquals(Sky.STORM, skyOf(95))
    }

    @Test fun teamSearch() {
        assertTrue(matchesTeam("Juventus", "juve"))
        assertTrue(matchesTeam("Inter Milan", "milan"))
        assertTrue(matchesTeam("Juventus", "Squadra del cuore"))
        assertTrue(matchesTeam("Juventus", "la mia squadra"))
        assertTrue(matchesTeam("Juventus", "squadr"))
        assertFalse(matchesTeam("Juventus", "cal"))
        assertFalse(matchesTeam("Juventus", "ju"))
        assertFalse(matchesTeam("Juventus", "whatsapp"))
        assertFalse(matchesTeam("", "squadra"))
    }
}
