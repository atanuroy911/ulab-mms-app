package bd.edu.ulab.mms.ui.teacher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import bd.edu.ulab.mms.ui.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import bd.edu.ulab.mms.ui.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.ApiException
import bd.edu.ulab.mms.data.MarkEntry
import bd.edu.ulab.mms.data.UnsentExam
import bd.edu.ulab.mms.data.UnsentMark
import bd.edu.ulab.mms.data.markInput
import bd.edu.ulab.mms.ui.OutlinedButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bd.edu.ulab.mms.graphql.ExamMarksQuery
import bd.edu.ulab.mms.graphql.SaveMarksMutation
import bd.edu.ulab.mms.graphql.fragment.ExamMarksFields
import bd.edu.ulab.mms.ui.Ask
import bd.edu.ulab.mms.ui.Block
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.CardList
import bd.edu.ulab.mms.ui.Choice
import bd.edu.ulab.mms.ui.Initials
import bd.edu.ulab.mms.ui.LoadedPage
import bd.edu.ulab.mms.ui.LocalSay
import bd.edu.ulab.mms.ui.Notice
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Quiet
import bd.edu.ulab.mms.ui.Tag
import bd.edu.ulab.mms.ui.TextBox
import bd.edu.ulab.mms.ui.count
import bd.edu.ulab.mms.ui.number
import bd.edu.ulab.mms.ui.rememberAct
import bd.edu.ulab.mms.ui.rememberLoaded
import bd.edu.ulab.mms.ui.warn
import bd.edu.ulab.mms.ui.weight

/** What is typed but not saved, by student record ID: one box, or one per CO and the Non-CO one. */
private val typedSaver = mapSaver<SnapshotStateMap<String, List<String>>>(
    save = { m -> m.mapValues { ArrayList(it.value) } },
    restore = { m -> mutableStateMapOf<String, List<String>>().apply { m.forEach { (k, v) -> @Suppress("UNCHECKED_CAST") put(k, v as List<String>) } } },
)

