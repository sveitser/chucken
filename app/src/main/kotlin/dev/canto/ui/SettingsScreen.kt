package dev.canto.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.canto.CardFont
import dev.canto.ColorTheme
import dev.canto.Interface
import dev.canto.Lang
import dev.canto.RecordingsState
import dev.canto.Settings
import dev.canto.Speaker
import dev.canto.SpeechState
import dev.canto.ThemeMode
import dev.canto.VoiceOption
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: Settings,
    speech: SpeechState,
    recordings: RecordingsState,
    onDownload: () -> Unit,
    onChange: ((Settings) -> Settings) -> Unit,
    onVoice: (Lang, VoiceOption) -> Unit,
    onCards: () -> Unit,
    problems: Int,
    onShareProblems: () -> Unit,
    onClearProblems: () -> Unit,
    onBack: () -> Unit,
    sync: @Composable () -> Unit,
    backup: @Composable () -> Unit,
) {
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(strings.settings) },
            navigationIcon = { IconButton(onBack) { Icon(Icons.Back, strings.back) } },
        )
    }) { insets ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            sync()
            Group(strings.voice) {
                SwitchRow(strings.recorded, settings.recordings) { v -> onChange { it.copy(recordings = v) } }
                if (settings.recordings) {
                    if (recordings.missing > 0) {
                        Row(
                            Modifier.fillMaxWidth().clickable(!recordings.busy, onClick = onDownload).heightIn(min = 60.dp),
                            Arrangement.spacedBy(16.dp),
                            Alignment.CenterVertically,
                        ) {
                            RecordingsStatus(recordings, MaterialTheme.typography.bodyLarge, Modifier.weight(1f).padding(vertical = 8.dp))
                            Icon(Icons.Download, null)
                        }
                    } else {
                        Text(
                            strings.recordings(recordings.have.size), Modifier.padding(bottom = 12.dp),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (speech.engines.size > 1) {
                    Expandable(strings.engine, speech.engines.find { it.name == settings.engine }?.label ?: strings.phoneDefault) {
                        (listOf(null) + speech.engines).forEach { engine ->
                            RadioRow(engine?.label ?: strings.phoneDefault, null, settings.engine == engine?.name) {
                                onChange { it.copy(engine = engine?.name) }
                            }
                        }
                    }
                }
                Lang.sides.forEach { lang -> VoicePicker(lang, settings, speech, onVoice) }
                Choice(strings.speed, listOf(0.6f, 0.8f, 1f), settings.speed, { if (it == 1f) "1×" else "$it×" }) { v -> onChange { it.copy(speed = v) } }
                SwitchRow(strings.autoSpeak, settings.autoSpeak) { v -> onChange { it.copy(autoSpeak = v) } }
            }
            Group(strings.learning) {
                Choice(strings.newPerDay, listOf(5, 10, 20), settings.newPerDay, Int::toString) { v -> onChange { it.copy(newPerDay = v) } }
                SoundAfter(settings, onChange)
                SwitchRow(strings.mixTones, settings.mixTones, strings.mixTonesDetail) { v -> onChange { it.copy(mixTones = v) } }
                Choice(strings.fourTones, listOf(true, false), settings.fourTones, { if (it) "4" else "6" }, detail = strings.fourTonesDetail) { v -> onChange { it.copy(fourTones = v) } }
                ToneTime(settings, onChange)
                LinkRow(strings.allCards, onCards)
            }
            Group(strings.card) {
                val name = strings::lang
                val english = strings.english
                Choice(strings.front, Lang.sides, settings.front, { if (it == Lang.Mandarin && !settings.mandarin) english else name(it) }) { v -> onChange { it.copy(front = v) } }
                // One of them always stays on.
                Options(strings.meaning, listOf(false, true), { if (it) settings.mandarin else settings.english }, { if (it) name(Lang.Mandarin) else english }) { mandarin ->
                    onChange {
                        val new = if (mandarin) it.copy(mandarin = !it.mandarin) else it.copy(english = !it.english)
                        if (new.english || new.mandarin) new else it
                    }
                }
                Choice(strings.romanization, listOf(false, true), settings.yale, { if (it) "Yale" else "Jyutping" }) { v -> onChange { it.copy(yale = v) } }
                Choice(
                    strings.font, CardFont.entries, settings.font,
                    label = { when (it) { CardFont.Sans -> "黑體"; CardFont.Serif -> "宋體"; CardFont.Kai -> "楷體" } },
                    style = { hanStyle(it, HONG_KONG) },
                ) { v -> onChange { it.copy(font = v) } }
                SwitchRow(strings.toneColors, settings.toneColors) { v -> onChange { it.copy(toneColors = v) } }
                Choice(strings.script, listOf(false, true), settings.traditionalMandarin, { if (it) "繁體" else "简体" }) { v ->
                    onChange { it.copy(traditionalMandarin = v) }
                }
            }
            backup()
            Group(strings.problems) {
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        strings.problems(problems),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (problems > 0) {
                        TextButton(onClearProblems) { Text(strings.clear) }
                        TextButton(onShareProblems) { Text(strings.export) }
                    }
                }
            }
            Group(strings.appearance) {
                Choice(strings.language, Interface.entries, settings.language, Interface::label) { v -> onChange { it.copy(language = v) } }
                Choice(strings.theme, ThemeMode.entries, settings.theme, strings::theme) { v -> onChange { it.copy(theme = v) } }
                ColorPicker(settings.colors) { v -> onChange { it.copy(colors = v) } }
            }
        }
    }
}

