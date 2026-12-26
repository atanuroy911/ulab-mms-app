package bd.edu.ulab.mms.ui.teacher

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import bd.edu.ulab.mms.ui.Icon
import bd.edu.ulab.mms.ui.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.OutlinedButton
import com.apollographql.apollo.api.Optional

private val DAYS = listOf("Saturday", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday")
private val TERMS = listOf("Spring", "Summer", "Fall")

/** What a new course and a course's settings both ask. */
private class Details(name: String = "", code: String = "", section: String = "", term: String, year: String, time: String = "", room: String = "", days: List<String> = emptyList()) {
    var name by mutableStateOf(name); var code by mutableStateOf(code); var section by mutableStateOf(section)
    var term by mutableStateOf(term); var year by mutableStateOf(year)
    var time by mutableStateOf(time); var room by mutableStateOf(room); var days by mutableStateOf(days)
    /** The first thing still to fill in, which the save button then asks for. */
    val missing get() = when { name.isBlank() -> "course name"; code.isBlank() -> "code"; section.isBlank() -> "section"; year.toIntOrNull() !in 2000..2100 -> "year"; else -> null }
    val ok get() = missing == null

    companion object {
        @Suppress("UNCHECKED_CAST")
        val KEEP = listSaver<Details, Any>({ listOf(it.name, it.code, it.section, it.term, it.year, it.time, it.room, it.days) }) { s -> Details(s[0] as String, s[1] as String, s[2] as String, s[3] as String, s[4] as String, s[5] as String, s[6] as String, s[7] as List<String>) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsForm(d: Details) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Field("Course name", d.name) { d.name = it }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field("Code", d.code, Modifier.weight(1.4f)) { d.code = it }; Field("Section", d.section, Modifier.weight(1f)) { d.section = it } }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Picker("Semester", (TERMS + d.term).distinct().map { it to it }, d.term, Modifier.weight(1.4f)) { d.term = it }
        Field("Year", d.year, Modifier.weight(1f), decimal = true) { d.year = it.trim() }
    }
    Quiet("Class days")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { DAYS.forEach { k -> FilterChip(k in d.days, { d.days = if (k in d.days) d.days - k else DAYS.filter { it in d.days || it == k } }, { Text(k.take(3)) }, colors = chosenColors()) } }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field("Time", d.time, Modifier.weight(1.6f), hint = "10:00 AM - 11:30 AM") { d.time = it }; Field("Room", d.room, Modifier.weight(1f)) { d.room = it } }
}

@Composable
fun AddCoursePage(back: () -> Unit, made: (String) -> Unit) {
    val api = App.of(LocalContext.current).api
    val act = rememberAct()
    val now = LocalDate.now()
    val d = rememberSaveable(saver = Details.KEEP) { Details(term = when (now.monthValue) { in 1..4 -> "Spring"; in 5..8 -> "Summer"; else -> "Fall" }, year = "${now.year}") }
    var lab by rememberSaveable { mutableStateOf(false) }
    Page("Add a course", careful(listOf(d.name, d.code, d.section).any { it.isNotBlank() }, "The course is not added yet.", back), bottom = {
        SaveBar(d.missing?.let { "Fill in the $it" } ?: "Add course", act.busy, d.ok) {
            act.run {
                val c = NewCourseInput(name = d.name.trim(), code = d.code.trim(), section = d.section.trim(), semester = d.term, year = d.year.toInt(), type = if (lab) CourseType.LAB else CourseType.THEORY, classTime = Optional.present(d.time.trim()), classRoom = Optional.present(d.room.trim()), classDays = Optional.present(d.days))
                made(api.change(AddCourseMutation(c)).addCourse.id)
            }
        }
    }) { m ->
        CardList(m) {
            item { Choice(listOf(false to "Theory", true to "Lab"), lab) { lab = it } }
            if (act.error != null) item { Wrong(act) }
            item { DetailsForm(d) }
            item { Quiet("It starts with the usual exams for its type. You add students next.") }
        }
    }
}

