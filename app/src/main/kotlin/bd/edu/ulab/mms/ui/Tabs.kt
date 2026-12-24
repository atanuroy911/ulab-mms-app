package bd.edu.ulab.mms.ui

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController

class Tab(val route: String, val label: String, val icon: ImageVector, val badge: Int = 0)

fun NavController.toTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

/** The bar at the bottom on the main pages; the pages under them have the whole screen. */
@Composable
fun TabbedApp(tabs: List<Tab>, nav: NavHostController = rememberNavController(), pages: NavGraphBuilder.() -> Unit) {
    val entry by nav.currentBackStackEntryAsState()
    val at = entry?.destination?.route
    Scaffold(
        bottomBar = {
            if (at == null || tabs.any { it.route == at }) NavigationBar {
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = at == t.route,
                        onClick = { nav.toTab(t.route) },
                        icon = { BadgedBox(badge = { if (t.badge > 0) Badge { Text(if (t.badge > 99) "99+" else "${t.badge}") } }) { Icon(t.icon, null) } },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        // The top belongs to each page's own bar.
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { inner -> NavHost(nav, startDestination = tabs.first().route, modifier = Modifier.padding(inner).consumeWindowInsets(inner), builder = pages) }
}
