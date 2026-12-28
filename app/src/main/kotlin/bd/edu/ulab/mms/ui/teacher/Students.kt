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
import androidx.compose.ui.unit.dp
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.TextBox
import com.apollographql.apollo.api.Optional

@Composable
fun StudentsPage(id: String, back: () -> Unit, open: (String) -> Unit) = Page("Students", back, actions = { IconButton({ open("course/$id/students/add") }) { Icon(Icons.Outlined.PersonAdd, "Add students") } }) { m ->
    val loaded = rememberLoaded("students") { it.query(CourseStudentsQuery(id)) }
    var search by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf("id") }
    LoadedPage(loaded, m) { d ->
        val c = d.course ?: return@LoadedPage Gone()
        val q = search.trim()
        val min = LocalAppInfo.current?.attendanceMinPercent ?: 0
        val list = c.students.filter { q.isEmpty() || it.student.studentFields.name.contains(q, true) || it.student.studentFields.studentId.contains(q, true) }.let { l ->
            // The ones to look after come first.
            when (order) { "name" -> l.sortedBy { it.student.studentFields.name }; "marks" -> l.sortedBy { if (it.markedWeight > 0) it.total / it.markedWeight else 2.0 }; "attendance" -> l.sortedBy { it.attendance.percent ?: 101.0 }; else -> l }
        }
        CardList {
            if (c.students.isEmpty()) item { Empty(Icons.Outlined.Groups, "No students yet", "Paste your class list to add everyone at once."); Button({ open("course/$id/students/add") }, Modifier.fillMaxWidth()) { Text("Add students") } }
            else item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextBox(search, { search = it }, "Find by name or ID", icon = Icons.Outlined.Search)
                    if (c.students.size > 1) Choice(listOf("id" to "ID", "name" to "Name", "marks" to "Marks", "attendance" to "Attendance"), order) { order = it }
                }
            }
            if (order == "marks" || order == "attendance") item { Quiet("Lowest first.") }
            if (list.isEmpty() && q.isNotEmpty()) item { Quiet("Nobody matches \"$q\".") }
            items(list.size, { list[it].student.studentFields.recordId }) { i ->
                val s = list[i]
                val who = s.student.studentFields
                Block(onClick = { open("course/$id/student/${who.recordId}") }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Initials(who.name)
                        Line(who.name, s.grade?.let { "${number(s.total)} · $it" } ?: "${number(s.total)} of ${number(s.markedWeight)}", Modifier.weight(1f), detail = who.studentId + (if (s.probation) " · on probation" else "") + (s.attendance.percent?.takeIf { order == "attendance" || it < min }?.let { " · attendance ${number(it)}%" } ?: ""))
                    }
                }
            }
        }
    }
}

@Composable
fun AddStudentsPage(id: String, back: () -> Unit) {
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    var text by rememberSaveable { mutableStateOf("") }
    var refused by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val (good, bad) = remember(text) { readStudents(text) }
    Page("Add students", careful(text.isNotBlank(), "The students you typed are not added yet.", back), bottom = {
        SaveBar(if (good.isEmpty()) "Type or paste students first" else "Add ${count(good.size, "student")}", act.busy, good.isNotEmpty()) {
            act.run {
                val r = api.change(AddStudentsMutation(id, good.map { NewStudentInput(it.first, it.second) })).addStudents
                if (r.added > 0) say("Added ${count(r.added, "student")}")
                refused = r.refused
                if (r.refused.isEmpty() && bad.isEmpty()) back() else text = bad.joinToString("\n")
            }
        }
    }) { m ->
        CardList(m) {
            item { Quiet("One student on each line: the ID, then the name. You can paste straight from a spreadsheet.") }
            if (act.error != null) item { Wrong(act) }
            if (refused.isNotEmpty()) item { Notice("Not added:\n${refused.joinToString("\n")}") }
            item { TextBox(text, { text = it; refused = emptyList() }, "Class list", lines = 8, example = "232014001 Ayesha Rahman") }
            if (bad.isNotEmpty()) item { Text("${count(bad.size, "line")} without both an ID and a name: ${bad.take(3).joinToString(", ")}", color = MaterialTheme.colorScheme.warn) }
        }
    }
}

