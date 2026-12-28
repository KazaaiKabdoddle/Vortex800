package com.vortex800.dash.ui

import android.graphics.Color as AndroidColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.vortex800.dash.model.DashboardProfile
import com.vortex800.dash.model.DashboardThemePreset

internal fun hexToColor(hex: String, fallback: Color = Color(0xFF00E5A8)): Color = runCatching {
    val normalized = hex.trim().let { if (it.startsWith("#")) it else "#$it" }
    Color(AndroidColor.parseColor(normalized))
}.getOrDefault(fallback)

internal fun colorToHex(color: Color): String = String.format("#%06X", 0xFFFFFF and color.toArgb())

internal fun normalizeHex(hex: String): String? {
    val candidate = hex.trim().let { if (it.startsWith("#")) it else "#$it" }
    return runCatching {
        val parsed = AndroidColor.parseColor(candidate)
        String.format("#%06X", 0xFFFFFF and parsed)
    }.getOrNull()
}

@Composable
internal fun VortexTheme(profile: DashboardProfile, content: @Composable () -> Unit) {
    val accent = hexToColor(profile.globalAccentColorHex)
    val background = hexToColor(profile.globalBackgroundColorHex, Color(0xFF071110))
    val text = hexToColor(profile.globalTextColorHex, Color(0xFFE8FFF8))
    val daylight = profile.themePreset == DashboardThemePreset.DAYLIGHT_HIGH_CONTRAST
    val scheme = if (daylight) {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            background = background,
            onBackground = text,
            surface = Color(0xFFF2F5F5),
            onSurface = text,
            surfaceVariant = Color(0xFFE3EAEA),
            onSurfaceVariant = Color(0xFF253238),
            secondary = Color(0xFF445B5D),
            error = Color(0xFFB3261E),
            outline = Color(0xFF899A9B),
            outlineVariant = Color(0xFFC3CECE),
        )
    } else {
        darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF04100D),
            background = background,
            onBackground = text,
            surface = background.copy(red = (background.red + 0.04f).coerceAtMost(1f), green = (background.green + 0.04f).coerceAtMost(1f), blue = (background.blue + 0.04f).coerceAtMost(1f)),
            onSurface = text,
            surfaceVariant = Color(0xFF172321),
            onSurfaceVariant = text,
            secondary = Color(0xFF9BB8AE),
            error = Color(0xFFFF5C64),
            outline = Color(0xFF50625D),
            outlineVariant = Color(0xFF293B36),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
