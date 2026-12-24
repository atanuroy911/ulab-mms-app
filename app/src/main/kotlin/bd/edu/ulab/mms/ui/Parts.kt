package bd.edu.ulab.mms.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What stands at the right of the main pages' bar (updates, account), and the room their floating tabs take. */
val LocalBarActions = staticCompositionLocalOf<@Composable RowScope.() -> Unit> { {} }
val LocalTabsHeight = staticCompositionLocalOf { 0.dp }

/** The main pages have the logo and a large title that shrinks into the bar as you scroll; the pages under them, the way back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(title: String, back: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}, bottom: @Composable () -> Unit = {}, content: @Composable (Modifier) -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
    val tabs = LocalBarActions.current
    Scaffold(
        modifier = if (back == null) Modifier.nestedScroll(scroll.nestedScrollConnection) else Modifier,
        topBar = {
            if (back == null) {
                LargeTopAppBar(
                    title = { Text(title, Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { Box(Modifier.padding(start = 12.dp, end = 4.dp)) { Logo(36) } },
                    actions = { actions(); tabs() }, colors = colors, scrollBehavior = scroll, expandedHeight = 116.dp,
                )
            } else {
                CenterAlignedTopAppBar(
                    title = { Text(title, Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium) },
                    navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBackIos, "Back", Modifier.size(20.dp)) } },
                    actions = actions, colors = colors,
                )
            }
        },
        bottomBar = bottom,
        contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + if (LocalTabsHeight.current > 0.dp) WindowInsetsSides.Top else WindowInsetsSides.Vertical),
    ) { inner -> content(Modifier.padding(inner)) }
}

/** The usual page body: cards under each other. */
@Composable
fun CardList(modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) =
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp + LocalTabsHeight.current), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)

@Composable
fun Block(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, color: Color = MaterialTheme.colorScheme.surfaceContainerLow, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = color),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

@Composable
fun Quiet(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) = Text(text, modifier, textAlign = align, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** A name on the left, a figure on the right. */
@Composable
fun Line(left: String, right: String, modifier: Modifier = Modifier, detail: String? = null, rightColor: Color = Color.Unspecified) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(left)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(right, fontWeight = FontWeight.Medium, color = rightColor)
    }
}

@Composable
fun Tag(text: String, color: Color = MaterialTheme.colorScheme.secondaryContainer, on: Color = MaterialTheme.colorScheme.onSecondaryContainer) =
    Surface(color = color, contentColor = on, shape = CircleShape) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
    }

@Composable
fun Notice(text: String, modifier: Modifier = Modifier) =
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer, shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.padding(14.dp), Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }

/** Attendance so far, and whether it is under the university's minimum. */
@Composable
fun AttendanceBar(classes: Int, attended: Int, percent: Double?, min: Int) {
    if (classes == 0 || percent == null) return Quiet("No classes recorded yet")
    val low = percent < min
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Quiet("Attendance: $attended of $classes")
            Text("${number(percent)}%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = if (low) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        }
        Bar((percent / 100).toFloat(), if (low) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        if (low) Text("Below the $min% needed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
fun Ask(title: String, text: String, yes: String, onYes: () -> Unit, onNo: () -> Unit) = AlertDialog(
    onDismissRequest = onNo,
    title = { Text(title) },
    text = { Text(text) },
    confirmButton = { TextButton(onClick = onYes) { Text(yes) } },
    dismissButton = { TextButton(onClick = onNo) { Text("Cancel") } },
)

/** "15% shared" for one of three quizzes that count 15% together. */
fun weight(percent: Double, shared: Boolean) = "${number(percent)}% of the grade${if (shared) ", shared" else ""}"

/** 17.0 -> "17", 17.25 -> "17.25" */
fun number(n: Double): String = String.format(Locale.US, "%.2f", n).trimEnd('0').trimEnd('.')

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)
private val SHORT_DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val MOMENT = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a", Locale.ENGLISH)
private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

fun day(iso: String): String = LocalDate.parse(iso).let { it.format(if (it.year == LocalDate.now().year) SHORT_DAY else DAY) }
private fun local(iso: String) = Instant.parse(iso).atZone(ZoneId.systemDefault())
fun moment(iso: String): String = local(iso).format(MOMENT)
fun time(iso: String): String = local(iso).format(TIME)
fun count(n: Int, one: String, many: String = "${one}s") = "$n ${if (n == 1) one else many}"
