package dev.canto.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.canto.Backup
import dev.canto.BackupFile
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

/** [onRead] gives null for a file that is no backup. */
@Composable
fun BackupSection(
    file: BackupFile?,
    onChoose: (Uri) -> Unit,
    onStop: () -> Unit,
    onRead: suspend (Uri) -> Backup?,
    onRestore: suspend (Backup) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var found by remember { mutableStateOf<Backup?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val create = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri -> if (uri != null) onChoose(uri) }
    val open = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            found = onRead(uri)
            if (found == null) message = "That file is not a Canto backup, or it was cut short. Nothing was changed."
        }
    }
    Group("Backup") {
        Row(
            Modifier.fillMaxWidth().clickable { create.launch("canto-backup.json") }.heightIn(min = 60.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text("Keep a backup file", style = MaterialTheme.typography.bodyLarge)
                val failed = file?.failed == true
                Text(
                    when {
                        file == null -> "Choose a place once, like Google Drive. It is updated whenever you leave the app."
                        failed -> "Could not save. Tap to choose a file again."
                        file.savedAt == 0L -> "Saving"
                        else -> "Saved ${TIME.format(Instant.ofEpochMilli(file.savedAt).atZone(ZoneId.systemDefault()))}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (file != null) TextButton(onStop) { Text("Stop") }
        }
        LinkRow("Restore from a file") { open.launch(arrayOf("*/*")) }
        Text(
            "Android also saves your progress to your Google account about once a day, if backup is on in the phone's settings.",
            Modifier.padding(top = 4.dp, bottom = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    found?.let { backup ->
        val studied = backup.reviews.distinctBy { it.cardKey }.size
        AlertDialog(
            onDismissRequest = { found = null },
            title = { Text("Replace your progress?") },
            text = { Text("The backup has $studied studied cards and ${backup.cards.size} of your own. It replaces everything in the app now.") },
            confirmButton = {
                TextButton({
                    found = null
                    scope.launch {
                        onRestore(backup)
                        message = "Your backup is restored."
                    }
                }) { Text("Replace") }
            },
            dismissButton = { TextButton({ found = null }) { Text("Cancel") } },
        )
    }
    message?.let {
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(it) },
            confirmButton = { TextButton({ message = null }) { Text("OK") } },
        )
    }
}

private val TIME = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH)
