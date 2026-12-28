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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.runtime.saveable.rememberSaveable
import java.time.format.DateTimeFormatter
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
import com.apollographql.apollo.api.Query

/** Today: the classes there are, and what is waiting. Each thing here is one tap from being done. */
@Composable
fun TeacherHome(onWaiting: (Int) -> Unit, open: (String) -> Unit) {
    val app = App.of(LocalContext.current)
    val person by app.session.person.collectAsStateWithLifecycle()
    val web = rememberWeb()
    val act = rememberAct()
    var tried by rememberSaveable { mutableStateOf<String?>(null) }
    Page("Hello, ${firstName(person?.name.orEmpty())}", null) { m ->
        val home = rememberLoaded("home") { it.query(TeacherHomeQuery()) }
        LaunchedEffect(home.data, home.old) { home.data?.let { onWaiting(it.attention.size); if (home.old == null) app.session.seenWaiting = it.attention.map { a -> waitingKey(a.id, a.text) }.toSet() } }
        val waiting by app.unsent.all.collectAsStateWithLifecycle()
        val left = waiting.marks + waiting.classes.size
        var before by remember { mutableIntStateOf(left) }
        LaunchedEffect(left) { if (left < before) home.refresh(pulled = true); before = left }
        // Fetched ahead, one after the other: today's class lists, so that attendance can be taken by hand should the classroom
        // have no connection, and the running courses, so that they open at once.
        LaunchedEffect(home.data, home.old) {
            val d = home.data?.takeIf { home.old == null } ?: return@LaunchedEffect
            suspend fun <D : Query.Data> ahead(query: Query<D>, hours: Int) {
                if (app.kept.at(query) < System.currentTimeMillis() - hours * 60 * 60_000L) runCatching { app.api.query(query) }.onFailure { if (it is CancellationException) throw it }
            }
            d.today(LocalDate.now()).forEach { ahead(CourseStudentsQuery(it.id), 12) }
            d.courses.filter { !it.finished }.take(8).forEach { ahead(CourseOverviewQuery(it.id), 6); ahead(CourseExamsQuery(it.id), 24) }
        }
        LoadedPage(home, m) { all ->
            val d = if (fromToday(home.old)) all else remember(all) { all.anotherDay() }
            val now = LocalDate.now()
            val today = d.today(now)
            CardList {
                item { Quiet(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH))) }
                item { UpdateBanner() }
                item { UnsentCard(open) }
                if (act.error != null) item {
                    Wrong(act)
                    val at = tried
                    if (act.error?.offline == true && at != null) OutlinedButton({ open("course/$at/sheet/$now") }, Modifier.fillMaxWidth()) { Text("Take it by hand, send it later") }
                }
                item { Heading("Today") }
                if (today.isEmpty()) item { Block { Text("No classes today", fontWeight = FontWeight.Medium); Quiet("Classes show here on the days set in a course's settings.") } }
                items(today.size, { "t${today[it].id}" }) { i ->
                    val c = today[i]
                    TodayCard(c, act.busy, open) { tried = c.id; act.run { app.api.change(StartClassMutation(c.id)); open("course/${c.id}/code") } }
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
