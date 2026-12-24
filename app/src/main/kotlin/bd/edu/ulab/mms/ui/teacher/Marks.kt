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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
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
import bd.edu.ulab.mms.data.MarkEntry
import bd.edu.ulab.mms.graphql.ExamMarksQuery
import bd.edu.ulab.mms.graphql.SaveMarksMutation
import bd.edu.ulab.mms.graphql.fragment.ExamMarksFields
import bd.edu.ulab.mms.graphql.type.MarkInput
import bd.edu.ulab.mms.ui.Ask
import bd.edu.ulab.mms.ui.Block
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.CardList
import bd.edu.ulab.mms.ui.Initials
import bd.edu.ulab.mms.ui.LoadedPage
import bd.edu.ulab.mms.ui.Notice
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Quiet
import bd.edu.ulab.mms.ui.Tag
import bd.edu.ulab.mms.ui.TextBox
import bd.edu.ulab.mms.ui.count
import bd.edu.ulab.mms.ui.number
import bd.edu.ulab.mms.ui.rememberAct
import bd.edu.ulab.mms.ui.rememberLoaded
import bd.edu.ulab.mms.ui.weight
import com.apollographql.apollo.api.Optional

/** What is typed but not saved, by student record ID: one box, or one per CO and the Non-CO one. */
private val typedSaver = mapSaver<SnapshotStateMap<String, List<String>>>(
    save = { m -> m.mapValues { ArrayList(it.value) } },
    restore = { m -> mutableStateMapOf<String, List<String>>().apply { m.forEach { (k, v) -> @Suppress("UNCHECKED_CAST") put(k, v as List<String>) } } },
)

@Composable
fun MarksPage(courseId: String, examId: String, back: () -> Unit) {
    val api = App.of(LocalContext.current).api
    val loaded = rememberLoaded("marks") { a -> listOfNotNull(a.query(ExamMarksQuery(courseId, examId)).course?.exam?.examMarksFields) }
    val typed = rememberSaveable(saver = typedSaver) { mutableStateMapOf() }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var said by rememberSaveable { mutableStateOf<String?>(null) }
    val act = rememberAct()
    val exam = loaded.data?.firstOrNull()

    BackHandler(enabled = typed.isNotEmpty()) { leaving = true }
    Page(
        exam?.name ?: "Marks",
        { if (typed.isNotEmpty()) leaving = true else back() },
        bottom = {
            if (exam != null && typed.isNotEmpty()) Surface(tonalElevation = 3.dp, modifier = Modifier.imePadding()) {
                val entries = typed.mapValues { MarkEntry.read(it.value, exam.cos, exam.outOf, exam.questions) }
                val wrong = entries.values.count { it is MarkEntry.Wrong }
                Button(
                    enabled = !act.busy && wrong == 0,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    onClick = {
                        act.run {
                            said = null
                            val sent = typed.toMap()
                            val marks = entries.mapNotNull { (id, e) ->
                                (e as? MarkEntry.Mark)?.let { MarkInput(studentRecordId = id, mark = Optional.present(it.total), coMarks = Optional.presentIfNotNull(it.cos), nonCoMark = Optional.presentIfNotNull(it.nonCo), questionMarks = Optional.presentIfNotNull(it.questions)) }
                            }
                            val r = api.change(SaveMarksMutation(courseId, examId, marks)).saveMarks
                            val refused = r.refused.associate { it.studentRecordId to it.reason }
                            // What was refused, or typed meanwhile, stays in its box.
                            sent.forEach { (id, v) -> if (id !in refused && typed[id] == v) typed.remove(id) }
                            loaded.set(listOf(r.exam.examMarksFields))
                            val names = r.exam.examMarksFields.marks.associate { it.student.studentFields.recordId to it.student.studentFields.name }
                            said = (listOf("Saved ${count(r.saved, "mark")}.") + refused.map { (id, why) -> "${names[id] ?: "A student"}: $why" }).joinToString("\n")
                        }
                    },
                ) { Text(if (act.busy) "Saving…" else if (wrong > 0) "${count(wrong, "entry", "entries")} to fix" else "Save ${count(typed.size, "mark")}") }
            }
        },
    ) { m ->
        LoadedPage(loaded, m) { found ->
            val e = found.firstOrNull()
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
                said?.let { item { Block { Text(it) } } }
                items(e.marks.size, { e.marks[it].student.studentFields.recordId }) { i -> StudentRow(e, e.marks[i], typed) { said = null } }
            }
        }
    }
    if (leaving) Ask("Leave without saving?", "${count(typed.size, "mark")} you typed ${if (typed.size == 1) "is" else "are"} not saved.", "Leave", onNo = { leaving = false }, onYes = { leaving = false; back() })
}

@Composable
private fun StudentRow(e: ExamMarksFields, m: ExamMarksFields.Mark, typed: SnapshotStateMap<String, List<String>>, onType: () -> Unit) = Block {
    val s = m.student.studentFields
    val saved = MarkEntry.boxes(e.cos, m.mark, m.coMarks, m.nonCoMark, e.questions, m.questionMarks)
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
        null -> if (split) m.mark?.let { Quiet("Total ${number(it)} of ${number(e.outOf)}") }
    }
}
