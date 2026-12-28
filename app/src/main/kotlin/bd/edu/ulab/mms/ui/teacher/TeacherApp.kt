package bd.edu.ulab.mms.ui.teacher

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import bd.edu.ulab.mms.data.ApiException
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import bd.edu.ulab.mms.ui.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.School
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.rememberNavController
import bd.edu.ulab.mms.ui.Tab
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.OutlinedButton
import com.apollographql.apollo.api.Optional

/**
 * Four places: today, your courses, your capstone groups, and the rest. Everything about a course is one
 * list on its page, and every page under it does one thing.
 */
@Composable
fun TeacherApp(link: String?, onLinkOpened: () -> Unit) {
    val nav = rememberNavController()
    val person by App.of(LocalContext.current).session.person.collectAsStateWithLifecycle()
    var waiting by rememberSaveable { mutableIntStateOf(0) }
    val api = App.of(LocalContext.current).api
    val crumbs = remember(nav) { Crumbs(nav, api, setOf("home", "courses", "capstone", "more"), ::placeName) }
    val back = crumbs::leave
    val open: (String) -> Unit = { to -> if (to in listOf("home", "courses", "capstone", "more")) nav.toTab(to) else nav.toPage(to) }
    TabbedApp(
        listOf(
            Tab("home", "Home", Icons.Outlined.Home, Icons.Filled.Home, waiting),
            Tab("courses", "Courses", Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Filled.MenuBook),
            Tab("capstone", "Capstone", Icons.Outlined.School, Icons.Filled.School),
            Tab("more", "More", Icons.Outlined.GridView, Icons.Filled.GridView),
        ),
        nav,
        actions = { IconButton({ open("search") }) { Icon(Icons.Outlined.Search, "Search") }; AccountButton(person?.name.orEmpty()) { open("me") } },
    ) {
        // Every page about a class says which one, and through which page it was reached; the same for a capstone group.
        fun course(path: String, page: String? = "", to: String? = null, show: @Composable (NavBackStackEntry) -> Unit) =
            under(crumbs, "course/{id}$path", { "course/" + it.arg("id") }, { inCourse(crumbs, it!!, page, to) }, show)
        /** Under one quick exam: its title is a step too. */
        fun exam(path: String, show: @Composable (NavBackStackEntry) -> Unit) = under(crumbs, "course/{id}$path", { "course/" + it.arg("id") + "/quick/" + it.arg("quickId") }, {
            val place = it!!.substringBefore("/quick/")
            inCourse(crumbs, place, "Quick exams", "quick") + listOfNotNull(crumbs.of(it)?.let { t -> Crumb(t, it) })
        }, show)
        fun group(path: String, show: @Composable (NavBackStackEntry) -> Unit) =
            under(crumbs, "group/{id}$path", { "group/" + it.arg("id") }, { listOf(Crumb("Capstone", "capstone"), Crumb(crumbs.of(it!!) ?: "Group", it.takeIf { path.isNotEmpty() }, strong = true)) }, show)

        tab("home") { TeacherHome({ waiting = it }, open) }
        tab("courses") { CoursesPage(open) }
        tab("capstone") { CapstoneGroupsPage(open) }
        tab("more") { MorePage(open) }
        under(crumbs, "me", way = { emptyList() }) { Page("Account", back) { m -> MePage(m, { open("report") }) { open("look") } } }
        under(crumbs, "report", way = { listOf(Crumb("Account", "me")) }) { ReportPage(back) }
        under(crumbs, "search", way = { emptyList() }) { SearchPage(back, open) }
        under(crumbs, "quickgrade", way = { listOf(Crumb("Capstone", "capstone")) }) { QuickGradePage(back, open) }
        under(crumbs, "overview", way = { listOf(Crumb("Capstone", "capstone")) }) { OverviewPage(back, open) }
        under(crumbs, "look", way = { listOf(Crumb("Account", "me")) }) { AppearancePage(back) }
        under(crumbs, "add", way = { listOf(Crumb("Courses", "courses")) }) { AddCoursePage(back) { id -> back(); open("course/$id") } }
        under(crumbs, "archived", way = { listOf(Crumb("More", "more")) }) { ArchivedPage(back, open) }
        under(crumbs, "mail", way = { listOf(Crumb("More", "more")) }) { SentMailPage(back) }
        under(crumbs, "resources", way = { listOf(Crumb("More", "more")) }) { ResourcesPage(null, back, open) }
        under(crumbs, "resources/{folder}", way = { listOf(Crumb("More", "more"), Crumb("Resources", "resources")) }) { ResourcesPage(it.arg("folder"), back, open) }

        course("", null) { CoursePage(it.arg("id"), back, open) }
        course("/classes") { ClassesPage(it.arg("id"), back, open) }
        course("/code", "Attendance", "classes") { CodePage(it.arg("id"), back) }
        course("/class/{classId}", "Attendance", "classes") { ClassPage(it.arg("id"), it.arg("classId"), back) }
        course("/sheet/{day}", "Attendance", "classes") { SheetPage(it.arg("id"), it.arg("day"), back) }
        course("/checkin", "Attendance", "classes") { CheckInSettingsPage(it.arg("id"), back) }
        course("/tools") { ToolsPage(it.arg("id"), back, open) }
        course("/tools/{tool}", "Mark tools", "tools") { ToolPage(it.arg("id"), it.arg("tool"), back) }
        course("/changes") { GradeChangesPage(it.arg("id"), back) }
        course("/students") { StudentsPage(it.arg("id"), back, open) }
        course("/students/add", "Students", "students") { AddStudentsPage(it.arg("id"), back) }
        course("/student/{recordId}", "Students", "students") { StudentPage(it.arg("id"), it.arg("recordId"), back) }
        course("/marks") { ExamsPage(it.arg("id"), back, open) }
        course("/exam/{examId}", "Enter marks", "marks") { e -> val id = e.arg("id"); MarksPage(id, e.arg("examId"), back) { open("course/$id/tools") } }
        course("/table") { TablePage(it.arg("id"), back, open) }
        course("/plan") { PlanPage(it.arg("id"), back) }
        course("/copo") { CoPoScreen(it.arg("id"), back, open) }
        course("/copo/setup", "CO-PO", "copo") { CoPoSetupPage(it.arg("id"), back) }
        course("/project") { ProjectPage(it.arg("id"), back, open) }
        course("/project/{groupId}/{examId}", "Project", "project") { ScorePage(it.arg("id"), it.arg("groupId"), it.arg("examId"), back) }
        course("/quick") { QuickExamsPage(it.arg("id"), back, open) }
        course("/quick/{quickId}", "Quick exams", "quick") { QuickExamScreen(it.arg("id"), it.arg("quickId"), back, open) }
        exam("/quick/{quickId}/{recordId}") { PaperPage(it.arg("id"), it.arg("quickId"), it.arg("recordId"), back) }
        course("/write", "Quick exams", "quick") { e -> val id = e.arg("id"); QuickWritePage(id, null, back) { back(); open("course/$id/quick/$it") } }
        exam("/write/{quickId}") { QuickWritePage(it.arg("id"), it.arg("quickId"), back) { back() } }
        course("/files") { FilesPage(it.arg("id"), back, open) }
        course("/settings") { SettingsPage(it.arg("id"), back) { open("courses") } }

        group("") { GroupPage(it.arg("id"), back, open) }
        group("/mark/{part}/{memberId}") { CapstoneMarkPage(it.arg("id"), it.arg("part"), it.arg("memberId"), back) }
        group("/part/{part}") { GroupPartPage(it.arg("id"), it.arg("part"), back, open) }
        group("/journal/{memberId}/{week}") { ReviewPage(it.arg("id"), it.arg("memberId"), it.arg("week").toInt(), back) }
    }
    LaunchedEffect(link) { if (link != null) { if (link in listOf("home", "courses", "capstone", "more")) nav.toTab(link, link = true) else open(link); onLinkOpened() } }
}

