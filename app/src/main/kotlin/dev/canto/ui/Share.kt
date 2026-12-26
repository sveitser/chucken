package dev.canto.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Keeps in [layer] what this looks like, with a margin of [color] around it. */
@Composable
internal fun Modifier.pictured(layer: GraphicsLayer, color: Color): Modifier {
    val margin = with(LocalDensity.current) { 16.dp.toPx() }
    return drawWithContent {
        layer.record(size = IntSize(size.width.roundToInt(), (size.height + 2 * margin).roundToInt())) {
            drawRect(color)
            translate(top = margin) { this@drawWithContent.drawContent() }
        }
        drawContent()
    }
}

/** Offers to send what [layer] shows, as a PNG. */
internal suspend fun share(context: Context, layer: GraphicsLayer) {
    val picture = layer.toImageBitmap().asAndroidBitmap()
    val file = withContext(Dispatchers.IO) {
        // One name, so that they do not pile up.
        File(context.cacheDir, "shared").apply { mkdirs() }.resolve("chucken.png").also { file ->
            file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.shared", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The preview reads the picture from here.
    send.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(send, null))
}
