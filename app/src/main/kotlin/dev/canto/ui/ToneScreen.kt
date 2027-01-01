package dev.canto.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.canto.Card
import dev.canto.Contour
import dev.canto.Drill
import dev.canto.Lang
import dev.canto.RecordingsState
import dev.canto.Settings
import dev.canto.SpeechState
import dev.canto.TonePractice

/** One tone after another, for as long as you like. */
@Composable
fun ToneScreen(
    /** Null until there is a question. */
    practice: TonePractice?,
    settings: Settings,
    speech: SpeechState,
    onSpeak: (Card, Lang) -> Unit,
    onPick: (Int) -> Unit,
    onBack: () -> Unit,
    onMet: () -> Unit = {},
    onDrill: (Drill) -> Unit = {},
    onWhole: (Boolean) -> Unit = {},
    recordings: RecordingsState = RecordingsState(),
    onDownload: () -> Unit = {},
    /** Null if there is no earlier one. */
    onLookBack: (() -> Unit)? = null,
    onLookOn: () -> Unit = {},
    flagged: Boolean = false,
    onFlag: () -> Unit = {},
) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().padding(bottom = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                IconButton(onBack) { Icon(Icons.Back, strings.back) }
                Text(if (settings.drill != Drill.Sentences) strings.tones else strings.tones(settings.topic), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (practice != null && practice.total > 0) {
                    Text(strings.toneScore(practice.right, practice.total), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // Always there, so that nothing moves.
                Row {
                    IconButton({ onLookBack?.invoke() }, enabled = onLookBack != null) { Icon(Icons.Previous, strings.lookBack) }
                    IconButton(onFlag, enabled = practice?.picked != null) {
                        if (flagged && practice?.picked != null) Icon(Icons.Flagged, strings.flaggedTone, tint = MaterialTheme.colorScheme.error)
                        else Icon(Icons.Flag, strings.flagTone)
                    }
                }
            }
            Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp)) {
                val strings = strings
                Choice("", Drill.entries, settings.drill, strings::drill, onSelect = onDrill)
                if (settings.drill == Drill.Words) Choice("", listOf(false, true), settings.wholeWord, { if (it) strings.wholeWord else strings.alone }, onSelect = onWhole)
            }
            if (practice?.question != null) ToneAsked(practice, settings, speech, onSpeak, onPick, Modifier.weight(1f), onMet, onLookOn)
            else if (practice != null && settings.drill != Drill.Sentences && recordings.missing > 0) Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
                Text(strings.needsRecordings, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.titleLarge)
                DownloadButton(recordings, onDownload)
            }
        }
    }
}

