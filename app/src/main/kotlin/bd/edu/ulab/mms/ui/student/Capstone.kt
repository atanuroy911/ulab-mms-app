package bd.edu.ulab.mms.ui.student

import bd.edu.ulab.mms.ui.Raw
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.MaterialTheme
import bd.edu.ulab.mms.ui.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.net.toUri
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.openInBrowser
import bd.edu.ulab.mms.graphql.MyCapstoneQuery
import bd.edu.ulab.mms.graphql.RenameCapstoneMutation
import bd.edu.ulab.mms.graphql.SaveJournalMutation
import bd.edu.ulab.mms.graphql.fragment.MyCapstoneFields
import bd.edu.ulab.mms.graphql.type.GradeKind
import bd.edu.ulab.mms.graphql.type.JournalAnswersInput
import bd.edu.ulab.mms.graphql.type.JournalState
import bd.edu.ulab.mms.graphql.type.PeerReviewState
import bd.edu.ulab.mms.ui.Ask
import bd.edu.ulab.mms.ui.Block
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.CardList
import bd.edu.ulab.mms.ui.Empty
import bd.edu.ulab.mms.ui.Heading
import bd.edu.ulab.mms.ui.Line
import bd.edu.ulab.mms.ui.Link
import bd.edu.ulab.mms.ui.LoadedPage
import bd.edu.ulab.mms.ui.LocalSay
import bd.edu.ulab.mms.ui.Notice
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Quiet
import bd.edu.ulab.mms.ui.Tag
import bd.edu.ulab.mms.ui.TextBox
import bd.edu.ulab.mms.ui.count
import bd.edu.ulab.mms.ui.day
import bd.edu.ulab.mms.ui.moment
import bd.edu.ulab.mms.ui.number
import bd.edu.ulab.mms.ui.rememberAct
import bd.edu.ulab.mms.ui.rememberLoaded
import com.apollographql.apollo.api.Optional

@Composable
private fun rememberCapstone(groupId: String) =
    rememberLoaded("capstone-$groupId") { api -> listOfNotNull(api.query(MyCapstoneQuery()).myCapstone.map { it.myCapstoneFields }.find { it.groupId == groupId }) }

@Composable
fun CapstonePage(groupId: String, back: () -> Unit, openPeer: () -> Unit, openWeek: (Int) -> Unit) = Page("Capstone", back) { m ->
    val loaded = rememberCapstone(groupId)
    LoadedPage(loaded, m) { found -> Group(found.firstOrNull(), { loaded.refresh() }, openPeer, openWeek) }
}

/** One group: its page at once. More, or none: a list. */
@Composable
fun CapstoneTab(openGroup: (String) -> Unit, openPeer: (String) -> Unit, openWeek: (String, Int) -> Unit) = Page("Capstone", null) { m ->
    val loaded = rememberLoaded("capstones") { api -> api.query(MyCapstoneQuery()).myCapstone.map { it.myCapstoneFields } }
    LoadedPage(loaded, m) { all ->
        val only = all.singleOrNull()
        if (only != null) Group(only, { loaded.refresh() }, { openPeer(only.groupId) }) { openWeek(only.groupId, it) }
        else CardList {
            if (all.isEmpty()) item { Empty(Icons.Outlined.School, "You are in no capstone group", "Your group, its marks and the weekly journal show up here.") }
            items(all.size, { all[it].groupId }) { i ->
                val g = all[i]
                Block(onClick = { openGroup(g.groupId) }) {
                    Quiet("${g.session} · Track ${g.track} · Group ${g.groupNumber}")
                    Text(g.title.ifBlank { "Untitled project" }, style = MaterialTheme.typography.titleMedium)
                    Tag(if (g.running) "Active" else "Finished")
                }
            }
        }
    }
}

