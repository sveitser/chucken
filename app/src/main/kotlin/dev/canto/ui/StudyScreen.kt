package dev.canto.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.canto.CantoViewModel
import dev.canto.Card
import dev.canto.Field
import dev.canto.Fsrs
import dev.canto.Lang
import dev.canto.Part
import dev.canto.Problem
import dev.canto.Romanization
import dev.canto.Session
import dev.canto.Settings
import dev.canto.SpeechState
import dev.canto.StudyState
import kotlin.math.ceil

private val STRIP = 190.dp
private val SEAM = 6.dp

private val ENGLISH = Part(Field.English)
private val MANDARIN = Part(Field.Mandarin)
private val PINYIN = Part(Field.Pinyin)
private val NOTE = Part(Field.Note)

@Composable
fun StudyScreen(
    study: StudyState,
    speech: SpeechState,
    settings: Settings,
    onReveal: () -> Unit,
    onGrade: (Boolean) -> Unit,
    onUndo: () -> Unit,
    onSpeak: (Card, Lang) -> Unit,
    onModel: (Card) -> Unit,
    problems: Map<String, Problem>,
    onReport: (Card) -> Unit,
    onMark: (Card, Part) -> Unit,
    onTakeBack: (Card) -> Unit,
    onRemove: () -> Unit,
    onMore: () -> Unit,
    onStats: () -> Unit,
    onBack: () -> Unit,
) {
    Surface(Modifier.fillMaxSize()) {
        val session = study.session ?: return@Surface
        // Ends with the card, so that grading is all it takes to move on.
        var marking by rememberSaveable(session.current?.key, session.done, session.queue.size) { mutableStateOf(false) }
        Column(Modifier.safeDrawingPadding().padding(bottom = 8.dp)) {
            TopBar(session, study.canUndo, onUndo, session.current?.let { it.key in problems }, {
                session.current?.let { if (it.key !in problems) onReport(it) }
                marking = !marking
            }, onRemove, onBack)
            if (speech.lacks(Lang.Cantonese) && !(settings.recordings && session.current?.let { it.person ?: it.model } != null)) MissingVoice()
            val card = session.current
            if (card == null) {
                Done(session, study.moreNew, onMore, onStats, Modifier.weight(1f))
            } else {
                // A new key per showing, so a fresh card starts folded instead of animating back.
                val marks = if (marking) Marks(problems[card.key]?.parts.orEmpty()) { onMark(card, it) } else null
                key(card.key, session.done, session.queue.size) {
                    CardPanels(card, session.front, study.revealed, speech, settings, onSpeak, onModel, marks, Modifier.weight(2f))
                }
                Column(Modifier.weight(1f)) {
                    if (marks != null) MarkBar(marks) { marking = false; onTakeBack(card) }
                    Actions(session, study.revealed, onReveal, onGrade, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TopBar(
    session: Session,
    canUndo: Boolean,
    onUndo: () -> Unit,
    /** Whether the card on screen was reported, or null without one. */
    reported: Boolean?,
    onProblem: () -> Unit,
    onRemove: () -> Unit,
    onBack: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onBack) { Icon(Icons.Back, "Back") }
        val total = session.done + session.queue.size
        LinearProgressIndicator(
            progress = { if (total == 0) 1f else session.done.toFloat() / total },
            modifier = Modifier.weight(1f).height(8.dp),
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            drawStopIndicator = {},
        )
        Text(
            "${session.queue.size} left",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row {
            IconButton(onUndo, enabled = canUndo) { Icon(Icons.Undo, "Undo last grade") }
            if (reported != null) {
                IconButton(onProblem) {
                    if (reported) Icon(Icons.Flagged, "Mark what is wrong", tint = MaterialTheme.colorScheme.error)
                    else Icon(Icons.Flag, "Report a problem")
                }
                IconButton(onRemove) { Icon(Icons.Remove, "Remove from deck") }
            }
        }
    }
}

/** The parts of the reported card marked as wrong, while they can be tapped. */
private class Marks(val parts: Set<Part>, val onMark: (Part) -> Unit)

/** Lets [part] be tapped while marking. It takes no room, so the card keeps its layout. */
@Composable
private fun Modifier.mark(marks: Marks?, part: Part): Modifier {
    if (marks == null) return this
    val on = part in marks.parts
    return clip(RoundedCornerShape(6.dp))
        .background(if (on) MaterialTheme.colorScheme.error else LocalContentColor.current.copy(alpha = 0.1f))
        .toggleable(on, role = Role.Checkbox) { marks.onMark(part) }
}

@Composable
private fun Marks?.ink(part: Part) = if (this != null && part in parts) MaterialTheme.colorScheme.onError else Color.Unspecified

@Composable
private fun MarkBar(marks: Marks, onTakeBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Tap what's wrong", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        val voice = Part(Field.Voice)
        FilterChip(
            voice in marks.parts, { marks.onMark(voice) }, { Text("Voice") },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.error, selectedLabelColor = MaterialTheme.colorScheme.onError,
            ),
        )
        TextButton(onTakeBack) { Text("Unflag") }
    }
}

/** Android has no Cantonese voice until one is downloaded, and nothing else says so. */
@Composable
private fun MissingVoice() {
    val context = LocalContext.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("No Cantonese voice on this phone", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton({ openSpeechSettings(context) }) { Text("Get one") }
        }
    }
}

fun openSpeechSettings(context: Context) {
    // The settings screen has no public constant, but has kept this action since Android 4.
    val settings = Intent("com.android.settings.TTS_SETTINGS")
    val fallback = Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
    try {
        context.startActivity(settings)
    } catch (_: ActivityNotFoundException) {
        context.startActivity(fallback)
    }
}

@Composable
private fun CardPanels(
    card: Card,
    front: Lang,
    revealed: Boolean,
    speech: SpeechState,
    settings: Settings,
    onSpeak: (Card, Lang) -> Unit,
    onModel: (Card) -> Unit,
    marks: Marks?,
    modifier: Modifier,
) {
    val answer = if (front == Lang.Cantonese) Lang.Mandarin else Lang.Cantonese
    fun other(lang: Lang): (() -> Unit)? =
        if (lang == Lang.Cantonese && settings.recordings && card.person != null && card.model != null) ({ onModel(card) }) else null
    // Starts settled, so undo and rotation show the answer at once.
    val fold = remember { Animatable(if (revealed) 1f else 0f) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(revealed) { fold.animateTo(if (revealed) 1f else 0f, spec) }

    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val full = maxHeight
        val strip = if (card.long) full * 0.47f else minOf(STRIP, full * 0.4f)
        val lead = full - (full - strip) * fold.value.coerceIn(0f, 1f)
        val outer = 36.dp
        val seam = 12.dp
        Column {
            val leadShape = if (revealed) RoundedCornerShape(outer, outer, seam, seam) else RoundedCornerShape(outer)
            Panel(front, speech.speaking == front, { onSpeak(card, front) }, Modifier.height(lead), leadShape, card.texts(front, settings), other(front), narrow = revealed) {
                if (revealed) Strip(card, front, settings, marks) else Face(card, front, full, settings, marks)
            }
            val rest = full - lead - SEAM
            if (revealed && rest > 0.dp) {
                Spacer(Modifier.height(SEAM))
                val shape = RoundedCornerShape(seam, seam, outer, outer)
                Panel(answer, speech.speaking == answer, { onSpeak(card, answer) }, Modifier.height(rest), shape, card.texts(answer, settings), other(answer)) {
                    // Sized for its final height, so the text does not grow while the panel does.
                    Face(card, answer, full - strip - SEAM, settings, marks, note = true)
                }
            }
        }
    }
}

/**
 * One language's half of the card. Tapping anywhere on it plays it and holding copies; the speaker mark lights up meanwhile.
 * [onModel] adds a button for hearing the voice model where the panel itself plays a person. It sits
 * beside the mark, or above it when the panel is [narrow] and keeps its text clear of that edge.
 */
@Composable
private fun Panel(
    lang: Lang,
    speaking: Boolean,
    onPlay: () -> Unit,
    modifier: Modifier,
    shape: RoundedCornerShape,
    texts: List<String>,
    onModel: (() -> Unit)? = null,
    narrow: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = langColors(lang)
    Surface(modifier.fillMaxWidth(), shape = shape, color = colors.panel, contentColor = colors.ink) {
        PlayOrCopy("Play ${lang.name}", onPlay, texts, Modifier.fillMaxSize()) {
            content()
            Icon(
                Icons.Speak,
                if (speaking) "Playing" else null,
                Modifier.align(Alignment.BottomEnd).padding(20.dp).size(28.dp),
                tint = if (speaking) colors.button else colors.ink.copy(alpha = 0.45f),
            )
            if (onModel != null) {
                val place = if (narrow) Modifier.padding(end = 10.dp, bottom = 58.dp) else Modifier.padding(end = 58.dp, bottom = 10.dp)
                IconButton(onModel, Modifier.align(Alignment.BottomEnd).then(place)) {
                    Icon(Icons.Model, "Hear the voice model", tint = colors.ink.copy(alpha = 0.7f))
                }
            }
        }
    }
}

/** Several sentences, too much for the panels at the usual sizes. */
private val Card.long get() = cantonese.length > 22

/** A language at full size. */
@Composable
private fun Face(
    card: Card,
    lang: Lang,
    height: Dp,
    settings: Settings,
    marks: Marks?,
    note: Boolean = false,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth - 48.dp
        val showNote = note && card.note.isNotEmpty()
        val english = if (card.english.length > 24) 72.dp else 38.dp
        val taken = 48.dp + 40.dp + (if (showNote) 76.dp else 0.dp) +
            (if (lang == Lang.Mandarin) english + 54.dp else 0.dp)
        val room = (height - taken).coerceAtLeast(80.dp)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(if (card.long) 12.dp else 20.dp, Alignment.CenterVertically),
        ) {
            if (lang == Lang.Cantonese) {
                CantoneseText(card, settings, marks, width, room, 200.dp)
            } else {
                Text(card.english, Modifier.mark(marks, ENGLISH), marks.ink(ENGLISH), style = if (card.long) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium)
                MandarinText(card, settings, marks, width, room, 150.dp)
                // Clear of the speaker mark, which a long card reaches down to.
                val pinyin = if (card.long) 18.sp else 26.sp
                Text(card.pinyin, Modifier.padding(end = 32.dp).mark(marks, PINYIN), marks.ink(PINYIN), fontSize = pinyin, lineHeight = pinyin * 1.25f)
            }
            if (showNote) Text(card.note, Modifier.mark(marks, NOTE), marks.ink(NOTE), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** The front, kept in view above the answer. */
@Composable
private fun Strip(card: Card, lang: Lang, settings: Settings, marks: Marks?) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 24.dp, end = 56.dp), Alignment.CenterStart) {
        val width = maxWidth
        val room = maxHeight - 24.dp
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (lang == Lang.Cantonese) {
                CantoneseText(card, settings, marks, width, room, 48.dp)
            } else {
                Text(card.english, Modifier.mark(marks, ENGLISH), marks.ink(ENGLISH), style = MaterialTheme.typography.titleMedium)
                MandarinText(card, settings, marks, width, room - 64.dp, 42.dp)
                Text(card.pinyin, Modifier.mark(marks, PINYIN), marks.ink(PINYIN), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun CantoneseText(card: Card, settings: Settings, marks: Marks?, width: Dp, height: Dp, max: Dp) {
    val style = hanStyle(settings.font, HONG_KONG)
    val syllables = remember(card, settings.yale) { Romanization.align(card.cantonese, card.jyutping, settings.yale) }
    if (syllables == null) {
        val size = fitGlyphs(listOf(card.cantonese.length), width, (height - 40.dp).coerceAtLeast(40.dp), 0.dp, 1.2f, 0.dp, max)
        val (whole, readings) = Part(Field.Cantonese) to Part(Field.Jyutping)
        Text(card.cantonese, Modifier.mark(marks, whole), marks.ink(whole), style = style, fontSize = size.fixedSp(), lineHeight = (size * 1.2f).fixedSp())
        Text(Romanization.show(card.jyutping, settings.yale), Modifier.mark(marks, readings), marks.ink(readings), style = MaterialTheme.typography.titleLarge)
        return
    }
    // A run of Latin letters is narrower than that many characters.
    val cells = syllables.sumOf { if (it.reading.isEmpty()) ceil(it.text.length * 0.6).toInt() else 1 }
    val size = fitGlyphs(listOf(cells), width, height, 10.dp, CJK_LINE, 30.dp, max)
    val reading = (size * 0.3f).coerceIn(15.dp, 24.dp)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = card.cantonese },
    ) {
        syllables.forEachIndexed { i, syllable ->
            val (character, sound) = Part(Field.Cantonese, i) to Part(Field.Jyutping, i)
            Column(Modifier.alignByBaseline(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(syllable.text, Modifier.mark(marks, character), marks.ink(character), style = style, fontSize = size.fixedSp(), lineHeight = (size * 1.16f).fixedSp(), maxLines = 1)
                val tap = if (syllable.reading.isEmpty()) Modifier else Modifier.mark(marks, sound)
                Text(syllable.reading, tap, marks.ink(sound), fontSize = reading.fixedSp(), lineHeight = (reading * 1.25f).fixedSp(), fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

@Composable
private fun MandarinText(card: Card, settings: Settings, marks: Marks?, width: Dp, height: Dp, max: Dp) {
    val traditional = settings.traditionalMandarin && card.traditional.isNotBlank()
    val text = if (traditional) card.traditional else card.simplified
    val phrases = if (card.long) listOf(text) else text.split(Regex("(?<=[，。？！])(?=.)"))
    val size = fitGlyphs(phrases.map { it.length }, width, height, 0.dp, 1.16f, 0.dp, max)
    Text(
        phrases.joinToString("\n"),
        Modifier.mark(marks, MANDARIN),
        marks.ink(MANDARIN),
        style = hanStyle(settings.font, if (traditional) TAIWAN else MAINLAND).copy(lineBreak = LineBreak.Heading),
        fontSize = size.fixedSp(),
        lineHeight = (size * 1.16f).fixedSp(),
    )
}

/** Characters are already sized to the panel, so they ignore the phone's font scale. */
@Composable
private fun Dp.fixedSp(): TextUnit = with(LocalDensity.current) { this@fixedSp.toSp() }

/** A single line of Noto Sans CJK is this much taller than its size, whatever line height is asked for. */
private const val CJK_LINE = 1.45f

/**
 * The largest character size at which every phrase fits in [width] by [height], where [phrases] holds
 * the number of square cells in each and each starts a new line. [line] is a row's height relative to
 * the size, [reading] the height of the romanization under it. Up to five characters stay on one row
 * and longer phrases on two, since many short rows read badly.
 */
internal fun fitGlyphs(phrases: List<Int>, width: Dp, height: Dp, gap: Dp, line: Float, reading: Dp, max: Dp): Dp {
    val cells = phrases.sum()
    var size = if (max < 100.dp || cells <= 1) max else if (cells == 2) max * 0.75f else max * 0.54f
    while (size > 22.dp) {
        // A hair under the width, as glyph advances round up to whole pixels.
        val perRow = ((width + gap - 1.dp) / (size + gap)).toInt()
        if (perRow > 0 && phrases.all { it <= perRow || it > 5 && it <= perRow * 2 }) {
            val rows = phrases.sumOf { ceil(it.toFloat() / perRow).toInt() }
            if ((size * line + reading) * rows + 8.dp * (rows - 1) <= height) return size
        }
        size -= 1.dp
    }
    return size
}

@Composable
private fun Actions(session: Session, revealed: Boolean, onReveal: () -> Unit, onGrade: (Boolean) -> Unit, modifier: Modifier) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!revealed) {
            val answer = langColors(if (session.front == Lang.Cantonese) Lang.Mandarin else Lang.Cantonese)
            Button(
                onReveal,
                Modifier.weight(1f).fillMaxHeight(),
                shape = RoundedCornerShape(36.dp),
                colors = ButtonDefaults.buttonColors(answer.panel, answer.ink),
            ) {
                Text(
                    if (session.front == Lang.Cantonese) "Show meaning" else "Show Cantonese",
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
            return@Row
        }
        val scheme = MaterialTheme.colorScheme
        val days = remember(session) { Fsrs.intervalDays(session.grade(true).memory) }
        GradeButton("Cross, I missed it", "again soon", Icons.Cross, scheme.errorContainer, scheme.onErrorContainer, Modifier.weight(1f)) {
            haptics.performHapticFeedback(HapticFeedbackType.Reject)
            onGrade(false)
        }
        GradeButton("Tick, I knew it", inDays(days), Icons.Tick, scheme.secondaryContainer, scheme.onSecondaryContainer, Modifier.weight(1f)) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            onGrade(true)
        }
    }
}

internal fun inDays(days: Int) = when {
    days == 1 -> "tomorrow"
    days < 60 -> "in $days days"
    days < 730 -> "in ${days / 30} months"
    else -> "in ${days / 365} years"
}

@Composable
private fun GradeButton(
    description: String,
    caption: String,
    icon: ImageVector,
    container: Color,
    content: Color,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick,
        modifier.fillMaxHeight(),
        shape = RoundedCornerShape(36.dp),
        colors = ButtonDefaults.buttonColors(container, content),
        contentPadding = PaddingValues(8.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, description, Modifier.size(72.dp))
            Text(caption, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Done(session: Session, moreNew: Boolean, onMore: () -> Unit, onStats: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(
            Modifier.fillMaxSize().clip(RoundedCornerShape(36.dp)).background(scheme.secondaryContainer).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            Text("Done for today", style = MaterialTheme.typography.displayMedium, color = scheme.onSecondaryContainer)
            val next = session.reviews.values.filter { it.dueDay > session.day }.minOfOrNull { it.dueDay }
            val cards = when (session.done) {
                0 -> "Nothing is due."
                1 -> "1 card reviewed."
                else -> "${session.done} cards reviewed."
            }
            Text(
                if (next == null) cards else "$cards The next review is ${inDays((next - session.day).toInt())}.",
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSecondaryContainer,
            )
            if (moreNew) {
                Button(
                    onMore,
                    Modifier.heightIn(min = 56.dp),
                    colors = ButtonDefaults.buttonColors(scheme.onSecondaryContainer, scheme.secondaryContainer),
                ) { Text("Learn ${CantoViewModel.MORE} more", style = MaterialTheme.typography.titleMedium) }
            }
            TextButton(onStats, colors = ButtonDefaults.textButtonColors(contentColor = scheme.onSecondaryContainer)) {
                Text("See your stats", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
