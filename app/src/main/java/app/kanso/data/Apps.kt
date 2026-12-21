package app.kanso.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.provider.Telephony
import android.util.LruCache
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import java.io.File
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppEntry(val pkg: String, val label: String, val category: Category)

/** Categorie che Kanso considera a rischio distrazione: l'attesa prima dell'apertura è più lunga. */
val DistractingCategories = setOf(Category.SOCIAL, Category.VIDEO, Category.GIOCHI, Category.SHOPPING)

class AppsRepository(internal val context: Context) {
    private val pm = context.packageManager
    private val icons = LruCache<String, ImageBitmap>(200)
    private val monoIcons = LruCache<String, ImageBitmap>(50)
    private val sources = HashMap<String, String>()

    /** Un'app aggiornata cambia cartella (sourceDir): le sue icone salvate sono vecchie, si rileggono. */
    private fun forgetIfUpdated(pkg: String, dir: String?) {
        val old = synchronized(sources) { sources.put(pkg, dir ?: "") }
        if (old != null && old != dir) { icons.remove(pkg); monoIcons.remove(pkg) }
    }

    suspend fun load(): List<AppEntry> = withContext(Dispatchers.IO) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .onEach { forgetIfUpdated(it.packageName, it.applicationInfo.sourceDir) }
            .map {
                val label = it.loadLabel(pm).toString()
                AppEntry(it.packageName, label, categorize(it.packageName, label, it.applicationInfo.category))
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    /** Manufacturer apps without a standard intent (notably calculators). */
    suspend fun systemRoles(apps: List<AppEntry>): Map<Slot, String> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<Slot, String>()
        for (app in apps) {
            val role = packageRole(app.pkg) ?: when (app.label.lowercase()) {
                "calcolatrice", "calculator", "calcolatore" -> Slot.CALCULATOR
                "orologio", "clock" -> Slot.ALARM
                "galleria", "gallery" -> Slot.GALLERY
                else -> continue
            }
            if (role in result) continue
            val flags = runCatching { pm.getApplicationInfo(app.pkg, 0).flags }.getOrNull() ?: continue
            if (flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0) result[role] = app.pkg
        }
        result
    }

    /** Telefono, Messaggi, Fotocamera, Galleria, Mappe: le app predefinite del telefono, se presenti. */
    fun essentials(): List<String> = listOfNotNull(
        resolve(Intent(Intent.ACTION_DIAL)),
        Telephony.Sms.getDefaultSmsPackage(context) ?: resolve(Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:"))),
        resolve(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) ?: resolve(Intent(MediaStore.ACTION_IMAGE_CAPTURE)),
        resolve(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)),
        resolve(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS))
            ?: resolve(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0"))),
    ).distinct()

    // "android" è il selettore di sistema: vuol dire che non c'è un'app predefinita.
    internal fun resolve(intent: Intent): String? =
        pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it != "android" }

    fun launchIntent(pkg: String): Intent? = pm.getLaunchIntentForPackage(pkg)

    suspend fun icon(pkg: String): ImageBitmap? {
        icons.get(pkg)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching { pm.getApplicationIcon(pkg).toBitmap(168, 168).asImageBitmap() }.getOrNull()?.also { icons.put(pkg, it) }
        }
    }

    fun cachedIcon(pkg: String): ImageBitmap? = icons.get(pkg)
    fun cachedMonoIcon(pkg: String): ImageBitmap? = monoIcons.get(pkg)

    /**
     * L'icona monocromatica di un'app, come quelle delle notifiche: una maschera da colorare col tema.
     * Il livello monocromatico dell'icona adattiva (Android 13+), altrimenti l'icona di una sua notifica,
     * salvata la prima volta che la si vede. Null se non ce n'è nessuna: si mostra l'iniziale.
     */
    suspend fun monoIcon(pkg: String): ImageBitmap? {
        monoIcons.get(pkg)?.let { return it }
        return withContext(Dispatchers.IO) {
            val saved = File(context.cacheDir, "mono/$pkg.png")
            runCatching {
                adaptiveMonochrome(pkg)
                    ?: NotificationCollector.active()?.firstOrNull { it.packageName == pkg }?.notification?.smallIcon?.loadDrawable(context)
                        ?.toBitmap(MONO, MONO, Bitmap.Config.ARGB_8888)?.also { b ->
                            saved.parentFile?.mkdirs()
                            saved.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        }
                    ?: saved.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
            }.getOrNull()?.asImageBitmap()?.also { monoIcons.put(pkg, it) }
        }
    }

    private fun adaptiveMonochrome(pkg: String): Bitmap? {
        if (Build.VERSION.SDK_INT < 33) return null
        val layer = (pm.getApplicationIcon(pkg) as? AdaptiveIconDrawable)?.monochrome ?: return null
        // Il livello è di 108 unità e se ne vedono le 72 centrali: si disegna più grande e si tiene il centro.
        return Bitmap.createBitmap(MONO, MONO, Bitmap.Config.ARGB_8888).also {
            layer.setBounds(-MONO / 4, -MONO / 4, MONO * 5 / 4, MONO * 5 / 4)
            layer.draw(Canvas(it))
        }
    }

    private companion object { const val MONO = 96 }
}
