package dev.canto.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.canto.CardFont
import dev.canto.Lang
import dev.canto.Kind
import dev.canto.Settings
import dev.canto.Speaker
import dev.canto.SpeechState
import dev.canto.ThemeMode
import dev.canto.VoiceOption

@Composable
fun SettingsScreen(
    settings: Settings,
    speech: SpeechState,
    onChange: ((Settings) -> Settings) -> Unit,
    onVoice: (Lang, VoiceOption) -> Unit,
    onCards: () -> Unit,
    onStats: () -> Unit,
    problems: Int,
    onShareProblems: () -> Unit,
    onClearProblems: () -> Unit,
    onBack: () -> Unit,
    backup: @Composable () -> Unit,
) {
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Settings") },
            navigationIcon = { IconButton(onBack) { Icon(Icons.Back, "Back") } },
        )
    }) { insets ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Group("Voice") {
                SwitchRow("Recorded Cantonese", settings.recordings) { v -> onChange { it.copy(recordings = v) } }
                if (speech.engines.size > 1) {
                    Expandable("Speech engine", speech.engines.find { it.name == settings.engine }?.label ?: "Phone default") {
                        (listOf(null) + speech.engines).forEach { engine ->
                            RadioRow(engine?.label ?: "Phone default", null, settings.engine == engine?.name) {
                                onChange { it.copy(engine = engine?.name) }
                            }
                        }
                    }
                }
                Lang.entries.forEach { lang -> VoicePicker(lang, settings, speech, onVoice) }
                Choice("Speed", listOf(0.6f, 0.8f, 1f), settings.speed, { if (it == 1f) "1×" else "$it×" }) { v -> onChange { it.copy(speed = v) } }
                SwitchRow("Speak automatically", settings.autoSpeak) { v -> onChange { it.copy(autoSpeak = v) } }
            }
            Group("Learning") {
                Choice("New cards a day", listOf(5, 10, 20), settings.newPerDay, Int::toString) { v -> onChange { it.copy(newPerDay = v) } }
                Options(
                    "Study", listOf(Kind.Sentence, Kind.Word, Kind.Slang), { it in settings.kinds },
                    label = { when (it) { Kind.Sentence -> "Sentences"; Kind.Word -> "Words"; else -> "Slang" } },
                ) { kind ->
                    onChange {
                        val kinds = if (kind in it.kinds) it.kinds - kind else it.kinds + kind
                        // Switching the last one off would leave nothing to learn.
                        if (kinds.isEmpty()) it else it.copy(kinds = kinds)
                    }
                }
                LinkRow("All cards, and your own", onCards)
                LinkRow("Stats", onStats)
            }
            Group("Card") {
                Choice("Front of card", Lang.entries, settings.front, Lang::name) { v -> onChange { it.copy(front = v) } }
                Choice("Romanization", listOf(false, true), settings.yale, { if (it) "Yale" else "Jyutping" }) { v -> onChange { it.copy(yale = v) } }
                Choice(
                    "Character font", CardFont.entries, settings.font,
                    label = { when (it) { CardFont.Sans -> "黑體"; CardFont.Serif -> "宋體"; CardFont.Kai -> "楷體" } },
                    style = { hanStyle(it, HONG_KONG) },
                ) { v -> onChange { it.copy(font = v) } }
                Choice("Mandarin script", listOf(false, true), settings.traditionalMandarin, { if (it) "繁體" else "简体" }) { v ->
                    onChange { it.copy(traditionalMandarin = v) }
                }
            }
            backup()
            Group("Reported problems") {
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (problems) { 0 -> "None. Tap the flag on a card."; 1 -> "1 card"; else -> "$problems cards" },
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (problems > 0) {
                        TextButton(onClearProblems) { Text("Clear") }
                        TextButton(onShareProblems) { Text("Export") }
                    }
                }
            }
            Group("Appearance") {
                Choice("Theme", ThemeMode.entries, settings.theme, ThemeMode::name) { v -> onChange { it.copy(theme = v) } }
            }
        }
    }
}

@Composable
private fun VoicePicker(lang: Lang, settings: Settings, speech: SpeechState, onVoice: (Lang, VoiceOption) -> Unit) {
    val context = LocalContext.current
    val options = speech.voices[lang].orEmpty()
    val current = Speaker.pick(options, settings.voice(lang))
    val status = when {
        current != null -> current.label
        speech.ready -> "None installed"
        else -> "Loading"
    }
    Expandable("${lang.name} voice", status) {
        options.forEach { voice ->
            val where = when {
                !voice.installed -> "Not downloaded"
                voice.network -> "Needs internet"
                else -> "On phone"
            }
            RadioRow(voice.label, where, voice == current, lang) {
                if (voice.installed) onVoice(lang, voice) else openSpeechSettings(context)
            }
        }
        TextButton({ openSpeechSettings(context) }) { Text("Get more voices") }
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
            .clickable(onClickLabel = if (open) "Collapse" else "Expand") { open = !open }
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

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked, null)
    }
}

@Composable
private fun <T> Choice(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    style: (T) -> TextStyle = { TextStyle.Default },
    onSelect: (T) -> Unit,
) = Options(title, options, { it == selected }, label, style, onSelect)

/** A connected button group: every option visible, one tap to change. */
@Composable
private fun <T> Options(
    title: String,
    options: List<T>,
    selected: (T) -> Boolean,
    label: (T) -> String,
    style: (T) -> TextStyle = { TextStyle.Default },
    onSelect: (T) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            options.forEachIndexed { i, option ->
                ToggleButton(
                    checked = selected(option),
                    onCheckedChange = { onSelect(option) },
                    shapes = when (i) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    colors = ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) { Text(label(option), style = MaterialTheme.typography.labelLarge.merge(style(option)), maxLines = 1) }
            }
        }
    }
}
