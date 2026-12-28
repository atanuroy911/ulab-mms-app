package bd.edu.ulab.mms.ui.teacher

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import bd.edu.ulab.mms.ui.Icon
import bd.edu.ulab.mms.ui.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.OutlinedButton
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import com.apollographql.apollo.api.Optional

@Composable
fun CoursesPage(open: (String) -> Unit) = Page("Courses", null, actions = { IconButton({ open("add") }) { Icon(Icons.Outlined.Add, "Add a course") } }) { m ->
    val courses = rememberLoaded("courses") { it.query(CoursesQuery()).courses }
    var showDone by rememberSaveable { mutableStateOf(false) }
    LoadedPage(courses, m) { all ->
        val (done, now) = all.partition { it.finished }
        CardList {
            if (now.isEmpty()) item { Empty(Icons.AutoMirrored.Outlined.MenuBook, "No running courses", "Add your first one here."); Button({ open("add") }, Modifier.fillMaxWidth()) { Text("Add a course") } }
            else item { Quiet("${count(now.size, "course")} · ${count(now.sumOf { it.studentCount }, "student")}") }
            items(now.size, { now[it].id }) { CourseCard(now[it], open) }
            if (done.isNotEmpty()) {
                item { Link(if (showDone) "Hide finished courses" else "Finished courses (${done.size})") { showDone = !showDone } }
                if (showDone) items(done.size, { done[it].id }) { CourseCard(done[it], open) }
            }
        }
    }
}

@Composable
private fun CourseCard(c: CoursesQuery.Course, open: (String) -> Unit) = Block(onClick = { open("course/${c.id}") }) {
    CourseLine(c.type, c.name, listOfNotNull(c.code, c.section?.let { "Sec $it" }, c.term).joinToString(" · "), listOfNotNull(count(c.studentCount, "student"), c.classTime).joinToString(" · "))
    c.openClass?.let { Tag("Class open: ${it.present + it.late} in", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary) }
}

@Composable
private fun CourseLine(type: CourseType, name: String, where: String, more: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    CourseIcon(type == CourseType.LAB)
    Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) { Text(name, style = MaterialTheme.typography.titleMedium); Quiet(where); Quiet(more) }
}

