package bd.edu.ulab.mms.ui.student

import bd.edu.ulab.mms.ui.Raw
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
import androidx.compose.ui.text.style.TextAlign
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

import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.core.content.edit
import org.json.JSONObject

/** Their answers so far, by question: a person, an option, an order or amounts, as one text each. Kept on this phone only. */
private class Draft(context: Context, private val group: String) {
    private val prefs = context.getSharedPreferences("peer-review", Context.MODE_PRIVATE)
    val all = mutableStateMapOf<String, String>().apply { prefs.getString(group, null)?.let { runCatching { JSONObject(it).let { j -> j.keys().forEach { k -> put(k, j.getString(k)) } } } } }
    operator fun set(key: String, value: String) { all[key] = value; prefs.edit { putString(group, JSONObject(all.toMap()).toString()) } }
    fun forget() = prefs.edit { remove(group) }
}

private fun amounts(text: String?) = text.orEmpty().split(";").mapNotNull { x -> x.split("=").takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
private fun PeerForm.Question.keys() = people.map { it.id } + if (withYourself) listOf("self") else emptyList()
private fun PeerForm.Question.left(text: String?): Double { val a = amounts(text); return Math.round(((total ?: 0.0) - keys().sumOf { typed(a[it].orEmpty()) ?: 0.0 }) * 100) / 100.0 }

private fun PeerForm.Question.answered(text: String?) = when {
    text.isNullOrEmpty() -> false
    kind == PeerQuestionKind.SPLIT -> left(text) == 0.0 && amounts(text).values.all { it.isEmpty() || (typed(it) ?: -1.0) >= 0 }
    kind == PeerQuestionKind.ORDER -> text.split(",").size == people.size
    else -> true
}

private fun PeerForm.Question.input(text: String) = when (kind) {
    PeerQuestionKind.ORDER -> PeerAnswerInput(key, order = Optional.present(text.split(",")))
    PeerQuestionKind.DESCRIBE -> PeerAnswerInput(key, option = Optional.present(text.toInt()))
    PeerQuestionKind.SPLIT -> { val a = amounts(text); PeerAnswerInput(key, split = Optional.present(keys().map { PeerAmountInput(it, typed(a[it].orEmpty()) ?: 0.0) })) }
    else -> PeerAnswerInput(key, pick = Optional.present(text))
}

/** The peer review: what it is, one question at a time, and a last look before it is sent for good. */
@Composable
fun PeerReviewPage(groupId: String, back: () -> Unit) {
    val context = LocalContext.current
    val api = App.of(context).api
    val say = LocalSay.current
    val act = rememberAct()
    val draft = remember { Draft(context, groupId) }
    var step by rememberSaveable { mutableIntStateOf(-1) }
    val loaded = rememberLoaded("peer") { it.query(MyPeerReviewQuery(groupId)).myPeerReview.peerForm }
    val form = loaded.data
    val questions = form?.questions.orEmpty()
    val q = questions.getOrNull(step)
    val same = questions.count { it.sameCounts && draft.all[it.key] in setOf("same", "none") }
    val missing = questions.indices.filter { !questions[it].answered(draft.all[questions[it].key]) }
    val open = form?.state == PeerReviewState.OPEN
    val previous: () -> Unit = { if (step >= 0 && open) step = step - 1 else back() }
    androidx.activity.compose.BackHandler(step >= 0 && open) { step-- }
    Page(if (q != null) "Question ${step + 1} of ${questions.size}" else "Peer review", previous, inner = step >= 0 && open, bottom = {
        if (open) when {
            step < 0 -> SaveBar(if (draft.all.isEmpty()) "Start" else "Continue", act.busy) {
                act.run {
                    if (!form.started) loaded.set(api.change(StartMyPeerReviewMutation(groupId)).startMyPeerReview.peerForm)
                    val now = loaded.data!!.questions
                    step = now.indexOfFirst { !it.answered(draft.all[it.key]) }.let { if (it < 0) now.size else it }
                }
            }
            q != null -> Column {
                if (q.kind == PeerQuestionKind.SPLIT) Shared(q, draft.all[q.key])
                SaveBar(if (step == questions.lastIndex) "Check my answers" else "Next", false, q.answered(draft.all[q.key])) { step++ }
            }
            else -> SaveBar("Send peer review", act.busy, missing.isEmpty() && same <= form.sameAtMost) {
                act.run {
                    loaded.set(api.change(SendMyPeerReviewMutation(groupId, questions.map { it.input(draft.all.getValue(it.key)) })).sendMyPeerReview.peerForm)
                    draft.forget(); step = -1; say("Sent")
                }
            }
        }
    }) { m ->
        LoadedPage(loaded, m) { f ->
            if (f.state != PeerReviewState.OPEN) return@LoadedPage CardList {
                item { if (f.state == PeerReviewState.SENT) Empty(Icons.Outlined.CheckCircle, "Sent. Thank you!", "Your answers are private to the coordinator.") else Empty(Icons.Outlined.Groups, "No peer review now", "It opens near the end of the capstone.") }
            }
            key(step) {
                CardList() {
                    if (act.error != null) item { Wrong(act) }
                    if (step >= 0) item { Bar((questions.size - missing.size) / questions.size.toFloat()) }
                    when {
                        step < 0 -> {
                            item { Text("How did your group work together?", style = MaterialTheme.typography.headlineSmall); Quiet("About 10 minutes.${f.closes?.let { " Closes ${day(it)}." }.orEmpty()}") }
                            item { Text("Think about the whole project, not just the last few weeks. Most questions ask you to compare teammates, on purpose: saying honestly who did what is fairer to everyone who worked hard.") }
                            item {
                                Block {
                                    listOf("Your answers are private. Teammates never see them.", "Everyone is judged by everyone, so one opinion can't sink or lift anyone.", "Careless answers (too fast, or against each other) are noticed and may be left out.", "\"About the same\" can be chosen at most ${count(f.sameAtMost.coerceAtLeast(0), "time")}.", "You can leave and come back: answers stay on this phone. Sending is final.")
                                        .forEach { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary); Quiet(it, Modifier.weight(1f)) } }
                                }
                            }
                        }
                        q != null -> item { Asked(q, draft.all[q.key], f.sameAtMost - same) { draft[q.key] = it } }
                        else -> {
                            item { Text(if (missing.isEmpty()) "All ${questions.size} questions are answered" else "${count(missing.size, "question")} still to answer", style = MaterialTheme.typography.titleLarge); Quiet("Once you send, you can't change your answers.") }
                            if (same > f.sameAtMost) item { Notice("\"About the same\" is used ${count(same, "time")}, and can be at most ${f.sameAtMost}.") }
                            if (missing.isNotEmpty()) item { Items(*missing.map { i -> Item(Icons.Outlined.QuestionMark, "Question ${i + 1}", questions[i].text) { step = i } }.toTypedArray()) }
                            else item { Link("Go through them again") { step = 0 } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Pick(text: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = corner(14.dp)
    Box(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(shape).background(if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow)
            .border(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape).selectable(on, enabled = enabled, role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        Alignment.CenterStart,
    ) { Text(text, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun Asked(q: PeerForm.Question, value: String?, sameLeft: Int, set: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Raw(q.text, style = MaterialTheme.typography.titleLarge)
    when (q.kind) {
        PeerQuestionKind.ORDER -> {
            val order = value?.split(",") ?: q.people.map { it.id }
            val name = q.people.associate { it.id to it.name }
            Quiet("Most at the top. Move with the arrows.")
            order.forEachIndexed { i, id ->
                fun move(by: Int) = set(order.toMutableList().also { val x = it.removeAt(i); it.add(i + by, x) }.joinToString(","))
                Block {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}. ${name[id]}", Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        IconButton({ move(-1) }, enabled = i > 0) { Icon(Icons.Outlined.ArrowUpward, "Move ${name[id]} up") }
                        IconButton({ move(1) }, enabled = i < order.lastIndex) { Icon(Icons.Outlined.ArrowDownward, "Move ${name[id]} down") }
                    }
                }
            }
            if (value == null) OutlinedButton({ set(order.joinToString(",")) }, Modifier.fillMaxWidth()) { Text("This order is right") }
        }
        PeerQuestionKind.PICK, PeerQuestionKind.COMPARE -> {
            val none = if (q.kind == PeerQuestionKind.COMPARE) "same" else "none"
            q.people.forEach { p -> Pick(p.name, value == p.id, onClick = { set(p.id) }) }
            val may = !q.sameCounts || value == none || sameLeft > 0
            Pick((if (q.kind == PeerQuestionKind.COMPARE) "About the same" else if (q.nobody) "No one - this never happened" else "Honestly about equal") + if (!q.sameCounts || value == none) "" else if (sameLeft > 0) " ($sameLeft left)" else " (used up)", value == none, may, onClick = { set(none) })
        }
        PeerQuestionKind.SPLIT -> {
            val now = amounts(value)
            q.keys().forEach { id ->
                val text = now[id].orEmpty()
                Field(if (id == "self") "You" else q.people.first { it.id == id }.name, text, decimal = true, wrong = text.isNotEmpty() && (typed(text) ?: -1.0) < 0) { x -> set(q.keys().joinToString(";") { k -> "$k=${(if (k == id) x else now[k].orEmpty()).filter { c -> c.isDigit() || c in ".," }}" }) }
            }
        }
        else -> {
            q.options.forEach { o -> Pick(o.text, value == "${o.index}", onClick = { set("${o.index}") }) }
            if (q.people.isEmpty()) Quiet("This one is about you and never affects anyone's mark.")
        }
    }
}

/** What is left of the amount to share: above the button, so the keyboard never hides it. */
@Composable
private fun Shared(q: PeerForm.Question, value: String?) {
    val left = q.left(value)
    val unit = q.unit ?: "points"
    val bad = amounts(value).values.any { it.isNotEmpty() && (typed(it) ?: -1.0) < 0 }
    val (text, color) = when {
        bad -> "Write the amounts in numbers" to MaterialTheme.colorScheme.error
        left == 0.0 -> "All ${amount(q.total ?: 0.0, unit)} shared" to MaterialTheme.colorScheme.good
        left > 0 -> "${amount(left, unit)} left to share" to MaterialTheme.colorScheme.onSurfaceVariant
        else -> "${amount(-left, unit)} too many" to MaterialTheme.colorScheme.error
    }
    Text(text, Modifier.fillMaxWidth().padding(horizontal = 16.dp), color = color, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
}

/** "৳10,00,000" the way it is written here, or "100 points". */
private fun amount(n: Double, unit: String): String {
    val text = number(n)
    val whole = text.substringBefore('.')
    val grouped = if (whole.length <= 3) whole else whole.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3)
    val full = grouped + text.removePrefix(whole)
    return if (unit.length == 1) unit + full else "$full $unit"
}