@Composable
private fun ColorPicker(selected: ColorTheme, onSelect: (ColorTheme) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(strings.colors, style = MaterialTheme.typography.bodyLarge)
        Text(strings.colors(selected), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).selectableGroup(), Arrangement.SpaceBetween) {
        ColorTheme.entries.forEach { theme ->
            val name = strings.colors(theme)
            Swatch(theme, Modifier.clip(CircleShape).selectable(theme == selected, role = Role.RadioButton) { onSelect(theme) }
                .semantics { contentDescription = name }
                .border(2.dp, if (theme == selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape))
        }
    }
}

/** A sample of [theme], light or dark like the rest of the app. */
@Composable
private fun Swatch(theme: ColorTheme, modifier: Modifier) {
    val context = LocalContext.current
    val dark = LocalDark.current
    val colors = remember(context, theme, dark) {
        theme.palette(context, dark).scheme.run { listOf(if (dark) secondary else secondaryContainer, primary, tertiary, surface) }
    }
    Canvas(modifier.size(48.dp).padding(5.dp)) {
        colors.forEachIndexed { i, color -> drawArc(color, i * 90f, 90f, useCenter = true) }
    }
}

@Composable
private fun VoicePicker(lang: Lang, settings: Settings, speech: SpeechState, onVoice: (Lang, VoiceOption) -> Unit) {
    val context = LocalContext.current
    val options = speech.voices[lang].orEmpty()
    val current = Speaker.pick(options, settings.voice(lang))
    val status = when {
        current != null -> strings.voiceNumber(current.number, current.taiwan)
        speech.ready -> strings.noneInstalled
        else -> strings.loading
    }
    Expandable(strings.voiceOf(lang), status) {
        options.forEach { voice ->
            val where = when {
                !voice.installed -> strings.notDownloaded
                voice.network -> strings.needsInternet
                else -> strings.onPhone
            }
            RadioRow(strings.voiceNumber(voice.number, voice.taiwan), where, voice == current, lang) {
                if (voice.installed) onVoice(lang, voice) else openSpeechSettings(context)
            }
        }
        TextButton({ openSpeechSettings(context) }) { Text(strings.moreVoices) }
    }
}

@Composable
internal fun Group(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            title,
            Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) { content() }
        }
    }
}

@Composable
private fun Expandable(title: String, status: String, content: @Composable () -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClickLabel = if (open) strings.collapse else strings.expand) { open = !open }
            .heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.Down, null, Modifier.rotate(if (open) 180f else 0f))
    }
    AnimatedVisibility(open) { Column { content() } }
}