@Composable
fun ArchivedPage(back: () -> Unit, open: (String) -> Unit) = Page("Archived courses", back) { m ->
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    val loaded = rememberLoaded("archived") { it.query(ArchivedCoursesQuery()).courses }
    LoadedPage(loaded, m) { all ->
        CardList {
            if (act.error != null) item { Wrong(act) }
            if (all.isEmpty()) item { Empty(Icons.Outlined.Archive, "Nothing archived", "Archive a course from its settings when you no longer need it.") }
            items(all.size, { all[it].id }) { i ->
                val c = all[i]
                Block(onClick = { open("course/${c.id}") }) {
                    CourseLine(c.type, c.name, listOfNotNull(c.code, c.section?.let { "Sec $it" }, c.term).joinToString(" · "), count(c.studentCount, "student"))
                    Link("Restore") { act.run { api.change(SetCourseStateMutation(c.id, CourseState.RESTORED)); loaded.refresh(); say("${c.code} is back in your courses") } }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ one course

/** Everything about a course, in the order it is needed: the class, the marks, the results, the setup. */
@Composable
fun CoursePage(id: String, back: () -> Unit, open: (String) -> Unit) {
    val api = App.of(LocalContext.current).api
    val act = rememberAct()
    val loaded = rememberLoaded("overview") { it.query(CourseOverviewQuery(id)) }
    val name = loaded.data?.course?.let { c -> listOfNotNull(c.code, c.section?.let { "($it)" }).joinToString(" ") }
    Page(name ?: "Course", back, actions = { IconButton({ open("course/$id/settings") }) { Icon(Icons.Outlined.Settings, "Course settings") } }) { m ->
        LoadedPage(loaded, m) { d ->
            val c = d.course ?: return@LoadedPage Gone()
            val classes = c.classes.map { it.classSummary }
            val now = classes.find { it.open }
            val held = classes.filter { !it.open }
            val came = held.sumOf { it.present + it.late }
            val everyone = held.sumOf { it.present + it.late + it.absent }
            val share = if (c.exams.isEmpty() || c.studentCount == 0) 0 else (c.exams.sumOf { it.markedCount } * 100.0 / (c.exams.size * c.studentCount)).roundToInt()
            val to = { page: String -> { open("course/$id/$page") } }
            CardList {
                item {
                    Text(c.name, style = MaterialTheme.typography.headlineSmall)
                    Quiet(listOfNotNull(c.term, c.classTime, c.classRoom?.let { "Room $it" }).joinToString(" · "))
                    if (c.archived) Tag("Archived") else if (c.finished) Tag("Finished")
                }
                if (act.error != null) item { Wrong(act) }
                if (!c.archived) item {
                    if (now != null) Button(to("code"), Modifier.fillMaxWidth()) { Icon(Icons.Outlined.QrCode2, null); Text("  Show the code · ${now.present + now.late} of ${c.studentCount} in") }
                    else if (c.studentCount == 0) Button(to("students/add"), Modifier.fillMaxWidth()) { Icon(Icons.Outlined.GroupAdd, null); Text("  Add students") }
                    else if (!c.finished) Button({ act.run { api.change(StartClassMutation(id)); open("course/$id/code") } }, Modifier.fillMaxWidth(), !act.busy) { Icon(Icons.Outlined.PlayArrow, null); Text(if (act.busy) "  Starting…" else "  Start attendance") }
                }
                item { Heading("Class") }
                item {
                    Items(
                        Item(Icons.Outlined.EventAvailable, "Attendance", if (everyone == 0) "No classes yet" else "${count(held.size, "class", "classes")} · ${(came * 100.0 / everyone).roundToInt()}% present", onClick = to("classes")),
                        Item(Icons.Outlined.Groups, "Students", if (c.studentCount == 0) "Nobody yet" else "${c.studentCount}, with their totals and grades", onClick = to("students")),
                    )
                }
                item { Heading("Marks") }
                item {
                    Items(
                        Item(Icons.Outlined.EditNote, "Enter marks", "$share% entered in ${count(c.exams.size, "exam")}", onClick = to("marks")),
                        Item(Icons.Outlined.AutoFixHigh, "Mark tools", "Attendance marks, missed quizzes, grace, scale", onClick = to("tools")),
                        Item(Icons.Outlined.Workspaces, "Project", "Groups and scores", onClick = to("project")),
                        Item(Icons.Outlined.Bolt, "Quick exams", "Results and written answers", onClick = to("quick")),
                    )
                }
                item { Heading("Results") }
                if (c.finished) item { Items(Item(Icons.Outlined.PublishedWithChanges, "Grade changes", "Grades that changed after you finished it, and their forms", onClick = to("changes"))) }
                item {
                    Items(
                        Item(Icons.Outlined.TableChart, "All marks", c.summary.average?.takeIf { share > 0 }?.let { "Everyone in one table · average ${number(it)}" } ?: "Everyone in one table", onClick = to("table")),
                        Item(Icons.Outlined.Hub, "CO-PO attainment", onClick = to("copo")),
                        Item(Icons.Outlined.Description, "Files and printing", "Course file, marks, attendance sheet", onClick = to("files")),
                    )
                }
                item { Heading("Setup") }
                item {
                    Items(
                        Item(Icons.Outlined.Balance, "Exams and weights", "Add, change, check they make 100", onClick = to("plan")),
                        Item(Icons.Outlined.Settings, "Course settings", "Times, what students see, finish, archive", onClick = to("settings")),
                    )
                }
            }
        }
    }
}

@Composable
fun Gone() = CardList { item { Empty(Icons.Outlined.SearchOff, "Not found", "It may have been removed.") } }

// ------------------------------------------------------------------ attendance

@Composable
fun ClassesPage(id: String, back: () -> Unit, open: (String) -> Unit) = Page("Attendance", back, actions = { IconButton({ open("course/$id/checkin") }) { Icon(Icons.Outlined.Tune, "Check-in settings") } }) { m ->
    val api = App.of(LocalContext.current).api
    val act = rememberAct()
    var closing by rememberSaveable { mutableStateOf(false) }
    var otherDay by rememberSaveable { mutableStateOf(false) }
    val loaded = rememberLoaded("classes") { it.query(CourseClassesQuery(id)) }
    LoadedPage(loaded, m) { d ->
        val c = d.course ?: return@LoadedPage Gone()
        val now = c.openClass?.classSummary
        CardList {
            if (act.error != null) item { Wrong(act) }
            item {
                Block(color = if (now != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
                    if (now != null) {
                        Text("Class open", style = MaterialTheme.typography.titleLarge)
                        Text("${now.present + now.late} of ${c.studentCount} in${if (now.late > 0) ", ${now.late} late" else ""} · ${day(now.day)}")
                        Button({ open("course/$id/code") }, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.QrCode2, null); Text("  Show the code") }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton({ open("course/$id/class/${now.id}") }, Modifier.weight(1f)) { Text("Mark by hand") }
                            OutlinedButton({ closing = true }, Modifier.weight(1f), !act.busy) { Text("Close class") }
                        }
                    } else {
                        Text("No class is open", style = MaterialTheme.typography.titleMedium)
                        if (c.archived) Quiet("This course is archived.")
                        else {
                            Quiet("Start one and students check in with their phones.")
                            Button({ act.run { api.change(StartClassMutation(id)); open("course/$id/code") } }, Modifier.fillMaxWidth(), !act.busy) { Text(if (act.busy) "Starting…" else "Start attendance") }
                            Link("For another day") { otherDay = true }
                            if (loaded.old != null || act.error?.offline == true) {
                                Quiet("No connection? Take it by hand and it goes out later.")
                                OutlinedButton({ open("course/$id/sheet/${LocalDate.now()}") }, Modifier.fillMaxWidth()) { Text("Take it by hand") }
                            }
                        }
                    }
                }
            }
            val past = c.classes.map { it.classSummary }.filter { !it.open }
            if (past.isNotEmpty()) item { Heading("Earlier classes (${past.size})") }
            items(past.size, { past[it].id }) { i ->
                val k = past[i]
                Block(onClick = { open("course/$id/class/${k.id}") }) { Line(day(k.day), "${k.present + k.late} in", detail = listOfNotNull(if (k.late > 0) "${k.late} late" else null, "${k.absent} absent").joinToString(" · ")) }
            }
        }
    }
    if (otherDay) DayPicker({ otherDay = false }) { day -> otherDay = false; act.run { api.change(StartClassMutation(id, Optional.present(day))); loaded.refresh(pulled = true) } }
    if (closing) Ask("Close the class?", "Whoever has not checked in is marked absent. You can still change anyone afterwards.", "Close class", onNo = { closing = false }, onYes = {
        closing = false
        act.run { val k = api.change(CloseClassMutation(id)).closeClass.classSummary; loaded.refresh(); open("course/$id/class/${k.id}") }
    })
}

/** A day up to today; attendance can't be taken ahead. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(close: () -> Unit, choose: (String) -> Unit) {
    val today = LocalDate.now()
    val state = rememberDatePickerState(selectableDates = object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long) = !dayOf(utcTimeMillis).isAfter(today)
        override fun isSelectableYear(year: Int) = year <= today.year
    })
    DatePickerDialog(close, confirmButton = { TextButton({ choose(dayOf(state.selectedDateMillis!!).toString()) }, enabled = state.selectedDateMillis != null) { Text("Start") } }, dismissButton = { TextButton(close) { Text("Cancel") } }) { DatePicker(state) }
}

private fun dayOf(utc: Long) = Instant.ofEpochMilli(utc).atZone(ZoneOffset.UTC).toLocalDate()

// ------------------------------------------------------------------ marks

@Composable
fun ExamsPage(id: String, back: () -> Unit, open: (String) -> Unit) = Page("Enter marks", back) { m ->
    val web = rememberWeb()
    val loaded = rememberLoaded("exams") { it.query(CourseExamsQuery(id)) }
    LoadedPage(loaded, m) { d ->
        val c = d.course ?: return@LoadedPage Gone()
        CardList {
            if (c.exams.isEmpty()) item { Empty(Icons.Outlined.Description, "No exams yet"); Button({ open("course/$id/plan") }, Modifier.fillMaxWidth()) { Text("Add exams") } }
            items(c.exams.size, { c.exams[it].id }) { i ->
                val e = c.exams[i]
                val why = e.onlyOnWebsite
                Block(onClick = { if (e.inProject) open("course/$id/project") else if (why == null) open("course/$id/exam/${e.id}") else web("/course/$id?view=marks") }) {
                    Line(e.name, "${e.markedCount} of ${c.studentCount}", detail = "Out of ${number(e.outOf)} · ${weight(e.weight, e.weightShared)}${if (e.cos > 0) " · ${count(e.cos, "CO")}" else ""}")
                    if (c.studentCount > 0) Bar(e.markedCount / c.studentCount.toFloat(), if (e.markedCount >= c.studentCount) MaterialTheme.colorScheme.good else MaterialTheme.colorScheme.primary)
                    e.average?.let { Quiet("Average ${number(it)}") }
                    if (e.inProject) Quiet("Scored by group") else if (why != null) Quiet("$why Opens on the website.")
                }
            }
        }
    }
}
