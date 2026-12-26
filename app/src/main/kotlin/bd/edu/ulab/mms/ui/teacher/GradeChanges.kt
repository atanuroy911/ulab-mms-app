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
import androidx.compose.ui.unit.dp
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import com.apollographql.apollo.api.Optional
import androidx.compose.ui.text.font.FontWeight
import bd.edu.ulab.mms.ui.OutlinedButton

/** A finished course whose grades have changed since: why, the form to sign, and when it has gone to the office. */
@Composable
fun GradeChangesPage(id: String, back: () -> Unit) = Page("Grade changes", back) { m ->
    val context = LocalContext.current
    val app = App.of(context)
    val say = LocalSay.current
    val web = rememberWeb()
    val act = rememberAct()
    val loaded = rememberLoaded("changes") { it.query(GradeChangesQuery(id)) }
    var explaining by rememberSaveable { mutableStateOf<String?>(null) }
    var sending by rememberSaveable { mutableStateOf<String?>(null) }
    var signing by rememberSaveable { mutableStateOf<String?>(null) }
    LoadedPage(loaded, m) { d ->
        val c = d.course ?: return@LoadedPage Gone()
        val (waiting, sent) = c.gradeChanges.partition { it.sentAt == null }
        val print = { path: String, sign: Boolean ->
            act.run { val file = sharedFile(context, "print.html"); app.api.download(path + if (sign) "&sign=1" else "", file); val html = file.readText(); file.delete(); print(context, html, "${c.code} grade change") }
        }
        val form = { path: String -> if (d.me.signature != null) signing = path else print(path, false) }
        CardList {
            if (act.error != null) item { Wrong(act) }
            if (waiting.isEmpty() && sent.isEmpty()) item { Empty(Icons.Outlined.TaskAlt, "No grade has changed", "When a mark changes after the course is finished and gives another grade, it shows here.") }
            if (waiting.isNotEmpty()) item { Heading("Waiting for a form (${waiting.size})"); Quiet("Give the reason, print and sign the form, and say when it has gone to the office.") }
            items(waiting.size, { waiting[it].id }) { i ->
                val g = waiting[i]
                Block {
                    Change(g)
                    if (g.again) {
                        Quiet("This grade was changed before, so its form is filled in by hand.")
                        Link("Do it on the website") { web("/course/$id") }
                    } else {
                        Quiet(if (g.reason.isBlank()) "No reason given yet" else "Reason: ${g.reason}")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton({ explaining = g.student.studentFields.recordId }, Modifier.weight(1f), !act.busy) { Text(if (g.reason.isBlank()) "Give a reason" else "Change it") }
                            OutlinedButton({ g.form?.let(form) }, Modifier.weight(1f), !act.busy && g.reason.isNotBlank()) { Text("Print form") }
                        }
                        Link("It has gone to the office") { sending = g.student.studentFields.recordId }
                    }
                }
            }
            if (sent.isNotEmpty()) item { Heading("Sent") }
            items(sent.size, { sent[it].id }) { i ->
                val g = sent[i]
                Block { Change(g); Quiet(listOfNotNull(g.sentAt?.let { "Sent ${moment(it)}" }, g.reason.ifBlank { null }).joinToString(" · ")); g.form?.let { f -> Link("Print it again") { form(f) } } }
            }
        }
        waiting.find { it.student.studentFields.recordId == explaining }?.let { g ->
            Sheet("Why did it change?", { explaining = null }) {
                var text by rememberSaveable { mutableStateOf(g.reason) }
                Wrong(act)
                Quiet("Printed on ${g.student.studentFields.name}'s form.")
                Field("Reason", text, lines = 3) { text = it }
                Button({ act.run { app.api.change(ExplainGradeChangeMutation(id, g.student.studentFields.recordId, text.trim())); loaded.refresh(pulled = true); explaining = null; say("Saved") } }, Modifier.fillMaxWidth(), text.isNotBlank() && !act.busy) { Text("Save") }
            }
        }
        waiting.find { it.student.studentFields.recordId == sending }?.let { g ->
            Ask("Has the signed form gone to the office?", "${g.to} then becomes the official grade of ${g.student.studentFields.name}. The app can't take that back.", "Yes, it has", { sending = null; act.run { app.api.change(SendGradeChangesMutation(id, listOf(g.student.studentFields.recordId))); loaded.refresh(pulled = true); say("Marked as sent") } }, { sending = null })
        }
        signing?.let { path ->
            Sheet("Put your signature on it?", { signing = null }) {
                Quiet("Your designation is on it either way.")
                Button({ signing = null; print(path, true) }, Modifier.fillMaxWidth()) { Text("With my signature") }
                OutlinedButton({ signing = null; print(path, false) }, Modifier.fillMaxWidth()) { Text("Without") }
            }
        }
    }
}

@Composable
private fun Change(g: GradeChangesQuery.GradeChange) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(g.student.studentFields.name, fontWeight = FontWeight.Medium)
        Quiet(g.student.studentFields.studentId)
        if (g.fromTotal != null && g.toTotal != null) Quiet("Total ${number(g.fromTotal)} to ${number(g.toTotal)}")
    }
    Text("${g.from} → ${g.to}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
}
