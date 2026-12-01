package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class LedgerSemanticColors(
    val paid: Color,
    val paidContainer: Color,
    val due: Color,
    val dueContainer: Color,
    val whatsApp: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val heroAccentTint: Color,
    val heroActionText: Color,
    val cardBorder: Color
)

val LocalLedgerColors = staticCompositionLocalOf {
    LedgerSemanticColors(
        paid = PaidGreen,
        paidContainer = PaidGreenContainer,
        due = DueCoral,
        dueContainer = DueCoralContainer,
        whatsApp = WhatsAppGreen,
        heroStart = DairyBlueBright,
        heroEnd = DairyBlueDark,
        heroAccentTint = Color(0xFFD6ECFF),
        heroActionText = DairyBlueDark,
        cardBorder = SubtleMilkBorder
    )
}

private val LightColorScheme = lightColorScheme(
    primary = DairyBlue,
    onPrimary = Color.White,
    primaryContainer = MilkSkyContainer,
    onPrimaryContainer = OnMilkSkyContainer,
    secondary = MalaiGold,
    onSecondary = Color.White,
    secondaryContainer = MalaiCreamContainer,
    onSecondaryContainer = OnMalaiCreamContainer,
    background = MilkCreamBackground,
    onBackground = DairyInkPrimary,
    surface = PureMilkSurface,
    onSurface = DairyInkPrimary,
    surfaceVariant = SkimMilkSurfaceVariant,
    onSurfaceVariant = DairyInkSecondary,
    outline = MilkBorderOutline,
    outlineVariant = SubtleMilkBorder,
    error = DueCoral,
    onError = Color.White,
    errorContainer = DueCoralContainer,
    onErrorContainer = DueCoral
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = Color(0xFF2E1B00),
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    background = DarkBackground,
    onBackground = DarkInkPrimary,
    surface = DarkSurface,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkInkSecondary,
    outline = DarkOutline,
    outlineVariant = Color(0xFF223347),
    error = DarkDueCoral,
    onError = Color(0xFF3A0A04),
    errorContainer = DarkDueCoralContainer,
    onErrorContainer = DarkDueCoral
)

@Composable
fun DoodhKhataTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) {
        LedgerSemanticColors(
            paid = DarkPaidGreen,
            paidContainer = DarkPaidGreenContainer,
            due = DarkDueCoral,
            dueContainer = DarkDueCoralContainer,
            whatsApp = WhatsAppGreen,
            heroStart = Color(0xFF1A5DA8),
            heroEnd = Color(0xFF0D3263),
            heroAccentTint = Color(0xFFCDE6FF),
            heroActionText = Color(0xFF0B3466),
            cardBorder = DarkOutline
        )
    } else {
        LedgerSemanticColors(
            paid = PaidGreen,
            paidContainer = PaidGreenContainer,
            due = DueCoral,
            dueContainer = DueCoralContainer,
            whatsApp = WhatsAppGreen,
            heroStart = DairyBlueBright,
            heroEnd = DairyBlueDark,
            heroAccentTint = Color(0xFFD6ECFF),
            heroActionText = DairyBlueDark,
            cardBorder = SubtleMilkBorder
        )
    }

    CompositionLocalProvider(LocalLedgerColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content
        )
    }
}
