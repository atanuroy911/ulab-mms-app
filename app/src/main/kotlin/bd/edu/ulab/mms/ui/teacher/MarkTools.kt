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
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import com.apollographql.apollo.api.Optional

// Work on many marks at once: the website's own tools. What a tool would do is shown first, and only what was shown is done.

private class Tool(val id: MarkTool, val icon: androidx.compose.ui.graphics.vector.ImageVector, val name: String, val what: String)

private val TOOLS = listOf(
    Tool(MarkTool.ATTENDANCE, Icons.Outlined.EventAvailable, "Attendance marks", "Work them out from the classes held"),
    Tool(MarkTool.AVERAGE_QUIZZES, Icons.Outlined.AutoFixHigh, "Fill missed quizzes", "With the average of the ones they took"),
    Tool(MarkTool.AVERAGE_ASSIGNMENTS, Icons.Outlined.AutoFixHigh, "Fill missed assignments", "With the average of the ones they did"),
    Tool(MarkTool.GRACE, Icons.Outlined.VolunteerActivism, "Grace marks", "For those just below the next grade"),
    Tool(MarkTool.RESCALE, Icons.Outlined.Straighten, "Convert an exam's marks", "Marked out of 30, counts out of 20"),
)

@Composable
fun ToolsPage(id: String, back: () -> Unit, open: (String) -> Unit) = Page("Mark tools", back) { m ->
    CardList(m) {
        item { Quiet("Each one shows what it would change before anything is saved.") }
        item { Items(*TOOLS.map { t -> Item(t.icon, t.name, t.what) { open("course/$id/tools/${t.id.rawValue}") } }.toTypedArray()) }
    }
}