@Composable
fun MarksPage(courseId: String, examId: String, back: () -> Unit, tools: () -> Unit) {
    val app = App.of(LocalContext.current)
    val api = app.api
    val all by app.unsent.all.collectAsStateWithLifecycle()
    /** Typed without a connection, by student record ID. */
    val waiting = all.exams.find { it.examId == examId }?.marks.orEmpty().associateBy { it.recordId }
    val loaded = rememberLoaded("marks") { a -> listOfNotNull(a.query(ExamMarksQuery(courseId, examId)).course?.exam?.examMarksFields) }
    val typed = rememberSaveable(saver = typedSaver) { mutableStateMapOf() }
    var search by rememberSaveable { mutableStateOf("") }
    var left by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var said by rememberSaveable { mutableStateOf<String?>(null) }
    val act = rememberAct()
    val say = LocalSay.current
    val exam = loaded.data?.firstOrNull()

    // Something kept here has gone out in the background: the page shows what the server has now.
    var before by remember { mutableIntStateOf(waiting.size) }
    LaunchedEffect(waiting.size) { if (waiting.size < before) loaded.refresh(pulled = true); before = waiting.size }

    fun save(e: ExamMarksFields) = act.run {
        said = null
        val sent = typed.toMap()
        val marks = sent.mapNotNull { (id, boxes) ->
            markInput(id, MarkEntry.read(boxes, e.cos, e.outOf, e.questions))
        }
        fun keep() {
            val on = e.marks.associateBy { it.student.studentFields.recordId }
            app.unsent.keep(UnsentExam(courseId, examId, e.name, e.cos, e.outOf, e.questions, sent.mapNotNull { (id, boxes) ->
                on[id]?.let { UnsentMark(id, it.student.studentFields.name, boxes, MarkEntry.boxes(e.cos, it.mark, it.coMarks, it.nonCoMark, e.questions, it.questionMarks), it.mark) }
            }))
            sent.forEach { (id, v) -> if (typed[id] == v) typed.remove(id) }
            say("Kept on this phone. It goes out when there is a connection.")
        }
        // The page is from before the connection went: what is there now has to be looked at first.
        if (loaded.old != null) loaded.settle()
        if (loaded.old != null) return@run keep()
        val r = try { api.change(SaveMarksMutation(courseId, examId, marks)).saveMarks } catch (x: ApiException) { if (x.offline) return@run keep() else throw x }
        val refused = r.refused.associate { it.studentRecordId to it.reason }
        // What was refused, or typed meanwhile, stays in its box.
        sent.forEach { (id, v) -> if (id !in refused && typed[id] == v) typed.remove(id) }
        app.unsent.drop(examId, sent.keys - refused.keys)
        loaded.set(listOf(r.exam.examMarksFields))
        val names = r.exam.examMarksFields.marks.associate { it.student.studentFields.recordId to it.student.studentFields.name }
        say("Saved ${count(r.saved, "mark")}")
        if (refused.isNotEmpty()) said = refused.map { (id, why) -> "${names[id] ?: "A student"}: $why" }.joinToString("\n", "Not saved:\n")
    }

    BackHandler(enabled = typed.isNotEmpty()) { leaving = true }
    Page(
        exam?.name ?: "Marks",
        { if (typed.isNotEmpty()) leaving = true else back() },
        actions = {
            if (exam != null && exam.onlyOnWebsite == null) {
                IconButton({ menu = true }) { Icon(Icons.Outlined.MoreVert, "More") }
                DropdownMenu(menu, { menu = false }) {
                    // Those who left the course are not marked absent with the rest.
                    val empty = exam.marks.filter { it.mark == null && !it.student.studentFields.withdrawn && it.student.studentFields.recordId !in typed && it.student.studentFields.recordId !in waiting }
                    DropdownMenuItem({ Text(if (empty.isEmpty()) "Nobody is without a mark" else "Put 0 for the ${empty.size} without a mark") }, {
                        menu = false; said = null
                        empty.forEach { x -> typed[x.student.studentFields.recordId] = MarkEntry.boxes(exam.cos, null, null, null, exam.questions).map { "0" } }
                    }, enabled = empty.isNotEmpty())
                    if (typed.isNotEmpty()) DropdownMenuItem({ Text("Undo what I typed") }, { menu = false; typed.clear() })
                    DropdownMenuItem({ Text("Mark tools") }, { menu = false; tools() })
                }
            }
        },
        bottom = {
            if (exam != null && typed.isNotEmpty()) Surface(tonalElevation = 3.dp, modifier = Modifier.imePadding()) {
                val entries = typed.mapValues { MarkEntry.read(it.value, exam.cos, exam.outOf, exam.questions) }
                val wrong = entries.values.count { it is MarkEntry.Wrong }
                val clears = entries.values.count { it == MarkEntry.Clear }
                Button(
                    enabled = !act.busy && wrong == 0,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    onClick = { if (clears > 0) removing = true else save(exam) },
                ) { Text(if (act.busy) "Saving…" else if (wrong > 0) "${count(wrong, "entry", "entries")} to fix" else "Save ${count(typed.size, "mark")}") }
            }
        },
    ) { m ->
        LoadedPage(loaded, m) { found ->
            val e = found.firstOrNull()
            val q = search.trim()
            val shown = e?.marks.orEmpty().filter { x -> val s = x.student.studentFields; (q.isEmpty() || s.name.contains(q, true) || s.studentId.contains(q, true)) && (!left || x.mark == null && s.recordId !in waiting) }
            CardList {
                if (e == null) {
                    item { Quiet("This exam was not found.") }
                    return@CardList
                }
                e.onlyOnWebsite?.let { why ->
                    item { Notice("$why Marks are entered on the website.") }
                    return@CardList
                }
                item {
                    Quiet("Out of ${number(e.outOf)} · ${weight(e.weight, e.weightShared)} · ${e.markedCount} marked${e.average?.let { " · average ${number(it)}" }.orEmpty()}")
                    if (e.questions > 0) Quiet("The mark is the total of its ${count(e.questions, "question")}.") else if (e.cos > 0) Quiet("The mark is the total of the CO marks and Non-CO.")
                }
                act.error?.let { item { Notice(it.message.orEmpty()) } }
                said?.let { item { Notice(it) } }
                val none = e.marks.count { it.mark == null && it.student.studentFields.recordId !in waiting }
                if (e.marks.size > 5) item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextBox(search, { search = it }, "Find by name or ID", icon = Icons.Outlined.Search)
                        Choice(listOf(false to "Everyone", true to "Not marked ($none)"), left) { left = it }
                    }
                }
                if (shown.isEmpty()) item { Quiet(if (e.marks.isEmpty()) "This class has no students yet." else if (q.isEmpty()) "Everyone has a mark." else "Nobody matches \"$q\".") }
                items(shown.size, { shown[it].student.studentFields.recordId }) { i -> val id = shown[i].student.studentFields.recordId; StudentRow(e, shown[i], waiting[id], typed, { app.unsent.drop(examId, setOf(id)) }, { app.unsent.insist(examId, id) }) { said = null } }
            }
        }
    }
    if (removing && exam != null) {
        val gone = typed.filterValues { MarkEntry.read(it, exam.cos, exam.outOf, exam.questions) == MarkEntry.Clear }.size
        Ask("Remove ${count(gone, "mark")}?", "${if (gone == 1) "That student is" else "Those students are"} then not marked, which is not the same as 0.", "Remove and save", onNo = { removing = false }, onYes = { removing = false; save(exam) })
    }
    if (leaving) Ask("Leave without saving?", "${count(typed.size, "mark")} you typed ${if (typed.size == 1) "is" else "are"} not saved.", "Leave", onNo = { leaving = false }, onYes = { leaving = false; back() })
}

