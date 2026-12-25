package bd.edu.ulab.mms.ui.student

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.startMinutes
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import bd.edu.ulab.mms.data.openInBrowser
import bd.edu.ulab.mms.graphql.StudentHomeQuery
import bd.edu.ulab.mms.graphql.fragment.QuickExamFields
import bd.edu.ulab.mms.graphql.type.CourseType
import bd.edu.ulab.mms.graphql.type.QuickExamState
import bd.edu.ulab.mms.ui.AttendanceBar
import bd.edu.ulab.mms.ui.Block
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.CardList
import bd.edu.ulab.mms.ui.Choice
import bd.edu.ulab.mms.ui.CourseIcon
import bd.edu.ulab.mms.ui.Empty
import bd.edu.ulab.mms.ui.Heading
import bd.edu.ulab.mms.ui.Item
import bd.edu.ulab.mms.ui.Items
import bd.edu.ulab.mms.ui.LoadedPage
import bd.edu.ulab.mms.ui.LocalAppInfo
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Quiet
import bd.edu.ulab.mms.ui.Tag
import bd.edu.ulab.mms.ui.Tile
import bd.edu.ulab.mms.ui.Tiles
import bd.edu.ulab.mms.ui.UpdateBanner
import bd.edu.ulab.mms.ui.count
import bd.edu.ulab.mms.ui.firstName
import bd.edu.ulab.mms.ui.moment
import bd.edu.ulab.mms.ui.number
import bd.edu.ulab.mms.ui.rememberLoaded
import bd.edu.ulab.mms.ui.toTab
import kotlin.math.roundToInt

private fun QuickExamFields.canStart() = state == QuickExamState.OPEN || state == QuickExamState.IN_PROGRESS

@Composable
fun HomePage(onUnread: (Int) -> Unit, toTab: (String) -> Unit, open: (String) -> Unit) {
    val person by App.of(LocalContext.current).session.person.collectAsStateWithLifecycle()
    Page("Welcome, ${firstName(person?.name.orEmpty())}", null) { m ->
        val home = rememberLoaded("home") { it.query(StudentHomeQuery()) }
        LaunchedEffect(home.data) { home.data?.let { onUnread(it.myNotifications.unread) } }
        LoadedPage(home, m) { d ->
            val now = d.myCourses.filter { !it.past }
            val exams = d.myQuickExams.map { it.quickExamFields }
            val soon = exams.filter { it.canStart() || it.state == QuickExamState.UPCOMING }
            val group = d.myCapstone.firstOrNull { it.running }
            val percents = now.mapNotNull { it.attendance.percent }
            val name = LocalDate.now().dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            val today = now.filter { !it.withdrawn && (name in it.meets || it.checkInOpen) }.sortedWith(compareBy({ !it.checkInOpen }, { startMinutes(it.classTime) ?: Int.MAX_VALUE }))
            CardList {
                item {
                    Quiet("Here's where you stand this semester.", Modifier.padding(bottom = 4.dp))
                }
                item {
                    Tiles(
                        { Tile(Icons.AutoMirrored.Outlined.MenuBook, "${now.size}", "Courses this semester", it) { toTab("courses") } },
                        { Tile(Icons.Outlined.EventAvailable, if (percents.isEmpty()) "-" else "${percents.average().roundToInt()}%", "Average attendance", it) { toTab("courses") } },
                        { val n = exams.count { e -> e.canStart() }; Tile(Icons.Outlined.Bolt, "$n", "Quick exams open", it, strong = n > 0) { toTab("exams") } },
                        { Tile(Icons.Outlined.School, if (group != null) "Active" else if (d.myCapstone.isEmpty()) "Not enrolled" else "Finished", "Capstone", it) { toTab("capstone") } },
                    )
                }
                item { UpdateBanner() }
                if (today.isEmpty()) item { Items(Item(Icons.Outlined.QrCodeScanner, "Check in to class", "Scan the code your teacher is showing") { toTab("checkin") }) }
                else item { Heading("Today") }
                items(today.size, { "t${today[it].id}" }) { TodayClass(today[it], open) { toTab("checkin") } }
                if (soon.isNotEmpty()) item { Heading("Needs your attention") }
                items(soon.size) { QuickExamCard(soon[it], open) }
                item { Heading("This semester") }
                if (now.isEmpty()) item { Empty(Icons.AutoMirrored.Outlined.MenuBook, "No courses this semester", "They show up here when your teacher adds you.") }
                items(now.size, { now[it].id }) { CourseCard(now[it], open) }
            }
        }
    }
}

