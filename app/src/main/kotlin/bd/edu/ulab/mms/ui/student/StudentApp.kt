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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.rememberNavController
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.Api
import bd.edu.ulab.mms.graphql.MyClassNameQuery
import bd.edu.ulab.mms.graphql.MyGroupNamesQuery
import bd.edu.ulab.mms.ui.AccountButton
import bd.edu.ulab.mms.ui.AppearancePage
import bd.edu.ulab.mms.ui.Crumb
import bd.edu.ulab.mms.ui.Crumbs
import bd.edu.ulab.mms.ui.className
import bd.edu.ulab.mms.ui.under
import bd.edu.ulab.mms.ui.MePage
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Tab
import bd.edu.ulab.mms.ui.ReportPage
import bd.edu.ulab.mms.ui.TabbedApp
import bd.edu.ulab.mms.ui.tab
import bd.edu.ulab.mms.ui.toTab

private val TABS = listOf("home", "checkin", "courses", "exams", "capstone")

/** The same five places as the website's student pages; updates and the account are at the top. */
@Composable
fun StudentApp(openAlerts: Boolean, onAlertsOpened: () -> Unit, link: String?, onLinkOpened: () -> Unit) {
    val nav = rememberNavController()
    val person by App.of(LocalContext.current).session.person.collectAsStateWithLifecycle()
    var unread by rememberSaveable { mutableIntStateOf(0) }
    val api = App.of(LocalContext.current).api
    val crumbs = remember(nav) { Crumbs(nav, api, TABS.toSet(), ::placeName) }
    val back = crumbs::leave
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
        tab("exams") { QuickExamsPage(nav::navigate) }
        tab("capstone") { CapstoneTab(openGroup = { nav.navigate("capstone/$it") }, openPeer = { nav.navigate("peer/$it") }) { id, week -> nav.navigate("capstone/$id/$week") } }
        under(crumbs, "alerts", way = { emptyList() }) { AlertsPage(back, { if (it in TABS) nav.toTab(it) else nav.navigate(it) }, onRead = { unread = 0 }) }
        under(crumbs, "me", way = { emptyList() }) { Page("Account", back) { m -> MePage(m, { nav.navigate("report") }) { nav.navigate("look") } } }
        under(crumbs, "report", way = { listOf(Crumb("Account", "me")) }) { ReportPage(back) }
        under(crumbs, "look", way = { listOf(Crumb("Account", "me")) }) { AppearancePage(back) }
        under(crumbs, "course/{id}", { "course/" + it.about }, way = { listOf(Crumb("Courses", "courses"), Crumb(crumbs.of(it!!) ?: "Class", strong = true)) }) { MyCoursePage(it.about, back) }
        under(crumbs, "capstone/{id}", { "capstone/" + it.about }, way = { listOf(Crumb("Capstone", "capstone"), Crumb(crumbs.of(it!!) ?: "Group", null, strong = true)) }) { e ->
            val id = e.about
            CapstonePage(id, back, { nav.navigate("peer/$id") }) { week -> nav.navigate("capstone/$id/$week") }
        }
        under(crumbs, "exam/{id}", { "exam/" + it.about }, way = { listOfNotNull(Crumb("Exams", "exams"), crumbs.of(it!!)?.let { c -> Crumb(c, strong = true) }) }) { ExamPage(it.about, back) }
        under(crumbs, "peer/{id}", { "capstone/" + it.about }, way = { listOf(Crumb("Capstone", "capstone"), Crumb(crumbs.of(it!!) ?: "Group", it, strong = true)) }) { PeerReviewPage(it.about, back) }
        under(crumbs, "capstone/{id}/{week}", { "capstone/" + it.about }, way = { listOf(Crumb("Capstone", "capstone"), Crumb(crumbs.of(it!!) ?: "Group", it, strong = true)) }) { e ->
            JournalPage(e.about, e.arguments?.getString("week")?.toIntOrNull() ?: 0, back)
        }
    }
    LaunchedEffect(link) { if (link != null) { if (link in TABS) nav.toTab(link) else nav.navigate(link) { launchSingleTop = true }; onLinkOpened() } }
    LaunchedEffect(openAlerts) { if (openAlerts) { nav.navigate("alerts") { launchSingleTop = true }; onAlertsOpened() } }
}

private val NavBackStackEntry.about get() = arguments?.getString("id").orEmpty()

private suspend fun placeName(api: Api, place: String): String? {
    val id = place.substringAfter('/')
    return if (place.startsWith("course/")) api.query(MyClassNameQuery(id)).myCourse?.let { className(it.code, it.section, it.term, it.past) }
    else if (!place.startsWith("capstone/")) null
    else api.query(MyGroupNamesQuery()).myCapstone.find { it.groupId == id }?.let { "Track ${it.track} · Group ${it.groupNumber} · ${it.session}" }
}
