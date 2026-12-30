package dev.canto.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import dev.canto.DayStats
import dev.canto.Stats
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun StatsScreen(stats: Stats?, onBack: () -> Unit, onTones: () -> Unit = {}) {
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(strings.stats) },
            navigationIcon = { IconButton(onBack) { Icon(Icons.Back, strings.back) } },
        )
    }) { insets ->
        if (stats == null) return@Scaffold
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Vocabulary(stats)
            WideButton(Icons.Tones, strings.tones, onTones)
            val today = stats.days.last()
            Tiles(
                Triple(strings.studied, "${stats.studied}", strings.ofCards(stats.cards)),
                Triple(strings.time, duration(stats.millis), strings.timeToday(duration(today.millis))),
            )
            Tiles(
                Triple(strings.streak, strings.days(stats.streak), if (today.reviews > 0) strings.todayIncluded else strings.todayMissing),
                Triple(strings.knew, if (stats.reviews == 0) "–" else "${(100.0 * stats.ticks / stats.reviews).roundToInt()}%", strings.ofAnswers(stats.reviews)),
            )
            Tiles(
                Triple(strings.solid, "${stats.solid}", strings.solidDetail),
                Triple(strings.due, "${stats.dueTomorrow}", strings.dueDetail),
            )
            Days(stats.days)
        }
    }
}

@Composable
private fun Vocabulary(stats: Stats) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(36.dp), color = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(strings.vocabulary, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${stats.words}", Modifier.alignByBaseline(), style = MaterialTheme.typography.displayLarge)
                Text(strings.words(stats.words), Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineSmall)
            }
            Text(
                strings.share((100 * stats.speech).roundToInt()),
                style = MaterialTheme.typography.bodyLarge,
            )
            // One day is no line.
            if (stats.growth.size > 1) Growth(stats.growth, strings.growth(stats.growth.first().second, date(stats.growth.first().first), stats.growth.last().second)) { "$it ${strings.words(it)}" }
            else Text(strings.growthLater, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** A number by day. Touching the graph picks a day, today at first. [guide] is a line at a height, with what it says. */
@Composable
internal fun Growth(points: List<Pair<Long, Int>>, described: String, top: Int = points.maxOf { it.second }, guide: Pair<Int, String>? = null, value: @Composable (Int) -> String) {
    var chosen by remember(points) { mutableIntStateOf(points.lastIndex) }
    val ink = LocalContentColor.current
    val panel = MaterialTheme.colorScheme.tertiaryContainer
    val (first, last) = points.first().first to points.last().first
    val measurer = rememberTextMeasurer()
    val small = MaterialTheme.typography.labelMedium.copy(color = ink)
    Canvas(
        Modifier.fillMaxWidth().padding(top = 16.dp).height(120.dp)
            .semantics { contentDescription = described }
            .pointerInput(points) {
                fun pick(x: Float) {
                    val day = first + x / size.width * (last - first)
                    chosen = points.indices.minBy { abs(points[it].first - day) }
                }
                awaitEachGesture {
                    pick(awaitFirstDown().position.x)
                    // Sideways only, so that the page still scrolls.
                    horizontalDrag(awaitHorizontalTouchSlopOrCancellation(currentEvent.changes.first().id) { change, _ -> change.consume() }?.id ?: return@awaitEachGesture) {
                        pick(it.position.x)
                        it.consume()
                    }
                }
            },
    ) {
        val dot = 5.dp.toPx()
        val most = top.coerceAtLeast(1)
        fun at(i: Int) = Offset(
            dot + (size.width - 2 * dot) * (points[i].first - first) / (last - first),
            size.height - (size.height - 2 * dot) * points[i].second / most,
        )
        val line = Path().apply { points.indices.forEach { i -> at(i).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
        val area = Path().apply {
            addPath(line)
            lineTo(at(points.lastIndex).x, size.height)
            lineTo(at(0).x, size.height)
            close()
        }
        drawPath(area, ink.copy(alpha = 0.1f))
        drawLine(ink.copy(alpha = 0.3f), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        if (guide != null) {
            val y = size.height - (size.height - 2 * dot) * guide.first / most
            drawLine(ink.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
            val text = measurer.measure(guide.second, small)
            // Below the line, or above it where there is no room.
            drawText(text, topLeft = Offset(size.width - text.size.width, if (y + text.size.height <= size.height) y else y - text.size.height))
        }
        drawPath(line, ink, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val mark = at(chosen)
        if (chosen != points.lastIndex) drawLine(ink.copy(alpha = 0.3f), Offset(mark.x, 0f), Offset(mark.x, size.height), 1.dp.toPx())
        drawCircle(panel, dot + 2.dp.toPx(), mark)
        drawCircle(ink, dot, mark)
    }
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, Arrangement.SpaceBetween) {
        val style = MaterialTheme.typography.labelMedium
        Text(date(first), style = style)
        if (chosen != points.lastIndex) {
            val (day, number) = points[chosen]
            Text("${date(day)}: ${value(number)}", style = MaterialTheme.typography.labelLarge)
        }
        Text(strings.today, style = style)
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
internal fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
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
        Text(strings.answersADay, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        Text("${name(day, days)}: ${strings.answers(day.reviews)}, ${duration(day.millis)}", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(120.dp)) {
            days.forEach { d ->
                val described = "${name(d, days)}: ${strings.answers(d.reviews)}"
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(d == day, interactionSource = null, indication = null) { chosen = d.day }
                        .semantics { contentDescription = described },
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
internal fun date(day: Long) = LocalDate.ofEpochDay(day).let { strings.day(it.monthValue, it.dayOfMonth) }

@Composable
private fun name(day: DayStats, days: List<DayStats>) =
    if (day == days.last()) strings.today else date(day.day)

@Composable
internal fun duration(millis: Long) = strings.duration((millis / 60_000.0).roundToInt(), millis > 0)
