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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.roundToInt
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.OutlinedButton
import com.apollographql.apollo.api.Optional

private val NAME = 132.dp
private val CELL = 88.dp

/** Everyone's marks in one table: names stay put while the exams scroll. Tap a name for the student. */
@Composable
fun TablePage(id: String, back: () -> Unit, open: (String) -> Unit) = Page("All marks", back) { m ->
    val loaded = rememberLoaded("students") { it.query(CourseStudentsQuery(id)) }
    LoadedPage(loaded, m) { d ->
        val c = d.course ?: return@LoadedPage Gone()
        val exams = c.students.firstOrNull()?.marks.orEmpty()
        val across = rememberScrollState()
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)) {
            item { Summary(c.summary); Spacer(Modifier.height(16.dp)) }
            stickyHeader {
                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
                    Text("Student", Modifier.width(NAME), style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.horizontalScroll(across)) {
                        listOf("Total" to null, "Grade" to null).plus(exams.map { it.name to it.outOf }).forEach { (name, outOf) -> Column(Modifier.width(CELL).padding(end = 6.dp)) { Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis); outOf?.let { Text("/ ${number(it)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } } }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            items(c.students.size, { c.students[it].student.studentFields.recordId }) { i ->
                val s = c.students[i]
                val who = s.student.studentFields
                Row(Modifier.fillMaxWidth().clickable { open("course/$id/student/${who.recordId}") }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(NAME).padding(end = 8.dp)) { Text(who.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(who.studentId, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Row(Modifier.horizontalScroll(across)) {
                        Text(number(s.total), Modifier.width(CELL), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(s.grade ?: "-", Modifier.width(CELL), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        s.marks.forEach { Text(it.mark?.let(::number) ?: "-", Modifier.width(CELL), style = MaterialTheme.typography.bodyMedium) }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun Summary(s: CourseStudentsQuery.Summary) = Block {
    Line("Class average so far", s.average?.let { number(it) } ?: "-")
    val most = s.distribution.maxOfOrNull { it.students } ?: return@Block Quiet("Letter grades show once every part of the grade has marks.")
    s.distribution.forEach { g ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Text(g.grade, Modifier.width(32.dp), fontWeight = FontWeight.Medium); Box(Modifier.weight(1f)) { Bar(g.students / most.toFloat()) }; Text("${g.students}", Modifier.width(28.dp)) }
    }
}

@Composable
fun CoPoScreen(id: String, back: () -> Unit, open: (String) -> Unit) = Page("CO-PO attainment", back) { m ->
    var who by rememberSaveable { mutableStateOf(false) }
    val loaded = rememberLoaded("copo") { it.query(CoPoPageQuery(id)) }
    LoadedPage(loaded, m) { d ->
        val c = d.course?.coPo ?: return@LoadedPage Gone()
        CardList {
            if (c.cos.isEmpty()) {
                item { Empty(Icons.Outlined.Hub, "Nothing to show yet", "It needs exams with CO marks, and how many marks each CO has. Set those once below.") }
            } else {
                item { Quiet("A student attains an outcome at ${c.threshold}% of its marks. From ${c.exams.joinToString(", ")}.") }
                item { Heading("Course outcomes") }
                item { Block { c.cos.forEach { OutcomeRow(it.name, it.average, it.attained, c.students, c.threshold) } } }
                if (c.pos.isNotEmpty()) {
                    item { Heading("Program outcomes") }
                    item { Block { c.pos.forEach { OutcomeRow(it.name, it.average, it.attained, c.students, c.threshold) } } }
                }
                if (c.mapping.isNotEmpty()) {
                    item { Heading("Which CO counts towards which PO") }
                    item { Block { c.mapping.forEach { Line(it.co, it.pos.joinToString(", ")) } } }
                }
                item { Link(if (who) "Hide students" else "Show each student") { who = !who } }
                if (who) items(c.results.size, { c.results[it].student.studentFields.recordId }) { i ->
                    val r = c.results[i]
                    Block {
                        Text(r.student.studentFields.name, fontWeight = FontWeight.Medium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            r.percents.forEachIndexed { k, p -> val ok = p >= c.threshold; val on = if (ok) MaterialTheme.colorScheme.good else MaterialTheme.colorScheme.error; Tag("${c.cos[k].name} ${p.roundToInt()}%", on.copy(alpha = 0.14f), on) }
                        }
                    }
                }
            }
            item { Items(Item(Icons.Outlined.Tune, "Mapping and CO marks", "Which PO each CO counts towards, and the most it can get") { open("course/$id/copo/setup") }) }
        }
    }
}

@Composable
private fun OutcomeRow(name: String, average: Double, attained: Int, of: Int, threshold: Int) {
    val color = if (average >= threshold) MaterialTheme.colorScheme.good else MaterialTheme.colorScheme.warn
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Line(name, "${number(average)}%", detail = "$attained of $of students attained it", rightColor = color)
        Bar((average / 100).toFloat(), color)
    }
}

// ------------------------------------------------------------------ files

@Composable
fun FilesPage(id: String, back: () -> Unit, open: (String) -> Unit) = Page("Files and printing", back) { m ->
    val context = LocalContext.current
    val app = App.of(context)
    val act = rememberAct()
    var making by rememberSaveable { mutableStateOf<String?>(null) }
    var signing by rememberSaveable { mutableStateOf<String?>(null) }
    val loaded = rememberLoaded("files") { it.query(CourseFilesQuery(id)) }
    LoadedPage(loaded, m) { d ->
        val c = d.course ?: return@LoadedPage Gone()
        val signature = d.me.signature != null
        val print = { f: CourseFilesQuery.File, sign: Boolean ->
            making = f.name
            act.run { try { val file = sharedFile(context, "print.html"); app.api.download(f.page.orEmpty() + if (sign) "&sign=1" else "", file); val html = file.readText(); file.delete(); print(context, html, "${c.code} ${f.name}") } finally { making = null } }
        }
        val get = { f: CourseFilesQuery.File, sign: Boolean ->
            making = f.name
            act.run { try { val file = sharedFile(context, "${f.name.replace(" · ", " ")}.${if ("file=marks" in f.path) "csv" else "xlsx"}"); app.api.download(f.path + if (sign) "&sign=1" else "", file); openFile(context, file) } finally { making = null } }
        }
        CardList {
            if (act.error != null) item { Wrong(act) }
            if (making != null) item { Block(color = MaterialTheme.colorScheme.primaryContainer) { Text("Making $making…"); LinearProgressIndicator(Modifier.fillMaxWidth()) } }
            listOf(FileKind.DOWNLOAD to "Download", FileKind.PRINT to "Print").forEach { (kind, title) ->
                val list = c.files.filter { it.kind == kind }
                if (list.isEmpty()) return@forEach
                item { Heading(title) }
                item {
                    Items(*list.map { f ->
                        val paper = kind == FileKind.PRINT
                        Item(if (paper) Icons.Outlined.Print else Icons.Outlined.Download, f.name, f.detail) { if (signature && ("course-file" in f.path || "copo-report" in f.page.orEmpty())) signing = f.path else if (paper) print(f, false) else get(f, false) }
                    }.toTypedArray())
                }
            }
            item { Quiet("Printing also saves as PDF.") }
            if (!signature) item { Items(Item(Icons.Outlined.Draw, "Add your signature", "For the course file and what you print") { open("me") }) }
        }
        c.files.find { it.path == signing }?.let { f ->
            Sheet("Put your signature on it?", { signing = null }) {
                Quiet("Your designation is on it either way.")
                Button({ signing = null; if (f.kind == FileKind.PRINT) print(f, true) else get(f, true) }, Modifier.fillMaxWidth()) { Text("With my signature") }
                OutlinedButton({ signing = null; if (f.kind == FileKind.PRINT) print(f, false) else get(f, false) }, Modifier.fillMaxWidth()) { Text("Without") }
            }
        }
    }
}

@Composable
fun ResourcesPage(folder: String?, back: () -> Unit, open: (String) -> Unit) {
    val context = LocalContext.current
    val app = App.of(context)
    val act = rememberAct()
    var getting by rememberSaveable { mutableStateOf<String?>(null) }
    val loaded = rememberLoaded("resources") { it.query(ResourcesQuery(Optional.presentIfNotNull(folder))).resources }
    Page(loaded.data?.name ?: "Resources", back) { m ->
        LoadedPage(loaded, m) { r ->
            CardList {
                if (act.error != null) item { Wrong(act) }
                if (getting != null) item { Block(color = MaterialTheme.colorScheme.primaryContainer) { Text("Downloading $getting…"); LinearProgressIndicator(Modifier.fillMaxWidth()) } }
                if (r.folders.isEmpty() && r.files.isEmpty()) item { Empty(Icons.Outlined.Folder, "Nothing in here yet") }
                if (r.folders.isNotEmpty()) item { Items(*r.folders.map { f -> Item(Icons.Outlined.Folder, f.name) { open("resources/${f.id}") } }.toTypedArray()) }
                if (r.files.isNotEmpty()) item {
                    Items(*r.files.map { f ->
                        Item(Icons.Outlined.Description, f.name, "${size(f.bytes)} · ${day(f.addedAt.take(10))}") { getting = f.name; act.run { try { val to = sharedFile(context, f.name); app.api.download(f.path, to); openFile(context, to) } finally { getting = null } } }
                    }.toTypedArray())
                }
            }
        }
    }
}

private fun size(bytes: Int) = when { bytes < 1024 -> "$bytes bytes"; bytes < 1024 * 1024 -> "${bytes / 1024} KB"; else -> "${number((bytes / 104857.6).roundToInt() / 10.0)} MB" }

@Composable
fun SentMailPage(back: () -> Unit) = Page("Sent mail", back) { m ->
    var pages by remember { mutableIntStateOf(1) }
    val loaded = rememberLoaded("mail") { it.query(SentMailQuery(Optional.present(1))).sentMail }
    val api = App.of(LocalContext.current).api
    val more = remember { mutableStateListOf<SentMailQuery.Item>() }
    val act = rememberAct()
    LoadedPage(loaded, m) { d ->
        val list = (d.items + more).distinctBy { it.id }
        CardList {
            // One email each to a whole class reads as one line.
            val sent = list.groupBy { listOf(it.subject, moment(it.at), it.sent, it.problem) }.values.toList()
            if (list.isEmpty()) item { Empty(Icons.Outlined.Mail, "Nothing sent yet", "Emails the site sends for you are listed here.") }
            items(sent.size, { sent[it].first().id }) { i ->
                val x = sent[i].first()
                Block {
                    Text(x.subject, fontWeight = FontWeight.Medium)
                    Quiet("${moment(x.at)} · to ${count(sent[i].sumOf { it.recipients }, "person", "people")}")
                    if (!x.sent) Text("Not sent${x.problem?.let { ": $it" }.orEmpty()}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (act.error != null) item { Wrong(act) }
            if (list.size < d.total) item { OutlinedButton({ act.run { more += api.query(SentMailQuery(Optional.present(pages + 1))).sentMail.items; pages++ } }, Modifier.fillMaxWidth(), !act.busy) { Text("Show more") } }
        }
    }
}
