package app.kanso.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExtrasTest {
    @Test fun matchTime() {
        // TheSportsDB dà l'orario in UTC; senza orario vale la mezzanotte UTC del giorno.
        assertEquals(1_796_924_700_000L, Football.matchTime("2026-12-10T17:45:00", "2026-12-10"))
        assertEquals(1_796_860_800_000L, Football.matchTime("", "2026-12-10"))
        assertNull(Football.matchTime("", ""))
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
}