@Composable
fun StudentPage(id: String, recordId: String, back: () -> Unit) = Page("Student", back) { m ->
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    val loaded = rememberLoaded("student") { it.query(CourseStudentPageQuery(id, recordId)) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf<StudentStatus?>(null) }
    var removing by rememberSaveable { mutableStateOf(false) }
    LoadedPage(loaded, m) { d ->
        val s = d.course?.student ?: return@LoadedPage Gone()
        val who = s.student.studentFields
        val now = if (who.withdrawn) StudentStatus.WITHDRAWN else if (s.incomplete) StudentStatus.INCOMPLETE else StudentStatus.ENROLLED
        val change: (StudentInput) -> Unit = { x -> act.run { api.change(UpdateStudentMutation(id, recordId, x)); loaded.refresh(); editing = false; say("Saved") } }
        CardList {
            if (act.error != null) item { Wrong(act) }
            item {
                Block {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Initials(who.name, 52)
                        Column(Modifier.weight(1f)) { Text(who.name, style = MaterialTheme.typography.titleLarge); Quiet(who.studentId) }
                        s.grade?.let { Text(it, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary) }
                    }
                    Text(if (s.markedWeight >= 100) "${number(s.total)} of 100" else "${number(s.total)} of the ${number(s.markedWeight)} marked so far")
                    if (s.probation) Tag("On probation")
                }
            }
            item { Heading("Attendance") }
            item { Block { AttendanceBar(s.attendance.classes, s.attendance.attended, s.attendance.percent, LocalAppInfo.current?.attendanceMinPercent ?: 0) } }
            item { Heading("Marks") }
            item { Block { if (s.marks.isEmpty()) Quiet("No exams yet."); s.marks.forEach { Line(it.name, it.mark?.let { n -> "${number(n)} / ${number(it.outOf)}" } ?: "-") } } }
            if (!d.course.archived) {
                item { Heading("In this course") }
                item {
                    Block {
                        Picker("Status", listOf(StudentStatus.ENROLLED to "Taking the course", StudentStatus.WITHDRAWN to "Withdrawn (W)", StudentStatus.INCOMPLETE to "Incomplete (I)"), now) { if (it != now) asking = it }
                        Toggle("On probation", s.probation, enabled = !act.busy) { change(StudentInput(probation = Optional.present(it))) }
                        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            // The form starts from what is there now, not from what was kept.
                            Link("Correct name or ID") { act.run { loaded.settle(); editing = true } }
                            if (s.marks.all { it.mark == null }) Link("Remove") { removing = true }
                        }
                    }
                }
            }
        }
        asking?.let { to ->
            Ask("Change ${who.name}?", when (to) { StudentStatus.WITHDRAWN -> "Their grade becomes W and they leave the averages. Their marks are kept."; StudentStatus.INCOMPLETE -> "Their grade becomes I until you change it back."; else -> "They are graded like everyone else again." }, "Change", { asking = null; change(StudentInput(status = Optional.present(to))) }, { asking = null })
        }
        if (removing) Ask("Remove ${who.name}?", "They have no marks. Their attendance in this course goes too.", "Remove", { removing = false; act.run { api.change(RemoveStudentMutation(id, recordId)); say("Removed"); back() } }, { removing = false })
        if (editing) Sheet("Name and ID", { editing = false }) {
            var name by remember { mutableStateOf(who.name) }
            var number by remember { mutableStateOf(who.studentId) }
            Wrong(act)
            Field("Name", name) { name = it }
            Field("Student ID", number) { number = it }
            Button({ change(StudentInput(studentId = Optional.present(number.trim()), name = Optional.present(name.trim()))) }, Modifier.fillMaxWidth(), !act.busy && name.isNotBlank() && number.isNotBlank()) { Text("Save") }
        }
    }
}
