package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class NexoraSemanticColors(
    val success: Color,
    val warning: Color,
    val accentCyan: Color,
    val editorBackground: Color,
    val editorGutter: Color,
    val syntaxKeyword: Color,
    val syntaxString: Color,
    val syntaxComment: Color,
    val syntaxType: Color,
    val syntaxNumber: Color,
    val syntaxFunction: Color,
    val terminalBackground: Color,
    val terminalGreen: Color,
    val terminalCyan: Color,
    val terminalYellow: Color,
    val terminalRed: Color,
    val terminalMuted: Color,
    val composerBorder: Color,
    val isDark: Boolean
)

val LocalNexoraColors = staticCompositionLocalOf {
    NexoraSemanticColors(
        success = NexoraEmerald,
        warning = NexoraAmber,
        accentCyan = NexoraCyan,
        editorBackground = LightSurface,
        editorGutter = LightSurfaceVariant,
        syntaxKeyword = SyntaxKeywordLight,
        syntaxString = SyntaxStringLight,
        syntaxComment = SyntaxCommentLight,
        syntaxType = SyntaxTypeLight,
        syntaxNumber = SyntaxNumberLight,
        syntaxFunction = SyntaxFunctionLight,
        terminalBackground = TerminalBgDark,
        terminalGreen = TerminalGreen,
        terminalCyan = TerminalCyan,
        terminalYellow = TerminalYellow,
        terminalRed = TerminalRed,
        terminalMuted = TerminalMuted,
        composerBorder = LightOutline,
        isDark = false
    )
}

private val LightColors = lightColorScheme(
    primary = NexoraIndigo,
    onPrimary = Color.White,
    primaryContainer = NexoraIndigoSoft,
    onPrimaryContainer = NexoraIndigo,
    secondary = NexoraCyan,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFFAFE),
    onSecondaryContainer = Color(0xFF0E7490),
    tertiary = NexoraEmerald,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightBackground,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = NexoraRose,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF818CF8),
    onPrimary = Color(0xFF0F172A),
    primaryContainer = Color(0xFF1E1B4B),
    onPrimaryContainer = Color(0xFFC7D2FE),
    secondary = NexoraCyanBright,
    onSecondary = Color(0xFF083344),
    secondaryContainer = Color(0xFF164E63),
    onSecondaryContainer = Color(0xFFCFFAFE),
    tertiary = NexoraEmerald,
    onTertiary = Color(0xFF022C22),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF283548),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

private val NexoraShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class ThemePreference { SYSTEM, LIGHT, DARK }

@Composable
fun NexoraTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val colorScheme = if (darkTheme) DarkColors else LightColors
    val semanticColors = if (darkTheme) {
        NexoraSemanticColors(
            success = NexoraEmerald,
            warning = NexoraAmber,
            accentCyan = NexoraCyanBright,
            editorBackground = Color(0xFF0B1120),
            editorGutter = Color(0xFF080D1A),
            syntaxKeyword = SyntaxKeywordDark,
            syntaxString = SyntaxStringDark,
            syntaxComment = SyntaxCommentDark,
            syntaxType = SyntaxTypeDark,
            syntaxNumber = SyntaxNumberDark,
            syntaxFunction = SyntaxFunctionDark,
            terminalBackground = TerminalBgDark,
            terminalGreen = TerminalGreen,
            terminalCyan = TerminalCyan,
            terminalYellow = TerminalYellow,
            terminalRed = TerminalRed,
            terminalMuted = TerminalMuted,
            composerBorder = Color(0xFF273449),
            isDark = true
        )
    } else {
        NexoraSemanticColors(
            success = NexoraEmerald,
            warning = NexoraAmber,
            accentCyan = NexoraCyan,
            editorBackground = Color(0xFFF8FAFC),
            editorGutter = Color(0xFFF1F5F9),
            syntaxKeyword = SyntaxKeywordLight,
            syntaxString = SyntaxStringLight,
            syntaxComment = SyntaxCommentLight,
            syntaxType = SyntaxTypeLight,
            syntaxNumber = SyntaxNumberLight,
            syntaxFunction = SyntaxFunctionLight,
            terminalBackground = TerminalBgDark,
            terminalGreen = TerminalGreen,
            terminalCyan = TerminalCyan,
            terminalYellow = TerminalYellow,
            terminalRed = TerminalRed,
            terminalMuted = TerminalMuted,
            composerBorder = LightOutline,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalNexoraColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NexoraTypography,
            shapes = NexoraShapes,
            content = content
        )
    }
}
