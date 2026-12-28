package bd.edu.ulab.mms.ui.teacher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.UnsentClass
import bd.edu.ulab.mms.graphql.ClassNameQuery
import bd.edu.ulab.mms.graphql.CourseStudentsQuery
import bd.edu.ulab.mms.graphql.type.AttendanceStatus
import bd.edu.ulab.mms.ui.Ask
import bd.edu.ulab.mms.ui.Block
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.CardList
import bd.edu.ulab.mms.ui.Figures
import bd.edu.ulab.mms.ui.Icon
import bd.edu.ulab.mms.ui.Initials
import bd.edu.ulab.mms.ui.Item
import bd.edu.ulab.mms.ui.Items
import bd.edu.ulab.mms.ui.LoadedPage
import bd.edu.ulab.mms.ui.LocalSay
import bd.edu.ulab.mms.ui.Notice
import bd.edu.ulab.mms.ui.OutlinedButton
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Quiet
import bd.edu.ulab.mms.ui.Text
import bd.edu.ulab.mms.ui.count
import bd.edu.ulab.mms.ui.day
import bd.edu.ulab.mms.ui.good
import bd.edu.ulab.mms.ui.rememberLoaded
import bd.edu.ulab.mms.ui.warn

internal val STATUSES = listOf(AttendanceStatus.PRESENT to "Present", AttendanceStatus.LATE to "Late", AttendanceStatus.ABSENT to "Absent")

/** Present, late or absent, one tap each. */
@Composable
internal fun StatusChips(now: AttendanceStatus?, enabled: Boolean, choose: (AttendanceStatus) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    STATUSES.forEach { (status, label) ->
        val on = when (status) { AttendanceStatus.PRESENT -> MaterialTheme.colorScheme.good; AttendanceStatus.LATE -> MaterialTheme.colorScheme.warn; else -> MaterialTheme.colorScheme.error }
        FilterChip(now == status, { if (now != status) choose(status) }, { Text(label, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }, Modifier.weight(1f), enabled, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = on.copy(alpha = 0.18f), selectedLabelColor = on))
    }
}

/** The attendance of a day taken by hand without a connection. Every tap is kept on the phone; it goes out once it is finished. */
@Composable
fun SheetPage(courseId: String, day: String, back: () -> Unit) {
    val unsent = App.of(LocalContext.current).unsent
    val all by unsent.all.collectAsStateWithLifecycle()
    val say = LocalSay.current
    val loaded = rememberLoaded("sheet") { a -> a.query(CourseStudentsQuery(courseId)) to runCatching { a.query(ClassNameQuery(courseId)).course }.getOrNull() }
    val sheet = all.classes.find { it.courseId == courseId && it.day == day }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val students = loaded.data?.first?.course?.students.orEmpty().map { it.student.studentFields }.filter { !it.withdrawn }
    fun put(statuses: Map<String, AttendanceStatus>, ready: Boolean = false) =
        unsent.keep((sheet ?: UnsentClass(courseId, loaded.data?.second?.code.orEmpty(), day, emptyMap())).copy(statuses = statuses, ready = ready, problem = null))
    // Sent while it was open: an empty sheet would look as if the work were lost.
    var sending by remember { mutableStateOf(false) }
    LaunchedEffect(sheet) { if (sheet != null) sending = sheet.ready else if (sending) { sending = false; say("Attendance sent"); back() } }
    fun drop(c: UnsentClass) { sending = false; unsent.drop(c); back() }
    Page("Attendance of ${day(day)}", back, actions = { if (sheet != null) IconButton({ deleting = true }) { Icon(Icons.Outlined.Delete, "Delete this sheet") } }, bottom = {
        if (sheet != null && !sheet.ready) Surface(tonalElevation = 3.dp) {
            Button({ put(sheet.statuses, true); say("Kept on this phone. It goes out when there is a connection.") }, Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) { Text("Finish and send") }
        }
    }) { m ->
        LoadedPage(loaded, m) {
            CardList {
                if (students.isEmpty()) { item { Quiet("This class has no students yet.") }; return@CardList }
                sheet?.problem?.let { item { Notice(it); OutlinedButton({ put(sheet.statuses, true) }, Modifier.fillMaxWidth()) { Text("Try again") } } }
                if (sheet != null && sheet.taken && !sheet.replace) item {
                    Block(color = MaterialTheme.colorScheme.errorContainer) {
                        Text("That day is recorded already", fontWeight = FontWeight.Medium)
                        Text("Its attendance came from somewhere else meanwhile. Nothing has been changed.")
                        OutlinedButton({ unsent.keep(sheet.copy(replace = true)) }, Modifier.fillMaxWidth()) { Text("Replace it with this one") }
                        OutlinedButton({ drop(sheet) }, Modifier.fillMaxWidth()) { Text("Keep what is recorded") }
                    }
                }
                item {
                    Block {
                        val s = sheet?.statuses.orEmpty()
                        val present = s.values.count { it == AttendanceStatus.PRESENT }
                        val late = s.values.count { it == AttendanceStatus.LATE }
                        Figures(Triple("$present", "Present", MaterialTheme.colorScheme.good), Triple("$late", "Late", MaterialTheme.colorScheme.warn), Triple("${students.size - present - late}", "Absent", MaterialTheme.colorScheme.error))
                        Quiet(if (sheet?.ready == true) "Waiting for a connection. You can still change it." else "Every tap is kept on this phone. Whoever you leave out is absent.")
                        OutlinedButton({ put(students.associate { it.recordId to AttendanceStatus.PRESENT }) }, Modifier.fillMaxWidth()) { Text("Everyone present") }
                    }
                }
                items(students.size, { students[it].recordId }) { i ->
                    val s = students[i]
                    Block {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Initials(s.name)
                            Column { Text(s.name, fontWeight = FontWeight.Medium); Quiet(s.studentId) }
                        }
                        StatusChips(sheet?.statuses?.get(s.recordId), true) { put(sheet?.statuses.orEmpty() + (s.recordId to it)) }
                    }
                }
            }
        }
    }
    if (deleting && sheet != null) Ask("Delete this sheet?", "It has not been sent, so nothing of it is kept.", "Delete", onNo = { deleting = false }, onYes = { deleting = false; drop(sheet) })
}

/** On Home: what still waits on this phone. */
@Composable
fun UnsentCard(open: (String) -> Unit) {
    val all by App.of(LocalContext.current).unsent.all.collectAsStateWithLifecycle()
    if (all.empty) return
    Items(
        *all.exams.map { e ->
            val stuck = e.marks.count { it.stuck }
            Item(if (stuck > 0) Icons.Outlined.ErrorOutline else Icons.Outlined.CloudUpload, e.name, if (stuck > 0) "${count(stuck, "mark")} waiting for your decision" else "${count(e.marks.size, "mark")} waiting for a connection") { open("course/${e.courseId}/exam/${e.examId}") }
        }.toTypedArray(),
        *all.classes.map { c ->
            Item(if (c.stuck) Icons.Outlined.ErrorOutline else Icons.Outlined.CloudUpload, "Attendance of ${day(c.day)}", listOf(c.course, if (c.stuck) "Waiting for your decision" else if (c.ready) "Waiting for a connection" else "Not finished").filter { it.isNotEmpty() }.joinToString(" · ")) { open("course/${c.courseId}/sheet/${c.day}") }
        }.toTypedArray(),
    )
}
