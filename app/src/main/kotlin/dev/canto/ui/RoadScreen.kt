package dev.canto.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.canto.Lang
import dev.canto.RoadState
import dev.canto.Settings
import dev.canto.SpeechState
import kotlin.math.roundToInt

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
        TopAppBar(title = { Text(strings.road(settings.topic)) }, navigationIcon = { IconButton(onBack) { Icon(Icons.Back, strings.back) } })
    }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).padding(bottom = 8.dp)) {
            val lacking = settings.road.filter { speech.lacks(it) && !(it == Lang.Cantonese && settings.recordings && recorded) }
            if (lacking.isNotEmpty()) MissingVoice(lacking.first())
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val card = state.card
                if (card != null) {
                    val front = settings.road.first().side
                    val (text, fit) = rememberCardText(card, settings, front, maxWidth - 32.dp, maxHeight, maxHeight)
                    key(card.key, front) {
                        CardPanels(card, front, true, SpeechState(speaking = state.speaking?.side), settings, { _, _ -> onPlay() }, null, text, fit)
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
            Playlist(settings, onChange)
        }
    }
}

/** The languages in the order they are played. Tap one to play it or not, drag it to move it. */
@Composable
private fun Playlist(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    val saved = settings.roadOrder.filter(settings::speaks)
    // Shown at once, while the settings are still being saved.
    var order by remember(saved) { mutableStateOf(saved) }
    var held by remember { mutableStateOf<Lang?>(null) }
    var dragged by remember { mutableFloatStateOf(0f) }
    val haptics = LocalHapticFeedback.current

    fun move(from: Int, to: Int) {
        if (to !in order.indices || to == from) return
        val new = order.toMutableList().apply { add(to, removeAt(from)) }
        order = new
        onChange { it.orderRoad(new) }
    }

    // The last one is where the phone would take a drag for going back.
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp).systemGestureExclusion()) {
        val gap = 6.dp
        val step = with(LocalDensity.current) { ((maxWidth + gap) / order.size).toPx() }
        val from = order.indexOf(held)
        val to = from + (dragged / step).roundToInt()
        Row(Modifier.height(56.dp), Arrangement.spacedBy(gap), Alignment.CenterVertically) {
            order.forEachIndexed { i, lang ->
                key(lang) {
                    // The others make room. Once the order changes they are where they moved to.
                    val room = key(order) {
                        animateFloatAsState(if (held == null) 0f else if (i in from + 1..to) -step else if (i in to..<from) step else 0f, label = "room").value
                    }
                    val moves = listOfNotNull(
                        CustomAccessibilityAction(strings.earlier) { move(i, i - 1); true }.takeIf { i > 0 },
                        CustomAccessibilityAction(strings.later) { move(i, i + 1); true }.takeIf { i < order.lastIndex },
                    )
                    val drag = rememberDraggableState { delta ->
                        val before = (dragged / step).roundToInt()
                        dragged = (dragged + delta).coerceIn(-i * step, (order.lastIndex - i) * step)
                        if ((dragged / step).roundToInt() != before) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    val plays = lang in settings.road
                    val scheme = MaterialTheme.colorScheme
                    Row(
                        Modifier.weight(1f).height(48.dp)
                            .zIndex(if (lang == held) 1f else 0f)
                            .graphicsLayer { translationX = if (lang == held) dragged else room }
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (plays) scheme.primary else scheme.surfaceContainerHighest)
                            .draggable(
                                drag, Orientation.Horizontal,
                                onDragStarted = { dragged = 0f; held = lang },
                                // A quick flick can end before the screen has been drawn again, so not [to].
                                onDragStopped = { move(i, i + (dragged / step).roundToInt()); held = null; dragged = 0f },
                            )
                            .toggleable(plays, role = Role.Checkbox) { onChange { it.toggleRoad(lang) } }
                            .semantics { customActions = moves }
                            .padding(horizontal = 6.dp),
                        Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
                    ) {
                        val ink = if (plays) scheme.onPrimary else scheme.onSurfaceVariant
                        Icon(Icons.Drag, null, Modifier.size(18.dp), ink.copy(alpha = 0.6f))
                        Text(strings.lang(lang), color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}
