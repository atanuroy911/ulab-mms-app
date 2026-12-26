package bd.edu.ulab.mms.ui.teacher

import bd.edu.ulab.mms.data.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import bd.edu.ulab.mms.ui.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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

/** Presentations, reports and posters, group after group: also of groups that are not this teacher's yet. */
@Composable
fun QuickGradePage(back: () -> Unit, open: (String) -> Unit) = Page("Quick grade", back) { m ->
    val loaded = rememberLoaded("quickgrade") { it.query(QuickGradeQuery()).quickGrade }
    var session by rememberSaveable { mutableStateOf("") }
    var part by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }
    LoadedPage(loaded, m) { all ->
        val s = all.find { it.id == session } ?: all.firstOrNull()
        CardList {
            if (s == null) { item { Empty(Icons.Outlined.Checklist, "Nothing to mark here", "Sessions where you may mark any group's presentation, report or poster show up here.") }; return@CardList }
            val parts = s.groups.flatMap { it.parts }.distinctBy { it.part }
            val now = parts.find { it.part == part } ?: parts.firstOrNull()
            val q = search.trim()
            val list = s.groups.filter { g -> q.isEmpty() || g.title.contains(q, true) || "${g.track}-${g.number}".contains(q, true) || g.supervisor.orEmpty().contains(q, true) || g.members.any { it.contains(q, true) } }
                .mapNotNull { g -> g.parts.find { it.part == now?.part }?.let { g to it } }.sortedBy { it.second.done }
            if (all.size > 1) item { Picker("Session", all.map { it.id to it.name }, s.id) { session = it } }
            if (parts.size > 1) item { Choice(parts.map { it.part to it.name }, now?.part) { part = it.orEmpty() } }
            item { TextBox(search, { search = it }, "Find a group, student or supervisor", icon = Icons.Outlined.Search) }
            item { Quiet("You have marked ${list.count { it.second.done }} of ${count(list.size, "group")}.") }
            items(list.size, { list[it].first.id }) { i ->
                val (g, p) = list[i]
                Block(onClick = { open("group/${g.id}/part/${p.part}") }) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Quiet("Track ${g.track} · Group ${g.number}")
                        if (p.done) Tag("Marked", MaterialTheme.colorScheme.good.copy(alpha = 0.16f), MaterialTheme.colorScheme.good) else if (p.started) Tag("Started")
                    }
                    Text(g.title.ifBlank { "Untitled project" }, style = MaterialTheme.typography.titleMedium)
                    Quiet(g.members.joinToString(", "))
                    Quiet(listOfNotNull(g.supervisor?.let { "Supervisor: $it" }, if (p.others > 0) "marked by ${count(p.others, "other")}" else null, if (g.role == null) "not your group yet" else null).joinToString(" · "))
                }
            }
        }
    }
}

/** One part of a group's mark, everyone on one page. */
@Composable
fun GroupPartPage(id: String, part: String, back: () -> Unit, open: (String) -> Unit) {
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    val loaded = rememberGroup(id)
    val g = loaded.data?.firstOrNull()
    val p = g?.marking?.find { it.part == part }
    val was = p?.marks.orEmpty().associate { it.memberId to it.score?.let(::number).orEmpty() }
    // Only what was typed here: the rest stays as the server has it.
    var typing by rememberSaveable { mutableStateOf(emptyMap<String, String>()) }
    var all by rememberSaveable { mutableStateOf("") }
    val outOf = p?.outOf ?: 0.0
    fun mark(text: String) = typed(text)?.takeIf { it in 0.0..outOf }
    val changed = typing.filter { (k, v) -> v.trim() != was[k].orEmpty() }
    val wrong = changed.values.any { mark(it) == null }
    Page(p?.name ?: "Marks", careful(changed.isNotEmpty(), "These marks are not saved yet.", back), bottom = {
        if (changed.isNotEmpty()) SaveBar(if (wrong) "Marks are 0 to ${number(outOf)}" else "Save ${count(changed.size, "mark")}", act.busy, !wrong) {
            act.run {
                val r = api.change(SaveCapstoneMarksMutation(id, part, changed.map { (k, v) -> CapstoneMarkInput(memberId = k, score = mark(v)!!) })).saveCapstoneMarks
                loaded.set(listOf(r.group.groupFields))
                if (r.refused.isNotEmpty()) throw ApiException(r.refused.joinToString("\n"))
                typing = emptyMap(); say("Saved"); back()
            }
        }
    }) { m ->
        LoadedPage(loaded, m) {
            if (g == null || p == null) return@LoadedPage Gone()
            CardList {
                item { Text(g.title.ifBlank { "Untitled project" }, style = MaterialTheme.typography.titleLarge); Quiet("Track ${g.track} · Group ${g.number} · out of ${number(p.outOf)}") }
                if (act.error != null) item { Wrong(act) }
                if (!g.running) { item { Notice("This session is finished, so its marks are read only.") }; return@CardList }
                if (g.members.size > 1) item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Field("Same mark for everyone", all, Modifier.weight(1f), decimal = true, wrong = all.isNotEmpty() && mark(all) == null) { all = it }
                        OutlinedButton({ typing = g.members.associate { it.id to all.trim() } }, enabled = mark(all) != null) { Text("Fill in") }
                    }
                }
                items(g.members.size, { g.members[it].id }) { i ->
                    val s = g.members[i]
                    val now = typing[s.id] ?: was[s.id].orEmpty()
                    Block {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Initials(s.name)
                            Column(Modifier.weight(1f)) { Text(s.name, fontWeight = FontWeight.Medium); Quiet(s.studentId) }
                            Field("Mark", now, Modifier.width(104.dp), decimal = true, wrong = s.id in changed && mark(now) == null) { typing = typing + (s.id to it) }
                        }
                        if (p.rubric != null) Link("Mark by rubric, or add a comment") { open("group/$id/mark/$part/${s.id}") }
                    }
                }
            }
        }
    }
}

