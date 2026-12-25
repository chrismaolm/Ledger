package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.local.ThemeMode

data class LedgerExtendedColors(
    val expenseAccent: Color,
    val expenseContainer: Color,
    val hairlineBorder: Color,
    val subtleSurface: Color
)

val LocalLedgerColors = staticCompositionLocalOf {
    LedgerExtendedColors(
        expenseAccent = TerracottaExpenseLight,
        expenseContainer = TerracottaContainerLight,
        hairlineBorder = HairlineBorderLight,
        subtleSurface = SurfaceSubtleLight
    )
}

private val LightColorScheme = lightColorScheme(
    primary = PinePrimaryLight,
    onPrimary = Color.White,
    primaryContainer = PineContainerLight,
    onPrimaryContainer = PinePrimaryLight,
    secondary = InkSecondaryLight,
    onSecondary = Color.White,
    tertiary = TerracottaExpenseLight,
    onTertiary = Color.White,
    tertiaryContainer = TerracottaContainerLight,
    onTertiaryContainer = TerracottaExpenseLight,
    background = PaperBackgroundLight,
    onBackground = InkPrimaryLight,
    surface = CardSurfaceLight,
    onSurface = InkPrimaryLight,
    surfaceVariant = SurfaceSubtleLight,
    onSurfaceVariant = InkSecondaryLight,
    outline = HairlineBorderLight,
    outlineVariant = HairlineBorderLight,
    error = TerracottaExpenseLight
)

private val DarkColorScheme = darkColorScheme(
    primary = MintPrimaryDark,
    onPrimary = Color(0xFF06291D),
    primaryContainer = MintContainerDark,
    onPrimaryContainer = MintPrimaryDark,
    secondary = InkSecondaryDark,
    onSecondary = CharcoalBackgroundDark,
    tertiary = AmberExpenseDark,
    onTertiary = Color(0xFF2B1204),
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = AmberExpenseDark,
    background = CharcoalBackgroundDark,
    onBackground = InkPrimaryDark,
    surface = CardSurfaceDark,
    onSurface = InkPrimaryDark,
    surfaceVariant = SurfaceSubtleDark,
    onSurfaceVariant = InkSecondaryDark,
    outline = HairlineBorderDark,
    outlineVariant = HairlineBorderDark,
    error = AmberExpenseDark
)

private val LedgerShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SnapLedgerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
    val extendedColors = if (isDark) {
        LedgerExtendedColors(
            expenseAccent = AmberExpenseDark,
            expenseContainer = AmberContainerDark,
            hairlineBorder = HairlineBorderDark,
            subtleSurface = SurfaceSubtleDark
        )
    } else {
        LedgerExtendedColors(
            expenseAccent = TerracottaExpenseLight,
            expenseContainer = TerracottaContainerLight,
            hairlineBorder = HairlineBorderLight,
            subtleSurface = SurfaceSubtleLight
        )
    }

    CompositionLocalProvider(LocalLedgerColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = LedgerShapes,
            content = content
        )
    }
}