/** The sentence with a tone left out, and what to choose from. */
@Composable
internal fun ToneAsked(
    practice: TonePractice,
    settings: Settings,
    speech: SpeechState,
    onSpeak: (Card, Lang) -> Unit,
    onPick: (Int) -> Unit,
    modifier: Modifier,
    onMet: () -> Unit = {},
    onLookOn: () -> Unit = {},
) {
    val hello = practice.hello
    // Another card by the same voice comes first, all of it.
    val question = hello ?: practice.question ?: return
    val listens = hello == null && question.heard != null
    val haptics = LocalHapticFeedback.current
    Column(modifier) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val (text, fit) = rememberCardText(question.card, settings, Lang.Cantonese, maxWidth - 32.dp, maxHeight, maxHeight, question.takeIf { hello == null })
            key(question) {
                CardPanels(
                    question.card, Lang.Cantonese, false, speech, settings, { _, lang -> onSpeak(if (listens && practice.picked == null) question.sound(settings) else question.card, lang) }, null, text, fit,
                    told = hello != null || practice.picked != null, onlyHeard = listens && practice.picked == null,
                    syllable = question.toneless(settings.yale).takeIf { question.drill == Drill.Words }, around = question.around(settings),
                )
            }
        }
        Box(Modifier.padding(horizontal = 24.dp, vertical = 14.dp), Alignment.CenterStart) {
            val asks = if (hello != null) strings.voice(hello.heard!!.voice) else if (question.drill == Drill.Words) strings.whichWord else if (listens) strings.whichHeard else strings.whichTone(question.character)
            // Characters make a line higher, so the question keeps its room and nothing moves.
            Text(asks, Modifier.alpha(0f).clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
            Text(
                when {
                    practice.picked == null -> asks
                    !practice.knew -> strings.itsTone(question.answer(settings), question.tone.takeIf { question.drill != Drill.Words })
                    question.four || question.heard != null -> strings.rightTone(question.answer(settings), question.tone.takeIf { question.drill != Drill.Words })
                    else -> strings.right
                },
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleLarge,
                // A word with what it means may be long.
                maxLines = if (practice.picked == null) Int.MAX_VALUE else 1,
                autoSize = if (practice.picked == null) null else TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.titleLarge.fontSize),
            )
        }
        if (hello != null) Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(20.dp)) {
            Text(strings.voiceHow, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyLarge)
            Button(onMet, Modifier.fillMaxWidth().heightIn(min = 92.dp), shape = RoundedCornerShape(24.dp), colors = ButtonDefaults.buttonColors(langColors(Lang.Cantonese).button)) {
                Text(strings.begin, style = MaterialTheme.typography.titleLarge)
            }
        } else Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            for (row in question.choices.chunked(question.columns)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                for (tones in row) Option(practice, tones, question.options(tones, settings.yale), settings, Modifier.weight(1f)) {
                    haptics.performHapticFeedback(if (question.accepts(tones[0])) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
                    onPick(tones[0])
                }
            }
            if (practice.back) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                // The panel plays all that is said.
                if (question.heard != null) FilledTonalButton({ onSpeak(question.heard!!.sound, Lang.Cantonese) }, Modifier.weight(1f).fillMaxHeight().heightIn(min = 64.dp), shape = RoundedCornerShape(24.dp), colors = ButtonDefaults.filledTonalButtonColors(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface), contentPadding = PaddingValues(8.dp)) {
                    Icon(Icons.Speak, null)
                    Text(strings.onlySyllable, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                }
                Button(onLookOn, Modifier.weight(1f).fillMaxHeight().heightIn(min = 64.dp), shape = RoundedCornerShape(24.dp), colors = ButtonDefaults.buttonColors(langColors(Lang.Cantonese).button)) {
                    Text(strings.lookOn, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** How the pitch of tones goes, each in a colour. */
@Composable
internal fun Contours(lines: List<Pair<Contour, Color>>) = Canvas(Modifier.size(40.dp, 22.dp)) {
    for ((contour, line) in lines) drawLine(line, Offset(5.dp.toPx(), contour.from.dp.toPx()), Offset(35.dp.toPx(), contour.to.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
}

@Composable
private fun Option(practice: TonePractice, tones: List<Int>, reading: String, settings: Settings, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val told = practice.picked != null
    val right = told && practice.question?.tone in tones
    val wrong = practice.picked in tones && !right
    val (ground, ink) = when {
        right -> scheme.secondaryContainer to scheme.onSecondaryContainer
        wrong -> scheme.errorContainer to scheme.onErrorContainer
        else -> scheme.surfaceContainerHighest to scheme.onSurface
    }
    val lines = tones.map { Contour.all[it - 1] to (toneColors.of(Lang.Cantonese, it).takeIf { settings.toneColors && !right && !wrong } ?: ink) }
    val word = practice.question?.word(tones)
    val possible = practice.question?.possible(tones) != false
    Surface(
        onClick, modifier.alpha(if (told && !right && !wrong) 0.4f else if (possible) 1f else 0.25f), enabled = !told && possible,
        shape = RoundedCornerShape(24.dp), color = ground, contentColor = ink,
    ) {
        Box(Modifier.heightIn(min = 92.dp), Alignment.Center) {
            if (word != null) Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(word.character, color = lines[0].second, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text(reading, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            } else Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Contours(lines)
                Text(reading, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = tones.size)
                Text(strings.toneName(tones), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            }
            if (right || wrong) {
                Icon(if (right) Icons.Tick else Icons.Cross, if (right) strings.right else strings.wrong, Modifier.align(Alignment.TopEnd).padding(8.dp).size(22.dp))
            }
        }
    }
}
