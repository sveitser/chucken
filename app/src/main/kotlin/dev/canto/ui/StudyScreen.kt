package dev.canto.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isUnspecified
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.canto.Card
import dev.canto.Faded
import dev.canto.Field
import dev.canto.Lang
import dev.canto.Part
import dev.canto.Problem
import dev.canto.Session
import dev.canto.Settings
import dev.canto.Shows
import dev.canto.Snippet
import dev.canto.SpeechState
import dev.canto.Study
import dev.canto.StudyState
import dev.canto.TonePractice
import kotlinx.coroutines.launch

private val ENGLISH = Part(Field.English)
private val MANDARIN = Part(Field.Mandarin)
private val PINYIN = Part(Field.Pinyin)
private val NOTE = Part(Field.Note)

@Composable
fun StudyScreen(
    study: StudyState,
    /** Asked in place of the next card while [StudyState.asking], once it is there. */
    tones: TonePractice?,
    onTone: (Int) -> Unit,
    speech: SpeechState,
    settings: Settings,
    /** Whether the card has a recording on the phone. */
    recorded: Boolean,
    lookup: Lookup,
    onReveal: () -> Unit,
    onGrade: (Boolean) -> Unit,
    onUndo: () -> Unit,
    onSpeak: (Card, Lang) -> Unit,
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
        // The syllable that was tapped to look it up.
        var tapped by rememberSaveable(session.current?.key) { mutableStateOf<Int?>(null) }
        var marking by rememberSaveable(session.current?.key, session.done, session.queue.size) { mutableStateOf(false) }
        val picture = rememberGraphicsLayer()
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        Column(Modifier.safeDrawingPadding().padding(bottom = 8.dp)) {
            // Only with the answer, as it is there to be asked about.
            val onShare = { scope.launch { share(context, picture) }; Unit }.takeIf { study.revealed }
            TopBar(session, study.canUndo && !study.asking, onUndo, onShare, session.current?.takeIf { !study.asking }?.let { it.key in problems }, {
                session.current?.let { if (it.key !in problems) onReport(it) }
                marking = !marking
            }, onRemove, onBack)
            val silent = speech.lacks(Lang.Cantonese) && !(settings.recordings && recorded)
            if (!study.asking && silent) MissingVoice(Lang.Cantonese)
            val card = session.current
            if (study.asking) {
                if (tones != null) ToneAsked(tones, settings, speech, onSpeak, onTone, Modifier.weight(1f))
            } else if (card == null) {
                Done(session, study.nextReview, study.moreNew, onMore, onStats, Modifier.weight(1f))
            } else {
                // A new key per showing, so a fresh card starts folded instead of animating back.
                val marks = if (marking) Marks(problems[card.key]?.parts.orEmpty()) { onMark(card, it) } else null
                // What cannot be heard has to be read.
                val faded = study.faded.takeIf { !silent }
                BoxWithConstraints(Modifier.weight(1f)) {
                    val (text, fit) = rememberCardText(card, settings, session.front, maxWidth - 32.dp, maxHeight * 2 / 3, min(maxHeight * 0.8f, maxHeight - 130.dp), fades = faded != null)
                    Column {
                        key(card.key, session.done, session.queue.size) {
                            // Not before the answer shows, as it would give it away.
                            Box(Modifier.pictured(picture, MaterialTheme.colorScheme.surface)) {
                                CardPanels(card, session.front, study.revealed, speech, settings, onSpeak, marks, text, fit, onLookUp = { tapped = it }, faded = faded)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            if (marks != null) MarkBar(marks) { marking = false; onTakeBack(card) }
                            Actions(session, study.revealed, study.wait, faded, onReveal, onGrade, Modifier.weight(1f))
                        }
                    }
                }
                tapped?.let { WordSheet(card, it, lookup, settings) { tapped = null } }
            }
        }
    }
}