@Composable
fun SettingsPage(id: String, back: () -> Unit, archived: () -> Unit) = Page("Course settings", back) { m ->
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    val loaded = rememberLoaded("setup") { it.query(CourseSetupQuery(id)) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    LoadedPage(loaded, m) { data ->
        val c = data.course ?: return@LoadedPage Gone()
        val s = c.settings
        val save: (CourseSettingsInput) -> Unit = { x -> act.run { api.change(UpdateCourseMutation(id, x)); loaded.refresh(); say("Saved") } }
        CardList {
            if (act.error != null) item { Wrong(act) }
            item {
                Block {
                    Text(c.name, style = MaterialTheme.typography.titleMedium)
                    Quiet(listOfNotNull(c.code, c.section?.let { "Sec $it" }, "${s.semester} ${s.year}").joinToString(" · "))
                    s.secondCode?.let { Quiet("Also taken as $it") }
                    Line("Days", c.classDays.joinToString(", ") { it.take(3) }.ifEmpty { "Not set" })
                    Line("Time", c.classTime ?: "Not set"); Line("Room", c.classRoom ?: "Not set")
                    if (!c.archived) Link("Change") { editing = true }
                }
            }
            if (!c.archived) {
                item { Heading("What students see") }
                item {
                    Block {
                        Picker("Their grade", listOf(GradesShown.HIDDEN to "Nothing yet", GradesShown.ESTIMATE to "An estimate so far", GradesShown.FINAL to "The final grade"), s.gradesShown) { if (it != s.gradesShown) save(CourseSettingsInput(gradesShown = Optional.present(it))) }
                        Toggle("Marks of the final exam", s.finalMarksShown, "Other marks show as you enter them", !act.busy) { save(CourseSettingsInput(finalMarksShown = Optional.present(it))) }
                    }
                }
                item { Items(Item(Icons.Outlined.Campaign, "Tell students marks are up", "An update to everyone who has marks") { asking = "announce" }) }
            }
            item { Heading("This course") }
            item {
                val finish = if (c.finished) Item(Icons.Outlined.LockOpen, "Reopen the course", "Grades can change freely again") { asking = "reopen" } else Item(Icons.Outlined.Flag, "Finish the course", "When all grades are final") { asking = "finish" }
                val archive = if (c.archived) Item(Icons.Outlined.Unarchive, "Restore from the archive") { act.run { api.change(SetCourseStateMutation(id, CourseState.RESTORED)); loaded.refresh(); say("Restored") } } else Item(Icons.Outlined.Archive, "Archive", "Out of your list; nothing is deleted") { asking = "archive" }
                if (c.archived) Items(archive) else Items(finish, archive)
            }
        }
        if (editing) Sheet("Course details", { editing = false }) {
            val d = remember { Details(c.name, c.code, c.section.orEmpty(), s.semester, "${s.year}", c.classTime.orEmpty(), c.classRoom.orEmpty(), c.classDays) }
            Wrong(act)
            DetailsForm(d)
            Button({
                act.run {
                    api.change(UpdateCourseMutation(id, CourseSettingsInput(name = Optional.present(d.name), code = Optional.present(d.code), section = Optional.present(d.section), semester = Optional.present(d.term), year = Optional.present(d.year.toInt()), classTime = Optional.present(d.time), classRoom = Optional.present(d.room), classDays = Optional.present(d.days))))
                    loaded.refresh(); editing = false; say("Saved")
                }
            }, Modifier.fillMaxWidth(), d.ok && !act.busy) { Text("Save") }
        }
        val no = { asking = null }
        val state: (CourseState, String) -> Unit = { to, text -> asking = null; act.run { api.change(SetCourseStateMutation(id, to)); if (to == CourseState.ARCHIVED) archived() else loaded.refresh(); say(text) } }
        when (asking) {
            "announce" -> Ask("Tell students?", "Everyone in ${c.code} who has marks gets an update that they are up. It can't be taken back.", "Tell them", { asking = null; act.run { say("Told ${count(api.change(AnnounceMarksMutation(id)).announceMarks, "student")}") } }, no)
            "finish" -> Ask("Finish ${c.code}?", "Today's grades become the final ones, and later changes are kept as grade changes. You can reopen it.", "Finish", { state(CourseState.FINISHED, "Finished") }, no)
            "reopen" -> Ask("Reopen ${c.code}?", "It counts as running again, and its grades are no longer final.", "Reopen", { state(CourseState.RUNNING, "Reopened") }, no)
            "archive" -> Ask("Archive ${c.code}?", "It leaves your courses. You can restore it from More at any time.", "Archive", { state(CourseState.ARCHIVED, "Archived") }, no)
        }
    }
}

// ------------------------------------------------------------------ exams and weights

private val KINDS = listOf(ExamKind.QUIZ to "Quiz", ExamKind.ASSIGNMENT to "Assignment", ExamKind.MIDTERM to "Midterm", ExamKind.FINAL to "Final", ExamKind.PROJECT to "Project", ExamKind.PRESENTATION to "Presentation", ExamKind.ATTENDANCE to "Attendance", ExamKind.CLASSWORK to "Class performance", ExamKind.OTHER to "Something else")

@Composable
fun PlanPage(id: String, back: () -> Unit) {
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    val loaded = rememberLoaded("plan") { a -> a.query(ExamPlanQuery(id)).course?.let { it to a.query(CourseSetupQuery(id)).course?.settings }.let { listOfNotNull(it) } }
    // An exam's ID, "" for a new one.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var groups by rememberSaveable { mutableStateOf(false) }
    val course = loaded.data?.firstOrNull()?.first
    Page("Exams and weights", back, actions = { if (course?.archived == false) IconButton({ editing = "" }) { Icon(Icons.Outlined.Add, "Add an exam") } }) { m ->
        LoadedPage(loaded, m) { found ->
            val (c, s) = found.firstOrNull() ?: return@LoadedPage Gone()
            val w = c.weights
            val full = w.problems.isEmpty()
            CardList {
                if (act.error != null) item { Wrong(act) }
                item {
                    Block {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Text("Adds up to", style = MaterialTheme.typography.titleMedium); Text("${number(w.total)} of 100", style = MaterialTheme.typography.titleMedium, color = if (full) MaterialTheme.colorScheme.good else MaterialTheme.colorScheme.warn) }
                        Bar((w.total / 100).toFloat(), if (full) MaterialTheme.colorScheme.good else MaterialTheme.colorScheme.warn)
                        w.parts.forEach { Line(it.name, "${number(it.weight)}%", detail = it.items?.let { n -> count(n, "item") }) }
                        w.problems.forEach { Text(it, color = MaterialTheme.colorScheme.warn, style = MaterialTheme.typography.bodyMedium) }
                        if (!c.archived) Link("Change quiz, assignment and project weights") { groups = true }
                    }
                }
                item { Heading("Exams") }
                if (c.exams.isEmpty()) item { Quiet("None yet. Add one with + above.") }
                items(c.exams.size, { c.exams[it].id }) { i ->
                    val e = c.exams[i]
                    Block(onClick = if (c.archived) null else ({ editing = e.id })) { Line(e.name, "${number(e.weight)}%${if (e.weightShared) " shared" else ""}", detail = "Out of ${number(e.outOf)}${if (e.questions > 0) " · ${count(e.questions, "question")}" else if (e.cos > 0) " · ${count(e.cos, "CO")}" else ""} · ${e.markedCount} marked") }
                }
            }
            editing?.let { which ->
                val e = c.exams.find { it.id == which }
                if (which.isEmpty() || e != null) ExamSheet(e, c.exams.map { it.category }.toSet(), s?.projectWeight ?: 0.0, act, { editing = null }, delete = { act.run { api.change(DeleteExamMutation(id, which)); loaded.refresh(); editing = null; say("Deleted") } }) { new, change ->
                    act.run {
                        if (new != null) api.change(AddExamMutation(id, new)) else api.change(UpdateExamMutation(id, which, change!!))
                        loaded.refresh(); editing = null; say("Saved")
                    }
                }
            }
            if (groups && s != null) WeightsSheet(s, act, { groups = false }) { x -> act.run { api.change(UpdateCourseMutation(id, x)); loaded.refresh(); groups = false; say("Saved") } }
        }
    }
}

