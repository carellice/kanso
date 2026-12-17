package app.kanso.ui

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kanso.KansoViewModel
import app.kanso.data.EventKind
import app.kanso.data.dayKey
import app.kanso.data.eventUri
import app.kanso.data.isBirthdayTitle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Gli impegni di oggi in Home, se accesi nelle impostazioni: una scheda come quella dei compleanni, con gli impegni in
 * un carosello da scorrere. Con l'agenda illustrata ognuno ha l'icona del suo tipo. Un impegno finito sparisce da solo.
 */
@Composable
fun TodayEventsCard(vm: KansoViewModel, modifier: Modifier = Modifier) {
    // vm.now scatta ogni minuto: gli impegni appena finiti escono dal carosello.
    val now = vm.now
    val events = remember(vm.agenda, now / 60_000) {
        val today = dayKey(now, false)
        vm.agenda.filter { it.day == today && (it.allDay || it.end > now) }
    }.let { list ->
        // Con i compleanni accesi, quelli di oggi stanno già nella loro scheda: qui non si ripetono.
        if (!vm.prefs.showBirthdays) list else list.filterNot { isBirthdayTitle(it.title) || vm.kindOf(it) == EventKind.COMPLEANNO }
    }
    AnimatedVisibility(
        vm.prefs.showTodayEvents && vm.hasCalendarAccess && events.isNotEmpty() && !vm.editing, modifier,
        enter = expandVertically(Motion.soft()) + fadeIn(tween(400)) + scaleIn(Motion.soft(), initialScale = 0.9f),
        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(250)),
    ) {
        val shape = RoundedCornerShape(if (K.metro) 0.dp else if (K.nothing) 16.dp else 26.dp)
        Column(
            Modifier.fillMaxWidth().padding(vertical = 8.dp).skin(shape, if (K.dueffe) K.SurfaceHigh else K.Surface, elevation = 4.dp)
                .padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Eyebrow(if (events.size == 1) "Un impegno oggi" else "${events.size} impegni oggi", Modifier.padding(horizontal = 18.dp))
            val state = rememberLazyListState()
            LazyRow(
                state = state,
                flingBehavior = rememberSnapFlingBehavior(state),
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(events, key = { "${it.id}-${it.begin}" }) { e ->
                    val live = !e.allDay && e.begin <= now && now < e.end
                    val kind = vm.kindOf(e)
                    Row(
                        Modifier.width(if (events.size == 1) 300.dp else 250.dp).animateItem()
                            .skin(RoundedCornerShape(20.dp), if (live) K.SurfaceHigh else K.Ink.copy(alpha = 0.25f),
                                border = if (live) K.Shu.copy(alpha = 0.5f) else if (kind != null) Color(e.color).readable().copy(alpha = 0.35f) else K.Line)
                            .pressable(pressedScale = 0.97f, onLongClick = { vm.kindPicker = e }) { vm.start(Intent(Intent.ACTION_VIEW, eventUri(e.id))) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (kind != null) KindBadge(kind, 36.dp, color = Color(e.color).readable())
                        else Box(Modifier.size(36.dp).clip(CircleShape).background(Color(e.color).readable().copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Event, null, Modifier.size(20.dp), tint = Color(e.color).readable())
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.title, style = MaterialTheme.typography.titleSmall, color = K.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                when {
                                    e.allDay -> "Tutto il giorno"
                                    live -> "In corso · fino alle ${time.format(Date(e.end))}"
                                    else -> "${time.format(Date(e.begin))} – ${time.format(Date(e.end))}"
                                } + if (e.location.isNotBlank()) " · ${e.location}" else "",
                                style = MaterialTheme.typography.labelMedium, color = if (live) K.Shu else K.Muted,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val time = SimpleDateFormat("HH:mm", Locale.ITALIAN)
