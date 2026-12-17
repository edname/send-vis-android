package io.github.edname.sendvis.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/*
 * One fixed blue palette (Material 3 tonal roles, blue primary, blue-grey neutrals), so the app looks the same on every
 * phone and matches the launcher icon (#0A84FF). Wallpaper-based dynamic colours are deliberately not used.
 * Dark is a true-black OLED theme: background and surfaces are #000000, containers only slightly lifted, and the
 * highlighted result card is dark grey, so as few pixels as possible are lit; filled buttons are dimmed
 * (primaryButtonColors) instead of using the bright `primary` as their fill.
 * The window background (res/values/colors.xml and values-night/colors.xml) must match `background` below.
 */

private val Light = lightColorScheme(
    primary = Color(0xFF0061A4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD1E4FF),
    onPrimaryContainer = Color(0xFF001D36),
    inversePrimary = Color(0xFF9ECAFF),
    secondary = Color(0xFF475D79),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD6E4F7),
    onSecondaryContainer = Color(0xFF0F1C2B),
    tertiary = Color(0xFF006A60),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF74F8E5),
    onTertiaryContainer = Color(0xFF00201C),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF8F9FF),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFF8F9FF),
    onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFDFE2EB),
    onSurfaceVariant = Color(0xFF43474E),
    surfaceTint = Color(0xFF0061A4),
    inverseSurface = Color(0xFF2E3135),
    inverseOnSurface = Color(0xFFEFF0F7),
    outline = Color(0xFF73777F),
    outlineVariant = Color(0xFFC3C7CF),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF8F9FF),
    surfaceDim = Color(0xFFD8DAE0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F3FA),
    surfaceContainer = Color(0xFFECEEF4),
    surfaceContainerHigh = Color(0xFFE6E8EE),
    surfaceContainerHighest = Color(0xFFE1E2E8),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9ECAFF),
    onPrimary = Color(0xFF003258),
    primaryContainer = Color(0xFF14171B),
    onPrimaryContainer = Color(0xFFD1E4FF),
    inversePrimary = Color(0xFF0061A4),
    secondary = Color(0xFFAFC8E8),
    onSecondary = Color(0xFF173149),
    secondaryContainer = Color(0xFF1C2633),
    onSecondaryContainer = Color(0xFFC9DDF5),
    tertiary = Color(0xFF53DBC9),
    onTertiary = Color(0xFF003731),
    tertiaryContainer = Color(0xFF005048),
    onTertiaryContainer = Color(0xFF74F8E5),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF000000),
    onBackground = Color(0xFFE1E2E8),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFE1E2E8),
    surfaceVariant = Color(0xFF43474E),
    onSurfaceVariant = Color(0xFFC3C7CF),
    surfaceTint = Color(0xFF9ECAFF),
    inverseSurface = Color(0xFFE1E2E8),
    inverseOnSurface = Color(0xFF2E3135),
    outline = Color(0xFF8D9199),
    outlineVariant = Color(0xFF43474E),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF2A2C31),
    surfaceDim = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0B0C0F),
    surfaceContainer = Color(0xFF111317),
    surfaceContainerHigh = Color(0xFF181A1E),
    surfaceContainerHighest = Color(0xFF212328),
)

/** Follows the system light/dark setting. */
@Composable
fun SendVisTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

// Dim fill for large filled controls in the OLED dark theme (instead of the bright `primary`).
private val DimFill = Color(0xFF26394F)
private val OnDimFill = Color(0xFFD1E4FF)

/** Filled buttons: standard primary in light; a dim blue in the OLED dark theme. */
@Composable
fun primaryButtonColors(): ButtonColors =
    if (isSystemInDarkTheme()) {
        ButtonDefaults.buttonColors(containerColor = DimFill, contentColor = OnDimFill)
    } else {
        ButtonDefaults.buttonColors()
    }

/** Switches: standard in light; dim track with a light thumb in the OLED dark theme. */
@Composable
fun switchColors(): SwitchColors =
    if (isSystemInDarkTheme()) {
        SwitchDefaults.colors(checkedTrackColor = DimFill, checkedThumbColor = OnDimFill, checkedBorderColor = DimFill)
    } else {
        SwitchDefaults.colors()
    }