@Composable
fun ToolPage(id: String, toolId: String, back: () -> Unit) {
    val tool = TOOLS.find { it.id.rawValue == toolId } ?: return Page("Mark tools", back) { Gone() }
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    val exams = rememberLoaded("exams") { it.query(CourseExamsQuery(id)) }
    var examId by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var zero by rememberSaveable { mutableStateOf(false) }
    // Not kept when Android closes the app: marks may have changed by then, so it is looked at again.
    var shown by remember { mutableStateOf<Pair<MarkToolInput, MarkToolPreviewQuery.MarkTool>?>(null) }
    var without by remember { mutableStateOf(emptySet<String>()) }
    var asking by remember { mutableStateOf(false) }
    var refused by rememberSaveable { mutableStateOf(emptyList<String>()) }

    val category = when (tool.id) { MarkTool.AVERAGE_QUIZZES -> "Quiz"; MarkTool.AVERAGE_ASSIGNMENTS -> "Assignment"; else -> null }
    val list = exams.data?.course?.exams.orEmpty().filter { if (tool.id == MarkTool.RESCALE) it.markedCount > 0 else it.category == category }
    val out = typed(from)
    val grace = typed(amount)
    val ready = when (tool.id) { MarkTool.RESCALE -> examId.isNotEmpty() && out != null && out > 0; MarkTool.GRACE -> amount.isBlank() || (grace != null && grace > 0 && grace <= 1); else -> true }
    val asked = MarkToolInput(
        tool = tool.id, examId = Optional.presentIfNotNull(examId.ifEmpty { null }), markedOutOf = Optional.presentIfNotNull(out.takeIf { tool.id == MarkTool.RESCALE }),
        amount = Optional.presentIfNotNull(grace.takeIf { tool.id == MarkTool.GRACE }), zeroIsMissing = Optional.presentIfNotNull(zero.takeIf { category != null }),
    )
    suspend fun look(input: MarkToolInput) { shown = api.query(MarkToolPreviewQuery(id, input)).course?.markTool?.let { input to it }; without = emptySet() }
    // An answer to another question than the one on the screen is no answer.
    val seen = shown?.takeIf { it.first == asked }?.second
    val students = seen?.changes.orEmpty().groupBy { it.student.studentFields.recordId }
    val chosen = seen?.changes.orEmpty().filter { it.student.studentFields.recordId !in without }

    Page(tool.name, back, bottom = {
        if (seen == null) SaveBar("See what it would change", act.busy, ready) { act.run { refused = emptyList(); look(asked) } }
        else if (seen.changes.isNotEmpty()) SaveBar("Change ${count(chosen.size, "mark")}", act.busy, chosen.isNotEmpty()) { asking = true }
    }) { m ->
        CardList(m) {
            item { Quiet(when (tool.id) {
                MarkTool.ATTENDANCE -> "Fills the Attendance exam from the classes held so far. A late class counts as set in the check-in settings."
                MarkTool.GRACE -> "Adds up to 1 mark for students who then reach the next letter grade."
                MarkTool.RESCALE -> "For marks typed in on another scale than the exam's own."
                else -> "A missed one gets the average of the student's others, marked as averaged."
            }) }
            if (tool.id == MarkTool.RESCALE) {
                item { if (exams.data != null && list.isEmpty()) Quiet("No exam has marks yet.") else Picker("Exam", list.map { it.id to it.name }, examId) { examId = it } }
                item { Field("The marks were out of", from, decimal = true, wrong = from.isNotEmpty() && (out == null || out <= 0), hint = list.find { it.id == examId }?.let { "They become marks out of ${number(it.outOf)}" }) { from = it } }
            }
            if (tool.id == MarkTool.GRACE) item { Field("Marks for each (optional)", amount, decimal = true, wrong = !ready, hint = "Up to 1. Left empty: just enough for each.") { amount = it } }
            if (category != null) {
                if (list.size > 1) item { Picker("Which", listOf("" to "All of them") + list.map { it.id to it.name }, examId) { examId = it } }
                item { Block { Toggle("A 0 also counts as missed", zero, "Otherwise only an empty mark does") { zero = it } } }
            }
            if (act.error != null) item { Wrong(act) }
            if (refused.isNotEmpty()) item { Notice(refused.joinToString("\n")) }
            if (seen != null) {
                if (seen.changes.isEmpty()) item { Empty(Icons.Outlined.TaskAlt, "Nothing to change") }
                else item { Heading("${count(students.size, "student")}, ${count(seen.changes.size, "mark")}"); if (!seen.wholeClass) Quiet("Tap a student to leave them out.") }
                if (seen.skipped.isNotEmpty()) item { Block { Text("Good to know", fontWeight = FontWeight.Medium); seen.skipped.take(8).forEach { Quiet(it) }; if (seen.skipped.size > 8) Quiet("and ${seen.skipped.size - 8} more") } }
                val ids = students.keys.toList()
                items(ids.size, { ids[it] }) { i ->
                    val mine = students.getValue(ids[i])
                    val who = mine.first().student.studentFields
                    val on = ids[i] !in without
                    Block(onClick = if (seen.wholeClass) null else ({ without = if (on) without + ids[i] else without - ids[i] })) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!seen.wholeClass) Checkbox(on, null)
                            Column(Modifier.weight(1f)) { Text(who.name, fontWeight = FontWeight.Medium); Quiet(who.studentId) }
                        }
                        mine.forEach { c -> Line(c.exam, "${c.before?.let(::number) ?: "-"} → ${number(c.after)}", detail = c.detail) }
                    }
                }
            }
        }
    }
    if (asking && seen != null) Ask("Change ${count(chosen.size, "mark")}?", "The new marks replace the ones there now." + if (tool.id == MarkTool.RESCALE) " Do this only once: a second time would convert them again." else "", "Change them", onNo = { asking = false }, onYes = {
        asking = false
        act.run {
            val only = if (seen.wholeClass || without.isEmpty()) Optional.absent() else Optional.present(students.keys.filter { it !in without })
            try {
                val r = api.change(ApplyMarkToolMutation(id, asked, seen.token, only)).applyMarkTool
                refused = r.refused
                say("Changed ${count(r.changed, "mark")}")
                shown = null
                if (r.refused.isEmpty()) back()
            } catch (e: ApiException) {
                // Somebody changed a mark since: show how it is now, and say so.
                if (e.reason == "changed") look(asked) else shown = null
                throw e
            }
        }
    })
}
