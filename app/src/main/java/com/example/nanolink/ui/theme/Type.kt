package com.example.nanolink.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val systemType = Typography()

val Typography = Typography(
    displayMedium = systemType.displayMedium.copy(
        fontFamily = FontFamily.Serif, fontSize = 52.sp, lineHeight = 56.sp, letterSpacing = (-1.6).sp,
    ),
    headlineMedium = systemType.headlineMedium.copy(
        fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, letterSpacing = (-0.6).sp,
    ),
    titleLarge = systemType.titleLarge.copy(
        fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, letterSpacing = (-0.35).sp,
    ),
)
