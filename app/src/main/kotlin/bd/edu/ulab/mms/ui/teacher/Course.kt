package bd.edu.ulab.mms.ui.teacher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.openInBrowser
import bd.edu.ulab.mms.graphql.CloseClassMutation
import bd.edu.ulab.mms.graphql.CourseClassesQuery
import bd.edu.ulab.mms.graphql.CourseExamsQuery
import bd.edu.ulab.mms.graphql.CourseStudentsQuery
import bd.edu.ulab.mms.graphql.StartClassMutation
import bd.edu.ulab.mms.ui.Ask
import bd.edu.ulab.mms.ui.AttendanceBar
import bd.edu.ulab.mms.ui.Block
import bd.edu.ulab.mms.ui.CardList
import bd.edu.ulab.mms.ui.Heading
import bd.edu.ulab.mms.ui.Line
import bd.edu.ulab.mms.ui.LoadedPage
import bd.edu.ulab.mms.ui.LocalAppInfo
import bd.edu.ulab.mms.ui.Notice
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Quiet
import bd.edu.ulab.mms.ui.Tag
import bd.edu.ulab.mms.ui.count
import bd.edu.ulab.mms.ui.day
import bd.edu.ulab.mms.ui.number
import bd.edu.ulab.mms.ui.rememberAct
import bd.edu.ulab.mms.ui.rememberLoaded
import bd.edu.ulab.mms.ui.weight

@Composable
fun CoursePage(id: String, back: () -> Unit, open: (String) -> Unit) {
    val classes = rememberLoaded("classes") { it.query(CourseClassesQuery(id)) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Page(classes.data?.course?.let { c -> listOfNotNull(c.code, c.section?.let { "($it)" }).joinToString(" ") } ?: "Course", back) { m ->
        Column(m) {
            PrimaryTabRow(tab) { listOf("Classes", "Students", "Marks").forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) } }
            when (tab) {
                0 -> LoadedPage(classes) { d -> d.course?.let { Classes(it, open) } ?: Gone() }
                1 -> Students(id)
                else -> Exams(id, open)
            }
        }
    }
}

@Composable
private fun Gone() = CardList { item { Quiet("This course was not found.") } }

