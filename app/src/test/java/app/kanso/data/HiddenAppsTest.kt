package app.kanso.data

import org.junit.Assert.*
import org.junit.Test

class HiddenAppsTest {
    private val camera = AppEntry("demo.camera", "Fotocamera", Category.ALTRO)
    private val photos = AppEntry("demo.gallery", "Foto", Category.ALTRO)
    private val installed = listOf(camera, photos)

    @Test fun hiddenAppsNeverReachSearchOrCategories() {
        val visible = visibleApps(installed, setOf(camera.pkg))
        assertTrue(matchApps(visible, "fotocamera").isEmpty())
        assertTrue(matchApps(visible, "camera").isEmpty())
        assertEquals(listOf(photos), matchApps(visible, "foto"))
        assertEquals(listOf(photos), visible.groupBy { it.category }[Category.ALTRO])
        assertEquals(installed, visibleApps(installed, emptySet()))
        assertTrue(visibleApps(installed, installed.map { it.pkg }.toSet()).isEmpty())
    }

    @Test fun hiddenBeforeResultLimitAndByPackage() {
        val sameLabel = (1..7).map { photos.copy(pkg = "gallery$it") }
        val visible = visibleApps(sameLabel, sameLabel.take(6).map { it.pkg }.toSet())
        assertEquals(sameLabel.takeLast(1), matchApps(visible, "foto"))
    }

    @Test fun editingHomePreservesHiddenTiles() {
        val old = listOf("a", "secret", "b")
        assertEquals(listOf("b", "secret", "a"), keepHidden(old, listOf("b","a"), setOf("secret")))
        assertEquals(listOf("secret"), keepHidden(old, emptyList(), setOf("secret")))
    }
}
