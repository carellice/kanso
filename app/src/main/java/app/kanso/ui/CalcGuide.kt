package app.kanso.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChangeHistory
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kanso.data.CalcGuide
import app.kanso.data.GuideSection
import app.kanso.data.GuideTopic
import app.kanso.data.displayExpression
import app.kanso.data.searchGuide

private fun sectionIcon(id: String): ImageVector = when (id) {
    "base" -> Icons.Rounded.Calculate
    "percent" -> Icons.Rounded.Percent
    "power" -> Icons.Rounded.Functions
    "combo" -> Icons.Rounded.Casino
    "log" -> Icons.Rounded.ShowChart
    "trig" -> Icons.Rounded.ChangeHistory
    "plane" -> Icons.Rounded.CropSquare
    "solid" -> Icons.Rounded.ViewInAr
    else -> Icons.Rounded.Straighten
}

/**
 * La guida della calcolatrice, dall'icona in alto a sinistra: i capitoli di matematica, geometria e unità di misura,
 * con la ricerca su tutte le voci. "Prova" porta l'esempio sul display; "Tieni a vista" la fissa sopra la calcolatrice.
 */
@Composable
fun CalcGuideScreen(onClose: () -> Unit, onPin: (GuideTopic) -> Unit, onTry: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val section = CalcGuide.firstOrNull { it.id == open }
    val searching = query.isNotBlank()
    BackHandler {
        when {
            searching -> query = ""
            section != null -> open = null
            else -> onClose()
        }
    }
    Column(Modifier.fillMaxSize().backdrop(cloth = true).statusBarsPadding().sideInsetsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(start = 24.dp, end = 16.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow(if (section != null && !searching) "Guida" else "Calcolatrice")
                Text(
                    if (section != null && !searching) section.title else "Guida",
                    style = MaterialTheme.typography.headlineMedium, color = K.Paper,
                )
            }
            if (section != null && !searching) {
                IconCircle(Icons.AutoMirrored.Rounded.ArrowBack, "Capitoli") { open = null }
                Spacer(Modifier.width(12.dp))
            }
            IconCircle(Icons.Rounded.Close, "Chiudi la guida", onClick = onClose)
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                FieldBox(query, { query = it }, "Cerca: area del cerchio, sconto, pollici…")
                Icon(Icons.Rounded.Search, null, Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(20.dp), tint = K.Muted)
            }
        }
        AnimatedContent(
            Triple(searching, open, query.takeIf { searching }), Modifier.weight(1f),
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) }, label = "guide",
        ) { (find, id, _) ->
            val pad = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)
            val chapter = CalcGuide.firstOrNull { it.id == id }
            when {
                find -> {
                    val results = remember(query) { searchGuide(query) }
                    if (results.isEmpty()) Text(
                        "Nessuna voce per «${query.trim()}». Prova con un'altra parola, per esempio area, IVA o litri.",
                        style = MaterialTheme.typography.bodyLarge, color = K.Muted, modifier = Modifier.padding(24.dp),
                    ) else LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(results, key = { (s, t) -> s.id + t.title }) { (s, t) -> TopicCard(t, s.title, onPin, onTry) }
                    }
                }
                chapter != null -> LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Text(chapter.subtitle, style = MaterialTheme.typography.bodyMedium, color = K.Muted, modifier = Modifier.padding(horizontal = 8.dp)) }
                    items(chapter.topics, key = { it.title }) { TopicCard(it, null, onPin, onTry) }
                }
                else -> LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(CalcGuide, key = { it.id }) { s -> SectionRow(s) { open = s.id } }
                }
            }
        }
    }
}

private val cardShape @Composable get() = RoundedCornerShape(if (K.metro) 0.dp else 22.dp)

@Composable
private fun SectionRow(section: GuideSection, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().skin(cardShape, elevation = 3.dp).pressable(pressedScale = 0.98f, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(K.Shu.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(sectionIcon(section.id), null, Modifier.size(22.dp), tint = K.Shu)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(section.title, style = MaterialTheme.typography.titleMedium, color = K.Paper)
            Text(section.subtitle, style = MaterialTheme.typography.bodyMedium, color = K.Muted)
        }
        Text("${section.topics.size}", style = MaterialTheme.typography.labelMedium, color = K.Faint)
        Icon(Icons.Rounded.ChevronRight, null, tint = K.Muted)
    }
}

/** Una voce: titolo, spiegazione, formule in un riquadro incassato e l'esempio da provare. Nella ricerca, sopra, il capitolo. */
@Composable
private fun TopicCard(topic: GuideTopic, chapter: String?, onPin: (GuideTopic) -> Unit, onTry: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().skin(cardShape, elevation = 3.dp).padding(horizontal = 20.dp, vertical = 18.dp)) {
        chapter?.let { Eyebrow(it); Spacer(Modifier.height(4.dp)) }
        Text(topic.title, style = MaterialTheme.typography.titleLarge, color = K.Paper)
        Spacer(Modifier.height(6.dp))
        Text(topic.text, style = MaterialTheme.typography.bodyMedium, color = K.Muted)
        if (topic.formulas.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.fillMaxWidth().skin(RoundedCornerShape(if (K.metro) 0.dp else 16.dp), K.SurfaceHigh, inset = true).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                topic.formulas.forEach { Text(it, style = MaterialTheme.typography.titleSmall, color = K.Paper) }
            }
        }
        topic.example?.let { example ->
            Spacer(Modifier.height(12.dp))
            GuideAction(Icons.Rounded.PlayArrow, "Prova: ${displayExpression(example)}") { onTry(example) }
        }
        Spacer(Modifier.height(if (topic.example != null) 2.dp else 12.dp))
        GuideAction(Icons.Rounded.PushPin, "Tieni a vista sulla calcolatrice") { onPin(topic) }
    }
}

@Composable
private fun GuideAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).pressable(pressedScale = 0.96f, onClick = onClick).padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = K.Shu)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = K.Shu)
    }
}

/**
 * La voce fissata dalla guida, sopra il display: titolo, formule e spiegazione restano a vista mentre si inseriscono i dati.
 * Scorre se è lunga; il tocco sul titolo riapre la guida, la X la toglie.
 */
@Composable
fun PinnedTopicCard(topic: GuideTopic, bodyHeight: Dp, onOpen: () -> Unit, onUnpin: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().skin(cardShape, elevation = 3.dp).padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(CircleShape).pressable(pressedScale = 0.98f, onClick = onOpen).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PushPin, null, Modifier.size(16.dp), tint = K.Shu)
                Spacer(Modifier.width(8.dp))
                Text(topic.title, style = MaterialTheme.typography.titleMedium, color = K.Paper, maxLines = 1)
            }
            IconCircle(Icons.Rounded.Close, "Togli la voce fissata", onClick = onUnpin)
        }
        Column(Modifier.animateContentSize(Motion.soft()).heightIn(max = bodyHeight).verticalScroll(rememberScrollState()).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            topic.formulas.forEach { Text(it, style = MaterialTheme.typography.titleSmall, color = K.Paper) }
            Text(topic.text, style = MaterialTheme.typography.bodyMedium, color = K.Muted)
        }
    }
}
