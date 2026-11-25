package com.projetoicc.presencanfc.ui.theme   // mantenha o package original do seu arquivo

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = TapInPurple,
    onPrimary = TapInOnPurple,
    primaryContainer = TapInPurpleContainer,
    onPrimaryContainer = TapInOnPurpleContainer,
    secondary = TapInViolet,
    onSecondary = TapInOnViolet,
    secondaryContainer = TapInVioletContainer,
    onSecondaryContainer = TapInOnVioletContainer,
    tertiary = TapInAccent,
    onTertiary = TapInOnAccent,
    tertiaryContainer = TapInAccentContainer,
    onTertiaryContainer = TapInOnAccentContainer,
    background = TapInBackground,
    onBackground = TapInOnBackground,
    surface = TapInBackground,
    onSurface = TapInOnBackground,
    surfaceVariant = TapInSurfaceVariant,
    onSurfaceVariant = TapInOnSurfaceVariant,
    outline = TapInOutline,
    // Cartões em lilás bem claro sobre o fundo branco
    surfaceDim = Color(0xFFDED8E1),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF8FF),
    surfaceContainer = Color(0xFFF7F2FB),
    surfaceContainerHigh = Color(0xFFF3EDF7),
    surfaceContainerHighest = Color(0xFFEEE8F3)
)

private val DarkColors = darkColorScheme(
    primary = TapInPurpleDark,
    onPrimary = TapInOnPurpleDark,
    primaryContainer = TapInPurpleContainerDark,
    onPrimaryContainer = TapInOnPurpleContainerDark,
    secondary = TapInVioletDark,
    onSecondary = TapInOnVioletDark,
    secondaryContainer = TapInVioletContainerDark,
    onSecondaryContainer = TapInOnVioletContainerDark,
    tertiary = TapInAccentDark,
    onTertiary = TapInOnAccentDark,
    tertiaryContainer = TapInAccentContainerDark,
    onTertiaryContainer = TapInOnAccentContainerDark,
    background = TapInBackgroundDark,
    onBackground = TapInOnBackgroundDark,
    surface = TapInBackgroundDark,
    onSurface = TapInOnBackgroundDark,
    surfaceVariant = TapInSurfaceVariantDark,
    onSurfaceVariant = TapInOnSurfaceVariantDark,
    outline = TapInOutlineDark,
    surfaceDim = Color(0xFF141218),
    surfaceBright = Color(0xFF3B383E),
    surfaceContainerLowest = Color(0xFF0F0D13),
    surfaceContainerLow = Color(0xFF1D1B20),
    surfaceContainer = Color(0xFF211F26),
    surfaceContainerHigh = Color(0xFF2B2930),
    surfaceContainerHighest = Color(0xFF36343B)
)

@Composable
fun TapInTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Sem cores dinâmicas do Android 12+, para o app manter sempre a identidade do TapIn
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}