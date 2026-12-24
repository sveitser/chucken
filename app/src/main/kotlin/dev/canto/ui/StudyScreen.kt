package dev.canto.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.canto.CantoViewModel
import dev.canto.Card
import dev.canto.Fsrs
import dev.canto.Lang
import dev.canto.Romanization
import dev.canto.Session
import dev.canto.Settings
import dev.canto.SpeechState
import dev.canto.StudyState
import kotlin.math.ceil

private val STRIP = 190.dp
private val SEAM = 6.dp

@Composable
fun StudyScreen(
    study: StudyState,
    speech: SpeechState,
    settings: Settings,
    onReveal: () -> Unit,
    onGrade: (Boolean) -> Unit,
    onUndo: () -> Unit,
    onSpeak: (Card, Lang) -> Unit,
    onMore: () -> Unit,
    onSettings: () -> Unit,
) {
    Surface(Modifier.fillMaxSize()) {
        val session = study.session ?: return@Surface
        Column(Modifier.safeDrawingPadding().padding(bottom = 8.dp)) {
            TopBar(session, study.canUndo, onUndo, onSettings)
            if (speech.lacks(Lang.Cantonese)) MissingVoice()
            val card = session.current
            if (card == null) {
                Done(session, study.moreNew, onMore, Modifier.weight(1f))
            } else {
                // A new key per showing, so a fresh card starts folded instead of animating back.
                key(card.key, session.done, session.queue.size) {
                    CardPanels(card, session.front, study.revealed, speech, settings, onSpeak, Modifier.weight(1f))
                }
                Actions(session, study.revealed, onReveal, onGrade)
            }
        }
    }
}

@Composable
private fun TopBar(session: Session, canUndo: Boolean, onUndo: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onUndo, enabled = canUndo) { Icon(Icons.Undo, "Undo last grade") }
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
        IconButton(onSettings) { Icon(Icons.Tune, "Settings") }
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
    modifier: Modifier,
) {
    val answer = if (front == Lang.Cantonese) Lang.Mandarin else Lang.Cantonese
    // Starts settled, so undo and rotation show the answer at once.
    val fold = remember { Animatable(if (revealed) 1f else 0f) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(revealed) { fold.animateTo(if (revealed) 1f else 0f, spec) }

    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val full = maxHeight
        val strip = minOf(STRIP, full * 0.4f)
        val lead = full - (full - strip) * fold.value.coerceIn(0f, 1f)
        val outer = 36.dp
        val seam = 12.dp
        Column {
            val leadShape = if (revealed) RoundedCornerShape(outer, outer, seam, seam) else RoundedCornerShape(outer)
            Panel(front, Modifier.height(lead), leadShape) {
                if (revealed) Strip(card, front, speech, settings, onSpeak) else Face(card, front, full, speech, settings, onSpeak)
            }
            val rest = full - lead - SEAM
            if (revealed && rest > 0.dp) {
                Spacer(Modifier.height(SEAM))
                Panel(answer, Modifier.height(rest), RoundedCornerShape(seam, seam, outer, outer)) {
                    // Sized for its final height, so the text does not grow while the panel does.
                    Face(card, answer, full - strip - SEAM, speech, settings, onSpeak, note = true)
                }
            }
        }
    }
}

@Composable
private fun Panel(lang: Lang, modifier: Modifier, shape: RoundedCornerShape, content: @Composable () -> Unit) {
    val colors = langColors(lang)
    Surface(modifier.fillMaxWidth(), shape = shape, color = colors.panel, contentColor = colors.ink, content = content)
}

