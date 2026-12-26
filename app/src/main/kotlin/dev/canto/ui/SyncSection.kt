package dev.canto.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.android.gms.common.api.ApiException
import dev.canto.PlayServices
import dev.canto.SyncProblem
import dev.canto.SyncState
import kotlinx.coroutines.launch

/** [state] is null while it is off. */
@Composable
fun SyncSection(state: SyncState?, onAgreed: () -> Unit, onStop: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val google = remember { PlayServices(context) }
    var failed by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(StartIntentSenderForResult()) { result -> if (google.agreed(result.data)) onAgreed() else failed = result.data != null }
    fun signIn() {
        failed = false
        scope.launch {
            try {
                val question = google.question()
                if (question == null) onAgreed() else ask.launch(IntentSenderRequest.Builder(question).build())
            } catch (_: ApiException) {
                failed = true
            }
        }
    }
    val signedOut = state == null || state.problem == SyncProblem.SignIn
    Group(strings.sync) {
        Row(Modifier.fillMaxWidth().clickable(signedOut, onClick = ::signIn).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(strings.syncDrive, style = MaterialTheme.typography.bodyLarge)
                val bad = failed || state?.problem != null && state.problem != SyncProblem.Offline
                Text(
                    if (failed) strings.signInFailed else if (state == null) strings.syncOff else strings.syncState(state),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state != null) TextButton(onStop) { Text(strings.stop) }
        }
    }
}