/** How the teacher's own groups stand: who writes their journal, and which marks are in. */
@Composable
fun OverviewPage(back: () -> Unit, open: (String) -> Unit) {
    var session by rememberSaveable { mutableStateOf<String?>(null) }
    val loaded = rememberLoaded("overview-$session") { it.query(CapstoneOverviewQuery(Optional.presentIfNotNull(session))).capstoneOverview }
    Page("Capstone overview", back) { m ->
        LoadedPage(loaded, m) { d ->
            // A week written ahead of time shows as soon as somebody has.
            val ahead = d.groups.flatMap { g -> g.members.flatMap { it.written } }.toSet()
            val weeks = d.weeks.filter { !it.upcoming || it.week in ahead }
            val lead = d.groups.any { it.role == CapstoneRole.SUPERVISOR }
            CardList {
                if (d.sessions.size > 1) item { Picker("Session", d.sessions.map { it.id to it.name }, d.sessionId.orEmpty()) { session = it } }
                if (d.groups.isEmpty()) item { Empty(Icons.Outlined.Groups, "No groups of yours in this session") }
                else item {
                    val people = d.groups.flatMap { it.members }
                    Figures(
                        Triple("${d.groups.sumOf { it.marked }}/${d.groups.sumOf { it.students }}", "Marked", MaterialTheme.colorScheme.good),
                        Triple("${people.sumOf { it.waiting.size }}", "To review", MaterialTheme.colorScheme.primary),
                        Triple("${people.sumOf { s -> weeks.count { !it.upcoming && it.week !in s.written } }}", "Not written", MaterialTheme.colorScheme.warn),
                    )
                }
                if (lead && weeks.isNotEmpty()) item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) { listOf(MaterialTheme.colorScheme.good to "Reviewed", MaterialTheme.colorScheme.primary to "Waiting for you", MaterialTheme.colorScheme.surfaceContainerHighest to "Not written").forEach { (c, t) -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Dot(c); Quiet(t) } } }
                }
                items(d.groups.size, { d.groups[it].id }) { i ->
                    val g = d.groups[i]
                    Block(onClick = { open("group/${g.id}") }) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Quiet("Group ${g.name}"); Tag(if (g.role == CapstoneRole.SUPERVISOR) "You supervise" else "You evaluate") }
                        Text(g.title.ifBlank { "Untitled project" }, style = MaterialTheme.typography.titleMedium)
                        Quiet("${g.marked} of ${count(g.students, "student")} marked by you")
                        g.members.forEach { s ->
                            val written = s.written.size
                            Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = tr("${s.name}: $written of ${weeks.size} weeks written, ${s.waiting.size} waiting for you${if (s.peerReviewSent) ", peer review sent" else ""}") }, Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(s.name, Modifier.weight(1f)); if (s.peerReviewSent) Quiet("Peer review sent") }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    weeks.forEach { w -> Dot(when (w.week) { in s.waiting -> MaterialTheme.colorScheme.primary; in s.written -> MaterialTheme.colorScheme.good; else -> MaterialTheme.colorScheme.surfaceContainerHighest }) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Dot(color: Color) = Box(Modifier.size(12.dp).clip(CircleShape).background(color))
