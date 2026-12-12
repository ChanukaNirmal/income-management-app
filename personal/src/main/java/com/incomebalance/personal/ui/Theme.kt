package com.incomebalance.personal.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

val Teal = Color(0xFF0F766E)
val TealDark = Color(0xFF115E59)
val TealSoft = Color(0xFFCCFBF1)
val Amber = Color(0xFFF59E0B)
val Ink = Color(0xFF0F172A)
val Muted = Color(0xFF64748B)
val AppBg = Color(0xFFF6F8F7)
val CardBorder = Color(0xFFE5EAE8)
val IncomeGreen = Color(0xFF047857)
val ExpenseRed = Color(0xFFDC2626)
val IncomeSoft = Color(0xFFDCFCE7)
val ExpenseSoft = Color(0xFFFEE2E2)
val InfoBlue = Color(0xFF2563EB)
val InfoBlueSoft = Color(0xFFEFF6FF)
val WarnAmber = Color(0xFFB45309)
val WarnAmberSoft = Color(0xFFFFFBEB)
val WarnAmberBorder = Color(0xFFFDE68A)

private val Colors = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    primaryContainer = TealSoft,
    onPrimaryContainer = TealDark,
    secondary = Amber,
    onSecondary = Color.White,
    background = AppBg,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFF1F5F4),
    onSurfaceVariant = Muted,
    outline = CardBorder,
    error = ExpenseRed
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.2.sp)
)

@Composable
fun IncomeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Colors,
        typography = AppTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(22.dp),
            extraLarge = RoundedCornerShape(28.dp)
        ),
        content = content
    )
}