@Composable
private fun ExamSheet(e: ExamPlanQuery.Exam?, there: Set<String>, projects: Double, act: Act, close: () -> Unit, delete: () -> Unit, save: (NewExamInput?, ExamInput?) -> Unit) = Sheet(if (e == null) "Add an exam" else e.name, close) {
    var kind by remember { mutableStateOf(ExamKind.QUIZ) }
    var name by remember { mutableStateOf(e?.name.orEmpty()) }
    var outOf by remember { mutableStateOf(e?.outOf?.let(::number).orEmpty()) }
    var weight by remember { mutableStateOf(e?.weight?.let(::number).orEmpty()) }
    // 0: one plain mark; 1..6: that many COs; 100 + n: n questions.
    val before = e?.let { if (it.questions > 0) 100 + it.questions else it.cos } ?: 0
    var cos by remember { mutableIntStateOf(before) }
    // Quizzes, assignments and projects have one weight together; the first project can bring it.
    val shared = if (e == null) kind == ExamKind.QUIZ || kind == ExamKind.ASSIGNMENT || (kind == ExamKind.PROJECT && "Project" in there) else e.weightShared
    val total = typed(outOf)?.takeIf { it > 0 }
    val share = typed(weight)?.takeIf { it in 0.0..100.0 }
    Wrong(act)
    if (e == null) Picker("What is it?", KINDS, kind) { kind = it; weight = if (it == ExamKind.PROJECT && projects > 0) number(projects) else "" }
    Field("Name", name, hint = if (e == null) "Left empty: the usual name, like Quiz 3" else null) { name = it }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Field("Out of", outOf, Modifier.weight(1f), decimal = true, wrong = outOf.isNotEmpty() && total == null) { outOf = it }
        if (!shared) Field("% of the grade", weight, Modifier.weight(1f), decimal = true, wrong = weight.isNotEmpty() && share == null) { weight = it }
    }
    if (shared) Quiet("It shares the weight of its group.")
    Picker("How it is marked", ((0..6) + (1..20).map { 100 + it } + before).distinct().map { it to if (it == 0) "One plain mark" else if (it > 100) "By question: ${count(it - 100, "question")}" else "Split over ${count(it, "CO")}" }, cos) { cos = it }
    val how = Optional.present(if (cos > 100) 0 else cos) to Optional.present(if (cos > 100) cos - 100 else 0)
    Button({
        if (e == null) save(NewExamInput(kind, Optional.presentIfNotNull(name.trim().ifEmpty { null }), total!!, Optional.presentIfNotNull(if (shared) null else share), how.first, questions = how.second), null)
        // Only what changed: a weight that didn't can't be refused.
        else save(null, ExamInput(
            name = if (name.trim() == e.name) Optional.absent() else Optional.present(name.trim()), outOf = if (total == e.outOf) Optional.absent() else Optional.present(total),
            weight = if (shared || share == e.weight) Optional.absent() else Optional.present(share), cos = if (cos == before) Optional.absent() else how.first, questions = if (cos == before) Optional.absent() else how.second,
        ))
    }, Modifier.fillMaxWidth(), !act.busy && total != null && (shared || share != null) && (e == null || name.isNotBlank())) { Text(if (e == null) "Add" else "Save") }
    if (e != null && e.markedCount == 0) TextButton(delete, Modifier.fillMaxWidth(), !act.busy) { Text("Delete this exam", color = MaterialTheme.colorScheme.error) }
}

