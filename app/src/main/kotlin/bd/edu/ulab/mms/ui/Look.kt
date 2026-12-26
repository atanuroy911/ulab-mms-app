package bd.edu.ulab.mms.ui

import bd.edu.ulab.mms.data.Language
import bd.edu.ulab.mms.data.tr
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.R
import bd.edu.ulab.mms.data.openInBrowser

// The small pictures that make a list quick to read: a course's tile, a person's initials, a ring
// for attendance, and what shows while a page loads or has nothing in it.

/** A course's picture, as on the website: a book, or an amber flask for a lab. */
@Composable
fun CourseIcon(lab: Boolean) = IconSpot(
    if (lab) Icons.Outlined.Science else Icons.AutoMirrored.Outlined.MenuBook,
    if (lab) MaterialTheme.colorScheme.warn.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer,
    if (lab) MaterialTheme.colorScheme.warn else MaterialTheme.colorScheme.onPrimaryContainer,
)

/** The institution's logo from the website; the app's own picture until it has come. */
@Composable
fun Logo(size: Int) {
    val logo by App.of(LocalContext.current).brand.logo.collectAsStateWithLifecycle()
    val image = logo
    if (image != null) Image(image, null, Modifier.height(size.dp).widthIn(max = (size * 2.5f).dp), contentScale = ContentScale.Fit, filterQuality = FilterQuality.High)
    else Image(painterResource(R.drawable.ic_crest), null, Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.24f).dp)))
}

private val TITLES = setOf("md", "mr", "mrs", "ms", "dr", "prof", "engr")
/** "Md. Rafiq Hasan" -> RH */
fun initials(name: String): String {
    val words = name.split(Regex("[\\s.]+")).filter { it.isNotEmpty() }
    val own = words.filter { it.lowercase() !in TITLES }.ifEmpty { words }
    return listOfNotNull(own.firstOrNull(), own.drop(1).lastOrNull()).joinToString("") { it.take(1).uppercase() }
}

/** "Md. Rafiq Hasan" -> Rafiq */
fun firstName(name: String): String {
    val words = name.split(Regex("\\s+")).filter { it.isNotEmpty() }
    return words.firstOrNull { it.lowercase().trimEnd('.') !in TITLES } ?: name
}

/** Opens a page of the website over the app; the browser is signed in from when the app was. */
@Composable
fun rememberWeb(): (String) -> Unit {
    val context = LocalContext.current
    return { path -> openInBrowser(context, "${App.of(context).session.server}$path".toUri()) }
}

@Composable
fun Initials(name: String, size: Int = 40) =
    Box(Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).clearAndSetSemantics {}, Alignment.Center) {
        Text(initials(name), color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold, fontSize = (size * 0.36f).sp)
    }

/** An icon in a soft square, or on its own coloured or glass tile, as chosen in Appearance. A colour given here keeps its meaning. */
@Composable
fun IconSpot(icon: ImageVector, color: Color? = null, on: Color? = null, size: Int = 44) {
    val shown = LocalShown.current
    val style = shown.a.icons
    val shape = if (shown.skin.cut) corner((size * 0.27f).dp) else RoundedCornerShape((size * 0.27f * if (style == "plain") shown.skin.corner.coerceAtMost(1f) else 1f).dp)
    val picture = @Composable { t: Color -> Icon(icon, null, Modifier.size((size * 0.52f).dp), tint = t) }
    if (style == "plain") {
        Box(Modifier.size(size.dp).clip(shape).background(color ?: MaterialTheme.colorScheme.primaryContainer), Alignment.Center) { picture(on ?: MaterialTheme.colorScheme.onPrimaryContainer) }
        return
    }
    // Amber on a see-through amber means something ("a lab", "look at this"); anything else goes by what the icon is.
    val tile = on?.takeIf { color != null && color.alpha < 1f } ?: tint(icon.name, shown.dark) ?: MaterialTheme.colorScheme.primary
    val brush = when (style) {
        "color" -> SolidColor(tile)
        "glass" -> Brush.verticalGradient(listOf(tile.copy(alpha = 0.62f), tile.copy(alpha = 0.85f)))
        else -> Brush.verticalGradient(listOf(lerp(tile, Color.White, 0.18f), tile))
    }
    Box(
        Modifier.size(size.dp).clip(shape).background(brush)
            .then(if (style == "color") Modifier else Modifier.background(Brush.linearGradient(0f to Color.White.copy(alpha = 0.5f), 0.42f to Color.White.copy(alpha = 0.08f), 0.6f to Color.Transparent)).border(1.dp, Color.White.copy(alpha = if (shown.dark) 0.22f else 0.35f), shape)),
        Alignment.Center,
    ) { picture(if (tile.luminance() > 0.62f) Color(0xFF1C1C1E) else Color.White) }
}

/** A page or list with nothing in it. */
@Composable
fun Empty(icon: ImageVector, title: String, text: String? = null) =
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        IconSpot(icon, size = 72)
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (text != null) Quiet(text, align = TextAlign.Center)
    }