@Composable
private fun Group(g: MyCapstoneFields?, refresh: () -> Unit, openPeer: () -> Unit, openWeek: (Int) -> Unit) = CardList {
    if (g == null) {
        item { Quiet("You are not in this group any more.") }
        return@CardList
    }
    item {
        Quiet("${g.session} · Track ${g.track} · Group ${g.groupNumber}")
        Text(g.title.ifBlank { "Untitled project" }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        if (g.running) Rename(g, refresh)
    }
    if (g.peerReview == PeerReviewState.OPEN) item {
        Block(color = MaterialTheme.colorScheme.primaryContainer) {
            Text("Peer review is waiting", style = MaterialTheme.typography.titleMedium)
            Text("Say how your group works together. Your answers stay private.")
            Button(openPeer, Modifier.fillMaxWidth()) { Text("Start the peer review") }
        }
    }
    // What to write now comes before everything that is only to look at.
    g.journal.find { it.state == JournalState.OPEN || it.state == JournalState.LATE }?.let { w -> item { WeekCard(w, openWeek) } }
    g.result?.let { r ->
        item {
            Block {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Tag(if (r.kind == GradeKind.FINAL) "Final grade" else "Estimate so far")
                    r.letter?.let { Text(it, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
                }
                Text("${number(r.score)} of ${number(r.outOf)}", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    item {
        Block {
            g.supervisor?.let { Line("Supervisor", it) }
            g.members.forEach { Line(it.name, it.studentId) }
        }
    }
    item { Heading("Weekly journal") }
    if (g.journal.isEmpty()) item { Quiet("No journal weeks are set up yet.") }
    items(g.journal.size, { g.journal[it].week }) { i -> WeekCard(g.journal[i], openWeek) }
}

@Composable
private fun Rename(g: MyCapstoneFields, refresh: () -> Unit) {
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    var naming by rememberSaveable { mutableStateOf(false) }
    Link("Change the title") { naming = true }
    if (naming) TitleSheet("Project title", g.title, act, { naming = false }) { t -> act.run { api.change(RenameCapstoneMutation(g.groupId, t)); refresh(); naming = false; say("Saved") } }
}

@Composable
private fun WeekCard(w: MyCapstoneFields.Journal, open: (Int) -> Unit) {
    val now = w.state == JournalState.OPEN || w.state == JournalState.LATE
    Block(onClick = if (w.canWrite || w.answers != null) ({ open(w.week) }) else null, color = if (now) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
        Line(
            "Week ${w.week}",
            when (w.state) {
                JournalState.UPCOMING -> "Not open yet"
                JournalState.OPEN -> "Write now"
                JournalState.LATE -> "Late - write now"
                JournalState.MISSED -> "Missed"
                JournalState.SUBMITTED -> "Submitted"
                JournalState.REVIEWED -> if (w.satisfied == false) "Needs work" else "Reviewed"
                else -> ""
            },
            detail = w.submittedAt?.let { "Sent ${moment(it)}${if (w.daysLate > 0) ", ${count(w.daysLate, "day")} late" else ""}" } ?: w.due?.let { "Due ${day(it)}" },
            rightColor = if (w.state == JournalState.MISSED || w.state == JournalState.LATE) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified,
        )
        w.comment?.takeIf { it.isNotBlank() }?.let { Text("Supervisor: $it", style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
fun JournalPage(groupId: String, week: Int, back: () -> Unit) {
    val loaded = rememberCapstone(groupId)
    LoadedJournal(loaded.data?.firstOrNull()?.journal?.find { it.week == week }, week, groupId, back) { content -> Page("Week $week", back) { m -> LoadedPage(loaded, m) { content() } } }
}

/** Reads a week that is closed, writes one that isn't. What was typed survives turning the phone, and leaving asks first. */
@Composable
private fun LoadedJournal(w: MyCapstoneFields.Journal?, week: Int, groupId: String, back: () -> Unit, frame: @Composable (@Composable () -> Unit) -> Unit) {
    val context = LocalContext.current
    val api = App.of(context).api
    if (w == null) return frame { Quiet("This week was not found.") }
    if (!w.canWrite) return frame {
        CardList {
            listOf("What I worked on" to w.answers?.worked, "What I finished" to w.answers?.finished, "Problems" to w.answers?.problems, "Next week" to w.answers?.next)
                .filter { !it.second.isNullOrBlank() }
                .forEach { (title, text) -> item { Block { Text(title, fontWeight = FontWeight.SemiBold); Raw(text.orEmpty()) } } }
            w.link?.takeIf { it.startsWith("http") }?.let { link -> item { Block(onClick = { openInBrowser(context, link.toUri()) }) { Text("Shown work", fontWeight = FontWeight.SemiBold); Quiet(link) } } }
            w.comment?.takeIf { it.isNotBlank() }?.let { item { Block { Text("Supervisor's comment", fontWeight = FontWeight.SemiBold); Text(it) } } }
        }
    }
    val was = w.answers
    var worked by rememberSaveable(week) { mutableStateOf(was?.worked.orEmpty()) }
    var finished by rememberSaveable(week) { mutableStateOf(was?.finished.orEmpty()) }
    var problems by rememberSaveable(week) { mutableStateOf(was?.problems.orEmpty()) }
    var next by rememberSaveable(week) { mutableStateOf(was?.next.orEmpty()) }
    var link by rememberSaveable(week) { mutableStateOf(w.link.orEmpty()) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    val act = rememberAct()
    val dirty = worked != was?.worked.orEmpty() || finished != was?.finished.orEmpty() || problems != was?.problems.orEmpty() || next != was?.next.orEmpty() || link != w.link.orEmpty()
    androidx.activity.compose.BackHandler(enabled = dirty) { leaving = true }
    Page("Week $week", { if (dirty) leaving = true else back() }) { m ->
        CardList(m) {
            w.due?.let { item { Quiet("Due ${day(it)}") } }
            item { Answer("What did you work on?", worked) { worked = it } }
            item { Answer("What did you finish? (optional)", finished) { finished = it } }
            item { Answer("Any problems? (optional)", problems) { problems = it } }
            item { Answer("What is next? (optional)", next) { next = it } }
            item {
                TextBox(link, { link = it }, "Link to your work", hint = "A document, repository, video or folder your supervisor can open", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            }
            act.error?.let { item { Notice(it.message.orEmpty()) } }
            item {
                Button(
                    enabled = !act.busy && worked.isNotBlank() && link.isNotBlank(),
                    onClick = {
                        act.run {
                            api.change(SaveJournalMutation(groupId, week, JournalAnswersInput(worked, Optional.present(finished), Optional.present(problems), Optional.present(next)), link.trim()))
                            back()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (act.busy) "Sending…" else if (was == null) "Submit" else "Save changes") }
            }
        }
    }
    if (leaving) Ask("Leave without saving?", "What you wrote for week $week is not sent yet.", "Leave", onYes = { leaving = false; back() }, onNo = { leaving = false })
}

@Composable
private fun Answer(label: String, value: String, onChange: (String) -> Unit) =
    TextBox(value, onChange, label, lines = 3, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
