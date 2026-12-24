package bd.edu.ulab.mms.ui

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.material3.Shapes
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.R
import bd.edu.ulab.mms.data.Look

// The website's colours (app/globals.css: :root and .dark), its font, and dark unless they choose otherwise.
internal val Light = lightColorScheme(
    primary = Color(0xFF005B9F), onPrimary = Color.White,
    primaryContainer = Color(0xFFE0ECF5), onPrimaryContainer = Color(0xFF004A82),
    secondary = Color(0xFF59656E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFF2F2F2), onSecondaryContainer = Color(0xFF111A22),
    background = Color(0xFFF8F8F8), onBackground = Color(0xFF040C13),
    surface = Color(0xFFF8F8F8), onSurface = Color(0xFF040C13),
    surfaceVariant = Color(0xFFF2F2F2), onSurfaceVariant = Color(0xFF59656E),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF2F2F2), surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE6E8EA),
    outline = Color(0xFF8E8E8E), outlineVariant = Color(0xFFE1E3E5),
    inverseSurface = Color(0xFF111A22), inverseOnSurface = Color(0xFFF8F8F8),
    error = Color(0xFFC80009), onError = Color.White, errorContainer = Color(0xFFFCE5E6), onErrorContainer = Color(0xFF8C0006),
)
internal val Dark = darkColorScheme(
    primary = Color(0xFF0099F0), onPrimary = Color.White,
    primaryContainer = Color(0xFF16344E), onPrimaryContainer = Color(0xFF6CC4FA),
    secondary = Color(0xFFAAB1BC), onSecondary = Color(0xFF111827),
    secondaryContainer = Color(0xFF374151), onSecondaryContainer = Color(0xFFF9FAFB),
    background = Color(0xFF111827), onBackground = Color(0xFFF3F4F6),
    surface = Color(0xFF111827), onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF374151), onSurfaceVariant = Color(0xFFAAB1BC),
    surfaceContainerLowest = Color(0xFF0B111E), surfaceContainerLow = Color(0xFF1F2937),
    surfaceContainer = Color(0xFF283341), surfaceContainerHigh = Color(0xFF1F2937), surfaceContainerHighest = Color(0xFF374151),
    outline = Color(0xFF6B7584), outlineVariant = Color(0xFF353E4B),
    inverseSurface = Color(0xFF374151), inverseOnSurface = Color(0xFFF9FAFB),
    error = Color(0xFFFF7A85), onError = Color(0xFF3B0009), errorContainer = Color(0xFF4A1C27), onErrorContainer = Color(0xFFFFD5D9),
)

@OptIn(ExperimentalTextApi::class)
private fun family(font: Int) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { Font(font, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) },
)
internal val Geist = family(R.font.geist)
internal val GeistMono = family(R.font.geist_mono)
internal val SpaceGrotesk = family(R.font.space_grotesk)
internal val Orbitron = family(R.font.orbitron)
internal val Oswald = family(R.font.oswald)

private fun Typography.map(f: (TextStyle) -> TextStyle) = Typography(
    f(displayLarge), f(displayMedium), f(displaySmall), f(headlineLarge), f(headlineMedium), f(headlineSmall), f(titleLarge), f(titleMedium),
    f(titleSmall), f(bodyLarge), f(bodyMedium), f(bodySmall), f(labelLarge), f(labelMedium), f(labelSmall),
)

/** The design's fonts: one for everything, maybe another for the large titles. */
private fun type(skin: Skin) = Typography().map { it.copy(fontFamily = skin.body, letterSpacing = 0.sp) }.run {
    val own = skin.head != skin.body
    fun large(t: TextStyle, tight: Double) = t.copy(fontFamily = skin.head, fontWeight = FontWeight.Bold, letterSpacing = if (own) 0.4.sp else tight.sp)
    copy(
        displaySmall = large(displaySmall, -0.8), headlineMedium = large(headlineMedium, -0.6), headlineSmall = large(headlineSmall, -0.4),
        titleLarge = large(titleLarge, -0.2).copy(fontSize = if (skin.head == Orbitron) 18.sp else 20.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Text fields and small parts get the website's corners. */
private fun shapes(skin: Skin) = Shapes(extraSmall = small(skin, 12), small = small(skin, 10), medium = small(skin, 12), large = small(skin, 16), extraLarge = small(skin, 28))
private fun small(skin: Skin, size: Int) = corner(skin, size.dp) as CornerBasedShape

@Composable
fun MmsTheme(content: @Composable () -> Unit) {
    val look by App.of(LocalContext.current).session.look.collectAsStateWithLifecycle()
    val dark = when (look) { Look.DARK -> true; Look.LIGHT -> false; Look.PHONE -> isSystemInDarkTheme() }
    val activity = LocalActivity.current as? ComponentActivity
    // The clock and battery must stay readable when the app is dark and the phone isn't.
    LaunchedEffect(dark) {
        val none = Color.Transparent.toArgb()
        val style = if (dark) SystemBarStyle.dark(none) else SystemBarStyle.light(none, none)
        activity?.enableEdgeToEdge(style, style)
    }
    val a by App.of(LocalContext.current).session.appearance.collectAsStateWithLifecycle()
    val shown = remember(a, dark) { Shown(SKINS.find { it.id == a.shown } ?: SKINS[0], a, dark) }
    CompositionLocalProvider(LocalShown provides shown) {
        MaterialTheme(remember(shown) { scheme(shown.skin, dark, a) }, remember(shown.skin) { shapes(shown.skin) }, remember(shown.skin) { type(shown.skin) }, content)
    }
}

val ColorScheme.isDark get() = background.red < 0.5f

/** Good / look at this, readable on cards in both themes. */
val ColorScheme.good get() = if (isDark) Color(0xFF4ADE9B) else Color(0xFF14713F)
val ColorScheme.warn get() = if (isDark) Color(0xFFFBBF24) else Color(0xFF8A5300)
