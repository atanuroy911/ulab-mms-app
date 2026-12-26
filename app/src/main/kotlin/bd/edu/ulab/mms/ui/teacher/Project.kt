package bd.edu.ulab.mms.ui.teacher

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import bd.edu.ulab.mms.ui.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.ui.text.style.TextAlign
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.OutlinedButton
import com.apollographql.apollo.api.Optional

/** A mark for each criterion by tapping a level; its words show under it. Criteria not chosen yet are null. */
@Composable
fun RubricForm(names: List<String>, levels: List<List<Pair<Int, String>>>, chosen: List<Int?>, onChange: (List<Int?>) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    names.forEachIndexed { i, name ->
        Block {
            Text(name, fontWeight = FontWeight.Medium)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                levels[i].forEach { (value, _) ->
                    FilterChip(chosen[i] == value, { onChange(chosen.toMutableList().also { it[i] = value }) }, { Text("$value", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }, Modifier.weight(1f), colors = chosenColors())
                }
            }
            Quiet(levels[i].find { it.first == chosen[i] }?.second ?: "Tap ${levels[i].first().first} to ${levels[i].last().first}")
        }
    }
}

@Composable
fun ProjectPage(id: String, back: () -> Unit, open: (String) -> Unit) {
    val context = LocalContext.current
    val api = App.of(context).api
    val say = LocalSay.current
    val act = rememberAct()
    val loaded = rememberLoaded("project") { it.query(ProjectQuery(id)) }
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    var moving by rememberSaveable { mutableStateOf<String?>(null) }
    // Opening the groups emails everyone, so it is asked about first.
    var opening by rememberSaveable { mutableStateOf<Int?>(null) }
    var solo by rememberSaveable { mutableStateOf(false) }
    Page("Project", back) { m ->
        LoadedPage(loaded, m) { d ->
            val c = d.course ?: return@LoadedPage Gone()
            val b = c.project.board
            val change: (String, ProjectChange) -> Unit = { done, x -> act.run { api.change(ArrangeProjectMutation(id, x)); loaded.refresh(); group = null; moving = null; say(done) } }
            CardList {
                if (act.error != null) item { Wrong(act) }
                if (!b.started) {
                    item { Empty(Icons.Outlined.Workspaces, "No project groups yet", "Let students form their own groups, or make them yourself.") }
                    if (!c.archived) item {
                        var max by rememberSaveable { mutableIntStateOf(4) }
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Picker("Members in a group", (1..10).map { it to "Up to $it" }, max) { max = it }
                            Button({ opening = max }, Modifier.fillMaxWidth(), !act.busy) { Text("Start the project") }
                        }
                    }
                    return@CardList
                }
                if (!c.archived) item {
                    Block {
                        Toggle("Students can change groups", b.open, if (b.open) "They join and leave on their own" else "Only you change them", !act.busy) { if (it) opening = b.maxMembers else change("Groups are closed", ProjectChange(ProjectAction.CLOSE)) }
                        Picker("Members in a group", ((1..10) + b.maxMembers).distinct().sorted().map { it to "Up to $it" }, b.maxMembers) { if (it != b.maxMembers) change("Saved", ProjectChange(ProjectAction.MAX_MEMBERS, maxMembers = Optional.present(it))) }
                        Link("Share the page where groups form") { shareText(context, b.link) }
                    }
                }
                if (b.exams.isEmpty()) item { Items(Item(Icons.Outlined.Add, "Add a project exam", "Its scores are given here, group by group") { open("course/$id/plan") }) }
                item {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Heading(count(b.groups.size, "group"))
                        if (!c.archived) TextButton({ change("Group added", ProjectChange(ProjectAction.ADD_GROUP)) }, enabled = !act.busy) { Text("Add a group") }
                    }
                }
                items(b.groups.size, { b.groups[it].id }) { i ->
                    val g = b.groups[i]
                    Block(onClick = if (c.archived) null else ({ group = g.id })) {
                        Text("Group ${g.number}${if (g.title.isBlank()) "" else ": ${g.title}"}", style = MaterialTheme.typography.titleMedium)
                        Quiet(if (g.members.isEmpty()) "Nobody in it" else g.members.joinToString(", ") { it.studentFields.name })
                        b.exams.forEach { e ->
                            val marks = g.scores.find { it.examId == e.id }?.members?.mapNotNull { it.mark }.orEmpty()
                            val shown = if (marks.isEmpty()) "Not scored" else if (marks.distinct().size == 1) "${number(marks[0])} / ${number(e.outOf)}" else "${number(marks.min())} to ${number(marks.max())} / ${number(e.outOf)}"
                            Line(e.name, shown, rightColor = if (marks.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.good)
                        }
                    }
                }
                if (b.ungrouped.isNotEmpty()) {
                    item { Heading("In no group (${b.ungrouped.size})") }
                    item {
                        Block {
                            b.ungrouped.forEach { u ->
                                val s = u.studentFields
                                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(s.name); Quiet(s.studentId) }; if (!c.archived) TextButton({ moving = s.recordId }) { Text("Place") } }
                            }
                            if (!c.archived) Link("Give each their own group") { solo = true }
                        }
                    }
                }
            }
            b.groups.find { it.id == group }?.let { g ->
                Sheet("Group ${g.number}", { group = null }) {
                    var title by remember { mutableStateOf(g.title) }
                    Wrong(act)
                    b.exams.forEach { e -> if (g.members.isNotEmpty()) Button({ group = null; open("course/$id/project/${g.id}/${e.id}") }, Modifier.fillMaxWidth()) { Text("Score ${e.name}") } }
                    Field("Project title", title) { title = it }
                    if (title.trim() != g.title) OutlinedButton({ change("Saved", ProjectChange(ProjectAction.TITLE, Optional.present(g.id), title = Optional.present(title.trim()))) }, Modifier.fillMaxWidth(), !act.busy) { Text("Save the title") }
                    g.members.forEach { u ->
                        val s = u.studentFields
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(s.name); Quiet(s.studentId) }; TextButton({ group = null; moving = s.recordId }) { Text("Move") } }
                    }
                    if (g.members.isEmpty()) TextButton({ change("Group deleted", ProjectChange(ProjectAction.DELETE_GROUP, Optional.present(g.id))) }, Modifier.fillMaxWidth(), !act.busy) { Text("Delete this group", color = MaterialTheme.colorScheme.error) }
                }
            }
            moving?.let { who ->
                val s = (b.ungrouped.map { it.studentFields } + b.groups.flatMap { g -> g.members.map { it.studentFields } }).find { it.recordId == who }
                val from = b.groups.find { g -> g.members.any { it.studentFields.recordId == who } }
                Sheet("Where should ${s?.name ?: "they"} go?", { moving = null }) {
                    Wrong(act)
                    b.groups.filter { it.id != from?.id }.forEach { g -> OutlinedButton({ change("Moved to group ${g.number}", ProjectChange(ProjectAction.MOVE, Optional.present(g.id), studentRecordId = Optional.present(who))) }, Modifier.fillMaxWidth(), !act.busy) { Text("Group ${g.number} · ${g.members.size} in it", maxLines = 1) } }
                    Button({ change("Moved to a new group", ProjectChange(ProjectAction.MOVE, newGroup = Optional.present(true), studentRecordId = Optional.present(who))) }, Modifier.fillMaxWidth(), !act.busy) { Text("A new group") }
                    if (from != null) TextButton({ change("Taken out of the group", ProjectChange(ProjectAction.MOVE, studentRecordId = Optional.present(who))) }, Modifier.fillMaxWidth(), !act.busy) { Text("Out of any group") }
                }
            }
            opening?.let { max -> Ask("Let students form groups?", "Each student gets an email with the link. Groups have up to $max.", "Open groups", { opening = null; change("Groups are open", ProjectChange(ProjectAction.OPEN, maxMembers = Optional.present(max))) }, { opening = null }) }
            if (solo) Ask("One group each?", "${count(b.ungrouped.size, "student")} without a group each get one of their own.", "Do it", { solo = false; change("Done", ProjectChange(ProjectAction.SOLO_FOR_UNGROUPED)) }, { solo = false })
        }
    }
}