/** A language at full size. */
@Composable
private fun Face(
    card: Card,
    lang: Lang,
    height: Dp,
    speech: SpeechState,
    settings: Settings,
    onSpeak: (Card, Lang) -> Unit,
    note: Boolean = false,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth - 48.dp
        val showNote = note && card.note.isNotEmpty()
        val english = if (card.english.length > 24) 72.dp else 38.dp
        val taken = 48.dp + 56.dp + 40.dp + (if (showNote) 76.dp else 0.dp) +
            (if (lang == Lang.Mandarin) english + 54.dp else 0.dp)
        val room = (height - taken).coerceAtLeast(80.dp)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            if (lang == Lang.Cantonese) {
                CantoneseText(card, settings, width, room, 200.dp)
            } else {
                Text(card.english, style = MaterialTheme.typography.headlineMedium)
                MandarinText(card, settings, width, room, 150.dp)
                Text(card.pinyin, fontSize = 26.sp, lineHeight = 32.sp)
            }
            if (showNote) Text(card.note, style = MaterialTheme.typography.bodyLarge)
            val colors = langColors(lang)
            Button(
                onClick = { onSpeak(card, lang) },
                modifier = Modifier.height(56.dp),
                colors = ButtonDefaults.buttonColors(colors.button, colors.onButton),
                contentPadding = ButtonDefaults.contentPaddingFor(56.dp, hasStartIcon = true),
            ) {
                Icon(Icons.Speak, null)
                Spacer(Modifier.width(10.dp))
                Text(if (speech.speaking == lang) "Playing" else lang.name, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** The front, kept in view above the answer. */
@Composable
private fun Strip(card: Card, lang: Lang, speech: SpeechState, settings: Settings, onSpeak: (Card, Lang) -> Unit) {
    Row(
        Modifier.fillMaxHeight().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val width = maxWidth
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (lang == Lang.Cantonese) {
                    CantoneseText(card, settings, width, 150.dp, 48.dp)
                } else {
                    Text(card.english, style = MaterialTheme.typography.titleMedium)
                    MandarinText(card, settings, width, 96.dp, 42.dp)
                    Text(card.pinyin, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        val colors = langColors(lang)
        FilledIconButton(
            onClick = { onSpeak(card, lang) },
            modifier = Modifier.size(56.dp),
            colors = IconButtonDefaults.filledIconButtonColors(colors.button, colors.onButton),
        ) {
            Icon(Icons.Speak, if (speech.speaking == lang) "Playing" else "Play ${lang.name}")
        }
    }
}

@Composable
private fun CantoneseText(card: Card, settings: Settings, width: Dp, height: Dp, max: Dp) {
    val style = hanStyle(settings.font, HONG_KONG)
    val syllables = remember(card, settings.yale) { Romanization.align(card.cantonese, card.jyutping, settings.yale) }
    if (syllables == null) {
        val size = fitGlyphs(card.cantonese.length, width, (height - 40.dp).coerceAtLeast(40.dp), 0.dp, 0f, max)
        Text(card.cantonese, style = style, fontSize = size.fixedSp(), lineHeight = (size * 1.2f).fixedSp())
        Text(Romanization.show(card.jyutping, settings.yale), style = MaterialTheme.typography.titleLarge)
        return
    }
    // A run of Latin letters is narrower than that many characters.
    val cells = syllables.sumOf { if (it.reading.isEmpty()) ceil(it.text.length * 0.6).toInt() else 1 }
    val size = fitGlyphs(cells, width, height, 10.dp, 0.36f, max)
    val reading = (size * 0.3f).coerceIn(15.dp, 24.dp)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = card.cantonese },
    ) {
        syllables.forEach { syllable ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(syllable.text, style = style, fontSize = size.fixedSp(), lineHeight = (size * 1.16f).fixedSp(), maxLines = 1)
                Text(syllable.reading, fontSize = reading.fixedSp(), lineHeight = (reading * 1.25f).fixedSp(), fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

@Composable
private fun MandarinText(card: Card, settings: Settings, width: Dp, height: Dp, max: Dp) {
    val traditional = settings.traditionalMandarin && card.traditional.isNotBlank()
    val text = if (traditional) card.traditional else card.simplified
    val size = fitGlyphs(text.length, width, height, 0.dp, 0f, max)
    Text(
        text,
        style = hanStyle(settings.font, if (traditional) TAIWAN else MAINLAND).copy(lineBreak = LineBreak.Heading),
        fontSize = size.fixedSp(),
        lineHeight = (size * 1.16f).fixedSp(),
    )
}

/** Characters are already sized to the panel, so they ignore the phone's font scale. */
@Composable
private fun Dp.fixedSp(): TextUnit = with(LocalDensity.current) { this@fixedSp.toSp() }

/**
 * The largest character size at which [count] square cells fill [width] by [height].
 * [reading] is the height of the line under each character relative to its size.
 * Up to four characters stay on one line, since splitting a short word reads badly.
 */
internal fun fitGlyphs(count: Int, width: Dp, height: Dp, gap: Dp, reading: Float, max: Dp): Dp {
    val cap = if (count <= 1) max else if (count == 2) max * 0.75f else max * 0.54f
    var size = if (max < 100.dp) max else cap
    while (size > 22.dp) {
        // A hair under the width, as glyph advances round up to whole pixels.
        val perRow = ((width + gap - 1.dp) / (size + gap)).toInt()
        if (perRow >= 1) {
            val rows = ceil(count.toFloat() / perRow).toInt()
            val tall = size * (1.16f + reading) * rows + 8.dp * (rows - 1)
            if (tall <= height && (rows == 1 || count > 4)) return size
        }
        size -= 1.dp
    }
    return size
}

@Composable
private fun Actions(session: Session, revealed: Boolean, onReveal: () -> Unit, onGrade: (Boolean) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp).height(112.dp),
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
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, description, Modifier.size(44.dp))
            Text(caption, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun Done(session: Session, moreNew: Boolean, onMore: () -> Unit, modifier: Modifier) {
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
                    Modifier.height(56.dp),
                    colors = ButtonDefaults.buttonColors(scheme.onSecondaryContainer, scheme.secondaryContainer),
                ) { Text("Learn ${CantoViewModel.MORE} more", style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}