@Composable
private fun StudentRow(e: ExamMarksFields, m: ExamMarksFields.Mark, waiting: UnsentMark?, typed: SnapshotStateMap<String, List<String>>, giveUp: () -> Unit, insist: () -> Unit, onType: () -> Unit) = Block {
    val s = m.student.studentFields
    val saved = waiting?.boxes ?: MarkEntry.boxes(e.cos, m.mark, m.coMarks, m.nonCoMark, e.questions, m.questionMarks)
    val split = e.cos > 0 || e.questions > 0
    val boxes = typed[s.recordId] ?: saved
    fun change(at: Int, text: String) {
        onType()
        val next = boxes.toMutableList().also { it[at] = text }
        // Back to what is saved: nothing to send.
        if (next == saved) { typed.remove(s.recordId) } else { typed[s.recordId] = next }
    }
    val entry = typed[s.recordId]?.let { MarkEntry.read(it, e.cos, e.outOf, e.questions) }
    val field: @Composable (Int, String, Dp) -> Unit = { i, label, width ->
        TextBox(
            boxes[i], { change(i, it) }, label, Modifier.width(width), wrong = entry is MarkEntry.Wrong,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Initials(s.name)
        Column(Modifier.weight(1f)) {
            Text(s.name, fontWeight = FontWeight.Medium)
            Quiet(s.studentId)
        }
        if (!split) field(0, "Mark", 104.dp)
    }
    if (s.withdrawn) Tag("Withdrawn")
    if (split) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        boxes.indices.forEach { i -> field(i, if (e.questions > 0) "Q${i + 1}" else if (i < e.cos) "CO${i + 1}" else "Non-CO", if (e.questions > 0) 72.dp else 96.dp) }
    }
    when (entry) {
        is MarkEntry.Wrong -> Text(entry.why, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        is MarkEntry.Mark -> Quiet(if (split) "Total ${number(entry.total)} of ${number(e.outOf)}, not saved yet" else "Not saved yet")
        MarkEntry.Clear -> Text("The mark will be removed", color = MaterialTheme.colorScheme.warn, style = MaterialTheme.typography.bodySmall)
        null -> if (waiting != null) Waiting(waiting, giveUp, insist) else if (split) m.mark?.let { Quiet("Total ${number(it)} of ${number(e.outOf)}") }
    }
}

/** Under a mark that is only on this phone so far: that it waits, or what stands in its way. */
@Composable
private fun Waiting(w: UnsentMark, giveUp: () -> Unit, insist: () -> Unit) {
    val problem = w.problem
    if (!w.stuck) return Quiet("Waiting for a connection")
    val theirs = w.theirMark?.let { number(it) }
    Text(problem ?: if (theirs == null) "This mark was removed somewhere else meanwhile." else "Changed to $theirs somewhere else meanwhile.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(giveUp) { Text(if (problem != null) "Discard mine" else if (theirs == null) "Leave it removed" else "Keep $theirs") }
        OutlinedButton(insist) { Text(if (problem != null) "Try again" else "Use mine") }
    }
}
