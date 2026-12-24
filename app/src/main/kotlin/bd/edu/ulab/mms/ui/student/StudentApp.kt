package bd.edu.ulab.mms.ui.student

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import bd.edu.ulab.mms.ui.MePage
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Tab
import bd.edu.ulab.mms.ui.TabbedApp
import bd.edu.ulab.mms.ui.toTab

@Composable
fun StudentApp(openAlerts: Boolean, onAlertsOpened: () -> Unit) {
    val nav = rememberNavController()
    var unread by rememberSaveable { mutableIntStateOf(0) }
    TabbedApp(
        listOf(
            Tab("home", "Home", Icons.Outlined.Home),
            Tab("checkin", "Check in", Icons.Outlined.QrCodeScanner),
            Tab("alerts", "Updates", Icons.Outlined.Notifications, unread),
            Tab("me", "Me", Icons.Outlined.AccountCircle),
        ),
        nav,
    ) {
        composable("home") { HomePage(onUnread = { unread = it }, open = nav::navigate) }
        composable("checkin") { CheckInPage(onDone = { nav.toTab("home") }) }
        composable("alerts") { AlertsPage(onRead = { unread = 0 }) }
        composable("me") { Page("Me", null) { MePage(it) } }
        composable("course/{id}") { MyCoursePage(it.arguments?.getString("id").orEmpty(), nav::popBackStack) }
        composable("exams") { QuickExamsPage(nav::popBackStack) }
        composable("capstone/{id}") { e ->
            val id = e.arguments?.getString("id").orEmpty()
            CapstonePage(id, nav::popBackStack) { week -> nav.navigate("capstone/$id/$week") }
        }
        composable("capstone/{id}/{week}") { e ->
            JournalPage(e.arguments?.getString("id").orEmpty(), e.arguments?.getString("week")?.toIntOrNull() ?: 0, nav::popBackStack)
        }
    }
    LaunchedEffect(openAlerts) { if (openAlerts) { nav.toTab("alerts"); onAlertsOpened() } }
}
