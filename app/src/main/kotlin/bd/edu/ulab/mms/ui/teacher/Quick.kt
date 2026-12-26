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
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.OutlinedButton
import com.apollographql.apollo.api.Optional

@Composable
fun QuickExamsPage(id: String, back: () -> Unit, open: (String) -> Unit) = Page("Quick exams", back, actions = { IconButton({ open("course/$id/write") }) { Icon(Icons.Outlined.Add, "Write a quick exam") } }) { m ->
    val loaded = rememberLoaded("quick") { it.query(QuickExamsQuery(id)) }
    LoadedPage(loaded, m) { d ->
        val list = d.course?.quickExams ?: return@LoadedPage Gone()
        CardList {
            if (list.isEmpty()) item { Empty(Icons.Outlined.Bolt, "No quick exams yet", "Students take them on their phone, and most of the marking is done for you."); Button({ open("course/$id/write") }, Modifier.fillMaxWidth()) { Text("Write a quick exam") } }
            items(list.size, { list[it].id }) { i ->
                val e = list[i]
                Block(onClick = { open("course/$id/quick/${e.id}") }) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Quiet("${count(e.questions, "question")} · ${count(e.minutes, "minute")}"); StatusTag(e.status, e.availability) }
                    Text(e.title, style = MaterialTheme.typography.titleMedium)
                    if (e.status != QuickExamStatus.DRAFT) Quiet("${e.submitted} handed in" + if (e.started > e.submitted) " · ${e.started - e.submitted} still writing" else "")
                    if (e.toMark > 0) Tag("${count(e.toMark, "answer")} to mark", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}

@Composable
private fun StatusTag(s: QuickExamStatus, availability: String) = Tag(when { s == QuickExamStatus.DRAFT -> "Draft"; s == QuickExamStatus.CLOSED -> "Closed"; availability == "open" -> "Open now"; availability == "upcoming" -> "Coming up"; else -> availability.replaceFirstChar(Char::uppercase) })

@Composable
fun QuickExamScreen(id: String, quickId: String, back: () -> Unit, open: (String) -> Unit) = Page("Quick exam", back) { m ->
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    val web = rememberWeb()
    var deleting by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var freeing by rememberSaveable { mutableIntStateOf(-1) }
    var asking by rememberSaveable { mutableStateOf<QuickExamAction?>(null) }
    val loaded = rememberLoaded("quickExam") { it.query(QuickExamPageQuery(id, quickId)) }
    LoadedPage(loaded, m) { d ->
        val e = d.course?.quickExam ?: return@LoadedPage Gone()
        Called("course/$id/quick/$quickId", e.title)
        CardList {
            if (act.error != null) item { Wrong(act) }
            item {
                Block {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Quiet("${count(e.questions, "question")} · ${count(e.minutes, "minute")} · out of ${number(e.outOf)}"); StatusTag(e.status, e.availability) }
                    Text(e.title, style = MaterialTheme.typography.titleLarge)
                    e.opensAt?.let { Quiet("Opens ${moment(it)}") }
                    e.closesAt?.let { Quiet("Closes ${moment(it)}") }
                    Quiet(e.marksColumn?.let { if (it.startsWith("No marks")) "Practice: marks go nowhere" else "Marks go into $it" } ?: "No marks column chosen yet")
                    when (e.status) {
                        QuickExamStatus.DRAFT -> {
                            e.setup.problems.forEach { Text(it, color = MaterialTheme.colorScheme.warn, style = MaterialTheme.typography.bodyMedium) }
                            Button({ asking = QuickExamAction.PUBLISH }, Modifier.fillMaxWidth(), !act.busy && e.setup.problems.isEmpty()) { Text("Publish to students") }
                        }
                        QuickExamStatus.CLOSED -> OutlinedButton({ asking = QuickExamAction.REOPEN }, Modifier.fillMaxWidth(), !act.busy) { Text("Open again") }
                        else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton({ asking = QuickExamAction.REMIND }, Modifier.weight(1f), !act.busy) { Text("Remind") }
                            OutlinedButton({ asking = QuickExamAction.CLOSE }, Modifier.weight(1f), !act.busy) { Text("Close now") }
                        }
                    }
                }
            }
            item {
                val change = Item(Icons.Outlined.Edit, if (e.started > 0) "Change the settings" else "Change the exam", if (e.started > 0) "Times, marks, who takes it" else "Questions, times, marks, who takes it") { open("course/$id/write/$quickId") }
                if (e.started == 0) Items(change, Item(Icons.Outlined.Delete, "Delete it", "Nobody has started it") { deleting = true }) else Items(change)
            }
            item { Figures(Triple("${e.submitted}", "Handed in", MaterialTheme.colorScheme.good), Triple("${e.started - e.submitted}", "Writing", MaterialTheme.colorScheme.warn), Triple("${e.toMark}", "To mark", MaterialTheme.colorScheme.primary)) }
            if (e.toMark > 0) item { Link("Accept the suggested marks") { asking = QuickExamAction.ACCEPT_AUTO_MARKS } }
            if (e.toMark > 0 && e.setup.paper.sets.any { s -> s.questions.any { it.type == QuestionKind.PRACTICAL } }) item { Items(Item(Icons.Outlined.PlayCircle, "Check the practical answers", "The website runs every student's code on hidden data", web = true) { web("/course/$id?view=quickExam") }) }
            item { Choice(listOf(0 to "Students", 1 to "Questions"), tab) { tab = it } }
            if (tab == 0) {
                // Who needs marking first, then who handed in.
                val papers = e.papers.sortedWith(compareBy({ it.toMark == 0 }, { it.score == null }))
                items(papers.size, { papers[it].student.studentFields.recordId }) { i ->
                    val p = papers[i]
                    val s = p.student.studentFields
                    val there = p.state != "not started"
                    Block(onClick = if (there) ({ open("course/$id/quick/$quickId/${s.recordId}") }) else null) {
                        Line(s.name, p.score?.let { "${number(it)} / ${number(p.outOf)}" } ?: p.state.replaceFirstChar(Char::uppercase), detail = s.studentId + if (p.warnings > 0) " · left the page ${count(p.warnings, "time")}" else "")
                        if (p.toMark > 0) Tag("${count(p.toMark, "answer")} to mark")
                    }
                }
            } else items(e.questionResults.size, { "${e.questionResults[it].set}-${e.questionResults[it].number}" }) { i ->
                val q = e.questionResults[i]
                Block {
                    Quiet("Question ${q.number}")
                    RichText(q.shown.rich)
                    if (q.free) Tag("Everyone gets its marks")
                    if (q.written) Quiet("${q.answered} answered · ${q.toMark} to mark")
                    else { Quiet("${q.right} of ${q.answered} right"); if (q.answered > 0) Bar(q.right / q.answered.toFloat(), if (q.right * 2 >= q.answered) MaterialTheme.colorScheme.good else MaterialTheme.colorScheme.warn) }
                    if (e.status != QuickExamStatus.DRAFT) Link(if (q.free) "Mark it as usual again" else "Something wrong with it?") { freeing = i }
                }
            }
        }
        e.questionResults.getOrNull(freeing)?.let { q ->
            val free = { on: Boolean -> freeing = -1; act.run { api.change(FreeQuickQuestionMutation(id, quickId, q.setIndex, q.number, on)); loaded.refresh(pulled = true); say("Done") } }
            if (q.free) Ask("Mark question ${q.number} as usual?", "Everyone gets the marks for their own answer again.", "As usual", { free(false) }, { freeing = -1 })
            else Ask("Give everyone question ${q.number}'s marks?", "For a question that was wrong or unclear. Whatever they answered, they get its full marks. You can take this back.", "Give the marks", { free(true) }, { freeing = -1 })
        }
        if (deleting) Ask("Delete ${e.title}?", "Its questions are gone for good.", "Delete", { deleting = false; act.run { api.change(DeleteQuickExamMutation(id, quickId)); back(); say("Deleted") } }, { deleting = false })
        asking?.let { a ->
            val (title, text, yes) = when (a) {
                QuickExamAction.PUBLISH -> Triple("Publish it?", "Students are told about it, and can start when it opens.", "Publish")
                QuickExamAction.CLOSE -> Triple("Close it now?", "Nobody can start or go on. You can open it again.", "Close")
                QuickExamAction.REOPEN -> Triple("Open it again?", "Students who haven't handed in can take it.", "Open")
                QuickExamAction.REMIND -> Triple("Remind students?", "Everyone who hasn't handed it in gets a reminder.", "Remind")
                else -> Triple("Accept the suggested marks?", "Written answers with a suggested mark get it. You can still change any of them.", "Accept")
            }
            Ask(title, text, yes, { asking = null; act.run { api.change(QuickExamDoMutation(id, quickId, a)); loaded.refresh(); say("Done") } }, { asking = null })
        }
    }
}

private class PaperNow(val paper: Paper, val state: String)

@Composable
fun PaperPage(id: String, quickId: String, recordId: String, back: () -> Unit) {
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    val loaded = rememberLoaded("paper") { a -> listOfNotNull(a.query(QuickPaperPageQuery(id, quickId, recordId)).course?.quickExam?.let { e -> e.paper?.paper?.let { p -> PaperNow(p, e.papers.find { it.student.recordId == recordId }?.state.orEmpty()) } }) }
    var menu by remember { mutableStateOf(false) }
    var doing by rememberSaveable { mutableStateOf<QuickPaperAction?>(null) }
    val state = loaded.data?.firstOrNull()?.state
    var marking by rememberSaveable { mutableStateOf<Int?>(null) }
    val name = loaded.data?.firstOrNull()?.paper?.student?.studentFields?.name
    fun go(a: QuickPaperAction, reason: String? = null) = act.run {
        api.change(QuickPaperDoMutation(id, quickId, recordId, a, Optional.presentIfNotNull(reason)))
        doing = null
        say(when (a) { QuickPaperAction.RETAKE -> "They can start again"; QuickPaperAction.HAND_IN -> "Handed in"; QuickPaperAction.CANCEL -> "Cancelled"; else -> "Their paper counts again" })
        if (a == QuickPaperAction.RETAKE) back() else loaded.refresh(pulled = true)
    }
    Page(name ?: "Paper", back, actions = {
        if (state != null) {
            IconButton({ menu = true }, enabled = !act.busy) { Icon(Icons.Outlined.MoreVert, "More") }
            DropdownMenu(menu, { menu = false }) {
                val choose = { a: QuickPaperAction -> menu = false; doing = a }
                if (state == "in progress" || state == "time up") DropdownMenuItem({ Text("Hand it in for them") }, { choose(QuickPaperAction.HAND_IN) })
                if (state == "cancelled") DropdownMenuItem({ Text("Count this paper again") }, { choose(QuickPaperAction.RESTORE) })
                else DropdownMenuItem({ Text("Cancel this paper") }, { choose(QuickPaperAction.CANCEL) })
                DropdownMenuItem({ Text("Let them take it again") }, { choose(QuickPaperAction.RETAKE) })
            }
        }
    }) { m ->
        LoadedPage(loaded, m) { found ->
            val p = found.firstOrNull()?.paper ?: return@LoadedPage Gone()
            CardList {
                if (act.error != null && marking == null && doing != QuickPaperAction.CANCEL) item { Wrong(act) }
                if (state == "cancelled") item { Notice("This paper is cancelled and counts as 0.") }
                item { Block { Line("Score", "${number(p.score)} / ${number(p.outOf)}", detail = if (!p.submitted) "Not handed in yet" else if (p.toMark > 0) "${count(p.toMark, "answer")} to mark" else null) } }
                items(p.answers.size, { p.answers[it].position }) { i ->
                    val a = p.answers[i]
                    val written = a.type != "mcq"
                    Block {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Quiet("Question ${i + 1}")
                            if (a.pending) Tag("To mark") else Text("${number(a.points ?: 0.0)} / ${number(a.outOf)}", fontWeight = FontWeight.SemiBold, color = if ((a.points ?: 0.0) >= a.outOf) MaterialTheme.colorScheme.good else MaterialTheme.colorScheme.onSurface)
                        }
                        RichText(a.shownQuestion.rich, style = LocalTextStyle.current.copy(fontWeight = FontWeight.Medium))
                        GivenAnswer(a)
                        a.pictures.forEach { ExamPicture(it) }
                        a.shownKey?.rich?.takeIf { it.text != a.shownAnswer?.rich?.text }?.let { key ->
                            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) { Text(if (written) "What you look for" else "Right answer", style = MaterialTheme.typography.labelMedium); RichText(key, style = MaterialTheme.typography.bodyMedium.inCode(a)) }
                        }
                        a.feedback?.let { Quiet("Your feedback: $it") }
                        if (written && p.submitted) Link(if (a.pending) "Mark this answer" else "Change the mark") { marking = a.position }
                    }
                }
            }
            when (doing) {
                null -> {}
                QuickPaperAction.CANCEL -> CancelSheet(name.orEmpty(), act, { doing = null }) { go(QuickPaperAction.CANCEL, it) }
                QuickPaperAction.RETAKE -> Ask("Let $name take it again?", "This paper and its marks are thrown away for good. They start with a new one.", "Throw it away", { doing = null; go(QuickPaperAction.RETAKE) }, { doing = null })
                QuickPaperAction.HAND_IN -> Ask("Hand it in for $name?", "They can't write any more. What they have answered is marked.", "Hand it in", { doing = null; go(QuickPaperAction.HAND_IN) }, { doing = null })
                else -> Ask("Count this paper again?", "$name gets the marks of their answers back.", "Count it", { doing = null; go(QuickPaperAction.RESTORE) }, { doing = null })
            }
            p.answers.find { it.position == marking }?.let { a ->
                Sheet("Mark this answer", { marking = null }) {
                    var mark by remember { mutableStateOf(a.points?.takeIf { !a.pending }?.let(::number).orEmpty()) }
                    var note by remember { mutableStateOf(a.feedback.orEmpty()) }
                    val n = typed(mark)?.takeIf { it in 0.0..a.outOf }
                    Wrong(act)
                    GivenAnswer(a)
                    a.pictures.forEach { ExamPicture(it) }
                    Field("Mark out of ${number(a.outOf)}", mark, decimal = true, wrong = mark.isNotEmpty() && n == null) { mark = it }
                    Field("Feedback (optional)", note, lines = 3) { note = it }
                    Button({ act.run { loaded.set(listOf(PaperNow(api.change(MarkQuickAnswerMutation(id, quickId, recordId, a.position, Optional.present(n), Optional.present(note.trim()))).markQuickAnswer.paper, state.orEmpty()))); marking = null; say("Saved") } }, Modifier.fillMaxWidth(), n != null && !act.busy) { Text("Save") }
                }
            }
        }
    }
}

@Composable
private fun CancelSheet(name: String, act: Act, close: () -> Unit, cancel: (String) -> Unit) = Sheet("Cancel $name's paper?", close) {
    var why by rememberSaveable { mutableStateOf("") }
    Wrong(act)
    Quiet("It counts as 0. Their answers are kept, and you can take this back.")
    Field("Reason (optional, the student sees it)", why, lines = 2) { why = it }
    Button({ cancel(why.trim()) }, Modifier.fillMaxWidth(), !act.busy) { Text("Cancel the paper") }
}

@Composable
private fun GivenAnswer(a: Paper.Answer) {
    val answer = a.shownAnswer?.rich
    when {
        answer != null -> RichText(answer, style = LocalTextStyle.current.inCode(a))
        a.pictures.isEmpty() -> Text("No answer", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun androidx.compose.ui.text.TextStyle.inCode(a: Paper.Answer) = if (a.type == "code" || a.type == "practical") copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace) else this
