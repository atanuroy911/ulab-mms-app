package bd.edu.ulab.mms.ui.teacher

import bd.edu.ulab.mms.ui.Link
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.openInBrowser
import bd.edu.ulab.mms.graphql.AttentionQuery
import bd.edu.ulab.mms.graphql.CapstoneGroupsQuery
import bd.edu.ulab.mms.graphql.CoursesQuery
import bd.edu.ulab.mms.graphql.type.CapstoneRole
import bd.edu.ulab.mms.graphql.type.CourseType
import bd.edu.ulab.mms.ui.Block
import bd.edu.ulab.mms.ui.CardList
import bd.edu.ulab.mms.ui.Choice
import bd.edu.ulab.mms.ui.CourseIcon
import bd.edu.ulab.mms.ui.Empty
import bd.edu.ulab.mms.ui.Heading
import bd.edu.ulab.mms.ui.Line
import bd.edu.ulab.mms.ui.LoadedPage
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Quiet
import bd.edu.ulab.mms.ui.Tag
import bd.edu.ulab.mms.ui.count
import bd.edu.ulab.mms.ui.number
import bd.edu.ulab.mms.ui.rememberLoaded
import bd.edu.ulab.mms.ui.tab
import bd.edu.ulab.mms.ui.warn

@Composable
fun CoursesPage(onTodo: (Int) -> Unit, toTodo: () -> Unit, open: (String) -> Unit) = Page("My courses", null) { m ->
    val courses = rememberLoaded("courses") { it.query(CoursesQuery()).courses }
    // For the number on the To do tab, and the first of them here.
    val todo = rememberLoaded("attention") { it.query(AttentionQuery()).attention }
    LaunchedEffect(todo.data) { todo.data?.let { onTodo(it.size) } }
    var type by rememberSaveable { mutableStateOf<CourseType?>(null) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    LoadedPage(courses, m) { all ->
        val (done, now) = all.partition { it.finished }
        val list = now.filter { type == null || it.type == type }
        CardList {
            item { Quiet("${count(now.size, "course")} · ${count(now.sumOf { it.studentCount }, "student")}") }
            if (now.any { it.type == CourseType.LAB } && now.any { it.type == CourseType.THEORY }) item { Choice(listOf(null to "All", CourseType.THEORY to "Theory", CourseType.LAB to "Lab"), type) { type = it } }
            val waiting = todo.data.orEmpty()
            if (waiting.isNotEmpty()) item {
                Block(onClick = toTodo) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Needs attention", style = MaterialTheme.typography.titleMedium)
                        Quiet("${waiting.size}")
                    }
                    waiting.take(2).forEach { a ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.PendingActions, null, tint = MaterialTheme.colorScheme.warn)
                            Column { Quiet(a.where); Text(a.text, style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                }
            }
            if (now.isEmpty()) item { Empty(Icons.AutoMirrored.Outlined.MenuBook, "No running courses", "Add one from More.") }
            items(list.size, { list[it].id }) { CourseCard(list[it], open) }
            if (done.isNotEmpty()) {
                item { TextButton(onClick = { showDone = !showDone }) { Text(if (showDone) "Hide finished courses" else "Finished courses (${done.size})") } }
                if (showDone) items(done.size, { done[it].id }) { CourseCard(done[it], open) }
            }
        }
    }
}

@Composable
private fun CourseCard(c: CoursesQuery.Course, open: (String) -> Unit) = Block(onClick = { open("course/${c.id}") }) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        CourseIcon(c.type == CourseType.LAB)
        Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
            Text(c.name, style = MaterialTheme.typography.titleMedium)
            Quiet(listOfNotNull(c.code, c.section?.let { "Sec $it" }, c.term).joinToString(" · "))
            Quiet(listOfNotNull(count(c.studentCount, "student"), c.classTime).joinToString(" · "))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    c.openClass?.let { Tag("Class open: ${it.present + it.late} in", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary) }
}

@Composable
fun TodoPage(onTodo: (Int) -> Unit, open: (String) -> Unit) = Page("To do", null) { m ->
    val context = LocalContext.current
    val server = App.of(context).session.server
    val todo = rememberLoaded("attention") { it.query(AttentionQuery()).attention }
    LaunchedEffect(todo.data) { todo.data?.let { onTodo(it.size) } }
    LoadedPage(todo, m) { items ->
        CardList {
            if (items.isEmpty()) item { Empty(Icons.Outlined.TaskAlt, "All done", "Nothing is waiting for you.") }
            items(items.size, { items[it].id }) { i ->
                val a = items[i]
                Block {
                    Quiet(a.where)
                    Text(a.text)
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        a.courseId?.let { Link("Open course") { open("course/$it") } }
                        Link("${a.action} on the website") { openInBrowser(context, "$server${a.path}".toUri()) }
                    }
                }
            }
        }
    }
}

@Composable
fun CapstoneGroupsPage() = Page("Capstone groups", null) { m ->
    val context = LocalContext.current
    val server = App.of(context).session.server
    val groups = rememberLoaded("capstone") { it.query(CapstoneGroupsQuery()).capstoneGroups }
    LoadedPage(groups, m) { all ->
        CardList {
            if (all.isEmpty()) item { Empty(Icons.Outlined.Groups, "No capstone groups", "Groups you supervise or evaluate show up here.") }
            listOf(CapstoneRole.SUPERVISOR to "You supervise", CapstoneRole.EVALUATOR to "You evaluate").forEach { (role, title) ->
                val mine = all.filter { it.role == role }.sortedByDescending { it.running }
                if (mine.isEmpty()) return@forEach
                item { Heading(title) }
                items(mine.size, { "$role${mine[it].id}" }) { GroupCard(mine[it]) { openInBrowser(context, "$server${mine[it].path}".toUri()) } }
            }
        }
    }
}

@Composable
private fun GroupCard(g: CapstoneGroupsQuery.CapstoneGroup, open: () -> Unit) = Block {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Quiet("${g.session} · Track ${g.track} · Group ${g.number}")
        if (!g.running) Tag("Finished")
    }
    Text(g.title.ifBlank { "Untitled project" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    if (g.role == CapstoneRole.EVALUATOR) g.supervisor?.let { Quiet("Supervisor: $it") }
    g.members.forEach { s ->
        Line(s.name, listOfNotNull(s.score?.let(::number), s.letter).joinToString(" · ").ifEmpty { "-" }, detail = "${s.studentId} · ${count(s.journalSubmitted, "journal entry", "journal entries")}")
    }
    if (g.toReview > 0) Tag("${count(g.toReview, "journal entry", "journal entries")} to review")
    g.marksDue.forEach { d -> Tag("${d.part}: ${d.done} of ${d.of} marked") }
    Link(if (g.toReview > 0 || g.marksDue.isNotEmpty()) "Review and mark on the website" else "Open on the website", open)
}