@Composable
private fun TopBar(
    session: Session,
    canUndo: Boolean,
    onUndo: () -> Unit,
    /** Null while there is no answer to show. */
    onShare: (() -> Unit)?,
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
        IconButton(onBack) { Icon(Icons.Back, strings.back) }
        val total = session.done + session.queue.size
        LinearProgressIndicator(
            progress = { if (total == 0) 1f else session.done.toFloat() / total },
            modifier = Modifier.weight(1f).height(8.dp),
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            drawStopIndicator = {},
        )
        Text(
            strings.leftToday(session.queue.size),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row {
            IconButton(onUndo, enabled = canUndo) { Icon(Icons.Undo, strings.undo) }
            if (reported != null) {
                IconButton(onProblem) {
                    if (reported) Icon(Icons.Flagged, strings.markWrong, tint = MaterialTheme.colorScheme.error)
                    else Icon(Icons.Flag, strings.report)
                }
                IconButton({ onShare?.invoke() }, enabled = onShare != null) { Icon(Icons.Share, strings.share) }
                IconButton(onRemove) { Icon(Icons.Remove, strings.remove) }
            }
        }
    }
}

/** The parts of the reported card marked as wrong, while they can be tapped. */
internal class Marks(val parts: Set<Part>, val onMark: (Part) -> Unit)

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
        Text(strings.tapWrong, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        val voice = Part(Field.Voice)
        FilterChip(
            voice in marks.parts, { marks.onMark(voice) }, { Text(strings.voice) },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.error, selectedLabelColor = MaterialTheme.colorScheme.onError,
            ),
        )
        TextButton(onTakeBack) { Text(strings.unflag) }
    }
}

