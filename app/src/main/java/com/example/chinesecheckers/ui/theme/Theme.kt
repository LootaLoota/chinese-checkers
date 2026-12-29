package com.example.chinesecheckers.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.chinesecheckers.game.PlayerColor

val WarmWoodLight = Color(0xFFE7C792)
val WarmWoodDark = Color(0xFFC59656)
val WoodRim = Color(0xFF7A4E24)
val HoleDimple = Color(0xFF9C723C)
val WarmBackground = Color(0xFFF6F1E9)
val WarmSurface = Color(0xFFFFFBF5)

fun PlayerColor.toComposeColor(): Color = when (this) {
    PlayerColor.RED -> Color(0xFFD93025)
    PlayerColor.BLUE -> Color(0xFF1A73E8)
    PlayerColor.GREEN -> Color(0xFF1E8E3E)
    PlayerColor.YELLOW -> Color(0xFFF9AB00)
    PlayerColor.ORANGE -> Color(0xFFE8710A)
    PlayerColor.PURPLE -> Color(0xFF8E24AA)
}

fun PlayerColor.toLightHighlight(): Color = when (this) {
    PlayerColor.RED -> Color(0xFFFF8A80)
    PlayerColor.BLUE -> Color(0xFF8AB4F8)
    PlayerColor.GREEN -> Color(0xFF81C995)
    PlayerColor.YELLOW -> Color(0xFFFDE293)
    PlayerColor.ORANGE -> Color(0xFFFCC992)
    PlayerColor.PURPLE -> Color(0xFFD7AEFB)
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF7A4E24),
    onPrimary = Color.White,
    secondary = Color(0xFFA67449),
    onSecondary = Color.White,
    background = WarmBackground,
    onBackground = Color(0xFF231A12),
    surface = WarmSurface,
    onSurface = Color(0xFF231A12),
    surfaceVariant = Color(0xFFEDE2D3),
    onSurfaceVariant = Color(0xFF4E3E2E)
)

@Composable
fun ChineseCheckersTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content
    )
}