@Composable
private fun TodayClass(c: StudentHomeQuery.MyCourse, open: (String) -> Unit, scan: () -> Unit) =
    Block(onClick = { open("course/${c.id}") }, color = if (c.checkInOpen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            CourseIcon(c.type == CourseType.LAB)
            Column(Modifier.weight(1f)) {
                Text(c.name, style = MaterialTheme.typography.titleMedium)
                Quiet(listOfNotNull(c.classTime, c.classRoom?.let { "Room $it" }).joinToString(" · ").ifEmpty { c.code })
            }
        }
        if (c.checkInOpen) Button(scan, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.QrCodeScanner, null); Text("  Check in now") }
    }

@Composable
fun MyCoursesPage(open: (String) -> Unit) = Page("My courses", null) { m ->
    val home = rememberLoaded("home") { it.query(StudentHomeQuery()) }
    var past by rememberSaveable { mutableStateOf(false) }
    LoadedPage(home, m) { d ->
        val list = d.myCourses.filter { it.past == past }
        CardList {
            item { Choice(listOf(false to "This semester", true to "Earlier"), past) { past = it } }
            if (list.isEmpty()) item { Empty(Icons.AutoMirrored.Outlined.MenuBook, if (past) "No earlier courses" else "No courses this semester") }
            items(list.size, { list[it].id }) { CourseCard(list[it], open) }
        }
    }
}

@Composable
private fun CourseCard(c: StudentHomeQuery.MyCourse, open: (String) -> Unit) = Block(onClick = { open("course/${c.id}") }) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        CourseIcon(c.type == CourseType.LAB)
        Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
            Quiet(listOfNotNull(c.code, c.section?.let { "Sec $it" }, c.term).joinToString(" · "))
            Text(c.name, style = MaterialTheme.typography.titleMedium)
            c.teacher?.let { Quiet(it) }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (c.withdrawn) Tag("Withdrawn")
    AttendanceBar(c.attendance.classes, c.attendance.attended, c.attendance.percent, LocalAppInfo.current?.attendanceMinPercent ?: 0)
}

@Composable
fun QuickExamCard(e: QuickExamFields, open: (String) -> Unit) {
    val openExam = { open("exam/${e.id}") }
    val ready = e.state == QuickExamState.OPEN || e.state == QuickExamState.IN_PROGRESS
    Block(onClick = openExam, color = if (ready) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Quiet(e.course)
            Tag(
                when (e.state) {
                    QuickExamState.OPEN -> "Open now"
                    QuickExamState.IN_PROGRESS -> "Started"
                    QuickExamState.UPCOMING -> "Coming up"
                    QuickExamState.SUBMITTED -> "Submitted"
                    QuickExamState.CANCELLED -> "Cancelled"
                    else -> "Closed"
                },
            )
        }
        Text(e.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Quiet("${count(e.questions, "question")}, ${count(e.minutes, "minute")}")
        if (e.state == QuickExamState.UPCOMING) e.opensAt?.let { Quiet("Opens ${moment(it)}") }
        if (ready) e.closesAt?.let { Quiet("Closes ${moment(it)}") }
        e.score?.let { Text("Your score: ${number(it)} of ${number(e.outOf ?: 0.0)}${if (e.pending > 0) " (${count(e.pending, "answer")} still to be marked)" else ""}") }
        if (ready) Button(onClick = openExam) { Text(if (e.state == QuickExamState.OPEN) "Start" else "Continue") }
    }
}

@Composable
fun QuickExamsPage(open: (String) -> Unit) = Page("Quick exams", null) { m ->
    val home = rememberLoaded("home") { it.query(StudentHomeQuery()) }
    LoadedPage(home, m) { d ->
        val (now, before) = d.myQuickExams.map { it.quickExamFields }.partition { it.canStart() || it.state == QuickExamState.UPCOMING }
        CardList {
            if (now.isEmpty() && before.isEmpty()) item { Empty(Icons.Outlined.Bolt, "No quick exams", "When a teacher opens one for you, it shows up here.") }
            items(now.size, { now[it].id }) { QuickExamCard(now[it], open) }
            if (before.isNotEmpty()) item { Heading("Earlier") }
            items(before.size, { before[it].id }) { QuickExamCard(before[it], open) }
        }
    }
}
