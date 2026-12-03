package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.santuracademy.designsystem.SanturAppFontFamily

// Aligned with SANTURA unified application font family
val Typography = Typography(
    bodyLarge = TextStyle(
        fontFamily = SanturAppFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    )
)
