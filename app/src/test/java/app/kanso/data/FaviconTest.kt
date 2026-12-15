package app.kanso.data

import org.junit.Assert.assertEquals
import org.junit.Test

class FaviconTest {
    @Test fun largestDeclaredSize() {
        assertEquals(512, Favicon.bestSize("192x192 512x512"))
        assertEquals(32, Favicon.bestSize("32X32"))
        assertEquals(0, Favicon.bestSize("any"))
        assertEquals(0, Favicon.bestSize(null))
    }
}
