package dev.canto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.canto.DayStats
import dev.canto.Kind
import dev.canto.Stats
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun StatsScreen(stats: Stats?, onBack: () -> Unit) {
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Stats") },
            navigationIcon = { IconButton(onBack) { Icon(Icons.Back, "Back") } },
        )
    }) { insets ->
        if (stats == null) return@Scaffold
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Vocabulary(stats)
            val today = stats.days.last()
            Tiles(
                Triple("Cards studied", "${stats.studied}", "of ${"%,d".format(Locale.ENGLISH, stats.kinds.values.sumOf { it.second })}"),
                Triple("Time studied", duration(stats.millis), "${duration(today.millis)} today"),
            )
            Tiles(
                Triple("Streak", if (stats.streak == 1) "1 day" else "${stats.streak} days", if (today.reviews > 0) "Today included" else "Not studied today"),
                Triple("Knew it", if (stats.reviews == 0) "–" else "${(100.0 * stats.ticks / stats.reviews).roundToInt()}%", "of ${stats.reviews} answers"),
            )
            Tiles(
                Triple("Solid", "${stats.solid}", "known for 3+ weeks"),
                Triple("Due by tomorrow", "${stats.dueTomorrow}", "cards to review"),
            )
            Days(stats.days)
            Kinds(stats.kinds)
        }
    }
}

@Composable
private fun Vocabulary(stats: Stats) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(36.dp), color = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Estimated vocabulary", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${stats.words}", Modifier.alignByBaseline(), style = MaterialTheme.typography.displayLarge)
                Text(if (stats.words == 1) "word" else "words", Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineSmall)
            }
            Text(
                "They make up about ${(100 * stats.speech).roundToInt()}% of everyday Hong Kong speech.",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/** Two figures side by side: label, value, detail. */
@Composable
private fun Tiles(vararg tiles: Triple<String, String, String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.forEach { (label, value, detail) ->
            Panel(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.headlineMedium)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(modifier, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
    }
}

/** Answers per day. The figures belong to the chosen day, today at first. */
@Composable
private fun Days(days: List<DayStats>) {
    var chosen by rememberSaveable { mutableStateOf(days.last().day) }
    val day = days.find { it.day == chosen } ?: days.last()
    val scheme = MaterialTheme.colorScheme
    val most = days.maxOf { it.reviews }.coerceAtLeast(1)
    Panel {
        Text("Answers a day", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        Text("${name(day, days)}: ${answers(day)}, ${duration(day.millis)}", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(120.dp)) {
            days.forEach { d ->
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(d == day, interactionSource = null, indication = null) { chosen = d.day }
                        .semantics { contentDescription = "${name(d, days)}: ${answers(d)}" },
                    Alignment.BottomCenter,
                ) {
                    if (d.reviews > 0) {
                        Box(
                            Modifier.width(16.dp).fillMaxHeight((d.reviews.toFloat() / most).coerceAtLeast(0.04f))
                                .background(if (d == day) scheme.primary else scheme.primary.copy(alpha = 0.45f), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = scheme.outlineVariant)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            listOf(days.first(), days.last()).forEach {
                Text(name(it, days), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Kinds(kinds: Map<Kind, Pair<Int, Int>>) {
    Panel {
        Text("Deck covered", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        kinds.forEach { (kind, count) ->
            val name = when (kind) { Kind.Sentence -> "Sentences"; Kind.Word -> "Words"; Kind.Slang -> "Slang"; Kind.Own -> "Your own" }
            Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text("${count.first} of ${count.second}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LinearProgressIndicator(
                    progress = { count.first.toFloat() / count.second },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    drawStopIndicator = {},
                )
            }
        }
    }
}

private fun answers(day: DayStats) = if (day.reviews == 1) "1 answer" else "${day.reviews} answers"

private fun name(day: DayStats, days: List<DayStats>) =
    if (day == days.last()) "Today" else LocalDate.ofEpochDay(day.day).format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))

internal fun duration(millis: Long): String {
    val minutes = (millis / 60_000.0).roundToInt()
    return when {
        millis == 0L -> "0 min"
        minutes == 0 -> "under 1 min"
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}
