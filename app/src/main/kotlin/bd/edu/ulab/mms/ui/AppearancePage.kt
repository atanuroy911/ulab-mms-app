package bd.edu.ulab.mms.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.Appearance
import bd.edu.ulab.mms.data.Look

/** Everything the website has in Settings -> Appearance. What is chosen shows at once, here and on the website. */
@Composable
fun AppearancePage(back: () -> Unit) = Page("Appearance", back) { m ->
    val app = App.of(LocalContext.current)
    val look by app.session.look.collectAsStateWithLifecycle()
    val a by app.session.appearance.collectAsStateWithLifecycle()
    val unsaved by app.looks.unsaved.collectAsStateWithLifecycle()
    val dark = LocalShown.current.dark
    LaunchedEffect(Unit) { app.looks.refresh() }
    fun choose(new: Appearance) = app.looks.choose(new)
    CardList(m) {
        item { Quiet("Your look follows your account, here and on the website. Dark or light is for this phone.") }
        if (unsaved) item { Notice("It shows on this phone, but your account could not be reached. It is sent the next time you open the app.") }
        item { Choice(listOf(Look.DARK to "Dark", Look.LIGHT to "Light", Look.PHONE to "As the phone"), look) { app.session.setLook(it) } }

        item { Heading("Accent colour") }
        item {
            Block {
                Column(Modifier.selectableGroup(), Arrangement.spacedBy(14.dp)) {
                    (PALETTES + null).chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { p ->
                                val on = a.palette == (p?.id ?: "custom")
                                Column(Modifier.weight(1f).clip(corner(12.dp)).selectable(on, role = Role.RadioButton) { choose(a.copy(palette = p?.id ?: "custom")) }.padding(vertical = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                                    val ring = MaterialTheme.colorScheme.onSurface
                                    Box(Modifier.size(46.dp).then(if (on) Modifier.border(2.dp, ring, CircleShape) else Modifier).padding(4.dp).clip(CircleShape).background(if (p != null) Brush.linearGradient(listOf(accent(p.hue, p.chroma, dark), accent(p.hue, p.chroma, dark))) else Brush.sweepGradient(RAINBOW)), Alignment.Center) {
                                        if (on) Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = Color.White)
                                    }
                                    Text(p?.name ?: "Your own", style = MaterialTheme.typography.labelMedium, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                }
                if (a.palette == "custom") {
                    var hue by remember(a.hue) { mutableFloatStateOf(a.hue.toFloat()) }
                    Box(contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(14.dp).clip(CircleShape).background(Brush.horizontalGradient(RAINBOW)))
                        Slider(
                            hue, { hue = it }, Modifier.semantics { contentDescription = "Colour" }, valueRange = 0f..359f, onValueChangeFinished = { choose(a.copy(hue = hue.toInt())) },
                            colors = SliderDefaults.colors(thumbColor = accent(hue, 0.15f, dark), activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent),
                        )
                    }
                }
            }
        }

        item { Heading("Design") }
        val designs = SKINS.filter { a.designs.isEmpty() || it.id in a.designs }
        if (a.designs.size == 1) item { Quiet("${designs.firstOrNull()?.name ?: "One design"} is on for everyone at the moment.") }
        else items(designs.chunked(2).size) { i ->
            Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
                designs.chunked(2)[i].forEach { s -> DesignTile(s, dark, a.shown == s.id, Modifier.weight(1f).fillMaxHeight()) { choose(a.copy(design = s.id)) } }
                if (designs.chunked(2)[i].size == 1) Spacer(Modifier.weight(1f))
            }
        }

        item { Heading("Background") }
        item {
            Block {
                Column(Modifier.selectableGroup(), Arrangement.spacedBy(12.dp)) {
                    (listOf(null) + WALLPAPERS).chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { w ->
                                val on = a.wallpaper == (w?.id ?: "none")
                                Column(Modifier.weight(1f).selectable(on, role = Role.RadioButton) { choose(a.copy(wallpaper = w?.id ?: "none")) }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                                    val shape = corner(12.dp)
                                    val box = Modifier.fillMaxWidth().height(84.dp).clip(shape).border(if (on) 2.5.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
                                    if (w == null) Box(box.background(MaterialTheme.colorScheme.background)) else WallpaperPicture(w, dark, box)
                                    Text(w?.name ?: "None", style = MaterialTheme.typography.labelMedium, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                if (a.wallpaper != "none") Row(Modifier.fillMaxWidth().toggleable(a.glass, role = Role.Switch) { choose(a.copy(glass = it)) }.padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("Glass cards", fontWeight = FontWeight.Medium); Quiet("The background shows through") }
                    Switch(a.glass, null)
                }
            }
        }

        item { Heading("Icons") }
        item {
            Row(Modifier.selectableGroup().height(IntrinsicSize.Max), Arrangement.spacedBy(8.dp)) {
                listOf("plain" to "Plain", "color" to "Colour", "glass" to "Glass", "glass-solid" to "Glossy").forEach { (id, name) ->
                    val on = a.icons == id
                    val shape = corner(14.dp)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLow).border(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
                            .selectable(on, role = Role.RadioButton) { choose(a.copy(icons = id)) }.padding(vertical = 12.dp),
                        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
                    ) {
                        CompositionLocalProvider(LocalShown provides Shown(LocalShown.current.skin, a.copy(icons = id), dark)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { IconSpot(Icons.Outlined.EventAvailable, size = 28); IconSpot(Icons.Outlined.School, size = 28) }
                        }
                        Text(name, style = MaterialTheme.typography.labelMedium, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
        if (a.copy(shown = "", designs = emptyList()) != Appearance(shown = "")) item { OutlinedButton({ choose(Appearance(designs = a.designs, shown = a.shown)) }, Modifier.fillMaxWidth()) { Text("Back to the standard look") } }
    }
}

private val RAINBOW = List(13) { ok(0.65f, 0.17f, it * 30f) }

/** A small page in the design's own colours, corners and fonts. */
@Composable
private fun DesignTile(s: Skin, dark: Boolean, on: Boolean, modifier: Modifier, choose: () -> Unit) {
    val c = remember(s, dark) { scheme(s, dark, Appearance()) }
    val shape = corner(14.dp)
    Column(
        modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLow).border(if (on) 2.5.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
            .selectable(on, role = Role.RadioButton, onClick = choose).semantics { contentDescription = "${s.name}: ${s.hint}" },
    ) {
        Column(Modifier.fillMaxWidth().background(c.background).padding(12.dp).clearAndSetSemantics {}, Arrangement.spacedBy(8.dp)) {
            Text("CSE 2101", color = c.onBackground, fontFamily = s.head, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            Column(Modifier.fillMaxWidth().clip(corner(s, 10.dp)).background(c.surfaceContainerLow.compositeOver(c.background)).border(if (s.id == "brutalist") 2.dp else 1.dp, c.outlineVariant, corner(s, 10.dp)).padding(9.dp), Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth(0.8f).height(5.dp).clip(CircleShape).background(c.onSurface))
                Box(Modifier.fillMaxWidth(0.5f).height(5.dp).clip(CircleShape).background(c.onSurfaceVariant))
                Box(Modifier.padding(top = 2.dp).fillMaxWidth(0.55f).height(16.dp).clip(corner(s, 6.dp)).background(c.primary))
            }
        }
        Column(Modifier.padding(12.dp)) {
            Text(s.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            Text(s.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Start)
        }
    }
}
