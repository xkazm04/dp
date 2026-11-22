package io.github.xkazm04.dp.ui.standup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.table.LightTable
import kotlinx.coroutines.launch

/**
 * The stand-up stage: the room goes dark, the table grows to room scale, and Glim walks the morning deck card by card.
 * Next, back, exit; exit returns to the same windows.
 */
@Composable
fun Standup() {
    val site by BlueprintStore.site.collectAsState()
    val index by BlueprintStore.standup.collectAsState()
    val navigator = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()
    val s = site ?: return
    val cards = s.bundle.morning.cards
    val card = cards.getOrNull(index) ?: return

    // Each card that names a place focuses it, so the big table shows what Glim is talking about.
    LaunchedEffect(card.id) { s.roomOfCard(card)?.let { BlueprintStore.focusRoom(it) } }

    Box(Modifier.fillMaxSize()) {
        LightTable(Modifier.fillMaxSize(), span = 2.4f, interactive = false)
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp).width(760.dp)
                .clip(RoundedCornerShape(28.dp)).background(Palette.paper.copy(alpha = 0.92f)).padding(28.dp)
        ) {
            Text("Stand-up · ${index + 1} of ${cards.size}", fontSize = 15.sp, color = Palette.inkQuiet)
            s.bundle.morning.sample?.let { Text(it, fontSize = 13.sp, color = Palette.watch) }
            Spacer(Modifier.height(6.dp))
            Text(card.headline, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Palette.ink)
            Spacer(Modifier.height(8.dp))
            card.lines.forEach { Text(it.text, fontSize = 17.sp, color = Palette.ink) }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Button(onClick = { BlueprintStore.standupStep(-1, cards.size) }, enabled = index > 0) { Text("Back") }
                Button(onClick = { BlueprintStore.standupStep(1, cards.size) }, enabled = index < cards.size - 1) { Text("Next") }
                Button(onClick = { scope.launch { navigator.closeStage() } }) { Text("Exit to desk") }
            }
        }
    }
}
