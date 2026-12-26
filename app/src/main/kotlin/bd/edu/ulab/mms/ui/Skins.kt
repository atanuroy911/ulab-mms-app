package bd.edu.ulab.mms.ui

import bd.edu.ulab.mms.data.tr
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import bd.edu.ulab.mms.R
import bd.edu.ulab.mms.data.Appearance
import kotlin.math.cos
import kotlin.math.sin

// The website's looks (Settings -> Appearance; lib/appearance.ts, app/designs.css, app/wallpapers.css,
// app/icons.css): the same ids, colours and pictures, drawn with the app's own cards and pages.

/** CSS oklch(). */
fun ok(l: Float, c: Float, h: Float, a: Float = 1f): Color {
    val r = Math.toRadians(h.toDouble())
    return Color(l, (c * cos(r)).toFloat(), (c * sin(r)).toFloat(), a, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
}

class Ink(val page: Color, val text: Color, val card: Color, val popover: Color, val accent: Color, val onAccent: Color, val muted: Color, val quiet: Color, val line: Color, val field: Color)

/** [corner]: how round, against the standard look; [cut]: corners cut off instead. */
class Skin(val id: String, val name: String, val hint: String, val corner: Float, val light: Ink?, val dark: Ink?, val cut: Boolean = false, val body: FontFamily = Geist, val head: FontFamily = body, val shout: Boolean = false)

val SKINS = listOf(
    Skin("classic", "Classic", "The standard look", 1f, null, null),
    Skin("minimal", "Modern Minimal", "Flat, monochrome, quiet", 0.5f, Ink(ok(1f, 0f, 0f), ok(0.16f, 0f, 0f), ok(1f, 0f, 0f), ok(1f, 0f, 0f), ok(0.2f, 0f, 0f), ok(0.99f, 0f, 0f), ok(0.97f, 0f, 0f), ok(0.48f, 0f, 0f), ok(0.92f, 0f, 0f), ok(0.7f, 0f, 0f)), Ink(ok(0.13f, 0f, 0f), ok(0.96f, 0f, 0f), ok(0.13f, 0f, 0f), ok(0.17f, 0f, 0f), ok(0.96f, 0f, 0f), ok(0.15f, 0f, 0f), ok(0.2f, 0f, 0f), ok(0.7f, 0f, 0f), ok(0.26f, 0f, 0f), ok(0.4f, 0f, 0f))),
    Skin("cyberpunk", "Cyberpunk", "Neon, angles and glow", 0.8f, Ink(ok(0.97f, 0.012f, 300f), ok(0.2f, 0.05f, 290f), ok(1f, 0f, 0f), ok(1f, 0f, 0f), ok(0.52f, 0.25f, 345f), ok(0.99f, 0f, 0f), ok(0.95f, 0.015f, 300f), ok(0.45f, 0.05f, 290f), ok(0.85f, 0.06f, 300f), ok(0.6f, 0.12f, 300f)), Ink(ok(0.13f, 0.03f, 290f), ok(0.94f, 0.03f, 200f), ok(0.17f, 0.04f, 290f), ok(0.18f, 0.05f, 290f), ok(0.7f, 0.25f, 345f), ok(0.13f, 0.03f, 290f), ok(0.22f, 0.05f, 285f), ok(0.76f, 0.06f, 220f), ok(0.35f, 0.1f, 300f), ok(0.45f, 0.13f, 300f)), cut = true, head = Orbitron, shout = true),
    Skin("brutalist", "Neo-Brutalist", "Bold lines, hard shadows", 0f, Ink(ok(0.97f, 0.03f, 95f), ok(0.12f, 0f, 0f), ok(1f, 0f, 0f), ok(1f, 0f, 0f), ok(0.5f, 0.24f, 265f), ok(1f, 0f, 0f), ok(0.94f, 0.03f, 95f), ok(0.38f, 0f, 0f), ok(0.12f, 0f, 0f), ok(0.12f, 0f, 0f)), Ink(ok(0.17f, 0f, 0f), ok(0.97f, 0.02f, 95f), ok(0.22f, 0f, 0f), ok(0.22f, 0f, 0f), ok(0.88f, 0.17f, 100f), ok(0.12f, 0f, 0f), ok(0.27f, 0f, 0f), ok(0.78f, 0.02f, 95f), ok(0.92f, 0.03f, 95f), ok(0.92f, 0.03f, 95f)), body = SpaceGrotesk),
    Skin("terminal", "Terminal", "Green phosphor, monospace", 0f, Ink(ok(0.97f, 0.015f, 110f), ok(0.32f, 0.09f, 150f), ok(0.99f, 0.01f, 110f), ok(0.99f, 0.01f, 110f), ok(0.42f, 0.13f, 150f), ok(0.98f, 0.02f, 110f), ok(0.94f, 0.02f, 120f), ok(0.45f, 0.07f, 150f), ok(0.75f, 0.08f, 150f), ok(0.55f, 0.1f, 150f)), Ink(ok(0.12f, 0.015f, 150f), ok(0.87f, 0.2f, 145f), ok(0.15f, 0.025f, 150f), ok(0.16f, 0.03f, 150f), ok(0.85f, 0.22f, 145f), ok(0.12f, 0.015f, 150f), ok(0.2f, 0.035f, 150f), ok(0.72f, 0.14f, 145f), ok(0.42f, 0.1f, 150f), ok(0.5f, 0.12f, 150f)), body = GeistMono),
    Skin("aurora", "Aurora Glass", "Frosted glass on a soft sky", 1.25f, Ink(ok(0.97f, 0.02f, 260f), ok(0.15f, 0.02f, 240f), ok(1f, 0f, 0f, 0.62f), ok(1f, 0f, 0f, 0.9f), ok(0.5f, 0.2f, 285f), ok(0.99f, 0f, 0f), ok(0.95f, 0.02f, 260f, 0.7f), ok(0.5f, 0.02f, 240f), ok(0.85f, 0.04f, 270f, 0.6f), ok(0.65f, 0f, 0f)), Ink(ok(0.15f, 0.04f, 275f), ok(0.96f, 0.01f, 260f), ok(0.24f, 0.05f, 275f, 0.55f), ok(0.22f, 0.05f, 275f, 0.92f), ok(0.75f, 0.15f, 285f), ok(0.15f, 0.04f, 275f), ok(0.28f, 0.05f, 275f, 0.6f), ok(0.8f, 0.03f, 260f), ok(0.6f, 0.06f, 280f, 0.3f), ok(0.6f, 0.06f, 280f, 0.5f))),
    Skin("doomsday", "Doomsday", "Iron, emerald, deep space", 0.25f, Ink(ok(0.93f, 0.006f, 170f), ok(0.22f, 0.015f, 170f), ok(0.975f, 0.004f, 170f), ok(0.985f, 0.004f, 170f), ok(0.47f, 0.12f, 160f), ok(0.99f, 0f, 0f), ok(0.91f, 0.008f, 170f), ok(0.44f, 0.02f, 170f), ok(0.8f, 0.012f, 170f), ok(0.72f, 0.02f, 170f)), Ink(ok(0.12f, 0.012f, 250f), ok(0.92f, 0.01f, 165f), ok(0.19f, 0.01f, 220f), ok(0.2f, 0.012f, 220f), ok(0.82f, 0.18f, 158f), ok(0.16f, 0.03f, 165f), ok(0.24f, 0.01f, 220f), ok(0.74f, 0.015f, 180f), ok(0.33f, 0.012f, 220f), ok(0.42f, 0.015f, 220f)), head = Oswald, shout = true),
)

class Palette(val id: String, val name: String, val hue: Float, val chroma: Float)
val PALETTES = listOf(
    Palette("ocean", "Ocean", 240f, 0.15f), Palette("indigo", "Indigo", 270f, 0.15f), Palette("violet", "Violet", 300f, 0.15f), Palette("rose", "Rose", 10f, 0.15f),
    Palette("sunset", "Sunset", 45f, 0.14f), Palette("forest", "Forest", 150f, 0.13f), Palette("teal", "Teal", 195f, 0.12f), Palette("graphite", "Graphite", 250f, 0.03f),
)

fun accent(hue: Float, chroma: Float, dark: Boolean) = if (dark) ok(0.65f, minOf(chroma + 0.03f, 0.18f), hue) else ok(0.45f, chroma, hue)

/** A design's colours with the chosen accent; Ocean, the standard, leaves each design its own. */
fun scheme(skin: Skin, dark: Boolean, a: Appearance): ColorScheme {
    val base = if (dark) Dark else Light
    val ink = if (dark) skin.dark else skin.light
    val palette = PALETTES.find { it.id == a.palette }
    val own = when {
        a.palette == "custom" -> accent(a.hue.toFloat(), 0.15f, dark)
        palette == null || palette.id == "ocean" -> null
        else -> accent(palette.hue, palette.chroma, dark)
    }
    val glass = a.glass && a.wallpaper != "none"
    var s = base
    if (ink != null) {
        val card = ink.card.compositeOver(ink.page)
        val muted = ink.muted.compositeOver(ink.page)
        s = base.copy(
            primary = ink.accent, onPrimary = ink.onAccent, secondary = ink.quiet, onSecondary = ink.page, secondaryContainer = muted, onSecondaryContainer = ink.text,
            background = ink.page, onBackground = ink.text, surface = ink.page, onSurface = ink.text, surfaceVariant = muted, onSurfaceVariant = ink.quiet,
            surfaceContainerLowest = if (dark) lerp(ink.page, Color.Black, 0.25f) else card, surfaceContainerLow = ink.card, surfaceContainer = muted,
            surfaceContainerHigh = ink.popover.compositeOver(ink.page), surfaceContainerHighest = lerp(muted, ink.text, 0.1f),
            outline = ink.field.compositeOver(ink.page), outlineVariant = ink.line, inverseSurface = ink.text, inverseOnSurface = ink.page,
        )
    }
    if (own != null) s = s.copy(primary = own, onPrimary = Color.White)
    if (own != null || ink != null) s = s.copy(
        primaryContainer = s.primary.copy(alpha = if (dark) 0.22f else 0.13f).compositeOver(s.surfaceContainerLow.compositeOver(s.background)),
        onPrimaryContainer = lerp(s.primary, s.onSurface, 0.35f), surfaceTint = s.primary, inversePrimary = s.primary,
    )
    return if (glass) s.copy(surfaceContainerLow = s.surfaceContainerLow.copy(alpha = 0.68f)) else s
}

class Shown(val skin: Skin, val a: Appearance, val dark: Boolean) {
    val backdrop get() = a.wallpaper != "none" && WALLPAPERS.any { it.id == a.wallpaper } || skin.id in listOf("cyberpunk", "aurora", "doomsday")
}
val LocalShown = staticCompositionLocalOf { Shown(SKINS[0], Appearance(), true) }

/** What pages and bars are painted with: nothing, when there is a picture behind them. */
val pageColor: Color @Composable get() = if (LocalShown.current.backdrop) Color.Transparent else MaterialTheme.colorScheme.background

/** The corners of cards, buttons and fields in this design. */
@Composable
fun corner(size: Dp): Shape = corner(LocalShown.current.skin, size)
fun corner(skin: Skin, size: Dp): Shape = if (skin.cut) CutCornerShape(topEnd = size * skin.corner, bottomStart = size * skin.corner) else RoundedCornerShape(size * skin.corner)

/** Buttons are pills in Aurora Glass. */
@Composable
fun buttonCorner(): Shape = if (LocalShown.current.skin.id == "aurora") RoundedCornerShape(50) else corner(12.dp)

/** Titles in capitals, or after a prompt, where the design has them. */
@Composable
fun titled(english: String): String { val text = tr(english); val s = LocalShown.current.skin; return if (s.id == "terminal") "> $text" else if (s.shout) text.uppercase() else text }

@Composable
fun cardLine(): BorderStroke? {
    val c = MaterialTheme.colorScheme
    return when (LocalShown.current.skin.id) {
        "brutalist" -> BorderStroke(2.dp, c.outlineVariant)
        "terminal" -> null
        "cyberpunk" -> BorderStroke(1.dp, neon(LocalShown.current.dark).copy(alpha = 0.45f))
        else -> BorderStroke(1.dp, c.outlineVariant)
    }
}

private fun neon(dark: Boolean) = if (dark) ok(0.85f, 0.15f, 200f) else ok(0.6f, 0.16f, 205f)

/** What a design draws around or on a card: a hard shadow, dashes, rivets. */
@Composable
fun Modifier.framed(shadow: Dp = 5.dp): Modifier {
    val line = MaterialTheme.colorScheme.outlineVariant
    val dark = LocalShown.current.dark
    return when (LocalShown.current.skin.id) {
        "brutalist" -> drawBehind { drawRect(line, Offset(shadow.toPx(), shadow.toPx()), size) }
        "terminal" -> drawWithContent {
            drawContent()
            val w = 1.dp.toPx()
            drawRect(line, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
        }
        "doomsday" -> {
            val energy = if (dark) ok(0.82f, 0.18f, 158f) else ok(0.6f, 0.15f, 158f)
            val rivet = if (dark) ok(0.5f, 0.012f, 220f) else ok(0.62f, 0.01f, 170f)
            drawWithContent {
                drawContent()
                drawRect(Brush.horizontalGradient(0.08f to Color.Transparent, 0.5f to energy.copy(alpha = 0.7f), 0.92f to Color.Transparent), size = Size(size.width, 1.dp.toPx()))
                val d = 7.dp.toPx()
                for (x in listOf(d, size.width - d)) for (y in listOf(d, size.height - d)) drawCircle(rivet, 1.5.dp.toPx(), Offset(x, y))
            }
        }
        else -> this
    }
}

// ------------------------------------------------------------------ behind the pages

/** A soft light: where (0-1), how wide and high (0-1), its colour. As CSS radial-gradient(w h at x y). */
class Glow(val w: Float, val h: Float, val x: Float, val y: Float, val color: Color)
class Scene(val base: Brush, val glows: List<Glow> = emptyList())
class Wallpaper(val id: String, val name: String, @param:DrawableRes val photo: Int? = null, val light: Scene? = null, val dark: Scene? = null)

private fun c(hex: Long) = Color(0xFF000000 or hex)
private fun scene(base: Long, vararg glows: Glow) = Scene(Brush.verticalGradient(listOf(c(base), c(base))), glows.toList())
private fun steel(a: Long, b: Long, d: Long) = Scene(Brush.linearGradient(0f to c(a), 0.55f to c(b), 1f to c(d)))

val WALLPAPERS = listOf(
    Wallpaper("campus", "Campus", R.drawable.wallpaper_campus),
    Wallpaper("field", "Field", R.drawable.wallpaper_field),
    Wallpaper("sky", "Sky", light = scene(0xE9ECFF, Glow(.6f, .7f, .1f, 0f, c(0x7CC4FF)), Glow(.6f, .6f, .9f, .2f, c(0xC9B8FF)), Glow(.7f, .6f, .6f, 1f, c(0xFFC1D4))), dark = scene(0x0D1022, Glow(.6f, .7f, .1f, 0f, c(0x1D3F86)), Glow(.6f, .6f, .9f, .2f, c(0x46308A)), Glow(.7f, .6f, .6f, 1f, c(0x7A2A52)))),
    Wallpaper("sunrise", "Sunrise", light = scene(0xFFE9E4, Glow(.7f, .6f, 0f, 0f, c(0xFFD29D)), Glow(.6f, .6f, 1f, .3f, c(0xFF9FB0)), Glow(.7f, .7f, .4f, 1f, c(0xB59CFF))), dark = scene(0x150D14, Glow(.7f, .6f, 0f, 0f, c(0x6B3418)), Glow(.6f, .6f, 1f, .3f, c(0x7A2448)), Glow(.7f, .7f, .4f, 1f, c(0x3A2A7A)))),
    Wallpaper("ocean", "Ocean", light = scene(0xDFF3FF, Glow(.7f, .6f, 0f, 0f, c(0x9EF0E1)), Glow(.6f, .7f, 1f, .2f, c(0x5FB4FF)), Glow(.8f, .6f, .5f, 1f, c(0x3C6CF0))), dark = scene(0x060D1C, Glow(.7f, .6f, 0f, 0f, c(0x0A5560)), Glow(.6f, .7f, 1f, .2f, c(0x0D3F80)), Glow(.8f, .6f, .5f, 1f, c(0x1A2A80)))),
    Wallpaper("meadow", "Meadow", light = scene(0xECFBE8, Glow(.7f, .6f, 0f, 0f, c(0xE7F7B0)), Glow(.6f, .7f, 1f, .3f, c(0x9EE6A8)), Glow(.8f, .6f, .4f, 1f, c(0x5EC7C2))), dark = scene(0x08130E, Glow(.7f, .6f, 0f, 0f, c(0x34501A)), Glow(.6f, .7f, 1f, .3f, c(0x145A3C)), Glow(.8f, .6f, .4f, 1f, c(0x0C4A50)))),
    Wallpaper("graphite", "Graphite", light = steel(0xEEF0F3, 0xCFD3DA, 0xA9AFBA), dark = steel(0x2A2C31, 0x1B1D22, 0x0E0F12)),
)

private fun DrawScope.glow(g: Glow) = withTransform({ translate(g.x * size.width, g.y * size.height); scale(g.w * size.width / 100f, g.h * size.height / 100f, Offset.Zero) }) {
    drawCircle(Brush.radialGradient(0f to g.color, 0.7f to g.color.copy(alpha = 0f), center = Offset.Zero, radius = 100f), 100f, Offset.Zero)
}

private fun DrawScope.paint(s: Scene) { drawRect(s.base); s.glows.asReversed().forEach { glow(it) } }

/** The wallpaper itself, in a box of any size. */
@Composable
fun WallpaperPicture(w: Wallpaper, dark: Boolean, modifier: Modifier = Modifier) {
    if (w.photo != null) Image(painterResource(w.photo), null, modifier, contentScale = ContentScale.Crop)
    else Canvas(modifier) { paint((if (dark) w.dark else w.light)!!) }
}

private fun DrawScope.sky(skin: Skin, dark: Boolean) {
    when (skin.id) {
        "aurora" -> listOf(
            Glow(.8f, .5f, .15f, .1f, if (dark) ok(0.45f, 0.15f, 200f, .7f) else ok(0.82f, 0.13f, 200f, .7f)), Glow(.8f, .55f, .85f, .2f, if (dark) ok(0.42f, 0.18f, 320f, .65f) else ok(0.8f, 0.15f, 320f, .65f)),
            Glow(.9f, .5f, .5f, 1f, if (dark) ok(0.45f, 0.14f, 150f, .55f) else ok(0.86f, 0.12f, 120f, .55f)),
        ).forEach { glow(it) }
        "cyberpunk" -> {
            val line = neon(dark).copy(alpha = 0.07f)
            val step = 32 * density
            var x = 0f; while (x < size.width) { drawLine(line, Offset(x, 0f), Offset(x, size.height), density); x += step }
            var y = 0f; while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y), density); y += step }
            glow(Glow(1f, .5f, .5f, 0f, ok(if (dark) 0.7f else 0.6f, 0.27f, 345f, if (dark) .14f else .1f)))
        }
        "doomsday" -> {
            if (dark) {
                val stars = listOf(Triple(20, 30, .55f), Triple(140, 80, .4f), Triple(90, 170, .6f), Triple(200, 210, .35f), Triple(250, 40, .55f), Triple(60, 250, .3f))
                val tile = 280 * density
                var x = 0f
                while (x < size.width) { var y = 0f; while (y < size.height) { stars.forEach { (a, b, o) -> drawCircle(Color.White.copy(alpha = o), 0.8f * density, Offset(x + a * density, y + b * density)) }; y += tile }; x += tile }
            }
            glow(Glow(.9f, .45f, .8f, 0f, ok(if (dark) 0.62f else 0.55f, 0.2f, 295f, if (dark) .4f else .16f)))
            glow(Glow(1f, .4f, .2f, 1.05f, ok(if (dark) 0.82f else 0.6f, 0.18f, 158f, .2f)))
        }
    }
}

