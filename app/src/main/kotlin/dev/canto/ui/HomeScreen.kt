package dev.canto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import dev.canto.CantoViewModel
import dev.canto.Session
import dev.canto.Stats
import dev.canto.StudyState

/** What is left today and what is done today, each a button to more of it. */
@Composable
fun HomeScreen(study: StudyState, stats: Stats?, onStudy: () -> Unit, onMore: () -> Unit, onRoad: () -> Unit, onStats: () -> Unit, onSettings: () -> Unit) {
    Scaffold(topBar = {
        TopAppBar(title = { Text("Canto") }, actions = { IconButton(onSettings) { Icon(Icons.Tune, "Settings") } })
    }) { insets ->
        val session = study.session ?: return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(insets).padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val scheme = MaterialTheme.colorScheme
            val left = session.queue.size
            when {
                left > 0 -> BigButton("Study", scheme.tertiaryContainer, onStudy, Modifier.weight(1.5f)) {
                    Figure("$left", "left today")
                    Text(makeup(session), style = MaterialTheme.typography.bodyLarge)
                }
                study.moreNew -> BigButton("Learn ${CantoViewModel.MORE} more", scheme.secondaryContainer, onMore, Modifier.weight(1.5f)) {
                    Text("Done for today", style = MaterialTheme.typography.displayMedium)
                }
                else -> BigButton(null, scheme.secondaryContainer, {}, Modifier.weight(1.5f)) {
                    Text("Done for today", style = MaterialTheme.typography.displayMedium)
                }
            }
            Surface(onRoad, Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = scheme.surfaceContainerHighest) {
                Row(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Icon(Icons.Road, null)
                    Text("On the road", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    Icon(Icons.Next, null)
                }
            }
            BigButton("Stats", scheme.primaryContainer, onStats, Modifier.weight(1f)) {
                // Kept empty rather than showing a zero that is about to change.
                if (stats != null) {
                    val today = stats.days.last()
                    Figure("${today.reviews}", if (today.reviews == 1) "answer today" else "answers today")
                    Text("${duration(today.millis)}, ${stats.streak}-day streak", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

private fun makeup(session: Session): String {
    val fresh = session.queue.count { it.key !in session.reviews }
    val review = session.queue.size - fresh
    return listOfNotNull("$review to review".takeIf { review > 0 }, "$fresh new".takeIf { fresh > 0 }).joinToString(", ")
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