/** Courses › CSE 2101 · Section 1 › Students. Only the course's own page has no page after its name. */
private fun inCourse(crumbs: Crumbs, place: String, page: String?, to: String? = null) = listOfNotNull(
    Crumb("Courses", "courses"),
    Crumb(crumbs.of(place) ?: "Class", place.takeIf { page != null }, strong = true),
    to?.let { Crumb(page!!, "$place/$it") },
)

private suspend fun placeName(api: Api, place: String): String? {
    val id = place.substringAfter('/')
    return if (place.startsWith("course/")) api.query(ClassNameQuery(id)).course?.let { className(it.code, it.section, it.term, it.finished) }
    else api.query(GroupNameQuery(id)).capstoneGroup?.let { "Track ${it.track} · Group ${it.number} · ${it.session}" }
}

private fun NavBackStackEntry.arg(name: String) = arguments?.getString(name).orEmpty()

@Composable
fun MorePage(open: (String) -> Unit) = Page("More", null) { m ->
    val context = LocalContext.current
    val api = App.of(context).api
    val act = rememberAct()
    var imported by rememberSaveable { mutableStateOf<String?>(null) }
    var made by rememberSaveable { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) act.run {
            val bytes = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() } ?: throw ApiException("That file could not be read.")
            val r = api.upload("/api/app/files?file=course", bytes, "application/json")
            api.changes.incrementAndGet()
            made = r.getString("id")
            imported = (listOf("${r.getString("name")} is in your courses, with its students, exams and marks.") + r.getJSONArray("warnings").let { w -> List(w.length()) { w.getString(it) } }).joinToString("\n")
        }
    }
    imported?.let { Ask("Course imported", it, "Open it", { imported = null; open("course/$made") }, { imported = null }) }
    CardList(m) {
        if (act.error != null) item { Wrong(act) }
        item { Heading("Courses") }
        item {
            Items(
                Item(Icons.Outlined.Add, "Add a course", "With its usual exams") { open("add") },
                Item(Icons.Outlined.UploadFile, if (act.busy) "Importing…" else "Import a course", "The JSON file the website exported") { if (!act.busy) pick.launch("*/*") },
                Item(Icons.Outlined.Archive, "Archived courses", "Look back, or restore one") { open("archived") },
            )
        }
        item { Heading("Capstone") }
        item {
            Items(
                Item(Icons.Outlined.Checklist, "Quick grade", "Mark a presentation, report or poster, group by group") { open("quickgrade") },
                Item(Icons.Outlined.BarChart, "Overview", "Who has written, and what is marked") { open("overview") },
            )
        }
        item { Heading("Files and mail") }
        item {
            Items(
                Item(Icons.Outlined.Folder, "Resources", "Templates and shared files") { open("resources") },
                Item(Icons.Outlined.Mail, "Sent mail", "What was emailed for you") { open("mail") },
            )
        }
        item { Heading("You") }
        item {
            Items(
                Item(Icons.Outlined.Person, "Account", "Name, appearance, updates, sign out") { open("me") },
                Item(Icons.Outlined.BugReport, "Report a problem", "Or tell us what would help") { open("report") },
            )
        }
    }
}
