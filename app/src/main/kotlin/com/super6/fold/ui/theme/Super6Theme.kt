package com.super6.fold.ui.theme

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

private val Super6DarkColors = darkColorScheme(
    primary = Color(0xFF7CB4FF),
    onPrimary = Color(0xFF002F65),
    primaryContainer = Color(0xFF0C468A),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFF5AD8C7),
    onSecondary = Color(0xFF003731),
    background = Color(0xFF0E1218),
    surface = Color(0xFF141922),
    surfaceVariant = Color(0xFF1F2735),
)

private val Super6LightColors = lightColorScheme(
    primary = Color(0xFF1256A8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E3FF),
    onPrimaryContainer = Color(0xFF001B3E),
    secondary = Color(0xFF006B60),
    background = Color(0xFFF6F8FC),
    surface = Color.White,
)

@Composable
fun Super6Theme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> Super6DarkColors
        else -> Super6LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
