package dev.canto.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The mockup's stroke icons. */
object Icons {
    val Undo = icon("Undo", "M8 5 4 9l4 4", "M4 9h10a5.5 5.5 0 0 1 0 11H9")
    val Tune = icon("Tune", "M4 7h9.4M18.6 7H20M4 17h1.4M10.6 17H20", "M13.4 7a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0", "M5.4 17a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0")
    val Back = icon("Back", "M19 12H5M11 6l-6 6 6 6")
    val Down = icon("Down", "m6 9.5 6 6 6-6")
    val Next = icon("Next", "m9.5 6 6 6-6 6")
    val Add = icon("Add", "M12 5v14M5 12h14")
    val Edit = icon("Edit", "M4 20h4L19 9l-4-4L4 16z")
    val Cross = icon("Cross", "M6 6l12 12M18 6 6 18", stroke = 2.6f)
    val Tick = icon("Tick", "M4.5 12.5 10 18 20 6.5", stroke = 2.6f)
    val Speak = icon("Speak", "M15.5 9a4.2 4.2 0 0 1 0 6M18 6.5a7.8 7.8 0 0 1 0 11", filled = "M4 9.5v5h3.5L12 18.5v-13L7.5 9.5z")
    val Flag = icon("Flag", "M6 21V4", "M6 4.5h12l-3 4.5 3 4.5H6")
    val Flagged = icon("Flagged", "M6 21V4", filled = "M6 4.5h12l-3 4.5 3 4.5H6z")
    val Road = icon("Road", "M4 15v-3a8 8 0 0 1 16 0v3", filled = "M4 14h3v6H5.5A1.5 1.5 0 0 1 4 18.5zM20 14h-3v6h1.5a1.5 1.5 0 0 0 1.5 -1.5z")
    val Topic = icon("Topic", "M4 4.5h7.5l8 8-7 7-8.5-8.5zM8.3 8.8v.01")
    val Tones = icon("Tones", "M3 7h5", "M9.5 17l5-9", "M16.5 9l4.5 9", stroke = 2.4f)
    val Share = icon("Share", "M12 15V4M8 7.5 12 3.5l4 4M7 11H5v9.5h14V11h-2")
    val Play = icon("Play", filled = "M8 5.5v13l10.5-6.5z")
    val Pause = icon("Pause", "M8.5 6v12M15.5 6v12", stroke = 3.4f)
    val Skip = icon("Skip", "M18 6v12", filled = "M6 6.5v11l8.5-5.5z")
    val Previous = icon("Previous", "M6 6v12", filled = "M18 6.5v11L9.5 12z")
    val Download = icon("Download", "M12 4v11M7 10.5l5 5 5-5M5 20h14")
    val Drag = icon("Drag", "M9 6v.01M15 6v.01M9 12v.01M15 12v.01M9 18v.01M15 18v.01", stroke = 2.8f)
    val Remove = icon("Remove", "M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0M6 6l12 12")

    private fun icon(name: String, vararg paths: String, filled: String? = null, stroke: Float = 2f): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            val ink = SolidColor(Color.Black)
            fun add(path: String, fill: Boolean) = addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                fill = if (fill) ink else null,
                stroke = ink,
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            filled?.let { add(it, true) }
            paths.forEach { add(it, false) }
        }.build()
}
