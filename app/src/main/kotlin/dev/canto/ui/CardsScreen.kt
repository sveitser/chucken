package dev.canto.ui

import android.icu.text.Transliterator
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import dev.canto.Card
import dev.canto.Lang
import dev.canto.Romanization
import dev.canto.Settings
import dev.canto.UserCard

@Composable
fun CardsScreen(
    cards: List<Card>,
    own: List<UserCard>,
    removed: Set<String>,
    settings: Settings,
    onSpeak: (Card, Lang) -> Unit,
    onEdit: (Long) -> Unit,
    onPutBack: (Card) -> Unit,
    onBack: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Removed cards come first, where they can be found again.
    val shown = remember(cards, query, removed) { cards.filter { it.matches(query.trim()) }.sortedBy { it.key !in removed } }
    val ownKeys = remember(own) { own.associate { it.key to it.id } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.cards) },
                navigationIcon = { IconButton(onBack) { Icon(Icons.Back, strings.back) } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text(strings.addCard) },
                icon = { Icon(Icons.Add, strings.addCard) },
                onClick = { onEdit(0) },
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                elevation = FloatingActionButtonDefaults.loweredElevation(),
            )
        },
    ) { insets ->
        Column(Modifier.padding(insets).imePadding()) {
            OutlinedTextField(
                query, { query = it },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                label = { Text(strings.search(cards.size)) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
            )
            if (shown.isEmpty()) Text(strings.noMatch, Modifier.padding(32.dp))
            LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)) {
                items(shown, key = { it.key }) { card ->
                    CardRow(card, settings, { onSpeak(card, Lang.Cantonese) }, ownKeys[card.key]?.let { id -> { onEdit(id) } }, if (card.key in removed) ({ onPutBack(card) }) else null)
                }
            }
        }
    }
}

/** Matches characters, English, or romanization typed with or without tones. */
internal fun Card.matches(query: String): Boolean {
    if (query.isEmpty()) return true
    val plain = jyutping.filterNot { it.isDigit() }
    return listOf(english, cantonese, simplified, traditional, jyutping, plain, pinyin).any { it.contains(query, ignoreCase = true) }
}

@Composable
private fun CardRow(card: Card, settings: Settings, onSpeak: () -> Unit, onEdit: (() -> Unit)?, onPutBack: (() -> Unit)?) {
    PlayOrCopy(strings.playLang(Lang.Cantonese), onSpeak, card.texts(Lang.Cantonese, settings) + card.texts(Lang.Mandarin, settings)) { Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.Bottom) {
                Text(card.cantonese, style = MaterialTheme.typography.titleLarge.merge(hanStyle(settings.font, HONG_KONG)))
                Text(
                    Romanization.show(card.jyutping, settings.yale),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            Text(
                listOf(card.english(settings), card.mandarin(settings)).filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onPutBack != null) TextButton(onPutBack) { Text(strings.putBack) }
        if (onEdit != null) IconButton(onEdit) { Icon(Icons.Edit, strings.edit) }
    } }
}

@Composable
fun EditScreen(card: UserCard, onSave: (UserCard) -> Unit, onDelete: (UserCard) -> Unit, onBack: () -> Unit) {
    var english by rememberSaveable(card.id) { mutableStateOf(card.english) }
    var mandarin by rememberSaveable(card.id) { mutableStateOf(card.simplified) }
    var pinyin by rememberSaveable(card.id) { mutableStateOf(card.pinyin) }
    var cantonese by rememberSaveable(card.id) { mutableStateOf(card.cantonese) }
    var jyutping by rememberSaveable(card.id) { mutableStateOf(card.jyutping) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (card.id == 0L) strings.newCard else strings.editCard) },
            navigationIcon = { IconButton(onBack) { Icon(Icons.Back, strings.back) } },
        )
    }) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Field(strings.english, english, KeyboardOptions(KeyboardCapitalization.Sentences)) { english = it }
            Field(strings.mandarinField, mandarin, KeyboardOptions(hintLocales = LocaleList(MAINLAND))) { mandarin = it }
            Field(strings.pinyin, pinyin, hint = strings.pinyinHint) { pinyin = it }
            Field(strings.lang(Lang.Cantonese), cantonese, KeyboardOptions(hintLocales = LocaleList(HONG_KONG))) { cantonese = it }
            Field(strings.jyutping, jyutping, hint = strings.jyutpingHint) { jyutping = it }
            Button(
                onClick = {
                    val zh = mandarin.trim()
                    onSave(
                        card.copy(
                            english = english.trim(),
                            simplified = zh,
                            traditional = transliterate("Hans-Hant", zh),
                            pinyin = pinyin.trim().ifEmpty { transliterate("Han-Latin", zh) },
                            cantonese = cantonese.trim(),
                            jyutping = jyutping.trim().lowercase().replace(Regex("\\s+"), " "),
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                enabled = cantonese.isNotBlank() && (english.isNotBlank() || mandarin.isNotBlank()),
            ) { Text(strings.save, style = MaterialTheme.typography.titleMedium) }
            if (card.id != 0L) {
                TextButton({ deleting = true }, Modifier.fillMaxWidth()) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(strings.deleteTitle) },
            text = { Text(strings.deleteText) },
            confirmButton = { TextButton({ deleting = false; onDelete(card) }) { Text(strings.deleteYes) } },
            dismissButton = { TextButton({ deleting = false }) { Text(strings.deleteNo) } },
        )
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    hint: String? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value, onChange,
        Modifier.fillMaxWidth(),
        label = { Text(label) },
        supportingText = hint?.let { { Text(it) } },
        keyboardOptions = keyboard,
        shape = RoundedCornerShape(16.dp),
    )
}

/** Android's own ICU tables: simplified to traditional, and characters to pinyin. */
private fun transliterate(id: String, text: String): String =
    runCatching { Transliterator.getInstance(id).transliterate(text) }.getOrDefault("")
