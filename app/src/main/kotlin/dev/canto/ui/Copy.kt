package dev.canto.ui

import android.content.ClipData
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import dev.canto.Card
import dev.canto.Lang
import dev.canto.Romanization
import dev.canto.Settings
import kotlinx.coroutines.launch

/** Plays when tapped, unless it has no voice; held down, offers each of [texts] to copy. Android itself confirms the copy. */
@Composable
fun PlayOrCopy(playLabel: String, onPlay: (() -> Unit)?, texts: List<String>, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    var open by remember { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Box(
        modifier.combinedClickable(
            onClickLabel = playLabel.takeIf { onPlay != null }, role = Role.Button, onLongClickLabel = strings.copy, onLongClick = { open = true }, onClick = onPlay ?: {},
        )
    ) {
        content()
        DropdownMenu(open, { open = false }) {
            texts.forEach { text ->
                DropdownMenuItem(
                    text = { Text(strings.copyText(text)) },
                    onClick = {
                        open = false
                        scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Canto", text))) }
                    },
                )
            }
        }
    }
}

fun Card.texts(lang: Lang, settings: Settings): List<String> = when (lang) {
    Lang.Cantonese -> listOf(cantonese, Romanization.show(jyutping, settings.yale))
    Lang.Mandarin, Lang.English -> mandarin(settings).let { listOf(it, if (it.isEmpty()) "" else pinyin, english(settings)) }
}.filter { it.isNotBlank() }
