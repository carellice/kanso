package app.kanso.data

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

/** Widget disegnati da Kanso. Hanno id negativi, così non si scontrano con quelli di Android. */
enum class KansoWidget(val id: Int, val title: String, val hint: String) {
    SCREEN_TIME(-1, "Tempo schermo", "Tempo e sblocchi di oggi, ora per ora"),
    TOP_APPS(-2, "App più usate", "Dove è andato il tempo oggi"),
    SUMMARY(-3, "Riassunto notifiche", "Le notifiche nel pannello in poche righe, con l'AI");

    companion object { fun of(id: Int) = entries.firstOrNull { it.id == id } }
}

/** Righe della pagina Widget: due widget a metà larghezza di fila stanno affiancati; gli altri occupano una riga. */
fun widgetRows(ids: List<Int>, half: Set<Int>): List<List<Int>> {
    val rows = mutableListOf<List<Int>>()
    var i = 0
    while (i < ids.size) {
        if (ids[i] in half && i + 1 < ids.size && ids[i + 1] in half) { rows += ids.subList(i, i + 2).toList(); i += 2 }
        else { rows += listOf(ids[i]); i++ }
    }
    return rows
}

/** Se la pagina ha qualcosa da mostrare: i widget di Android valgono solo se [installed], non su un altro telefono o senza la loro app. */
fun anyWidget(ids: List<Int>, installed: (Int) -> Boolean) = ids.any { KansoWidget.of(it) != null || installed(it) }

/** I widget di Android ospitati nella pagina Widget. */
object Widgets {
    private const val HOST_ID = 0x4b414e // "KAN"
    private var host: AppWidgetHost? = null

    fun host(context: Context) = host ?: object : AppWidgetHost(context.applicationContext, HOST_ID) {
        override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView = HostView(context)
    }.also { host = it }
    fun manager(context: Context): AppWidgetManager = AppWidgetManager.getInstance(context)
    fun anyVisible(context: Context, ids: List<Int>) = anyWidget(ids) { manager(context).getAppWidgetInfo(it) != null }

    /** Widget in bianco e nero; se non scorrevole, i trascinamenti vanno alla pagina e non al widget. */
    class HostView(context: Context) : AppWidgetHostView(context) {
        var scrollable = true
        private var downX = 0f
        private var downY = 0f
        private val slop = ViewConfiguration.get(context).scaledTouchSlop

        init {
            setLayerType(View.LAYER_TYPE_HARDWARE, Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) })
        }

        // Non scorrevole: oltre la soglia il gesto si toglie ai figli (ricevono CANCEL), i tocchi restano.
        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            if (scrollable) return false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = ev.x; downY = ev.y }
                MotionEvent.ACTION_MOVE -> return abs(ev.x - downX) > slop || abs(ev.y - downY) > slop
            }
            return false
        }

        // Non scorrevole: le liste del widget non possono impedire alla pagina di scorrere.
        override fun requestDisallowInterceptTouchEvent(disallow: Boolean) {
            if (scrollable || !disallow) super.requestDisallowInterceptTouchEvent(disallow)
        }

        // Il widget si ridisegna per la misura che ha davvero.
        @Suppress("DEPRECATION")
        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val d = resources.displayMetrics.density
            val wd = (w / d).toInt()
            val hd = (h / d).toInt()
            if (wd > 0 && hd > 0) updateAppWidgetSize(Bundle(), wd, hd, wd, hd)
        }
    }
}