@Composable
internal fun LinkRow(title: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Icon(Icons.Next, null)
    }
}

@Composable
private fun RadioRow(label: String, detail: String?, selected: Boolean, lang: Lang = Lang.Mandarin, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RadioButton(selected, null, colors = RadioButtonDefaults.colors(selectedColor = langColors(lang).button))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (detail != null) {
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** After how many right answers only the sound of a card is left. Only stored once let go of. */
@Composable
private fun SoundAfter(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    var moved by remember(settings.soundAfter) { mutableStateOf(settings) }
    val chosen = strings.soundAfter(moved.soundAfter)
    val title = strings.soundOnly
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(Modifier.clearAndSetSemantics {}) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(chosen, style = MaterialTheme.typography.bodyLarge)
        }
        Slider(
            moved.soundAfter.toFloat(), { moved = moved.copy(soundAfter = it.roundToInt()) },
            Modifier.semantics { contentDescription = title; stateDescription = chosen },
            onValueChangeFinished = { onChange { it.copy(soundAfter = moved.soundAfter) } },
            valueRange = 0f..Settings.NEVER.toFloat(), steps = Settings.NEVER - 1,
            colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        val small = MaterialTheme.typography.bodyMedium
        val soft = MaterialTheme.colorScheme.onSurfaceVariant
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, Arrangement.SpaceBetween) {
            Text(strings.always, style = small, color = soft)
            Text(strings.never, style = small, color = soft)
        }
        Text(strings.learnedOn(moved.learnedOn), Modifier.padding(top = 8.dp), style = small, color = soft)
    }
}

/** How long the result of a tone shows. Only stored once let go of. */
@Composable
private fun ToneTime(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    var moved by remember(settings.toneSeconds) { mutableStateOf(settings) }
    val time = strings.seconds(moved.toneSeconds)
    val title = strings.toneSeconds
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(Modifier.clearAndSetSemantics {}) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(time, style = MaterialTheme.typography.bodyLarge)
        }
        Slider(
            moved.toneSeconds, { moved = moved.withToneSeconds(it) },
            Modifier.semantics { contentDescription = title; stateDescription = time },
            onValueChangeFinished = { onChange { it.withToneSeconds(moved.toneSeconds) } },
            valueRange = Settings.TONE_SECONDS_LEAST..Settings.TONE_SECONDS_MOST,
            colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        )
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, null)
    }
}

@Composable
internal fun <T> Choice(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    style: (T) -> TextStyle = { TextStyle.Default },
    detail: String? = null,
    onSelect: (T) -> Unit,
) = Options(title, options, { it == selected }, label, style, detail, onSelect)

/** A connected button group: every option visible, one tap to change. */
@Composable
internal fun <T> Options(
    title: String,
    options: List<T>,
    selected: (T) -> Boolean,
    label: (T) -> String,
    style: (T) -> TextStyle = { TextStyle.Default },
    detail: String? = null,
    onSelect: (T) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Without one, the buttons have all the room.
        if (title.isNotEmpty()) Column(Modifier.weight(1f).padding(vertical = if (detail == null) 0.dp else 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(if (title.isEmpty()) Modifier.weight(1f) else Modifier, Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            options.forEachIndexed { i, option ->
                ToggleButton(
                    checked = selected(option),
                    onCheckedChange = { onSelect(option) },
                    modifier = if (title.isEmpty()) Modifier.weight(1f) else Modifier,
                    shapes = when (i) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    colors = ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    contentPadding = PaddingValues(horizontal = if (title.isEmpty()) 2.dp else 14.dp),
                ) {
                    val look = MaterialTheme.typography.labelLarge.merge(style(option))
                    // All have the same width then, so a long one gets smaller if the phone's text is large.
                    Text(label(option), style = look, maxLines = 1, autoSize = if (title.isEmpty()) TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = look.fontSize) else null)
                }
            }
        }
    }
}
