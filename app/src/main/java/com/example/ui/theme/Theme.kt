package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider

private val DarkColorScheme =
  darkColorScheme(
    primary = SunsetPrimary,
    primaryContainer = SunsetPrimaryContainer,
    onPrimaryContainer = SunsetOnPrimaryContainer,
    secondary = SunsetPrimary.copy(alpha = 0.8f),
    tertiary = Color(0xFFFF9E80),
    background = SunsetBackground,
    surface = SunsetSurface,
    surfaceVariant = SunsetSurfaceVariant,
    onBackground = Color(0xFFF0EAE8),
    onSurface = Color(0xFFF0EAE8),
    onSurfaceVariant = Color(0xFFD6C8C5),
    outline = Color(0xFF534340),
    error = ImmersiveError
  )

private val ClassicLightColorScheme =
  lightColorScheme(
    primary = Color(0xFF2B55E2),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE8EDFF),
    onPrimaryContainer = Color(0xFF001552),
    secondary = Color(0xFF435C91),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2E7FC),
    onSecondaryContainer = Color(0xFF0F1E3D),
    tertiary = Color(0xFF7D5260),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF9FAFF),
    onBackground = Color(0xFF1B1B1F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1B1F),
    surfaceVariant = Color(0xFFE2E2EC),
    onSurfaceVariant = Color(0xFF45464F),
    outline = Color(0xFF767680),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF)
  )

private val GlassColorScheme =
  darkColorScheme(
    primary = CosmicPrimary,
    primaryContainer = CosmicPrimaryContainer,
    onPrimaryContainer = CosmicOnPrimaryContainer,
    secondary = CosmicPrimary.copy(alpha = 0.8f),
    tertiary = Color(0xFF80DEEA),
    background = CosmicBackground,
    surface = CosmicSurface,
    surfaceVariant = CosmicSurfaceVariant,
    onBackground = Color(0xFFE2E9F3),
    onSurface = Color(0xFFE2E9F3),
    onSurfaceVariant = Color(0xFFB0BDD4),
    outline = Color(0xFF3B4861),
    error = ImmersiveError
  )

private val FrostedColorScheme =
  darkColorScheme(
    primary = AuroraPrimary,
    primaryContainer = AuroraPrimaryContainer,
    onPrimaryContainer = AuroraOnPrimaryContainer,
    secondary = AuroraPrimary.copy(alpha = 0.8f),
    tertiary = Color(0xFF80CBC4),
    background = AuroraBackground,
    surface = AuroraSurface,
    surfaceVariant = AuroraSurfaceVariant,
    onBackground = Color(0xFFE1ECE6),
    onSurface = Color(0xFFE1ECE6),
    onSurfaceVariant = Color(0xFFB2CBBF),
    outline = Color(0xFF384E44),
    error = ImmersiveError
  )

@Composable
fun MyApplicationTheme(
  themeName: String = "SYSTEM",
  darkTheme: Boolean = true,
  dynamicColor: Boolean = false,
  currentLanguage: String = "EN",
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when (themeName) {
      "LIGHT" -> ClassicLightColorScheme
      "DARK" -> DarkColorScheme
      "GLASS" -> GlassColorScheme
      "FROSTED" -> FrostedColorScheme
      else -> {
        if (darkTheme) DarkColorScheme else ClassicLightColorScheme
      }
    }

  val alignedTypography = if (currentLanguage == "FA") {
    androidx.compose.material3.Typography(
      displayLarge = com.example.ui.theme.Typography.displayLarge.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
      displayMedium = com.example.ui.theme.Typography.displayMedium.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
      displaySmall = com.example.ui.theme.Typography.displaySmall.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
      headlineLarge = com.example.ui.theme.Typography.headlineLarge.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
      headlineMedium = com.example.ui.theme.Typography.headlineMedium.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
      headlineSmall = com.example.ui.theme.Typography.headlineSmall.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
      titleLarge = com.example.ui.theme.Typography.titleLarge.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
      titleMedium = com.example.ui.theme.Typography.titleMedium.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
      titleSmall = com.example.ui.theme.Typography.titleSmall.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
      bodyLarge = com.example.ui.theme.Typography.bodyLarge.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
      bodyMedium = com.example.ui.theme.Typography.bodyMedium.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
      bodySmall = com.example.ui.theme.Typography.bodySmall.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
      labelLarge = com.example.ui.theme.Typography.labelLarge.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
      labelMedium = com.example.ui.theme.Typography.labelMedium.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
      labelSmall = com.example.ui.theme.Typography.labelSmall.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl)
    )
  } else {
    com.example.ui.theme.Typography
  }

  MaterialTheme(colorScheme = colorScheme, typography = alignedTypography) {
    val localTextStyle = LocalTextStyle.current
    val farsiTextStyle = if (currentLanguage == "FA") {
      localTextStyle.copy(textAlign = TextAlign.Right, textDirection = TextDirection.Rtl)
    } else {
      localTextStyle
    }
    CompositionLocalProvider(LocalTextStyle provides farsiTextStyle, content = content)
  }
}