/** Android may lack a voice until one is downloaded, and nothing else says so. */
@Composable
internal fun MissingVoice(lang: Lang) {
    val context = LocalContext.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(strings.noVoice(lang), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton({ openSpeechSettings(context) }) { Text(strings.getVoice) }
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
internal fun CardPanels(
    card: Card,
    front: Lang,
    revealed: Boolean,
    speech: SpeechState,
    settings: Settings,
    onSpeak: (Card, Lang) -> Unit,
    marks: Marks?,
    text: CardText,
    fit: Fit,
    /** Given the syllable tapped, once the answer shows. */
    onLookUp: ((Int) -> Unit)? = null,
    /** Whether the tone that [text] asks for may show. */
    told: Boolean = true,
    /** What of the Cantonese does not show before the answer does. */
    faded: Faded? = null,
    /** Nothing shows, as the question is what is heard. */
    onlyHeard: Boolean = false,
    /** What does show of it then: how it is read without the tone, and that there are others [around] it. */
    syllable: String? = null,
    around: Snippet.Stretch? = null,
) {
    val answer = if (front == Lang.Cantonese) Lang.Mandarin else Lang.Cantonese
    // Starts settled, so undo and rotation show the answer at once.
    val fold = remember { Animatable(if (revealed) 1f else 0f) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(revealed) { fold.animateTo(if (revealed) 1f else 0f, spec) }

    val lead = fit.panels - (fit.panels - fit.strip) * fold.value.coerceIn(0f, 1f)
    val outer = 36.dp
    val seam = 12.dp
    Column(Modifier.height(fit.panels).fillMaxWidth().padding(horizontal = 16.dp)) {
        val leadShape = if (revealed) RoundedCornerShape(outer, outer, seam, seam) else RoundedCornerShape(outer)
        Panel(front, speech.speaking == front, { onSpeak(card, front) }.takeIf { settings.speaks(front) }, Modifier.height(lead), leadShape,
            // Not what is hidden.
            texts = if (onlyHeard || faded != null && !revealed && faded.shows != Shows.Everything) emptyList() else if (told) card.texts(front, settings) else listOf(card.cantonese),
            stage = faded.takeIf { !revealed },
            mark = !onlyHeard,
        ) {
            if (revealed) Strip(card, front, text, fit.lead, marks, onLookUp, faded)
            else if (onlyHeard || faded?.shows == Shows.Sound) Ear(speech.speaking == front, syllable, around)
            else Face(card, front, text, fit.front, marks, null, told, faded)
        }
        val rest = fit.panels - lead - SEAM
        if (revealed && rest > 0.dp) {
            Spacer(Modifier.height(SEAM))
            val shape = RoundedCornerShape(seam, seam, outer, outer)
            Panel(answer, speech.speaking == answer, { onSpeak(card, answer) }.takeIf { settings.speaks(answer) }, Modifier.height(rest), shape, card.texts(answer, settings)) {
                // Sized for its final height, so the text does not grow while the panel does.
                Face(card, answer, text, fit.answer, marks, onLookUp)
            }
        }
    }
}

/**
 * One language's half of the card. Tapping anywhere on it plays it and holding copies; the speaker mark lights up meanwhile.
 */
@Composable
private fun Panel(
    lang: Lang,
    speaking: Boolean,
    /** Null when it has no voice. */
    onPlay: (() -> Unit)?,
    modifier: Modifier,
    shape: RoundedCornerShape,
    texts: List<String>,
    /** Says how much of the card shows. */
    stage: Faded? = null,
    /** Shows that it speaks. */
    mark: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = langColors(lang)
    Surface(modifier.fillMaxWidth(), shape = shape, color = colors.panel, contentColor = colors.ink) {
        PlayOrCopy(strings.playLang(lang), onPlay, texts, Modifier.fillMaxSize()) {
            content()
            if (stage != null) Stage(stage, Modifier.align(Alignment.BottomStart))
            if (onPlay != null && mark && stage?.shows != Shows.Sound) Icon(
                Icons.Speak,
                if (speaking) strings.playing else null,
                Modifier.align(Alignment.BottomEnd).padding(20.dp).size(28.dp),
                tint = if (speaking) colors.button else colors.ink.copy(alpha = 0.45f),
            )
        }
    }
}

/** How much is left to read, as a bar and in words. */
@Composable
private fun Stage(faded: Faded, modifier: Modifier) {
    val ink = LocalContentColor.current
    // As high as the speaker mark next to it.
    Row(modifier.padding(start = 24.dp, bottom = 20.dp, end = 60.dp).height(28.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Canvas(Modifier.size(72.dp, 10.dp)) {
            val line = 2.dp.toPx()
            drawRoundRect(ink, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(size.height / 2), Stroke(line))
            drawRoundRect(ink, size = Size(size.width * faded.left, size.height), cornerRadius = CornerRadius(size.height / 2))
        }
        Text(strings.shows(faded.shows), style = MaterialTheme.typography.titleSmall, maxLines = 1)
    }
}

/** In place of a card of which only the sound is left, or that and a [syllable] without its tone. */
@Composable
private fun Ear(speaking: Boolean, syllable: String?, around: Snippet.Stretch?) {
    val scheme = MaterialTheme.colorScheme
    @Composable fun Speaker(size: Dp) = Box(Modifier.size(size).background(langColors(Lang.Cantonese).button.copy(alpha = if (speaking) 0.75f else 1f), CircleShape), Alignment.Center) {
        Icon(Icons.Speak, if (speaking) strings.playing else null, Modifier.size(size / 2), tint = scheme.onTertiary)
    }
    if (syllable == null) Box(Modifier.fillMaxSize().padding(bottom = 40.dp), Alignment.Center) { Speaker(176.dp) }
    else BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                // They get narrower if the syllable leaves little room.
                @Composable fun others(count: Int) = repeat(count) {
                    Box(Modifier.weight(1f, fill = false).width(44.dp).fillMaxHeight().padding(vertical = 12.dp).background(LocalContentColor.current.copy(alpha = 0.2f), RoundedCornerShape(12.dp)))
                }
                others(around?.before ?: 0)
                Text(syllable, style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                others(around?.after ?: 0)
            }
            Speaker((this@BoxWithConstraints.maxHeight * 0.4f).coerceIn(56.dp, 136.dp))
        }
    }
}

/** A language at full size. */
@Composable
private fun Face(card: Card, lang: Lang, text: CardText, sizes: Sizes, marks: Marks?, onLookUp: ((Int) -> Unit)?, told: Boolean = true, faded: Faded? = null) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = Place.Face.sides / 2, vertical = sizes.pad),
            verticalArrangement = Arrangement.spacedBy(sizes.gap, Alignment.CenterVertically),
        ) {
            if (lang == Lang.Cantonese) CantoneseText(card, text, sizes, marks, onLookUp, told, hidden = faded) else MandarinText(card, text, sizes, Place.Face, marks)
            if (sizes.note) Text(card.note, Modifier.padding(end = MARK_ROOM).mark(marks, NOTE), marks.ink(NOTE), style = text.note(sizes.text))
        }
    }
}

