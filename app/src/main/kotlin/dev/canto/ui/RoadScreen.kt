package dev.canto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.canto.Lang
import dev.canto.RoadState
import dev.canto.Settings
import dev.canto.SpeechState

/** Hands-free: the card being played, big buttons, and what to play. */
@Composable
fun RoadScreen(
    state: RoadState,
    speech: SpeechState,
    settings: Settings,
    /** Whether the card has a recording on the phone. */
    recorded: Boolean,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onChange: ((Settings) -> Settings) -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(topBar = {
        TopAppBar(title = { Text(strings.road) }, navigationIcon = { IconButton(onBack) { Icon(Icons.Back, strings.back) } })
    }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).padding(bottom = 8.dp)) {
            val lacking = settings.road.filter { speech.lacks(it) && !(it == Lang.Cantonese && settings.recordings && recorded) }
            if (lacking.isNotEmpty()) MissingVoice(lacking.first())
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val card = state.card
                if (card != null) {
                    val front = settings.road.first()
                    val (text, fit) = rememberCardText(card, settings, front, maxWidth - 32.dp, maxHeight, maxHeight)
                    key(card.key, front) {
                        CardPanels(card, front, true, SpeechState(speaking = state.speaking), settings, { _, _ -> onPlay() }, null, text, fit)
                    }
                }
            }
            if (state.silent) {
                Text(strings.silent, Modifier.padding(horizontal = 32.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.error)
            }
            Row(Modifier.fillMaxWidth().height(104.dp), Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                FilledTonalIconButton(onPrevious, Modifier.size(72.dp)) { Icon(Icons.Previous, strings.previous, Modifier.size(32.dp)) }
                FilledIconButton(if (state.playing) onPause else onPlay, Modifier.size(88.dp)) {
                    if (state.playing) Icon(Icons.Pause, strings.pause, Modifier.size(44.dp)) else Icon(Icons.Play, strings.play, Modifier.size(44.dp))
                }
                FilledTonalIconButton(onNext, Modifier.size(72.dp)) { Icon(Icons.Skip, strings.next, Modifier.size(32.dp)) }
            }
            // Without Mandarin on the cards there is nothing to choose.
            if (settings.mandarin) Column(Modifier.padding(horizontal = 24.dp)) {
                val name = strings::lang
                Options(strings.roadPlays, Lang.entries, { it in settings.roadPlays }, name) { lang ->
                    onChange {
                        val plays = if (lang in it.roadPlays) it.roadPlays - lang else it.roadPlays + lang
                        // Without either there would be nothing to hear.
                        if (plays.isEmpty()) it else it.copy(roadPlays = plays)
                    }
                }
                // Keeps its place, so that the card above does not jump.
                Box(Modifier.height(60.dp)) {
                    if (settings.roadPlays.size > 1) {
                        Choice(strings.roadFirst, Lang.entries, settings.roadFirst, name) { lang -> onChange { it.copy(roadFirst = lang) } }
                    }
                }
            }
        }
    }
}
