package dev.canto.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.canto.Contour
import dev.canto.Trend
import dev.canto.Drill
import dev.canto.Hearing
import dev.canto.Lang
import dev.canto.Picked
import dev.canto.Settings
import dev.canto.ToneStats

/** How well each tone is told apart, in one of the ways to practise. */
@Composable
fun ToneStatsScreen(stats: ToneStats?, settings: Settings, onTone: (Int) -> Unit, onBack: () -> Unit) = Page(strings.tones, onBack) {
    if (stats == null) return@Page
    var drill by rememberSaveable { mutableStateOf(settings.drill) }
    val hearing = stats.of(drill)
    Choice("", Drill.entries, drill, strings::drill) { drill = it }
    AllTones(hearing)
    Panel {
        Text(strings.eachTone, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        hearing.tones.forEachIndexed { i, trend -> Tone(i + 1, trend, settings) { onTone(i + 1) } }
    }
}

@Composable
private fun Page(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Scaffold(topBar = {
    TopAppBar(title = { Text(title) }, navigationIcon = { IconButton(onBack) { Icon(Icons.Back, strings.back) } })
}) { insets ->
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets).padding(16.dp), Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun AllTones(hearing: Hearing) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(36.dp), color = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(strings.right, style = MaterialTheme.typography.titleMedium)
            val now = hearing.all.now
            if (now == null) return@Column Text(strings.tonesLater, style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("$now%", Modifier.alignByBaseline(), style = MaterialTheme.typography.displayLarge)
                Text(strings.ofLast(hearing.all.count), Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyLarge)
            }
            val points = hearing.all.points
            val (since, was) = points.first()
            // One day is no line.
            if (points.size > 1) {
                Text(strings.percentOn(was, date(since)), style = MaterialTheme.typography.bodyLarge)
                Growth(points, strings.percents(was, date(since), now), top = 100, guide = hearing.guess to strings.guessing(hearing.guess)) { "$it%" }
            } else Text(strings.guessing(hearing.guess), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** One tone: how it goes, how it went, and how well it is told now. */
@Composable
private fun Tone(tone: Int, trend: Trend, settings: Settings, onClick: () -> Unit) {
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).heightIn(min = 56.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Contours(listOf(line(tone, settings)))
        Column(Modifier.weight(1f)) {
            Text("$tone", style = MaterialTheme.typography.titleMedium)
            Text(strings.toneNames[tone - 1], style = MaterialTheme.typography.bodySmall, color = soft)
        }
        Lines(listOf(Triple("", trend, soft)), Modifier.size(64.dp, 32.dp).clearAndSetSemantics {}, labels = false)
        Text(trend.now?.let { "$it%" } ?: "–", Modifier.width(56.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End)
        Icon(Icons.Next, null, tint = soft)
    }
}

@Composable
private fun line(tone: Int, settings: Settings) =
    Contour.all[tone - 1] to (toneColors.of(Lang.Cantonese, tone).takeIf { settings.toneColors } ?: MaterialTheme.colorScheme.onSurface)

/** One tone in all ways to practise, and what it is mistaken for. */
@Composable
fun OneToneScreen(stats: ToneStats?, tone: Int, settings: Settings, onBack: () -> Unit) = Page(strings.toneTitle(tone), onBack) {
    if (stats == null) return@Page
    val scheme = MaterialTheme.colorScheme
    // Pink and cyan are as light as each other, so to some they look the same. The mix is what tells them apart then.
    val cyan = lerp(scheme.primary, scheme.surfaceContainer, if (scheme.surface.luminance() < 0.5f) 0.5f else 0.3f)
    val all = Drill.entries.map { drill ->
        Triple(strings.drill(drill), stats.of(drill).tones[tone - 1], when (drill) { Drill.Sounds -> scheme.tertiary; Drill.Words -> scheme.onSurface; Drill.Sentences -> cyan })
    }
    Panel {
        for ((name, trend, color) in all) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(color, CircleShape))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                val was = trend.points.firstOrNull()?.takeIf { trend.points.size > 1 }
                val detail = if (was != null) strings.percentOn(was.second, date(was.first)) else if (trend.now != null) strings.ofLast(trend.count) else strings.tonesLater
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
            Text(trend.now?.let { "$it%" } ?: "–", style = MaterialTheme.typography.headlineMedium)
        }
    }
    val drawn = all.filter { it.second.points.size > 1 }
    if (drawn.isNotEmpty()) Panel {
        Text(strings.rightOverTime, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        val described = drawn.map { (name, trend) -> name + ": " + strings.percents(trend.points.first().second, date(trend.points.first().first), trend.now!!) }.joinToString()
        Lines(drawn, Modifier.fillMaxWidth().height(180.dp).padding(top = 8.dp).semantics { contentDescription = described }, labels = true)
        Row(Modifier.fillMaxWidth().padding(start = SCALE).clearAndSetSemantics {}, Arrangement.SpaceBetween) {
            Text(date(drawn.minOf { it.second.points.first().first }), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Text(strings.today, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        }
    }
    val picked = Drill.entries.map { it to stats.of(it).picked[tone - 1] }.filter { it.second.isNotEmpty() }
    for ((drill, choices) in picked) Panel {
        Text(strings.pickedFor(tone, drill), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        for (choice in choices) Choice(choice, settings)
    }
    if (picked.isEmpty()) Panel {
        Text(strings.pickedFor(tone, settings.drill), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        Text(strings.pickedLater, style = MaterialTheme.typography.bodyLarge)
    }
}

/** What was chosen, with a bar for how often. */
@Composable
private fun Choice(choice: Picked, settings: Settings) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Contours(choice.tones.map { line(it, settings) })
        Text("${choice.tones.joinToString(" / ")} ${strings.toneName(choice.tones)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Box(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth((choice.percent / 100f).coerceAtLeast(0.02f)).height(16.dp).background(if (choice.right) scheme.primary else scheme.onSurfaceVariant, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)))
        }
        Text("${choice.percent}%", Modifier.width(44.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End)
    }
}

private val SCALE = 44.dp

/** Percent over time, with a scale and names if there is room for [labels]. */
@Composable
private fun Lines(trends: List<Triple<String, Trend, Color>>, modifier: Modifier, labels: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val small = MaterialTheme.typography.labelMedium
    Canvas(modifier) {
        val drawn = trends.filter { it.second.points.isNotEmpty() }
        if (drawn.isEmpty()) return@Canvas
        val dot = if (labels) 5.dp.toPx() else 4.dp.toPx()
        val left = if (labels) SCALE.toPx() else 0f
        val (first, last) = drawn.minOf { it.second.points.first().first } to drawn.maxOf { it.second.points.last().first }
        fun y(percent: Int) = size.height - dot - (size.height - 2 * dot) * percent / 100
        fun at(point: Pair<Long, Int>) = Offset(if (last == first) size.width - dot else left + dot + (size.width - left - 2 * dot) * (point.first - first) / (last - first), y(point.second))
        if (labels) for (percent in listOf(0, 50, 100)) {
            drawLine(scheme.outlineVariant, Offset(left, y(percent)), Offset(size.width, y(percent)), 1.dp.toPx())
            val text = measurer.measure("$percent%", small.copy(color = scheme.onSurfaceVariant))
            drawText(text, topLeft = Offset(left - 8.dp.toPx() - text.size.width, y(percent) - text.size.height / 2))
        }
        for ((_, trend, color) in drawn) {
            val line = Path().apply { trend.points.forEachIndexed { i, point -> at(point).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
            drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(scheme.surfaceContainer, dot + 2.dp.toPx(), at(trend.points.last()))
            drawCircle(color, dot, at(trend.points.last()))
        }
        var free = 0f
        if (labels) drawn.sortedByDescending { it.second.now }.forEachIndexed { i, (name, trend) ->
            val text = measurer.measure(name, small.copy(color = scheme.onSurface))
            val end = at(trend.points.last())
            // The upper one above its line, the others below and never on each other.
            val above = i == 0 && end.y - dot - 6.dp.toPx() - text.size.height >= 0
            val wanted = if (above) end.y - dot - 6.dp.toPx() - text.size.height else maxOf(free, end.y + dot + 6.dp.toPx()).coerceAtMost(size.height - text.size.height * (drawn.size - i))
            val corner = Offset(size.width - text.size.width, wanted)
            free = wanted + text.size.height
            // On ground of its own, as a steep line would run through it.
            drawRoundRect(scheme.surfaceContainer.copy(alpha = 0.85f), corner - Offset(4.dp.toPx(), 0f), Size(text.size.width + 8.dp.toPx(), text.size.height.toFloat()), CornerRadius(4.dp.toPx()))
            drawText(text, topLeft = corner)
        }
    }
}
