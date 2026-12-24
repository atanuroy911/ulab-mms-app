package bd.edu.ulab.mms.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// The website's colours (app/globals.css).
private val Light = lightColorScheme(
    primary = Color(0xFF0B5C9E), onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E8F8), onPrimaryContainer = Color(0xFF06345B),
    secondary = Color(0xFF4A6076), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE8F3), onSecondaryContainer = Color(0xFF1C3347),
    background = Color(0xFFF8FAFC), onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF8FAFC), onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE8EDF3), onSurfaceVariant = Color(0xFF526071),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF0F4F8), surfaceContainerHigh = Color(0xFFE9EEF4), surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = Color(0xFF8593A3), outlineVariant = Color(0xFFD9E0E8),
    error = Color(0xFFB3261E), onError = Color.White, errorContainer = Color(0xFFFBE4E2), onErrorContainer = Color(0xFF7A1712),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF7DBDF5), onPrimary = Color(0xFF05294A),
    primaryContainer = Color(0xFF134B7C), onPrimaryContainer = Color(0xFFD6E8F8),
    secondary = Color(0xFFB3C6D9), onSecondary = Color(0xFF1C3347),
    secondaryContainer = Color(0xFF2B4259), onSecondaryContainer = Color(0xFFDDE8F3),
    background = Color(0xFF111827), onBackground = Color(0xFFE5E9EF),
    surface = Color(0xFF111827), onSurface = Color(0xFFE5E9EF),
    surfaceVariant = Color(0xFF2A3544), onSurfaceVariant = Color(0xFFA9B5C3),
    surfaceContainerLowest = Color(0xFF0D131F), surfaceContainerLow = Color(0xFF1B2432),
    surfaceContainer = Color(0xFF1B2432), surfaceContainerHigh = Color(0xFF243042), surfaceContainerHighest = Color(0xFF2D3A4D),
    outline = Color(0xFF74808F), outlineVariant = Color(0xFF334155),
    error = Color(0xFFF5B5B0), onError = Color(0xFF5C120D), errorContainer = Color(0xFF7A231D), onErrorContainer = Color(0xFFFBE4E2),
)

@Composable
fun MmsTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)

/** Good / look at this, readable on cards in both themes. */
val ColorScheme.good get() = if (background.red < 0.5f) Color(0xFF7FD6A4) else Color(0xFF14713F)
val ColorScheme.warn get() = if (background.red < 0.5f) Color(0xFFF2C063) else Color(0xFF8A5300)
