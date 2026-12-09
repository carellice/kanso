package app.kanso.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.kanso.KansoViewModel
import app.kanso.data.Birthday
import app.kanso.data.birthdaysOn
import app.kanso.data.key
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.sin

/**
 * I compleanni di oggi in Home, se accesi nelle impostazioni: una scheda con la torta dello stile e i coriandoli
 * che cadono. Senza bottoni e sempre visibile per tutto il giorno, così fa da promemoria per gli auguri; tenendo premuto un
 * compleanno lo si nasconde fino a domani, e la riga «Mostra» lo fa tornare.
 */
@Composable
fun BirthdayCard(vm: KansoViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val on = vm.prefs.showBirthdays
    // Si rilegge tornando in Home: il giorno può essere cambiato, o un contatto modificato.
    val today = remember(vm.returnSignal) { LocalDate.now() }
    val people by produceState(emptyList<Birthday>(), on, today) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        value = if (on && granted) withContext(Dispatchers.IO) { birthdaysOn(context, today) } else emptyList()
    }
    // Tenendo premuto un compleanno lo si nasconde per oggi; «Mostra» li fa tornare.
    val day = key(today)
    val hidden = vm.prefs.hiddenBirthdays(day)
    val shown = people.filter { it.contactId !in hidden }
    val hiddenCount = people.size - shown.size
    fun hide(person: Birthday) {
        vm.prefs.saveHiddenBirthdays(day, hidden + person.contactId)
        vm.toast("${person.name} nascosto per oggi")
    }
    AnimatedVisibility(
        people.isNotEmpty() && !vm.editing, modifier,
        enter = expandVertically(Motion.soft()) + fadeIn(tween(400)) + scaleIn(Motion.soft(), initialScale = 0.9f),
        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(250)),
    ) {
        val shape = RoundedCornerShape(if (K.metro) 0.dp else if (K.nothing) 16.dp else 26.dp)
        Column(
            Modifier.fillMaxWidth().padding(vertical = 8.dp).skin(shape, if (K.dueffe) K.SurfaceHigh else K.Surface, elevation = 4.dp)
                .then(if (shown.isNotEmpty()) Modifier.confetti() else Modifier)
                .then(if (shown.size == 1) Modifier.pressable(onLongClick = { hide(shown[0]) }, pressedScale = 0.98f) {} else Modifier)
                .animateContentSize(Motion.soft())
                .padding(horizontal = 18.dp, vertical = if (shown.isEmpty()) 10.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (shown.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Cake()
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Eyebrow(if (shown.size == 1) "Compleanno oggi" else "${shown.size} compleanni oggi")
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (shown.size == 1) "Fai gli auguri a ${shown[0].name}" else "Ricordati di fare gli auguri",
                            style = MaterialTheme.typography.titleMedium, color = K.Paper, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                shown.forEach { person ->
                    Row(
                        (if (shown.size > 1) Modifier.pressable(onLongClick = { hide(person) }, pressedScale = 0.97f) {} else Modifier).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            if (shown.size > 1) Text(person.name, style = MaterialTheme.typography.bodyLarge, color = K.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            person.age?.let { Text("Compie $it anni", style = MaterialTheme.typography.bodyMedium, color = K.Muted) }
                        }
                    }
                }
            }
            if (hiddenCount > 0) {
                Text(
                    (if (hiddenCount == 1) "Un compleanno nascosto" else "$hiddenCount compleanni nascosti") + " · Mostra",
                    Modifier.pressable(pressedScale = 0.97f) { vm.prefs.saveHiddenBirthdays(day, emptySet()) },
                    style = MaterialTheme.typography.labelMedium, color = K.Muted,
                )
            }
        }
    }
}

/** La torta dello stile in uso, che ondeggia piano come se le candele tremolassero. */
@Composable
private fun Cake() {
    val context = LocalContext.current
    val style = K.style().name.lowercase()
    @android.annotation.SuppressLint("DiscouragedApi")
    val id = remember(style) { context.resources.getIdentifier("classic_${style}_birthday", "drawable", context.packageName) }
    if (id == 0) return
    val t by rememberInfiniteTransition(label = "cake").animateFloat(
        -1f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "sway",
    )
    Image(
        painterResource(id), null,
        Modifier.size(48.dp).graphicsLayer {
            // Nothing: niente molle, la torta sta ferma.
            if (!K.nothing) { rotationZ = t * 4f; scaleX = 1f + t * 0.03f; scaleY = 1f - t * 0.03f }
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
        },
        colorFilter = ColorFilter.tint(if (K.skeuo || K.dueffe) K.Shu else K.Paper),
    )
}

/** Coriandoli che cadono dietro il contenuto della scheda, nei colori dello stile. */
@Composable
private fun Modifier.confetti(): Modifier {
    val t by rememberInfiniteTransition(label = "confetti").animateFloat(
        0f, 1f, infiniteRepeatable(tween(9_000, easing = LinearEasing)), label = "fall",
    )
    val bits = remember { val r = kotlin.random.Random(4); List(26) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    val colors = listOf(K.Shu, K.Matcha, K.Paper, K.Muted)
    return drawBehind {
        bits.forEachIndexed { i, (x, y, spin, speed) ->
            val fall = ((y + t * (1f + speed)) % 1f)
            val cx = x * size.width + sin((t * 6f + spin) * 6.28f) * 10.dp.toPx()
            val cy = fall * (size.height + 16.dp.toPx()) - 8.dp.toPx()
            val color = colors[i % colors.size].copy(alpha = 0.18f + 0.22f * (1f - fall))
            rotate(t * 720f * (spin - 0.5f) + spin * 360f, Offset(cx, cy)) {
                // Metro e Nothing: tasselli quadrati e punti; gli altri stili striscioline di carta.
                when {
                    K.nothing -> drawCircle(color, 2.dp.toPx(), Offset(cx, cy))
                    K.metro -> drawRect(color, Offset(cx - 3.dp.toPx(), cy - 3.dp.toPx()), Size(6.dp.toPx(), 6.dp.toPx()))
                    else -> drawRect(color, Offset(cx - 4.dp.toPx(), cy - 1.5.dp.toPx()), Size(8.dp.toPx(), 3.dp.toPx()))
                }
            }
        }
    }
}
