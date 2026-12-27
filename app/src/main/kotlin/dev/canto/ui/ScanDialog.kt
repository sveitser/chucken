package dev.canto.ui

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive

/** [onCode] says whether it was the right kind. */
@Composable
fun ScanDialog(onCode: (String) -> Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) true else null) }
    var failed by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { allowed = it }
    LaunchedEffect(Unit) { if (allowed == null) ask.launch(Manifest.permission.CAMERA) }
    AlertDialog(
        onDismissRequest = onDone,
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) {
                if (allowed == false || failed) Text(strings.noCamera) else {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))) {
                        if (allowed == true) Camera({ failed = true }) { if (onCode(it)) onDone() else wrong = true }
                    }
                    Text(
                        if (wrong) strings.notACode else strings.scanCodeHow,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onDone) { Text(strings.cancel) } },
    )
}

@Composable
private fun Camera(onFailed: () -> Unit, onText: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var request by remember { mutableStateOf<SurfaceRequest?>(null) }
    LaunchedEffect(Unit) {
        val thread = Executors.newSingleThreadExecutor()
        val cameras = try {
            ProcessCameraProvider.awaitInstance(context).apply {
                val preview = Preview.Builder().build().apply { setSurfaceProvider { request = it } }
                val frames = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                // One at a time.
                var last: String? = null
                frames.setAnalyzer(thread) { image ->
                    val text = image.use(::read)
                    if (text != null && text != last) {
                        last = text
                        context.mainExecutor.execute { onText(text) }
                    }
                }
                val camera = if (hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                bindToLifecycle(owner, camera, preview, frames)
            }
        } catch (e: Exception) {
            // Closed before it opened.
            ensureActive()
            Log.w("Canto", "No camera", e)
            thread.shutdown()
            return@LaunchedEffect onFailed()
        }
        try {
            awaitCancellation()
        } finally {
            cameras.unbindAll()
            thread.shutdown()
        }
    }
    request?.let { CameraXViewfinder(it, Modifier.fillMaxSize()) }
}

/** The text of a QR code in the picture, which may lie on any side. */
private fun read(image: ImageProxy): String? {
    val plane = image.planes[0]
    val bytes = ByteArray(plane.buffer.remaining()).also(plane.buffer::get)
    return readCode(bytes, plane.rowStride, image.width, image.height)
}

/** From the brightness of each pixel. The last row may end where the picture does. */
internal fun readCode(brightness: ByteArray, rowLength: Int, width: Int, height: Int): String? = try {
    val whole = if (brightness.size < rowLength * height) brightness.copyOf(rowLength * height) else brightness
    QRCodeReader().decode(BinaryBitmap(HybridBinarizer(PlanarYUVLuminanceSource(whole, rowLength, height, 0, 0, width, height, false)))).text
} catch (_: ReaderException) {
    null
}
