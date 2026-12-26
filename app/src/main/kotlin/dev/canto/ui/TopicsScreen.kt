package dev.canto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.canto.Card
import dev.canto.Topic

/** What to study and to hear on the road: everything, or the cards about one topic. */
@Composable
fun TopicsScreen(
    /** Those in the deck, without the removed ones. */
    cards: List<Card>,
    selected: Topic?,
    onSelect: (Topic?) -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(topBar = {
        TopAppBar(title = { Text(strings.topic) }, navigationIcon = { IconButton(onBack) { Icon(Icons.Back, strings.back) } })
    }) { insets ->
        val counts = remember(cards) { Topic.count(cards) }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets).padding(bottom = 8.dp)) {
            TopicRow(strings.allTopics, cards.size, selected == null) { onSelect(null) }
            for ((topic, count) in counts) TopicRow(strings.topic(topic), count, topic == selected) { onSelect(topic) }
        }
    }
}

@Composable
private fun TopicRow(name: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 24.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        RadioButton(selected, null)
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(strings.cardCount(count), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
