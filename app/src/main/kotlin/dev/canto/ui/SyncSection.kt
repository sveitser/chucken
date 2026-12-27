package dev.canto.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import dev.canto.SyncState

/** [state] is null while it is off. [onJoin] says whether it was the code of another device. */
@Composable
fun SyncSection(state: SyncState?, onInvite: () -> String, onJoin: (String) -> Boolean, onStop: () -> Unit) {
    var code by remember { mutableStateOf<String?>(null) }
    var before by remember { mutableIntStateOf(0) }
    var scans by remember { mutableStateOf(false) }
    Group(strings.sync) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(strings.syncDevices, style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (state == null) strings.syncOff else strings.syncState(state),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state != null) TextButton(onStop) { Text(strings.stop) }
        }
        LinkRow(strings.showCode) {
            before = state?.others ?: 0
            code = onInvite()
        }
        LinkRow(strings.scanCode) { scans = true }
    }
    code?.let {
        AlertDialog(
            onDismissRequest = { code = null },
            text = { CodeCard(it, (state?.others ?: 0) > before) },
            confirmButton = { TextButton({ code = null }) { Text(strings.ok) } },
        )
    }
    if (scans) ScanDialog(onJoin) { scans = false }
}

@Composable
fun CodeCard(code: String, connected: Boolean) = Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) {
    if (connected) return@Column Text(strings.connected, style = MaterialTheme.typography.headlineSmall)
    val matrix = remember(code) { Encoder.encode(code, ErrorCorrectionLevel.M).matrix }
    val name = strings.showCode
    // Black on white in dark mode, too, as not every camera reads it the other way around.
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f).background(Color.White, RoundedCornerShape(16.dp)).padding(20.dp).fillMaxSize().semantics { contentDescription = name }) {
        // Whole pixels, or lines show between them.
        val side = (size.width / matrix.width).toInt().toFloat()
        val start = (size.width - side * matrix.width) / 2
        for (y in 0..<matrix.height) for (x in 0..<matrix.width) {
            if (matrix.get(x, y).toInt() == 1) drawRect(Color.Black, Offset(start + x * side, start + y * side), Size(side, side))
        }
    }
    Text(strings.showCodeHow, style = MaterialTheme.typography.bodyMedium)
}
