package bd.edu.ulab.mms.ui.student

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.core.net.toUri
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.openInBrowser
import bd.edu.ulab.mms.graphql.StudentHomeQuery
import bd.edu.ulab.mms.graphql.fragment.QuickExamFields
import bd.edu.ulab.mms.graphql.type.QuickExamState
import bd.edu.ulab.mms.ui.AttendanceBar
import bd.edu.ulab.mms.ui.Block
import bd.edu.ulab.mms.ui.CardList
import bd.edu.ulab.mms.ui.Heading
import bd.edu.ulab.mms.ui.LoadedPage
import bd.edu.ulab.mms.ui.LocalAppInfo
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Quiet
import bd.edu.ulab.mms.ui.Tag
import bd.edu.ulab.mms.ui.count
import bd.edu.ulab.mms.ui.moment
import bd.edu.ulab.mms.ui.number
import bd.edu.ulab.mms.ui.rememberLoaded

@Composable
fun HomePage(onUnread: (Int) -> Unit, open: (String) -> Unit) = Page("My courses", null) { m ->
    val home = rememberLoaded("home") { it.query(StudentHomeQuery()) }
    var showPast by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(home.data) { home.data?.let { onUnread(it.myNotifications.unread) } }
    LoadedPage(home, m) { d ->
        val (past, now) = d.myCourses.partition { it.past }
        val exams = d.myQuickExams.map { it.quickExamFields }
        val soon = exams.filter { it.state == QuickExamState.OPEN || it.state == QuickExamState.IN_PROGRESS || it.state == QuickExamState.UPCOMING }
        CardList {
            items(soon.size) { QuickExamCard(soon[it]) }
            items(d.myCapstone.size) { i ->
                val g = d.myCapstone[i]
                Block(onClick = { open("capstone/${g.groupId}") }) {
                    Tag(if (g.running) "Capstone" else "Capstone (finished)")
                    Text(g.title.ifBlank { "Untitled project" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Quiet(g.session)
                }
            }
            if (now.isEmpty() && d.myCapstone.isEmpty()) item { Quiet("You are in no course this semester.") }
            items(now.size, { now[it].id }) { CourseCard(now[it], open) }
            if (exams.isNotEmpty()) item { TextButton(onClick = { open("exams") }) { Text("All quick exams (${exams.size})") } }
            if (past.isNotEmpty()) {
                item { TextButton(onClick = { showPast = !showPast }) { Text(if (showPast) "Hide earlier courses" else "Earlier courses (${past.size})") } }
                if (showPast) items(past.size, { past[it].id }) { CourseCard(past[it], open) }
            }
        }
    }
}

@Composable
private fun CourseCard(c: StudentHomeQuery.MyCourse, open: (String) -> Unit) = Block(onClick = { open("course/${c.id}") }) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Quiet(listOfNotNull(c.code, c.section?.let { "Section $it" }).joinToString(" · "))
        if (c.withdrawn) Tag("Withdrawn")
    }
    Text(c.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Quiet(listOfNotNull(c.teacher, c.term).joinToString(" · "))
    AttendanceBar(c.attendance.classes, c.attendance.attended, c.attendance.percent, LocalAppInfo.current?.attendanceMinPercent ?: 0)
}

@Composable
fun QuickExamCard(e: QuickExamFields) {
    val context = LocalContext.current
    val server = App.of(context).session.server
    val openExam = { openInBrowser(context, "$server${e.path}".toUri()) }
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
        // The exam page keeps its own timer and rules, so it stays on the website.
        if (ready) Button(onClick = openExam) { Text(if (e.state == QuickExamState.OPEN) "Start in the browser" else "Continue in the browser") }
    }
}

@Composable
fun QuickExamsPage(back: () -> Unit) = Page("Quick exams", back) { m ->
    val home = rememberLoaded("exams") { it.query(StudentHomeQuery()).myQuickExams.map { e -> e.quickExamFields } }
    LoadedPage(home, m) { exams ->
        CardList {
            item { Heading("${count(exams.size, "exam")}") }
            items(exams.size, { exams[it].id }) { QuickExamCard(exams[it]) }
        }
    }
}
