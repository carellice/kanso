package app.kanso.ui

import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Check
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.foundation.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import app.kanso.KansoViewModel
import app.kanso.data.AppEntry
import app.kanso.data.Category
import app.kanso.data.DistractingCategories

/** Lucchetto e app dello spazio privato, nella finestra nascosta della Home. */
@Composable
fun PrivateSpaceContent(vm: KansoViewModel, onLaunch: () -> Unit = {}) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (vm.privateLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, null, Modifier.size(20.dp), tint = K.Muted)
            Spacer(Modifier.width(10.dp))
            Text("Spazio privato", style = MaterialTheme.typography.titleLarge, color = K.Paper, modifier = Modifier.weight(1f))
            Text(
                if (vm.privateLocked) "Sblocca" else "Blocca", style = MaterialTheme.typography.labelLarge, color = K.Paper,
                modifier = Modifier.skin(CircleShape, K.SurfaceHigh, border = Color.Transparent, elevation = 2.dp).pressable { vm.togglePrivate() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        AnimatedVisibility(
            !vm.privateLocked && vm.privateApps.isNotEmpty(),
            enter = fadeIn(tween(300)) + expandVertically(Motion.soft()),
            exit = fadeOut(tween(150)) + shrinkVertically(Motion.soft()),
        ) {
            Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                vm.privateApps.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { app ->
                            Column(Modifier.weight(1f).pressable { vm.launchPrivate(app); onLaunch() }, horizontalAlignment = Alignment.CenterHorizontally) {
                                val icon by produceState(app.icon, app.key) { value = app.loadIcon() }
                                Box(Modifier.size(48.dp)) {
                                    icon?.let { Image(it, null, Modifier.size(48.dp), colorFilter = if (vm.prefs.monochrome) grayscale else null) }
                                }
                                Spacer(Modifier.height(8.dp))
                                AppLabel(app.label, Modifier.padding(horizontal = 2.dp))
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}
