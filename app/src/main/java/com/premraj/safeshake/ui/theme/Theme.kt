package com.premraj.safeshake.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF0A6C74),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFA8EFF5),
    onPrimaryContainer = Color(0xFF002022),
    secondary = Color(0xFF4A6365),
    secondaryContainer = Color(0xFFCDE8EA),
    surface = Color(0xFFF7FAFA),
    surfaceVariant = Color(0xFFDCE4E4),
    background = Color(0xFFF7FAFA),
    error = Color(0xFFBA1A1A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF87D3D9),
    onPrimary = Color(0xFF00363A),
    primaryContainer = Color(0xFF004F55),
    onPrimaryContainer = Color(0xFFA8EFF5),
    secondary = Color(0xFFB1CCCE),
    secondaryContainer = Color(0xFF334B4D),
    surface = Color(0xFF101414),
    background = Color(0xFF101414),
)

@Composable
fun SafeShakeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
