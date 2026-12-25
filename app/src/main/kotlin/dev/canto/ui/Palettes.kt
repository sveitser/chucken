package dev.canto.ui

import android.R
import android.content.Context
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.canto.Accents
import dev.canto.ColorTheme
import dev.canto.accents

internal fun ColorTheme.palette(context: Context, dark: Boolean) = when (this) {
    ColorTheme.Neon -> if (dark) Dark else Light
    ColorTheme.Phone -> phone(context, dark)
    else -> palette(accents(dark)!!)
}

/** The panels take shades of fixed lightness, on which our tones can be read whatever the wallpaper. The system's own containers may be bright in the dark. */
private fun phone(context: Context, dark: Boolean): Palette {
    fun shade(id: Int) = Color(context.getColor(id))
    return if (dark) Palette(dynamicDarkColorScheme(context).copy(
        primaryContainer = shade(R.color.system_accent1_700),
        onPrimaryContainer = shade(R.color.system_accent1_100),
        secondaryContainer = shade(R.color.system_accent2_700),
        onSecondaryContainer = shade(R.color.system_accent2_100),
        tertiaryContainer = shade(R.color.system_accent3_700),
        onTertiaryContainer = shade(R.color.system_accent3_100),
    ), Dark.tones) else Palette(dynamicLightColorScheme(context).copy(
        primaryContainer = shade(R.color.system_accent1_100),
        onPrimaryContainer = shade(R.color.system_accent1_900),
        secondaryContainer = shade(R.color.system_accent2_100),
        onSecondaryContainer = shade(R.color.system_accent2_900),
        tertiaryContainer = shade(R.color.system_accent3_100),
        onTertiaryContainer = shade(R.color.system_accent3_900),
    ), Light.tones)
}

/** The app's roles filled from the few colours of a published theme. */
private fun palette(from: Accents): Palette {
    val ground = Color(from.page)
    val text = Color(from.ink)
    val scheme = (if (from.dark) darkColorScheme() else lightColorScheme()).copy(
        primary = Color(from.mandarin),
        onPrimary = ground,
        primaryContainer = Color(from.mandarinPanel),
        onPrimaryContainer = text,
        secondary = Color(from.tick),
        onSecondary = ground,
        secondaryContainer = Color(from.tickPanel),
        onSecondaryContainer = text,
        tertiary = Color(from.cantonese),
        onTertiary = ground,
        tertiaryContainer = Color(from.cantonesePanel),
        onTertiaryContainer = text,
        error = Color(from.cross),
        onError = ground,
        errorContainer = Color(from.crossPanel),
        onErrorContainer = text,
        background = ground,
        onBackground = text,
        surface = ground,
        onSurface = text,
        surfaceVariant = Color(from.highest),
        onSurfaceVariant = Color(from.softInk),
        surfaceContainerLowest = ground,
        surfaceContainerLow = ground,
        surfaceContainer = Color(from.raised),
        surfaceContainerHigh = Color(from.raised),
        surfaceContainerHighest = Color(from.highest),
        outline = Color(from.outline),
        outlineVariant = Color(from.outlineVariant),
    )
    return Palette(scheme, ToneColors(*from.tones.toLongArray()))
}

internal fun contrast(a: Color, b: Color): Float {
    val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
    return (high + 0.05f) / (low + 0.05f)
}