/** Behind every page: the plain colour, the design's own sky, or the wallpaper under a wash that keeps text readable. */
@Composable
fun Backdrop(content: @Composable BoxScope.() -> Unit) {
    val shown = LocalShown.current
    val page = MaterialTheme.colorScheme.background
    val wallpaper = remember(shown.a.wallpaper) { WALLPAPERS.find { it.id == shown.a.wallpaper } }
    Box(Modifier.fillMaxSize().background(page)) {
        if (wallpaper != null) {
            WallpaperPicture(wallpaper, shown.dark, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(page.copy(alpha = if (wallpaper.photo != null) if (shown.dark) 0.78f else 0.74f else 0.38f)))
        } else if (shown.backdrop) Canvas(Modifier.fillMaxSize()) { sky(shown.skin, shown.dark) }
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { content() }
    }
}

// ------------------------------------------------------------------ icons

/** Apple's system colours, light and dark, by what the icon is - as on the website. */
private val TINTS = listOf(
    Triple(0x007AFF, 0x0A84FF, "Person PersonAdd Groups GroupAdd Badge Home GridView Mail MarkEmailRead Smartphone"),
    Triple(0xFF3B30, 0xFF453A, "EventAvailable EventBusy Event Notifications Flag Campaign Delete Close Warning ErrorOutline"),
    Triple(0x5856D6, 0x5E5CE6, "Timer MoreTime HourglassEmpty School CoPresent"),
    Triple(0xFF9500, 0xFF9F0A, "MenuBook Edit EditNote Draw Notes ShortText QuestionMark"),
    Triple(0x00C7BE, 0x63E6E2, "Science Workspaces"),
    Triple(0x30B0C7, 0x40C8E0, "Checklist Quiz RateReview Link Shuffle ContentPaste"),
    Triple(0xAF52DE, 0xBF5AF2, "BarChart Assessment Palette"),
    Triple(0xFF2D55, 0xFF375F, "Hub Balance"),
    Triple(0xFFCC00, 0xFFD60A, "Bolt FitnessCenter"),
    Triple(0x34C759, 0x30D158, "TableChart CheckCircle Check"),
    Triple(0x32ADE6, 0x64D2FF, "Description Folder Archive Unarchive Print AddAPhoto"),
    Triple(0x8E8E93, 0x8E8E93, "Settings Tune Search SearchOff"),
    Triple(0x636366, 0x7C7C80, "Download UploadFile Calculate Code LockOpen QrCode2 QrCodeScanner PlayCircle PlayArrow CloudOff CloudDone SystemUpdate"),
).flatMap { (light, dark, names) -> names.split(" ").map { it to (Color(0xFF000000 or light.toLong()) to Color(0xFF000000 or dark.toLong())) } }.toMap()

/** The colour of an icon's tile, or null for the accent. */
fun tint(iconName: String, dark: Boolean): Color? = TINTS[iconName.substringAfterLast('.')]?.let { if (dark) it.second else it.first }