/** A figure with its picture, two to a row, as on the website's first pages. */
@Composable
fun Tile(icon: ImageVector, value: String, label: String, modifier: Modifier = Modifier, strong: Boolean = false, share: Float? = null, onClick: (() -> Unit)? = null) =
    Block(modifier.fillMaxHeight().semantics(mergeDescendants = true) {}, onClick) {
        if (strong) IconSpot(icon, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary, 36) else IconSpot(icon, size = 36)
        Text(value, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(13.sp, MaterialTheme.typography.headlineSmall.fontSize, 1.sp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (share != null) Bar(share)
    }

@Composable
fun Tiles(vararg tiles: @Composable (Modifier) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    tiles.toList().chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
            pair.forEach { it(Modifier.weight(1f)) }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
fun Bar(share: Float, color: Color = MaterialTheme.colorScheme.primary) =
    LinearProgressIndicator({ share.coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(6.dp), color = color, trackColor = MaterialTheme.colorScheme.surfaceContainerHighest, strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {})

/** One line of a list like the phone's own settings. `web`: it opens the website. */
class Item(val icon: ImageVector, val title: String, val detail: String? = null, val web: Boolean = false, val badge: Int = 0, val onClick: () -> Unit)

@Composable
fun Items(vararg items: Item) = Card(
    Modifier.fillMaxWidth().framed(), shape = corner(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    border = cardLine(),
) {
    items.forEachIndexed { i, item ->
        if (i > 0) HorizontalDivider(Modifier.padding(start = 64.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().clickable(onClick = item.onClick).padding(horizontal = 16.dp, vertical = 11.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            IconSpot(item.icon, size = 34)
            Column(Modifier.weight(1f)) {
                Text(item.title, fontWeight = FontWeight.Medium)
                if (item.detail != null) Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (item.badge > 0) Badge(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) { Text("${item.badge}") }
            Icon(if (item.web) Icons.AutoMirrored.Outlined.OpenInNew else Icons.AutoMirrored.Filled.KeyboardArrowRight, if (item.web) "Opens the website" else null, Modifier.size(if (item.web) 17.dp else 22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One of a few, side by side in one box. */
@Composable
fun <T> Choice(options: List<Pair<T, String>>, chosen: T, modifier: Modifier = Modifier, onChoose: (T) -> Unit) =
    Row(modifier.fillMaxWidth().clip(corner(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(3.dp).selectableGroup()) {
        options.forEach { (value, label) ->
            val on = value == chosen
            Box(
                Modifier.weight(1f).height(42.dp).clip(corner(9.dp)).background(if (on) if (MaterialTheme.colorScheme.isDark) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.surfaceContainerLowest else Color.Transparent)
                    .selectable(on, role = Role.Tab) { onChoose(value) },
                Alignment.Center,
            ) { Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }

/** Each language in its own words, so that everybody finds theirs. */
@Composable
fun LanguageChoice(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Choice(listOf(false to "English", true to "বাংলা"), Language.bangla, modifier) { Language.choose(context, it) }
}

/** You, at the top right of every main page. */
@Composable
fun AccountButton(name: String, onClick: () -> Unit) = IconButton(onClick, Modifier.padding(end = 8.dp).semantics { contentDescription = tr("Your account") }) { Initials(name, 36) }

/** Buttons with the website's corners. */
@Composable
fun Button(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    androidx.compose.material3.Button(onClick, (if (enabled) modifier.framed(3.dp) else modifier).heightIn(min = 48.dp), enabled, buttonCorner(), border = if (enabled && LocalShown.current.skin.id == "brutalist") cardLine() else null, content = content)

@Composable
fun OutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    androidx.compose.material3.OutlinedButton(onClick, modifier.heightIn(min = 48.dp), enabled, buttonCorner(), ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), content = content)

/** A link in a card, in line with the text above it. */
@Composable
fun Link(text: String, onClick: () -> Unit) = TextButton(onClick, Modifier.defaultMinSize(minWidth = 1.dp), contentPadding = PaddingValues(0.dp)) { Text(text) }

/** Figures side by side: "12 Present, 2 Late, 3 Absent". */
@Composable
fun Figures(vararg items: Triple<String, String, Color>) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    items.forEach { (value, label, color) ->
        Column(Modifier.weight(1f).clip(corner(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(vertical = 10.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = color)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The shape of what is coming, while it loads. */
@Composable
fun Skeleton() {
    val glow by rememberInfiniteTransition(label = "loading").animateFloat(0.45f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "glow")
    val bar = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp).clearAndSetSemantics { contentDescription = tr("Loading") }, Arrangement.spacedBy(12.dp)) {
        repeat(4) {
            Block {
                Row(Modifier.alpha(glow), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(corner(14.dp)).background(bar))
                    Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.fillMaxWidth(0.7f).height(14.dp).clip(CircleShape).background(bar))
                        Box(Modifier.fillMaxWidth(0.45f).height(11.dp).clip(CircleShape).background(bar))
                    }
                }
            }
        }
    }
}
