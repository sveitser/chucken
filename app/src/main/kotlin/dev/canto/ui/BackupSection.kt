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
    val strings = strings
    var found by remember { mutableStateOf<Backup?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val create = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri -> if (uri != null) onChoose(uri) }
    val open = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            found = onRead(uri)
            if (found == null) message = strings.notABackup
        }
    }
    Group(strings.backup) {
        Row(
            Modifier.fillMaxWidth().clickable { create.launch("chucken-backup.json") }.heightIn(min = 60.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(strings.keepBackup, style = MaterialTheme.typography.bodyLarge)
                val failed = file?.failed == true
                Text(
                    when {
                        file == null -> strings.chooseBackup
                        failed -> strings.backupFailed
                        file.savedAt == 0L -> strings.saving
                        else -> Instant.ofEpochMilli(file.savedAt).atZone(ZoneId.systemDefault()).let { strings.saved(it.monthValue, it.dayOfMonth, "%02d:%02d".format(it.hour, it.minute)) }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (file != null) TextButton(onStop) { Text(strings.stop) }
        }
        LinkRow(strings.restore) { open.launch(arrayOf("*/*")) }
        Text(
            strings.googleBackup,
            Modifier.padding(top = 4.dp, bottom = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    found?.let { backup ->
        val studied = backup.reviews.distinctBy { it.cardKey }.size
        AlertDialog(
            onDismissRequest = { found = null },
            title = { Text(strings.replaceTitle) },
            text = { Text(strings.replaceText(studied, backup.cards.size)) },
            confirmButton = {
                TextButton({
                    found = null
                    scope.launch {
                        onRestore(backup)
                        message = strings.restored
                    }
                }) { Text(strings.replace) }
            },
            dismissButton = { TextButton({ found = null }) { Text(strings.cancel) } },
        )
    }
    message?.let {
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(it) },
            confirmButton = { TextButton({ message = null }) { Text(strings.ok) } },
        )
    }
}
