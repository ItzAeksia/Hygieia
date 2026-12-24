package io.github.itzaeksia.hygieia.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Dark = darkColorScheme(
    primary = Color(0xFFC4A6FF), onPrimary = Color(0xFF24104F), primaryContainer = Color(0xFF4A2C8F), onPrimaryContainer = Color(0xFFF0E8FF),
    secondary = Color(0xFF9DBBFF), onSecondary = Color(0xFF0B2352), tertiary = Color(0xFFFF8CC3), onTertiary = Color(0xFF4F0A2D),
    background = Color(0xFF0D0A1F), onBackground = Color(0xFFF0ECFF), surface = Color(0xFF0D0A1F), onSurface = Color(0xFFF0ECFF),
    surfaceVariant = Color(0xFF1D1838), onSurfaceVariant = Color(0xFFC9C1E6), outline = Color(0xFF8379A8), outlineVariant = Color(0xFF9A8FC4),
    surfaceContainerHigh = Color(0xFF1D1838), surfaceContainerHighest = Color(0xFF2A2450),
    error = Color(0xFFFFB0A8), onError = Color(0xFF5A0A06), errorContainer = Color(0xFF5E1A22), onErrorContainer = Color(0xFFFFE0DD),
)

private val Light = lightColorScheme(
    primary = Color(0xFF5F35C4), onPrimary = Color.White, primaryContainer = Color(0xFFE9DEFF), onPrimaryContainer = Color(0xFF24104F),
    secondary = Color(0xFF2B5BB8), onSecondary = Color.White, tertiary = Color(0xFFB0206A), onTertiary = Color.White,
    background = Color(0xFFFBF8FF), onBackground = Color(0xFF1B1530), surface = Color(0xFFFBF8FF), onSurface = Color(0xFF1B1530),
    surfaceVariant = Color(0xFFEFE9FA), onSurfaceVariant = Color(0xFF524A6B), outline = Color(0xFF7A7096), outlineVariant = Color(0xFF8A7FA8),
    surfaceContainerHigh = Color(0xFFF1EBFC), surfaceContainerHighest = Color(0xFFE6DEF6),
    error = Color(0xFFB3261E), onError = Color.White, errorContainer = Color(0xFFFFE0DD), onErrorContainer = Color(0xFF410E0B),
)

/** Plain for now. The shared themes come in stage 2. */
@Composable
fun HygieiaTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
