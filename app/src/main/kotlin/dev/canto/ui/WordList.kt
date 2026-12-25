package dev.canto.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.canto.Card
import dev.canto.Lang
import dev.canto.Romanization
import dev.canto.Settings
import dev.canto.Word

/** What a card's words mean, and ways to hear and to study one. */
class Lookup(
    val words: suspend (Card) -> List<Word>,
    /** Null without a Cantonese voice. */
    val onSay: ((Word) -> Unit)?,
    /** Null without Pleco. */
    val onPleco: ((Word) -> Unit)?,
)

/** The words of [card], opened at the one that syllable [at] belongs to. */
@Composable
internal fun WordSheet(card: Card, at: Int, lookup: Lookup, settings: Settings, onClose: () -> Unit) {
    val words by produceState<List<Word>?>(null, card) { value = lookup.words(card) }
    // Open at once as far as it goes, or its end is off the screen, but leave the start of the card in sight.
    val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    ModalBottomSheet(onClose, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Box(Modifier.heightIn(max = height * 0.6f)) { words?.let { WordList(it, at, lookup, settings) } }
    }
}

@Composable
internal fun WordList(words: List<Word>, at: Int, lookup: Lookup, settings: Settings) {
    var open by remember(words) { mutableIntStateOf(words.indexOfFirst { at < it.to }.coerceAtLeast(0)) }
    // The word before it stays in sight, to show that there are more.
    val list = rememberLazyListState((open - 1).coerceAtLeast(0))
    LazyColumn(state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(words) { i, word ->
            val scheme = MaterialTheme.colorScheme
            Surface(shape = RoundedCornerShape(20.dp), color = if (i == open) scheme.primaryContainer else scheme.surfaceContainerHigh) {
                Row(Modifier.fillMaxWidth().clickable { open = i }.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            val tones = if (settings.toneColors) Romanization.tones(word.text, word.reading) else null
                            Text(toned(word.text, Lang.Cantonese, tones), Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineSmall.merge(hanStyle(settings.font, HONG_KONG)))
                            Text(Romanization.show(word.reading, settings.yale), Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyLarge)
                        }
                        Text(
                            word.meanings.joinToString("; ").ifEmpty { strings.notInDictionary },
                            style = MaterialTheme.typography.bodyMedium, maxLines = if (i == open) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (i == open && lookup.onPleco != null) TextButton({ lookup.onPleco(word) }) { Text("Pleco") }
                    if (lookup.onSay != null) IconButton({ lookup.onSay(word) }) { Icon(Icons.Speak, strings.play) }
                }
            }
        }
    }
}

private const val PLECO = "com.pleco.chinesesystem"

internal fun hasPleco(context: Context) = context.packageManager.getLaunchIntentForPackage(PLECO) != null

/** The address is the one Pleco's developer gives for iOS and Android. */
internal fun openPleco(context: Context, word: String) {
    val uri = Uri.Builder().scheme("plecoapi").authority("x-callback-url").path("s").appendQueryParameter("q", word).build()
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(PLECO))
    } catch (_: ActivityNotFoundException) {
        // An old version without this address. Open it, at least.
        context.packageManager.getLaunchIntentForPackage(PLECO)?.let(context::startActivity)
    }
}
