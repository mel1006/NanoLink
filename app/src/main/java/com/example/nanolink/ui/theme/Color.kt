package com.example.nanolink.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

internal val DayColors = lightColorScheme(
    primary = Color(0xFF92452F), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDECB), onPrimaryContainer = Color(0xFF552C20),
    secondary = Color(0xFF77536A), secondaryContainer = Color(0xFFEEDDEA),
    onSecondaryContainer = Color(0xFF472B40),
    background = Color(0xFFF9F4EC), onBackground = Color(0xFF302831),
    surface = Color(0xFFF9F4EC), onSurface = Color(0xFF302831),
    surfaceContainer = Color(0xFFFFFCF7), surfaceContainerHigh = Color(0xFFEFE5DB),
    surfaceVariant = Color(0xFFEEE3D9), onSurfaceVariant = Color(0xFF645653),
    outline = Color(0xFF897770), outlineVariant = Color(0xFFDFD3C9),
)

internal val NightColors = darkColorScheme(
    primary = Color(0xFFFFB495), onPrimary = Color(0xFF522719),
    primaryContainer = Color(0xFF643B32), onPrimaryContainer = Color(0xFFFFDDCA),
    secondary = Color(0xFFDCB8D1), secondaryContainer = Color(0xFF513B4D),
    onSecondaryContainer = Color(0xFFFFE6F7),
    background = Color(0xFF1E1A20), onBackground = Color(0xFFF6EDE7),
    surface = Color(0xFF1E1A20), onSurface = Color(0xFFF6EDE7),
    surfaceContainer = Color(0xFF2C252B), surfaceContainerHigh = Color(0xFF392F36),
    surfaceVariant = Color(0xFF463B40), onSurfaceVariant = Color(0xFFDBCCC6),
    outline = Color(0xFFAD9792), outlineVariant = Color(0xFF53464B),
)