/** The front, kept in view above the answer. */
@Composable
private fun Strip(card: Card, lang: Lang, text: CardText, sizes: Sizes, marks: Marks?, onLookUp: ((Int) -> Unit)?, faded: Faded?) {
    Box(Modifier.fillMaxSize().padding(start = 24.dp, end = Place.Strip.sides - 24.dp), Alignment.CenterStart) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(vertical = sizes.pad),
            verticalArrangement = Arrangement.spacedBy(sizes.gap),
        ) {
            if (lang == Lang.Cantonese) CantoneseText(card, text, sizes, marks, onLookUp, wasHidden = faded?.takeIf { it.shows != Shows.Sound }?.characters.orEmpty()) else MandarinText(card, text, sizes, Place.Strip, marks)
        }
    }
}

@Composable
private fun CantoneseText(
    card: Card,
    text: CardText,
    sizes: Sizes,
    marks: Marks?,
    onLookUp: ((Int) -> Unit)?,
    told: Boolean = true,
    hidden: Faded? = null,
    /** Characters that did not show before, to be marked. */
    wasHidden: Set<Int> = emptySet(),
) {
    if (text.syllables == null) {
        Column {
            val (whole, readings) = Part(Field.Cantonese) to Part(Field.Jyutping)
            Text(card.cantonese, Modifier.mark(marks, whole), marks.ink(whole), style = text.character(sizes.glyph))
            Text(text.jyutping, Modifier.mark(marks, readings), marks.ink(readings), style = text.jyutping(sizes.text))
        }
        return
    }
    val colors = toneColors
    val (character, reading) = remember(text, sizes) { text.character(sizes.glyph) to text.reading(sizes.glyph) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(text.cellGap(sizes.text)),
        verticalArrangement = Arrangement.spacedBy(text.rowGap(sizes.text)),
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = if (hidden == null || hidden.characters.isEmpty()) card.cantonese
            else text.syllables.withIndex().joinToString("") { (i, it) -> if (i in hidden.characters) "…" else it.text }
        },
    ) {
        text.syllables.forEachIndexed { i, syllable ->
            val (glyph, sound) = Part(Field.Cantonese, i) to Part(Field.Jyutping, i)
            // Letters are not in the dictionary. Tapping those still plays.
            val look = if (marks != null || onLookUp == null || syllable.reading.isEmpty()) Modifier
            else Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = strings.lookUp) { onLookUp(i) }
            val asked = text.asked?.takeIf { it.marks(i, told) }
            val open = asked != null && !told
            val toneless = open || hidden != null && i in hidden.tones
            Column(if (asked == null && i !in wasHidden) look else look.asked(told), horizontalAlignment = Alignment.CenterHorizontally) {
                val ink = marks.ink(glyph).takeOrElse { colors.of(Lang.Cantonese, text.tones?.get(i))?.takeIf { !toneless } ?: Color.Unspecified }
                Text(syllable.text, if (hidden != null && i in hidden.characters) Modifier.slot() else Modifier.mark(marks, glyph), ink, style = character, maxLines = 1, softWrap = false)
                val tap = if (syllable.reading.isEmpty()) Modifier else if (hidden != null && i in hidden.readings) Modifier.bar() else Modifier.mark(marks, sound)
                Text(if (open) asked.open(text.yale) else if (toneless) syllable.toneless else syllable.reading, tap, marks.ink(sound), style = reading, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** An empty place of the same size as the character that is hidden. */
@Composable
private fun Modifier.slot(): Modifier {
    val ground = LocalContentColor.current.copy(alpha = 0.15f)
    return clearAndSetSemantics {}.drawWithContent {
        val by = size.height * 0.08f
        drawRoundRect(ground, Offset(0f, by), Size(size.width, size.height - 2 * by), CornerRadius(size.height * 0.18f))
    }
}

/** In place of a reading. It does not tell how long that is. */
@Composable
private fun Modifier.bar(): Modifier {
    val ground = LocalContentColor.current.copy(alpha = 0.15f)
    return clearAndSetSemantics {}.drawWithContent {
        val bar = Size(size.height * 1.5f, size.height * 0.45f)
        drawRoundRect(ground, Offset((size.width - bar.width) / 2, (size.height - bar.height) / 2), bar, CornerRadius(bar.height / 2))
    }
}

/** Marks the character whose tone is asked for. Once told, it is on a ground that its colour is easy to read on. */
@Composable
private fun Modifier.asked(told: Boolean): Modifier {
    val ground = if (!told) LocalContentColor.current.copy(alpha = 0.14f) else if (LocalDark.current) Color.Black.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.55f)
    return drawBehind {
        val by = 4.dp.toPx()
        drawRoundRect(ground, Offset(-by, -by), Size(size.width + 2 * by, size.height + 2 * by), CornerRadius(12.dp.toPx()))
    }
}

/** The English, the characters and the pinyin, as items of the panel's column. */
@Composable
private fun MandarinText(card: Card, text: CardText, sizes: Sizes, place: Place, marks: Marks?) {
    if (text.english.isNotEmpty()) Text(text.english, Modifier.mark(marks, ENGLISH), marks.ink(ENGLISH), style = text.english(place, sizes.text))
    if (sizes.mandarin.isEmpty()) return
    val ink = marks.ink(MANDARIN)
    Text(toned(sizes.mandarin, Lang.Mandarin, text.mandarinTones.takeIf { ink.isUnspecified }), Modifier.mark(marks, MANDARIN), ink, style = text.mandarin(sizes.glyph))
    // On a full panel, clear of the speaker mark, which a long card reaches down to.
    val clear = if (place == Place.Face) Modifier.padding(end = MARK_ROOM) else Modifier
    Text(card.pinyin, clear.mark(marks, PINYIN), marks.ink(PINYIN), style = text.pinyin(place, sizes.text))
}

@Composable
private fun Actions(session: Session, revealed: Boolean, wait: Int, faded: Faded?, onReveal: () -> Unit, onGrade: (Boolean) -> Unit, modifier: Modifier) {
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
                    if (session.front == Lang.Cantonese) strings.showMeaning else strings.showCantonese,
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
            return@Row
        }
        val scheme = MaterialTheme.colorScheme
        GradeButton(strings.cross, strings.soon, strings.thenMore.takeIf { faded?.helps == true }, Icons.Cross, scheme.errorContainer, scheme.onErrorContainer, Modifier.weight(1f)) {
            haptics.performHapticFeedback(HapticFeedbackType.Reject)
            onGrade(false)
        }
        GradeButton(strings.tick, strings.inDays(wait), faded?.then?.let(strings::then), Icons.Tick, scheme.secondaryContainer, scheme.onSecondaryContainer, Modifier.weight(1f)) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            onGrade(true)
        }
    }
}

