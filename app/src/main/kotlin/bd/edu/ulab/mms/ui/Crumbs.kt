package bd.edu.ulab.mms.ui

import bd.edu.ulab.mms.data.tr
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import bd.edu.ulab.mms.data.Api
import bd.edu.ulab.mms.data.ApiException
import bd.edu.ulab.mms.data.OldIsFine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

/** One step of the way to a page: "CSE 2101 · Section 1", and its page. Without a page it is where you are. */
data class Crumb(val text: String, val to: String? = null, val strong: Boolean = false)

/**
 * The way to every page under the main ones, so that nobody has to remember which class they are in.
 * [name] asks the server what a class or a group is called; it is asked once, and again after a change.
 */
class Crumbs(private val nav: NavHostController, private val api: Api, private val tabs: Set<String>, private val name: suspend (Api, String) -> String?) {
    private val names = mutableStateMapOf<String, String>()
    private val asked = mutableMapOf<String, Int>()

    /** Where a tap on a crumb goes once the page agrees to be left. */
    private var wanted: String? = null

    fun of(place: String) = names[place]

    /** A page that already knows what its thing is called says so, for itself and the pages under it. */
    fun tell(place: String, text: String) { names[place] = text }

    suspend fun learn(about: String) {
        // "course/12/quick/7" is in class 12; the exam says its own name (tell).
        val place = about.split('/').take(2).joinToString("/")
        val now = api.changes.get()
        if (names[place] != null && asked[place] == now) return
        try {
            // The name from last time, until the server has said it again.
            if (names[place] == null) try { withContext(OldIsFine(only = true)) { name(api, place) }?.let { names[place] = it } } catch (_: ApiException) { }
            withContext(OldIsFine()) { name(api, place) }?.let { names[place] = it; asked[place] = now }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The page itself says what is wrong; until then the crumb says "Class" or "Group".
        }
    }

    /** Leaves the page: one step back, or to the crumb that was tapped. */
    fun leave() {
        val to = wanted
        wanted = null
        when {
            to == null -> nav.popBackStack()
            // Back to where the way began. Not as the tab bar goes there: that would bring back the very page that is being left.
            nav.popBackStack(to, false) -> {}
            to in tabs -> nav.navigate(to) { popUpTo(nav.graph.findStartDestination().id); launchSingleTop = true }
            else -> nav.toPage(to)
        }
    }

    /** The page's own way out is used, so one with unsaved work still asks first. */
    fun go(to: String, leavePage: () -> Unit) { wanted = to; leavePage() }
    fun stay() { wanted = null }
}

val LocalCrumbs = staticCompositionLocalOf<Crumbs?> { null }
/** This page is about [place], and it is called [text]. */
@Composable
fun Called(place: String, text: String) {
    val crumbs = LocalCrumbs.current
    LaunchedEffect(place, text) { crumbs?.tell(place, text) }
}

val LocalWay = compositionLocalOf<List<Crumb>> { emptyList() }

/** A page under the main ones. [place] is what it is about ("course/12"), [way] the steps to it from what that is called. */
fun NavGraphBuilder.under(crumbs: Crumbs, route: String, place: (NavBackStackEntry) -> String? = { null }, way: (String?) -> List<Crumb>, page: @Composable (NavBackStackEntry) -> Unit) = composable(route) { e ->
    val at = remember(e) { place(e) }
    if (at != null) LaunchedEffect(at) { crumbs.learn(at) }
    CompositionLocalProvider(LocalCrumbs provides crumbs, LocalWay provides way(at)) { page(e) }
}

@Composable
fun CrumbLine(way: List<Crumb>, leavePage: (() -> Unit)?) {
    val crumbs = LocalCrumbs.current
    val scroll = rememberScrollState()
    // The end of the way is what matters when it doesn't all fit.
    LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 10.dp).semantics { contentDescription = tr("You are in") }, Arrangement.Center, Alignment.CenterVertically) {
        way.forEachIndexed { i, c ->
            if (i > 0) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            val tap = c.to?.takeIf { leavePage != null && crumbs != null }
            Text(
                c.text,
                Modifier.clip(corner(8.dp)).then(if (tap != null) Modifier.clickable(role = Role.Button) { crumbs!!.go(tap, leavePage!!) } else Modifier).heightIn(min = 36.dp).wrapContentHeight().padding(horizontal = 6.dp),
                style = MaterialTheme.typography.bodySmall, fontWeight = if (c.strong) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, softWrap = false,
                color = if (tap != null) MaterialTheme.colorScheme.primary else if (c.strong) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "CSE 2101 · Section 1", with the semester once it is over. */
fun className(code: String, section: String?, term: String?, over: Boolean) = listOfNotNull(code, section?.takeIf { it.isNotBlank() }?.let { if (it.startsWith("Sec", ignoreCase = true)) it else "Section $it" }, term?.takeIf { over && it.isNotBlank() }).joinToString(" · ")
