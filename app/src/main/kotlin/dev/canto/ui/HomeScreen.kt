package dev.canto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.canto.RecordingsState
import dev.canto.Session
import dev.canto.Stats
import dev.canto.Study
import dev.canto.StudyState
import dev.canto.Topic

/** What is left today and what is done today, each a button to more of it. */
@Composable
fun HomeScreen(
    study: StudyState,
    stats: Stats?,
    /** The only one studied, or null for all. */
    topic: Topic?,
    /** Null when they are not wanted. */
    recordings: RecordingsState?,
    onDownload: () -> Unit,
    onStudy: () -> Unit,
    onMore: () -> Unit,
    onTopics: () -> Unit,
    onTones: () -> Unit,
    onRoad: () -> Unit,
    onStats: () -> Unit,
    onSettings: () -> Unit,
) {
    Scaffold(topBar = {
        TopAppBar(title = { Text("Chucken") }, actions = { IconButton(onSettings) { Icon(Icons.Tune, strings.settings) } })
    }) { insets ->
        val session = study.session ?: return@Scaffold
        BoxWithConstraints(Modifier.fillMaxSize().padding(insets)) {
            Column(
                // Fills the screen, and scrolls where large text needs more than that.
                Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).height(IntrinsicSize.Min).padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val scheme = MaterialTheme.colorScheme
                val left = session.queue.size
                when {
                    left > 0 -> BigButton(strings.study, scheme.tertiaryContainer, onStudy, Modifier.weight(1.5f)) {
                        Figure("$left", strings.left)
                        Text(makeup(session), style = MaterialTheme.typography.bodyLarge)
                    }
                    study.moreNew -> BigButton(strings.learnMore(Study.MORE), scheme.secondaryContainer, onMore, Modifier.weight(1.5f)) {
                        Text(strings.done, style = MaterialTheme.typography.displayMedium)
                    }
                    else -> BigButton(null, scheme.secondaryContainer, {}, Modifier.weight(1.5f)) {
                        Text(strings.done, style = MaterialTheme.typography.displayMedium)
                    }
                }
                if (recordings != null && recordings.missing > 0) DownloadButton(recordings, onDownload)
                WideButton(Icons.Topic, topic?.let(strings::topic) ?: strings.allTopics, onTopics)
                WideButton(Icons.Tones, strings.tones, onTones)
                WideButton(Icons.Road, strings.road, onRoad)
                BigButton(strings.stats, scheme.primaryContainer, onStats, Modifier.weight(1f)) {
                    // Kept empty rather than showing a zero that is about to change.
                    if (stats != null) {
                        val today = stats.days.last()
                        Figure("${today.reviews}", strings.answersToday(today.reviews))
                        Text(strings.today(duration(today.millis), stats.streak), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DownloadButton(recordings: RecordingsState, onDownload: () -> Unit) {
    Surface(onDownload, Modifier.fillMaxWidth(), enabled = !recordings.busy, shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Icon(Icons.Download, null)
            RecordingsStatus(recordings, MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
internal fun WideButton(icon: ImageVector, text: String, onClick: () -> Unit) {
    Surface(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Icon(icon, null)
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Icon(Icons.Next, null)
        }
    }
}

/** What the download button says. */
@Composable
internal fun RecordingsStatus(state: RecordingsState, title: TextStyle, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(strings.getRecordings, style = title)
        Text(
            when {
                state.busy -> strings.downloading(state.have.size, state.all)
                state.failed -> strings.downloadFailed
                else -> strings.recordingsSize(state.missing, state.missingMegabytes)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.busy) {
            LinearProgressIndicator({ state.have.size.toFloat() / state.all }, Modifier.fillMaxWidth().padding(top = 6.dp), trackColor = MaterialTheme.colorScheme.outlineVariant, drawStopIndicator = {})
        }
    }
}

@Composable
private fun makeup(session: Session): String {
    val fresh = session.queue.count { it.key !in session.reviews }
    return strings.makeup(session.queue.size - fresh, fresh)
}

@Composable
private fun Figure(value: String, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(value, Modifier.alignByBaseline(), style = MaterialTheme.typography.displayLarge)
        Text(label, Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineSmall)
    }
}

/** A panel that is one button. Without an [action] it only informs. */
@Composable
private fun BigButton(action: String?, color: Color, onClick: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    Surface(
        onClick, modifier.fillMaxWidth(), enabled = action != null, shape = RoundedCornerShape(36.dp),
        color = color, contentColor = MaterialTheme.colorScheme.contentColorFor(color),
    ) {
        Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
            if (action != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(action, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                    Icon(Icons.Next, null)
                }
            }
        }
    }
}
