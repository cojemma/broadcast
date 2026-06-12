package com.broadcast.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.isSystemInDarkTheme

private val LightColors = lightColorScheme(
    primary = BroadcastPrimary,
    secondary = BroadcastSecondary,
)

private val DarkColors = darkColorScheme(
    primary = BroadcastSecondary,
    secondary = BroadcastPrimary,
)

@Composable
fun BroadcastTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colors,
        content = content,
    )
}
