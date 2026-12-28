package bd.edu.ulab.mms.ui.teacher

import bd.edu.ulab.mms.data.tr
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
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.OutlinedButton
import com.apollographql.apollo.api.Optional

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign

private val WIDE = 46.dp

/** Which PO each CO counts towards, as a grid to tap, and the most marks each CO can get in every exam. */
@Composable
fun CoPoSetupPage(id: String, back: () -> Unit) {
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    val loaded = rememberLoaded("coposetup", keptFirst = false) { it.query(CoPoPageQuery(id)) }
    // By CO, as numbers; null while nothing has been changed.
    var changed by rememberSaveable { mutableStateOf<ArrayList<ArrayList<Int>>?>(null) }
    var rows by rememberSaveable { mutableIntStateOf(0) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var resetting by rememberSaveable { mutableStateOf(false) }
    val c = loaded.data?.course?.coPo
    fun digits(s: String) = s.filter(Char::isDigit).toIntOrNull() ?: 0
    val saved = c?.mapping.orEmpty().associate { digits(it.co) to it.pos.map(::digits) }
    val used = maxOf(rows, saved.keys.maxOrNull() ?: 0, c?.cos.orEmpty().maxOfOrNull { digits(it.name) } ?: 0, c?.maximums.orEmpty().maxOfOrNull { it.maximums.size } ?: 0, 4).coerceAtMost(12)
    val now = changed ?: ArrayList(List(used) { ArrayList(saved[it + 1].orEmpty()) })
    val leave = { if (changed != null) leaving = true else back() }
    androidx.activity.compose.BackHandler(changed != null) { leaving = true }
    Page("CO-PO setup", leave, bottom = {
        if (changed != null) SaveBar("Save the mapping", act.busy) {
            act.run {
                api.change(SaveCoPoMappingMutation(id, Optional.present(now.mapIndexed { i, pos -> CoPoRowInput(i + 1, pos) }.filter { it.pos.isNotEmpty() }), false))
                changed = null; loaded.refresh(pulled = true); say("Saved")
            }
        }
    }) { m ->
        LoadedPage(loaded, m) { d ->
            val copo = d.course?.coPo ?: return@LoadedPage Gone()
            CardList {
                if (act.error != null) item { Wrong(act) }
                item { Heading("Which CO counts towards which PO") }
                item { if (copo.canEdit) Quiet("Tap a box to join a course outcome with a program outcome.") else Quiet("Your department sets this mapping for the course.") }
                item {
                    Block {
                        Row {
                            Column(Modifier.width(52.dp)) { Box(Modifier.height(32.dp)); now.indices.forEach { Box(Modifier.height(WIDE), Alignment.CenterStart) { Text("CO${it + 1}", fontWeight = FontWeight.SemiBold) } } }
                            Column(Modifier.horizontalScroll(rememberScrollState())) {
                                Row { (1..12).forEach { Text("PO$it", Modifier.width(WIDE).height(32.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center) } }
                                now.forEachIndexed { co, pos ->
                                    Row {
                                        (1..12).forEach { po ->
                                            val on = po in pos
                                            Box(
                                                Modifier.size(WIDE).padding(3.dp).clip(corner(9.dp)).background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
                                                    .toggleable(on, copo.canEdit && !act.busy, Role.Checkbox) { changed = ArrayList(now.mapIndexed { i, was -> if (i == co) ArrayList((if (on) was - po else (was + po).sorted())) else was }) }
                                                    .semantics { contentDescription = tr("CO${co + 1} to PO$po") },
                                                Alignment.Center,
                                            ) { if (on) Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimary) }
                                        }
                                    }
                                }
                            }
                        }
                        if (copo.canEdit && now.size < 12) Link("Add CO${now.size + 1}") { rows = now.size + 1; changed = changed?.let { ArrayList(it + arrayListOf(arrayListOf<Int>())) } }
                        if (copo.canEdit && copo.department) Link("Use the department's mapping") { resetting = true }
                    }
                }
                item { Heading("The most each CO can get") }
                if (copo.maximums.isEmpty()) item { Quiet("No exam has CO marks yet. Choose how many COs an exam has under Exams and weights.") }
                else item { Quiet("How an exam's marks are shared over its COs. Attainment is worked out from this.") }
                items(copo.maximums.size, { copo.maximums[it].examId }) { i ->
                    val e = copo.maximums[i]
                    val set = e.maximums.any { it > 0 }
                    Block(onClick = { editing = e.examId }) {
                        Line(e.name, "/ ${number(e.outOf)}", detail = if (set) e.maximums.mapIndexed { k, n -> "CO${k + 1}: ${number(n)}" }.joinToString("  ") else null)
                        if (!set) Tag("Not set yet", MaterialTheme.colorScheme.warn.copy(alpha = 0.16f), MaterialTheme.colorScheme.warn)
                    }
                }
            }
            copo.maximums.find { it.examId == editing }?.let { e ->
                Sheet(e.name, { editing = null }) {
                    val boxes = remember { mutableStateListOf(*e.maximums.map { if (it > 0) number(it) else "" }.toTypedArray()) }
                    val figures = boxes.map { if (it.isBlank()) 0.0 else typed(it)?.takeIf { n -> n >= 0 } }
                    val sum = figures.sumOf { it ?: 0.0 }
                    Wrong(act)
                    boxes.forEachIndexed { k, text -> Field("CO${k + 1}", text, decimal = true, wrong = figures[k] == null) { boxes[k] = it } }
                    Text("${number(sum)} of ${number(e.outOf)}", fontWeight = FontWeight.SemiBold, color = if (sum > e.outOf) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    if (sum < e.outOf) Quiet("The other ${number(e.outOf - sum)} are Non-CO.")
                    Button({ act.run { api.change(SaveCoMaximumsMutation(id, e.examId, figures.map { it!! })); editing = null; loaded.refresh(pulled = true); say("Saved") } }, Modifier.fillMaxWidth(), !act.busy && figures.all { it != null } && sum > 0 && sum <= e.outOf) { Text("Save") }
                }
            }
        }
    }
    if (leaving) Ask("Leave without saving?", "The mapping you changed is not saved.", "Leave", { leaving = false; back() }, { leaving = false })
    if (resetting) Ask("Use the department's mapping?", "Your own mapping for this course is replaced by it.", "Use it", { resetting = false; act.run { api.change(SaveCoPoMappingMutation(id, Optional.absent(), true)); changed = null; loaded.refresh(pulled = true); say("The department's mapping is back") } }, { resetting = false })
}
