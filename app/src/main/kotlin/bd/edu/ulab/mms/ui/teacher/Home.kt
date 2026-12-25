package bd.edu.ulab.mms.ui.teacher

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.OutlinedButton
import com.apollographql.apollo.api.Optional

/** Today: the classes there are, and what is waiting. Each thing here is one tap from being done. */
@Composable
fun TeacherHome(onWaiting: (Int) -> Unit, open: (String) -> Unit) {
    val app = App.of(LocalContext.current)
    val person by app.session.person.collectAsStateWithLifecycle()
    val web = rememberWeb()
    val act = rememberAct()
    Page("Hello, ${firstName(person?.name.orEmpty())}", null) { m ->
        val home = rememberLoaded("home") { it.query(TeacherHomeQuery()) }
        LaunchedEffect(home.data) { home.data?.let { onWaiting(it.attention.size); if (home.old == null) app.session.seenWaiting = it.attention.map { a -> waitingKey(a.id, a.text) }.toSet() } }
        LoadedPage(home, m) { d ->
            val now = LocalDate.now()
            val name = now.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            val today = d.courses.filter { !it.finished && (name in it.classDays || it.openClass != null || it.todayClass != null) }.sortedWith(compareBy({ it.openClass == null }, { it.todayClass != null }, { startMinutes(it.classTime) ?: Int.MAX_VALUE }))
            CardList {
                item { Quiet(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH))) }
                item { UpdateBanner() }
                if (act.error != null) item { Wrong(act) }
                item { Heading("Today") }
                if (today.isEmpty()) item { Block { Text("No classes today", fontWeight = FontWeight.Medium); Quiet("Classes show here on the days set in a course's settings.") } }
                items(today.size, { "t${today[it].id}" }) { i ->
                    val c = today[i]
                    TodayCard(c, act.busy, open) { act.run { app.api.change(StartClassMutation(c.id)); open("course/${c.id}/code") } }
                }
                item { Heading("Waiting for you") }
                if (d.attention.isEmpty()) item { Block { Text("All done", fontWeight = FontWeight.Medium); Quiet("Nothing is waiting for you.") } }
                else item {
                    Items(*d.attention.map { a ->
                        val to = teacherRoute(a.path)
                        Item(attentionIcon(a.kind), a.text, a.where, web = to == null) { if (to != null) open(to) else web(a.path) }
                    }.toTypedArray())
                }
            }
        }
    }
}

private fun attentionIcon(kind: String) = when {
    "journal" in kind -> Icons.Outlined.RateReview
    "class" in kind || "attendance" in kind -> Icons.Outlined.EventAvailable
    "weight" in kind -> Icons.Outlined.Balance
    "quick" in kind -> Icons.Outlined.Bolt
    "co" == kind || "copo" in kind -> Icons.Outlined.Hub
    "finish" in kind -> Icons.Outlined.Flag
    else -> Icons.Outlined.EditNote
}

@Composable
private fun TodayCard(c: TeacherHomeQuery.Course, busy: Boolean, open: (String) -> Unit, start: () -> Unit) =
    Block(color = if (c.openClass != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow, onClick = { open("course/${c.id}") }) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            CourseIcon(c.type == CourseType.LAB)
            Column(Modifier.weight(1f)) {
                Text(c.name, style = MaterialTheme.typography.titleMedium)
                Quiet(listOfNotNull(c.code, c.section?.let { "Sec $it" }).joinToString(" · "))
                Quiet(listOfNotNull(c.classTime, c.classRoom?.let { "Room $it" }).joinToString(" · "))
            }
        }
        val now = c.openClass
        if (now != null) Button({ open("course/${c.id}/code") }, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.QrCode2, null); Text("  Show the code · ${now.present + now.late} of ${c.studentCount} in") }
        else if (c.todayClass != null) OutlinedButton({ open("course/${c.id}/class/${c.todayClass.id}") }, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.good); Text("  Done · ${c.todayClass.present + c.todayClass.late} of ${c.todayClass.present + c.todayClass.late + c.todayClass.absent} came") }
        else OutlinedButton(start, Modifier.fillMaxWidth(), !busy) { Icon(Icons.Outlined.PlayArrow, null); Text("  Start attendance") }
    }
