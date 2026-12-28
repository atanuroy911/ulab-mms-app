package bd.edu.ulab.mms.ui

import bd.edu.ulab.mms.data.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.activity.BackEventCompat
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.foundation.layout.imePadding
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController

/** `here`: the filled icon, for the page you are on. */
class Tab(val route: String, val label: String, val icon: ImageVector, val here: ImageVector, val badge: Int = 0)

/** Opens a page unless it is the one on the screen (two quick taps). The same page about another class is another page:
 * launchSingleTop would keep showing the first one's content. */
fun NavController.toPage(route: String) {
    val e = currentBackStackEntry
    val here = e?.destination?.route?.replace(Regex("\\{(\\w+)\\}")) { e.arguments?.getString(it.groupValues[1]).orEmpty() }
    if (here != route) navigate(route)
}

/** A tab goes back to where it was left; a [link] from outside to the tab's own page. */
fun NavController.toTab(route: String, link: Boolean = false) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = !link }
    launchSingleTop = true
    restoreState = !link
}

private val BAR = 68.dp

/** Says in passing that something worked, at the bottom of the screen. */
val LocalSay = staticCompositionLocalOf<(String) -> Unit> { {} }

/** The main pages, with the tabs floating over them; the pages under them have the whole screen. */
@Composable
fun TabbedApp(tabs: List<Tab>, nav: NavHostController = rememberNavController(), actions: @Composable RowScope.() -> Unit = {}, pages: NavGraphBuilder.() -> Unit) {
    val entry by nav.currentBackStackEntryAsState()
    val at = entry?.destination?.route
    val onTab = at == null || tabs.any { it.route == at }
    val below = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val said = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val say: (String) -> Unit = { text -> scope.launch { said.currentSnackbarData?.dismiss(); said.showSnackbar(tr(text)) } }
    // Pages of a design with a picture behind them have no colour of their own.
    val clear = LocalShown.current.backdrop
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBarActions provides actions, LocalSay provides say) {
            NavHost(
                nav, startDestination = tabs.first().route,
                enterTransition = { fadeIn(tween(220)) + if (targetState.isTab(tabs)) EnterTransition.None else slideInHorizontally(tween(320, easing = Glide)) { it / 4 } },
                exitTransition = { fadeOut(tween(140)) },
                popEnterTransition = { fadeIn(tween(220)) },
                popExitTransition = { fadeOut(tween(180)) + slideOutHorizontally(tween(320, easing = Glide)) { it / 4 } },
                predictivePopEnterTransition = { edge -> swipedIn(edge, clear) },
                predictivePopExitTransition = { edge -> swipedOut(edge, clear) },
            ) { pages() }
        }
        SnackbarHost(said, Modifier.align(Alignment.BottomCenter).padding(bottom = below + if (onTab) BAR + 12.dp else 8.dp).imePadding()) { Snackbar(it, shape = corner(14.dp)) }
        AnimatedVisibility(onTab, Modifier.align(Alignment.BottomCenter), enter = fadeIn(tween(200)), exit = fadeOut(tween(120))) {
            Surface(
                Modifier.padding(start = 12.dp, end = 12.dp, bottom = below + 8.dp).widthIn(max = 560.dp).fillMaxWidth().height(BAR),
                shape = corner(22.dp), color = if (MaterialTheme.colorScheme.isDark) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shadowElevation = 10.dp,
            ) {
                Row(Modifier.padding(6.dp).selectableGroup()) { tabs.forEach { t -> TabButton(t, at == t.route, Modifier.weight(1f)) { nav.toTab(t.route) } } }
            }
        }
    }
}

/** A main page: it leaves room for the tabs above it. */
fun NavGraphBuilder.tab(route: String, page: @Composable () -> Unit) = composable(route) {
    val below = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    CompositionLocalProvider(LocalTabsHeight provides BAR + 8.dp + below, content = page)
}

private fun NavBackStackEntry.isTab(tabs: List<Tab>) = tabs.any { it.route == destination.route }

/** The curve the website moves by (iOS's own). */
private val Glide = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

private const val SWIPE = 280

/**
 * Going back with a swipe: the page goes with the finger, off the screen, over the one it came from. (The library's own way shrinks
 * it to a card that stays there until the end.) Even speed, or the page would not keep up with the finger. [clear] pages fade
 * past each other, since one shows through the other.
 */
private fun swipedOut(edge: Int, clear: Boolean): ExitTransition {
    val way = if (edge == BackEventCompat.EDGE_RIGHT) -1 else 1
    val go = slideOutHorizontally(tween(SWIPE, easing = LinearEasing)) { it * way }
    return if (clear) go + fadeOut(tween(SWIPE / 2, easing = LinearEasing)) else go
}

private fun swipedIn(edge: Int, clear: Boolean): EnterTransition {
    val way = if (edge == BackEventCompat.EDGE_RIGHT) 1 else -1
    return if (clear) fadeIn(tween(SWIPE / 2, SWIPE / 3, LinearEasing)) else slideInHorizontally(tween(SWIPE, easing = LinearEasing)) { it / 4 * way }
}

@Composable
private fun TabButton(t: Tab, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.fillMaxHeight().clip(corner(16.dp)).background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent).selectable(on, role = Role.Tab, onClick = onClick),
        Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        BadgedBox(badge = { if (t.badge > 0) Badge { Text(if (t.badge > 99) "99+" else "${t.badge}") } }) { Icon(if (on) t.here else t.icon, null, Modifier.size(24.dp), tint = color) }
        Text(t.label, style = MaterialTheme.typography.labelSmall, fontSize = 11.sp, color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else color, maxLines = 1)
    }
}