private fun shareText(context: Context, text: String) = context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))

/** One project exam for one group: the same for everyone, or member by member. */
@Composable
fun ScorePage(id: String, groupId: String, examId: String, back: () -> Unit) {
    val loaded = rememberLoaded("project") { it.query(ProjectQuery(id)) }
    val b = loaded.data?.course?.project?.board
    val g = b?.groups?.find { it.id == groupId }
    val e = b?.exams?.find { it.id == examId }
    if (g == null || e == null) Page("Score", back) { m -> LoadedPage(loaded, m) { Gone() } } else ScoreForm(id, g, e, back)
}

@Composable
private fun ScoreForm(id: String, g: Board.Group, e: Board.Exam, back: () -> Unit) {
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    val was = remember { g.scores.find { it.examId == e.id } }
    val rubric = e.rubric
    val none = List<Int?>(rubric?.size ?: 0) { null }
    var each by rememberSaveable { mutableStateOf(was != null && was.levels == null && was.mark == null && was.members.any { it.mark != null }) }
    var levels by remember { mutableStateOf<List<Int?>>(was?.levels ?: none) }
    var mark by rememberSaveable { mutableStateOf(was?.mark?.let(::number).orEmpty()) }
    val ownLevels = remember { mutableStateMapOf<String, List<Int?>>().apply { g.members.forEach { s -> val r = s.studentFields.recordId; put(r, was?.members?.find { it.recordId == r }?.levels ?: was?.levels ?: none) } } }
    val ownMarks = remember { mutableStateMapOf<String, String>().apply { g.members.forEach { s -> val r = s.studentFields.recordId; put(r, was?.members?.find { it.recordId == r }?.mark?.let(::number).orEmpty()) } } }
    var note by rememberSaveable { mutableStateOf(was?.note.orEmpty()) }
    var touched by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    fun ok(text: String?) = typed(text.orEmpty())?.takeIf { it in 0.0..e.outOf }
    val ready = when { each && rubric != null -> ownLevels.values.all { l -> l.all { it != null } }; each -> ownMarks.values.all { ok(it) != null }; rubric != null -> levels.all { it != null }; else -> ok(mark) != null }
    val leave = { if (touched) leaving = true else back() }
    BackHandler(touched) { leaving = true }
    Page(e.name, leave, bottom = {
        SaveBar(if (ready) "Save the score" else if (rubric != null) "Mark every line first" else if (each) "Mark everyone first" else "Fill in the mark", act.busy, ready) {
            act.run {
                val members = g.members.map { it.studentFields.recordId }
                val score = ProjectScoreInput(
                    levels = if (!each && rubric != null) Optional.present(levels.filterNotNull()) else Optional.absent(),
                    mark = if (!each && rubric == null) Optional.present(ok(mark)) else Optional.absent(),
                    members = if (each) Optional.present(members.map { r -> if (rubric != null) ProjectMemberInput(r, levels = Optional.present(ownLevels[r]!!.filterNotNull())) else ProjectMemberInput(r, mark = Optional.present(ok(ownMarks[r]))) }) else Optional.absent(),
                    note = Optional.present(note.trim()),
                )
                api.change(ScoreProjectMutation(id, e.id, g.id, score)); say("Saved for group ${g.number}"); back()
            }
        }
    }) { m ->
        CardList(m) {
            item { Text("Group ${g.number}${if (g.title.isBlank()) "" else ": ${g.title}"}", style = MaterialTheme.typography.titleLarge); Quiet("${g.members.joinToString(", ") { it.studentFields.name }} · out of ${number(e.outOf)}") }
            if (act.error != null) item { Wrong(act) }
            if (g.members.size > 1) item { Choice(listOf(false to "Same for everyone", true to "Each member"), each) { each = it; touched = true } }
            val names = rubric?.map { it.name }.orEmpty()
            val steps = rubric?.map { k -> k.levels.map { it.value to it.text } }.orEmpty()
            if (!each) item { if (rubric != null) RubricForm(names, steps, levels) { levels = it; touched = true } else Field("Mark", mark, decimal = true, wrong = mark.isNotEmpty() && ok(mark) == null) { mark = it; touched = true } }
            else items(g.members.size, { g.members[it].studentFields.recordId }) { i ->
                val s = g.members[i].studentFields
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Heading(s.name)
                    if (rubric != null) RubricForm(names, steps, ownLevels[s.recordId] ?: none) { ownLevels[s.recordId] = it; touched = true }
                    else Field("Mark", ownMarks[s.recordId].orEmpty(), decimal = true, wrong = !ownMarks[s.recordId].isNullOrEmpty() && ok(ownMarks[s.recordId]) == null) { ownMarks[s.recordId] = it; touched = true }
                }
            }
            item { Field("Note (optional, only you see it)", note, lines = 2) { note = it; touched = true } }
        }
    }
    if (leaving) Ask("Leave without saving?", "This score is not saved yet.", "Leave", { leaving = false; back() }, { leaving = false })
}
