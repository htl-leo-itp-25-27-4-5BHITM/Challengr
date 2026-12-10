package com.challengrapp.challengr.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** Challengr-Farben wie im iOS-Asset-Katalog */
val ChallengrRed = Color(0xFFBA1F33)
val ChallengrDark = Color(0xFF1E000E)
val ChallengrYellow = Color(0xFFFDD006)

/** Hintergrund von Login und Onboarding (iOS `OnboardingView`) */
val ChallengrGradient = Brush.linearGradient(
    listOf(Color(0xFF140009), Color(0xFF2E0514), ChallengrRed.copy(alpha = 0.85f))
)

private val colors = darkColorScheme(
    primary = ChallengrRed,
    onPrimary = Color.White,
    secondary = ChallengrYellow,
    onSecondary = ChallengrDark,
    background = ChallengrDark,
    onBackground = Color.White,
    surface = ChallengrDark,
    onSurface = Color.White,
)

@Composable
fun ChallengrTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}