@Composable
private fun WeightsSheet(s: CourseSetupQuery.Settings, act: Act, close: () -> Unit, save: (CourseSettingsInput) -> Unit) = Sheet("Group weights", close) {
    var quiz by remember { mutableStateOf(number(s.quizWeight)) }
    var quizBest by remember { mutableIntStateOf(s.quizBestOf) }
    var work by remember { mutableStateOf(number(s.assignmentWeight)) }
    var workBest by remember { mutableIntStateOf(s.assignmentBestOf) }
    var project by remember { mutableStateOf(number(s.projectWeight)) }
    val figures = listOf(quiz, work, project).map { typed(it)?.takeIf { n -> n in 0.0..100.0 } }
    val best = (0..10).map { it to if (it == 0) "All count" else "Best $it count" }
    Wrong(act)
    Quiet("What each group counts for in the final grade, in %.")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field("Quizzes", quiz, Modifier.weight(1f), decimal = true, wrong = figures[0] == null) { quiz = it }; Picker("Which", best, quizBest, Modifier.weight(1.4f)) { quizBest = it } }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field("Assignments", work, Modifier.weight(1f), decimal = true, wrong = figures[1] == null) { work = it }; Picker("Which", best, workBest, Modifier.weight(1.4f)) { workBest = it } }
    Field("Project", project, decimal = true, wrong = figures[2] == null, hint = "Used when the course has project exams") { project = it }
    Button({
        save(CourseSettingsInput(quizWeight = Optional.present(figures[0]), quizBestOf = Optional.present(quizBest), assignmentWeight = Optional.present(figures[1]), assignmentBestOf = Optional.present(workBest), projectWeight = Optional.present(figures[2])))
    }, Modifier.fillMaxWidth(), !act.busy && figures.all { it != null }) { Text("Save") }
}