@Composable
private fun GradeButton(
    description: String,
    caption: String,
    /** What happens to the card. */
    detail: String?,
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
            // Smaller when a long card or the marking bar takes some of the room.
            Icon(icon, description, Modifier.weight(1f, fill = false).size(72.dp))
            Text(caption, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            if (detail != null) Text(detail, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Done(session: Session, nextReview: Int?, moreNew: Boolean, onMore: () -> Unit, onStats: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(
            Modifier.fillMaxSize().clip(RoundedCornerShape(36.dp)).background(scheme.secondaryContainer).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            Text(strings.done, style = MaterialTheme.typography.displayMedium, color = scheme.onSecondaryContainer)
            Text(
                strings.reviewed(session.done) + nextReview?.let(strings::nextReview).orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSecondaryContainer,
            )
            if (moreNew) {
                Button(
                    onMore,
                    Modifier.heightIn(min = 56.dp),
                    colors = ButtonDefaults.buttonColors(scheme.onSecondaryContainer, scheme.secondaryContainer),
                ) { Text(strings.learnMore(Study.MORE), style = MaterialTheme.typography.titleMedium) }
            }
            TextButton(onStats, colors = ButtonDefaults.textButtonColors(contentColor = scheme.onSecondaryContainer)) {
                Text(strings.seeStats, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
