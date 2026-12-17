package io.github.edname.sendvis.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Blue = Color(0xFF0A84FF)
private val BlueDark = Color(0xFF003EAA)

/** Material You colours from the wallpaper (Android 12+). */
private val dynamicColors = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun SendVisTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        dynamicColors && dark -> dynamicDarkColorScheme(context)
        dynamicColors -> dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = Color(0xFF7CB8FF), secondary = Blue)
        else -> lightColorScheme(primary = BlueDark, secondary = Blue)
    }
    MaterialTheme(colorScheme = colors, content = content)
}
