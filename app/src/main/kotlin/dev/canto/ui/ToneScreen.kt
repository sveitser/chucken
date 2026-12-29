package dev.canto.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import dev.canto.Card
import dev.canto.Contour
import dev.canto.Lang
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
) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().padding(bottom = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 24.dp, top = 6.dp, bottom = 6.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                IconButton(onBack) { Icon(Icons.Back, strings.back) }
                Text(strings.tones(settings.topic), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (practice != null && practice.total > 0) {
                    Text(strings.toneScore(practice.right, practice.total), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (practice != null) ToneAsked(practice, settings, speech, onSpeak, onPick, Modifier.weight(1f))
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
) {
    val question = practice.question ?: return
    val haptics = LocalHapticFeedback.current
    Column(modifier) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val (text, fit) = rememberCardText(question.card, settings, Lang.Cantonese, maxWidth - 32.dp, maxHeight, maxHeight, question)
            key(question) {
                CardPanels(question.card, Lang.Cantonese, false, speech, settings, onSpeak, null, text, fit, told = practice.picked != null)
            }
        }
        Box(Modifier.padding(horizontal = 24.dp, vertical = 14.dp), Alignment.CenterStart) {
            val asks = strings.whichTone(question.character)
            // Characters make a line higher, so the question keeps its room and nothing moves.
            Text(asks, Modifier.alpha(0f).clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
            Text(
                when {
                    practice.picked == null -> asks
                    !practice.knew -> strings.itsTone(question.option(question.tone, settings.yale), question.tone)
                    question.four -> strings.rightTone(question.option(question.tone, settings.yale), question.tone)
                    else -> strings.right
                },
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            for (row in question.choices.chunked(question.choices.size / 2)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                for (tones in row) Option(practice, tones, question.options(tones, settings.yale), settings.toneColors, Modifier.weight(1f)) {
                    haptics.performHapticFeedback(if (question.accepts(tones[0])) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
                    onPick(tones[0])
                }
            }
        }
    }
}

@Composable
private fun Option(practice: TonePractice, tones: List<Int>, reading: String, colored: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val told = practice.picked != null
    val right = told && practice.question?.tone in tones
    val wrong = practice.picked in tones && !right
    val (ground, ink) = when {
        right -> scheme.secondaryContainer to scheme.onSecondaryContainer
        wrong -> scheme.errorContainer to scheme.onErrorContainer
        else -> scheme.surfaceContainerHighest to scheme.onSurface
    }
    val lines = tones.map { Contour.all[it - 1] to (toneColors.of(Lang.Cantonese, it).takeIf { colored && !right && !wrong } ?: ink) }
    Surface(
        onClick, modifier.alpha(if (told && !right && !wrong) 0.4f else 1f), enabled = !told,
        shape = RoundedCornerShape(24.dp), color = ground, contentColor = ink,
    ) {
        Box(Modifier.heightIn(min = 92.dp), Alignment.Center) {
            Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size(40.dp, 22.dp)) {
                    for ((contour, line) in lines) drawLine(line, Offset(5.dp.toPx(), contour.from.dp.toPx()), Offset(35.dp.toPx(), contour.to.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
                }
                Text(reading, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = tones.size)
                Text(strings.toneName(tones), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            }
            if (right || wrong) {
                Icon(if (right) Icons.Tick else Icons.Cross, if (right) strings.right else strings.wrong, Modifier.align(Alignment.TopEnd).padding(8.dp).size(22.dp))
            }
        }
    }
}