@Composable
private fun Classes(c: CourseClassesQuery.Course, open: (String) -> Unit) {
    val api = App.of(LocalContext.current).api
    val act = rememberAct()
    var closing by rememberSaveable { mutableStateOf(false) }
    val now = c.openClass?.classSummary
    CardList {
        act.error?.let { item { Notice(it.message.orEmpty()) } }
        item {
            Block(color = if (now != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
                if (now != null) {
                    Text("Class open", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("${now.present + now.late} of ${c.studentCount} in${if (now.late > 0) ", ${now.late} late" else ""} · ${day(now.day)}")
                    Button(onClick = { open("course/${c.id}/code") }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.QrCode2, null); Text("  Show the code") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { open("course/${c.id}/class/${now.id}") }, modifier = Modifier.weight(1f)) { Text("Mark by hand") }
                        OutlinedButton(onClick = { closing = true }, enabled = !act.busy, modifier = Modifier.weight(1f)) { Text("Close class") }
                    }
                } else {
                    Text("No class is open", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Quiet("Start one and students check in with their phones.")
                    if (c.archived) Quiet("This course is archived.")
                    else Button(enabled = !act.busy, modifier = Modifier.fillMaxWidth(), onClick = { act.run { api.change(StartClassMutation(c.id)); open("course/${c.id}/code") } }) { Text(if (act.busy) "Starting…" else "Start today's class") }
                }
            }
        }
        val past = c.classes.map { it.classSummary }.filter { !it.open }
        if (past.isNotEmpty()) item { Heading("Earlier classes (${past.size})") }
        items(past.size, { past[it].id }) { i ->
            val k = past[i]
            Block(onClick = { open("course/${c.id}/class/${k.id}") }) { Line(day(k.day), "${k.present + k.late} in", detail = listOfNotNull(if (k.late > 0) "${k.late} late" else null, "${k.absent} absent").joinToString(" · ")) }
        }
    }
    if (closing) {
        Ask("Close the class?", "Whoever has not checked in is marked absent. You can still change anyone afterwards.", "Close class", onNo = { closing = false }, onYes = {
            closing = false
            act.run { api.change(CloseClassMutation(c.id)).closeClass.classSummary.let { open("course/${c.id}/class/${it.id}") } }
        })
    }
    // Opened and closed from here: the list behind it is out of date.
    val loaded = rememberLoaded("classes") { it.query(CourseClassesQuery(c.id)) }
    androidx.compose.runtime.LaunchedEffect(act.busy) { if (!act.busy) loaded.onResume() }
}

@Composable
private fun Students(id: String) {
    val loaded = rememberLoaded("students") { it.query(CourseStudentsQuery(id)) }
    var search by rememberSaveable { mutableStateOf("") }
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    LoadedPage(loaded) { d ->
        val c = d.course ?: return@LoadedPage Gone()
        val q = search.trim()
        val list = c.students.filter { q.isEmpty() || it.student.studentFields.name.contains(q, true) || it.student.studentFields.studentId.contains(q, true) }
        CardList {
            item { Summary(c.summary) }
            item { OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Find by name or ID") }, leadingIcon = { Icon(Icons.Outlined.Search, null) }) }
            if (list.isEmpty()) item { Quiet(if (q.isEmpty()) "No students yet." else "Nobody matches \"$q\".") }
            items(list.size, { list[it].student.studentFields.recordId }) { i ->
                val s = list[i]
                val who = s.student.studentFields
                Block(onClick = { shown = if (shown == who.recordId) null else who.recordId }) {
                    Line(who.name, s.grade?.let { "${number(s.total)} · $it" } ?: "${number(s.total)} of ${number(s.markedWeight)}", detail = who.studentId)
                    if (s.probation) Tag("Probation")
                    if (shown == who.recordId) {
                        AttendanceBar(s.attendance.classes, s.attendance.attended, s.attendance.percent, LocalAppInfo.current?.attendanceMinPercent ?: 0)
                        s.marks.forEach { Line(it.name, it.mark?.let { n -> "${number(n)} / ${number(it.outOf)}" } ?: "-") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Summary(s: CourseStudentsQuery.Summary) = Block {
    Line("Class average so far", s.average?.let { number(it) } ?: "-")
    val most = s.distribution.maxOfOrNull { it.students } ?: return@Block Quiet("Letter grades show once every part of the grade has marks.")
    s.distribution.forEach { g ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(g.grade, Modifier.weight(0.15f), fontWeight = FontWeight.Medium)
            LinearProgressIndicator({ g.students / most.toFloat() }, Modifier.weight(0.7f), drawStopIndicator = {}, gapSize = 0.dp)
            Text("${g.students}", Modifier.weight(0.15f))
        }
    }
}

@Composable
private fun Exams(id: String, open: (String) -> Unit) {
    val context = LocalContext.current
    val server = App.of(context).session.server
    val loaded = rememberLoaded("exams") { it.query(CourseExamsQuery(id)) }
    LoadedPage(loaded) { d ->
        val c = d.course ?: return@LoadedPage Gone()
        CardList {
            if (c.exams.isEmpty()) item { Quiet("No exams yet. Add them on the website.") }
            items(c.exams.size, { c.exams[it].id }) { i ->
                val e = c.exams[i]
                val web = e.onlyOnWebsite
                Block(onClick = { if (web == null) open("course/$id/exam/${e.id}") else openInBrowser(context, "$server/course/$id?view=marks".toUri()) }) {
                    Line(e.name, "${e.markedCount} of ${c.studentCount}", detail = "${category(e.category)} · out of ${number(e.outOf)} · ${weight(e.weight, e.weightShared)}${if (e.cos > 0) " · ${count(e.cos, "CO")}" else ""}")
                    e.average?.let { Quiet("Average ${number(it)}") }
                    if (web != null) Quiet("$web Opens on the website.")
                }
            }
        }
    }
}

/** "ClassPerformance" -> "Class performance" */
private fun category(raw: String) = raw.replace(Regex("(?<=[a-z])(?=[A-Z])"), " ").lowercase().replaceFirstChar(Char::uppercase)
