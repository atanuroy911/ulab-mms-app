package bd.edu.ulab.mms.ui.teacher

import bd.edu.ulab.mms.ui.Raw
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
import androidx.activity.compose.BackHandler
import androidx.core.net.toUri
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
fun CapstoneGroupsPage(open: (String) -> Unit) = Page("Capstone", null) { m ->
    val ways = listOf(Item(Icons.Outlined.Checklist, "Quick grade", "Mark a presentation, report or poster, group by group") { open("quickgrade") }, Item(Icons.Outlined.BarChart, "Overview", "Who has written, and what is marked") { open("overview") })
    val groups = rememberLoaded("capstone") { it.query(CapstoneGroupsQuery()).capstoneGroups }
    LoadedPage(groups, m) { all ->
        CardList {
            item { Items(*ways.toTypedArray()) }
            if (all.isEmpty()) item { Empty(Icons.Outlined.Groups, "No capstone groups", "Groups you supervise or evaluate show up here.") }
            listOf(CapstoneRole.SUPERVISOR to "You supervise", CapstoneRole.EVALUATOR to "You evaluate").forEach { (role, title) ->
                val mine = all.filter { it.role == role }.sortedByDescending { it.running }
                if (mine.isEmpty()) return@forEach
                item { Heading(title) }
                items(mine.size, { "$role${mine[it].id}" }) { i ->
                    val g = mine[i]
                    Block(onClick = { open("group/${g.id}") }) {
                        Quiet("${g.session} · Track ${g.track} · Group ${g.number}")
                        Text(g.title.ifBlank { "Untitled project" }, style = MaterialTheme.typography.titleMedium)
                        Quiet(g.members.joinToString(", ") { it.name })
                        val left = g.marksDue.sumOf { it.of - it.done }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!g.running) Tag("Finished")
                            else {
                                if (g.toReview > 0) Tag("${count(g.toReview, "journal")} to review", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
                                Tag(if (left > 0) "${count(left, "mark")} left" else "All marked")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun rememberGroup(id: String) = rememberLoaded("group") { a -> listOfNotNull(a.query(CapstoneGroupPageQuery(id)).capstoneGroup?.groupFields) }

/** A group: its marks and, for its supervisor, the journal. */
@Composable
fun GroupPage(id: String, back: () -> Unit, open: (String) -> Unit) {
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    val loaded = rememberGroup(id)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var all by rememberSaveable { mutableStateOf(false) }
    var remind by rememberSaveable { mutableStateOf(false) }
    Page(loaded.data?.firstOrNull()?.let { "Track ${it.track} · Group ${it.number}" } ?: "Group", back) { m ->
        LoadedPage(loaded, m) { found ->
            val g = found.firstOrNull() ?: return@LoadedPage Gone()
            val lead = g.role == CapstoneRole.SUPERVISOR
            val waiting = g.journal.flatMap { it.weeks }.filter { it.state == ReviewState.TO_REVIEW }.mapNotNull { it.entryId }
            CardList {
                item { Text(g.title.ifBlank { "Untitled project" }, style = MaterialTheme.typography.headlineSmall); Quiet(listOfNotNull(g.session, if (lead) "You supervise" else g.supervisor?.let { "Supervisor: $it" }).joinToString(" · ")) }
                if (act.error != null) item { Wrong(act) }
                if (lead) item { Choice(listOf(0 to "Marks", 1 to if (waiting.isEmpty()) "Journal" else "Journal (${waiting.size})"), tab) { tab = it } }
                if (tab == 0) {
                    g.marking.forEach { p ->
                        item { Heading("${p.name} · out of ${number(p.outOf)}") }
                        item {
                            Items(*g.members.map { s ->
                                val x = p.marks.find { it.memberId == s.id }
                                Item(if (x?.score == null) Icons.Outlined.RadioButtonUnchecked else Icons.Outlined.CheckCircle, s.name, x?.score?.let { "${number(it)} of ${number(p.outOf)}" } ?: "Not marked yet") { if (g.running) open("group/$id/mark/${p.part}/${s.id}") else say("This session is finished, so its marks are read only") }
                            }.toTypedArray())
                        }
                    }
                    item { Heading("Where they stand") }
                    item { Block { g.members.forEach { Line(it.name, listOfNotNull(it.score?.let(::number), it.letter).joinToString(" · ").ifEmpty { "-" }, detail = it.studentId) }; Quiet("Other graders' marks count here once yours are in.") } }
                } else {
                    if (g.running) item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (waiting.size > 1) Button({ all = true }, Modifier.fillMaxWidth(), !act.busy) { Text("Review all ${waiting.size} at once") }
                            OutlinedButton({ remind = true }, Modifier.fillMaxWidth(), !act.busy) { Text("Remind them to write") }
                        }
                    }
                    g.journal.forEach { j ->
                        item { Heading(j.name) }
                        val weeks = j.weeks.filter { it.state != ReviewState.UPCOMING }
                        item {
                            if (weeks.isEmpty()) Quiet("No weeks yet.")
                            else Items(*weeks.map { w ->
                                Item(weekIcon(w), "Week ${w.week}", weekText(w)) { open("group/$id/journal/${j.memberId}/${w.week}") }
                            }.toTypedArray())
                        }
                    }
                }
            }
            if (all) ReviewSheet("Review ${count(waiting.size, "entry", "entries")}", act, { all = false }) { ok, text -> act.run { loaded.set(listOf(api.change(ReviewJournalMutation(id, waiting, ok, text)).reviewJournal.groupFields)); all = false; say("Reviewed") } }
            if (remind) Ask("Remind the group?", "Each member gets an email with the weeks they still have to write.", "Send", { remind = false; act.run { say("Sent ${count(api.change(RemindJournalMutation(id)).remindJournal, "email")}") } }, { remind = false })
        }
    }
}

private fun weekIcon(w: GroupFields.Week) = when (w.state) { ReviewState.TO_REVIEW -> Icons.Outlined.RateReview; ReviewState.REVIEWED -> if (w.satisfied == false) Icons.Outlined.ThumbDown else Icons.Outlined.CheckCircle; ReviewState.CLOSED_AS_MISSED -> Icons.Outlined.EventBusy; else -> Icons.Outlined.HourglassEmpty }

private fun weekText(w: GroupFields.Week) = when (w.state) {
    ReviewState.TO_REVIEW -> "Read and review" + if (w.daysLate > 0) " · ${count(w.daysLate, "day")} late" else ""
    ReviewState.REVIEWED -> if (w.satisfied == false) "Not satisfied" else "Satisfied"
    ReviewState.CLOSED_AS_MISSED -> "Closed as missed"
    else -> "Not written" + w.due?.let { " · due ${day(it)}" }.orEmpty()
}

@Composable
private fun ReviewSheet(title: String, act: Act, close: () -> Unit, send: (Boolean, String) -> Unit) = Sheet(title, close) {
    var text by rememberSaveable { mutableStateOf("") }
    Wrong(act)
    Field("Feedback (optional)", text, lines = 3) { text = it }
    Quiet("Students get it in one email, and it can't be changed here afterwards.")
    Button({ send(true, text.trim()) }, Modifier.fillMaxWidth(), !act.busy) { Text("Satisfied") }
    OutlinedButton({ send(false, text.trim()) }, Modifier.fillMaxWidth(), !act.busy) { Text("Not satisfied") }
}

@Composable
fun ReviewPage(id: String, memberId: String, week: Int, back: () -> Unit) {
    val context = LocalContext.current
    val api = App.of(context).api
    val say = LocalSay.current
    val act = rememberAct()
    val loaded = rememberGroup(id)
    var reviewing by rememberSaveable { mutableStateOf(false) }
    var closing by rememberSaveable { mutableStateOf(false) }
    val g = loaded.data?.firstOrNull()
    val who = g?.journal?.find { it.memberId == memberId }
    val w = who?.weeks?.find { it.week == week }
    Page("Week $week", back, bottom = { if (g?.running == true && w?.state == ReviewState.TO_REVIEW) SaveBar("Review", act.busy) { reviewing = true } }) { m ->
        LoadedPage(loaded, m) {
            if (who == null || w == null) return@LoadedPage Gone()
            CardList {
                item { Text(who.name, style = MaterialTheme.typography.titleLarge); Quiet(listOfNotNull(who.studentId, w.submittedAt?.let { "sent ${moment(it)}" }, if (w.daysLate > 0) "${count(w.daysLate, "day")} late" else null).joinToString(" · ")) }
                if (act.error != null) item { Wrong(act) }
                if (w.state == ReviewState.REVIEWED || w.state == ReviewState.CLOSED_AS_MISSED) item { Block(color = MaterialTheme.colorScheme.primaryContainer) { Text(weekText(w), fontWeight = FontWeight.SemiBold); w.feedback?.let { Raw(it) } } }
                val a = w.answers
                if (a == null) item { Empty(Icons.Outlined.HourglassEmpty, "Not written", w.due?.let { "It was due ${day(it)}." }) }
                listOf("What they worked on" to a?.worked, "What they finished" to a?.finished, "Problems" to a?.problems, "Next" to a?.next).filter { !it.second.isNullOrBlank() }.forEach { (t, x) -> item { Block { Text(t, fontWeight = FontWeight.SemiBold); Raw(x.orEmpty()) } } }
                w.link?.takeIf { it.startsWith("http") }?.let { l -> item { Items(Item(Icons.Outlined.Link, "See their work", l, web = true) { openInBrowser(context, l.toUri()) }) } }
                if (g?.running == true && w.state == ReviewState.NOT_WRITTEN) item { OutlinedButton({ closing = true }, Modifier.fillMaxWidth(), !act.busy) { Text("Close as missed") } }
            }
        }
    }
    if (reviewing && w?.entryId != null) ReviewSheet("Week $week, ${who.name}", act, { reviewing = false }) { ok, text -> act.run { loaded.set(listOf(api.change(ReviewJournalMutation(id, listOf(w.entryId), ok, text)).reviewJournal.groupFields)); reviewing = false; say("Reviewed"); back() } }
    if (closing) Ask("Close week $week as missed?", "It counts as not done for ${who?.name}, and they can no longer write it.", "Close it", { closing = false; act.run { loaded.set(listOf(api.change(CloseMissedWeekMutation(id, memberId, week, "")).closeMissedWeek.groupFields)); say("Closed") } }, { closing = false })
}

@Composable
fun CapstoneMarkPage(id: String, part: String, memberId: String, back: () -> Unit) {
    val loaded = rememberGroup(id)
    val g = loaded.data?.firstOrNull()
    val p = g?.marking?.find { it.part == part }
    val who = g?.members?.find { it.id == memberId }
    if (p == null || who == null) Page("Mark", back) { m -> LoadedPage(loaded, m) { Gone() } } else MarkForm(id, p, who, back)
}

@Composable
private fun MarkForm(id: String, p: GroupFields.Marking, who: GroupFields.Member, back: () -> Unit) {
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    val was = remember { p.marks.find { it.memberId == who.id } }
    val rubric = p.rubric
    var byRubric by rememberSaveable { mutableStateOf(rubric != null && (was?.score == null || was.levels != null)) }
    var levels by remember { mutableStateOf<List<Int?>>(was?.levels ?: List(rubric?.size ?: 0) { null }) }
    var mark by rememberSaveable { mutableStateOf(was?.score?.let(::number).orEmpty()) }
    var comment by rememberSaveable { mutableStateOf(was?.comment.orEmpty()) }
    var touched by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    val score = if (byRubric) levels.takeIf { l -> l.all { it != null } }?.sumOf { it!! }?.toDouble() else typed(mark)?.takeIf { it in 0.0..p.outOf }
    BackHandler(touched) { leaving = true }
    Page(p.name, { if (touched) leaving = true else back() }, bottom = {
        SaveBar(score?.let { "Save ${number(it)} of ${number(p.outOf)}" } ?: if (byRubric) "Mark every line first" else "Fill in the mark", act.busy, score != null) {
            act.run {
                val r = api.change(SaveCapstoneMarksMutation(id, p.part, listOf(CapstoneMarkInput(who.id, score!!, if (byRubric) Optional.present(levels.filterNotNull()) else Optional.absent(), Optional.present(comment.trim()))))).saveCapstoneMarks
                if (r.refused.isNotEmpty()) throw ApiException(r.refused.first())
                say("Saved for ${firstName(who.name)}"); back()
            }
        }
    }) { m ->
        CardList(m) {
            item { Text(who.name, style = MaterialTheme.typography.titleLarge); Quiet("${who.studentId} · out of ${number(p.outOf)}") }
            if (act.error != null) item { Wrong(act) }
            if (rubric != null) item { Choice(listOf(true to "By rubric", false to "Just the mark"), byRubric) { byRubric = it } }
            if (byRubric && rubric != null) item { RubricForm(rubric.map { it.name }, rubric.map { k -> k.levels.map { it.value to it.text } }, levels) { levels = it; touched = true } }
            else item { Field("Mark", mark, decimal = true, wrong = mark.isNotEmpty() && score == null) { mark = it; touched = true } }
            item { Field("Comment (optional)", comment, lines = 2) { comment = it; touched = true } }
        }
    }
    if (leaving) Ask("Leave without saving?", "This mark is not saved yet.", "Leave", { leaving = false; back() }, { leaving = false })
}
