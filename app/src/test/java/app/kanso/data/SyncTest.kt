package app.kanso.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncTest {
    @Test fun linkBecomesConfigUrl() {
        assertEquals("http://192.168.1.10:8790/api/abc123/config", Sync.normalize("http://192.168.1.10:8790/abc123"))
        assertEquals("http://192.168.1.10:8790/api/abc123/config", Sync.normalize(" 192.168.1.10:8790/abc123/ "))
        assertEquals("https://casa.ts.net/api/abc123/config", Sync.normalize("https://casa.ts.net/abc123"))
    }

    @Test(expected = IllegalArgumentException::class) fun linkWithoutCode() { Sync.normalize("http://192.168.1.10:8790") }
}
