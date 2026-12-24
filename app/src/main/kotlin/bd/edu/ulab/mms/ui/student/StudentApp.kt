package bd.edu.ulab.mms.ui.student

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.ui.AccountButton
import bd.edu.ulab.mms.ui.MePage
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Tab
import bd.edu.ulab.mms.ui.TabbedApp
import bd.edu.ulab.mms.ui.tab
import bd.edu.ulab.mms.ui.toTab

/** The same five places as the website's student pages; updates and the account are at the top. */
@Composable
fun StudentApp(openAlerts: Boolean, onAlertsOpened: () -> Unit) {
    val nav = rememberNavController()
    val person by App.of(LocalContext.current).session.person.collectAsStateWithLifecycle()
    var unread by rememberSaveable { mutableIntStateOf(0) }
    TabbedApp(
        listOf(
            Tab("home", "Home", Icons.Outlined.Home, Icons.Filled.Home),
            Tab("checkin", "Check-in", Icons.Outlined.QrCodeScanner, Icons.Filled.QrCodeScanner),
            Tab("courses", "Courses", Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Filled.MenuBook),
            Tab("exams", "Exams", Icons.Outlined.Bolt, Icons.Filled.Bolt),
            Tab("capstone", "Capstone", Icons.Outlined.School, Icons.Filled.School),
        ),
        nav,
        actions = {
            IconButton(onClick = { nav.navigate("alerts") { launchSingleTop = true } }) {
                BadgedBox(badge = { if (unread > 0) Badge { Text(if (unread > 99) "99+" else "$unread") } }) { Icon(Icons.Outlined.Notifications, if (unread > 0) "Updates, $unread new" else "Updates") }
            }
            AccountButton(person?.name.orEmpty()) { nav.navigate("me") { launchSingleTop = true } }
        },
    ) {
        tab("home") { HomePage(onUnread = { unread = it }, toTab = nav::toTab, open = nav::navigate) }
        tab("checkin") { CheckInPage(onDone = { nav.toTab("home") }) }
        tab("courses") { MyCoursesPage(nav::navigate) }
        tab("exams") { QuickExamsPage() }
        tab("capstone") { CapstoneTab(openGroup = { nav.navigate("capstone/$it") }) { id, week -> nav.navigate("capstone/$id/$week") } }
        composable("alerts") { AlertsPage(nav::popBackStack, onRead = { unread = 0 }) }
        composable("me") { Page("Account", nav::popBackStack) { MePage(it) } }
        composable("course/{id}") { MyCoursePage(it.arguments?.getString("id").orEmpty(), nav::popBackStack) }
        composable("capstone/{id}") { e ->
            val id = e.arguments?.getString("id").orEmpty()
            CapstonePage(id, nav::popBackStack) { week -> nav.navigate("capstone/$id/$week") }
        }
        composable("capstone/{id}/{week}") { e ->
            JournalPage(e.arguments?.getString("id").orEmpty(), e.arguments?.getString("week")?.toIntOrNull() ?: 0, nav::popBackStack)
        }
    }
    LaunchedEffect(openAlerts) { if (openAlerts) { nav.navigate("alerts") { launchSingleTop = true }; onAlertsOpened() } }
}
