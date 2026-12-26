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
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.*
import bd.edu.ulab.mms.graphql.*
import bd.edu.ulab.mms.graphql.fragment.*
import bd.edu.ulab.mms.graphql.type.*
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.OutlinedButton
import com.apollographql.apollo.api.Optional

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import bd.edu.ulab.mms.ui.student.LANGUAGES
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** One question as it is written; the server says what is missing in it. */
data class Card(
    val type: QuestionKind, val text: String = "", val points: Double = 1.0, val options: List<String> = emptyList(), val right: Int? = null, val accepted: List<String> = emptyList(),
    val keys: List<Pair<String, Double>> = emptyList(), val model: String = "", val language: String? = null, val checks: List<String> = emptyList(), val avoid: List<String> = emptyList(), val topic: String? = null,
    val problems: List<String> = emptyList(), val notes: List<String> = emptyList(),
) {
    fun input() = QuickCardInput(
        type, text, points, Optional.present(options), Optional.presentIfNotNull(right), Optional.present(accepted), Optional.present(keys.map { QuickKeyPointInput(it.first, it.second) }),
        Optional.present(model), Optional.presentIfNotNull(language), Optional.present(checks), Optional.present(avoid), Optional.presentIfNotNull(topic),
    )
    /** What was written, without what the server said about it. */
    fun bare() = copy(problems = emptyList(), notes = emptyList())
}

private fun cards(p: PaperText) = p.sets.map { s -> s.name to s.questions.map { Card(it.type, it.text, it.points, it.options, it.right, it.accepted, it.keyPoints.map { k -> k.text to k.points }, it.modelAnswer, it.language, it.checks, it.avoid, it.topic, it.problems, it.notes) } }

private val TYPES = listOf(
    Triple(QuestionKind.CHOICE, "Multiple choice", "Marked by itself"), Triple(QuestionKind.SHORT, "Short answer", "A word or a figure, marked by itself"),
    Triple(QuestionKind.WRITTEN, "Written answer", "Sentences, drawings, photos of work"), Triple(QuestionKind.CODE, "Code", "Read and marked, not run"), Triple(QuestionKind.PRACTICAL, "Practical", "SQL or Python they run, different for everyone"),
)
private fun fresh(type: QuestionKind) = when (type) {
    QuestionKind.CHOICE -> Card(type, options = listOf("", "", "", ""))
    QuestionKind.SHORT -> Card(type, accepted = listOf(""))
    QuestionKind.PRACTICAL -> Card(type, points = 5.0, language = "sql")
    else -> Card(type, points = 5.0, language = if (type == QuestionKind.CODE) "python" else null)
}
private fun icon(t: QuestionKind) = when (t) { QuestionKind.CHOICE -> Icons.Outlined.RadioButtonChecked; QuestionKind.SHORT -> Icons.Outlined.ShortText; QuestionKind.WRITTEN -> Icons.Outlined.Notes; QuestionKind.CODE -> Icons.Outlined.Code; else -> Icons.Outlined.PlayCircle }

/** The exam being written, kept while the page is turned or left for another app. */
class Writing : ViewModel() {
    var ready by mutableStateOf(false)
    var id by mutableStateOf<String?>(null)
    var published by mutableStateOf(false)
    var locked by mutableStateOf(false)
    var title by mutableStateOf(""); var instructions by mutableStateOf("")
    var sets by mutableStateOf(listOf("A" to emptyList<Card>())); var set by mutableIntStateOf(0)
    var minutes by mutableStateOf("20"); var opens by mutableStateOf<String?>(null); var closes by mutableStateOf<String?>(null)
    var shuffleQuestions by mutableStateOf(true); var shuffleOptions by mutableStateOf(true); var staysOpen by mutableStateOf(true); var guarded by mutableStateOf(true); var attendance by mutableStateOf(false); var trust by mutableStateOf(false)
    /** "new", "none" or an exam's ID. */
    var column by mutableStateOf("new"); var newName by mutableStateOf(""); var newOutOf by mutableStateOf("")
    var only by mutableStateOf<List<String>?>(null); var extra by mutableStateOf<Map<String, Int>>(emptyMap())
    var problems by mutableStateOf<List<String>>(emptyList())
    private var kept by mutableStateOf("")

    val cards get() = sets[set.coerceIn(0, sets.lastIndex)].second
    fun put(list: List<Card>) { sets = sets.mapIndexed { i, s -> if (i == set) s.first to list else s } }
    val marks get() = cards.sumOf { it.points }
    private fun paperKey() = sets.map { s -> s.first to s.second.map(Card::bare) }.toString()
    private var keptPaper = ""
    private fun key() = listOf(title, instructions, paperKey(), minutes, opens, closes, shuffleQuestions, shuffleOptions, staysOpen, guarded, attendance, trust, column, newName, newOutOf, only, extra).toString()
    val changed get() = ready && key() != kept

    fun open(id: String?, status: QuickExamStatus?, s: Setup?) {
        this.id = id
        published = status != null && status != QuickExamStatus.DRAFT
        if (s != null) {
            title = s.title; instructions = s.instructions; locked = s.locked; problems = s.problems
            sets = cards(s.paper.paperText).ifEmpty { listOf("A" to emptyList()) }; set = set.coerceIn(0, sets.lastIndex)
            minutes = "${s.minutes}"; opens = s.opensAt; closes = s.closesAt
            shuffleQuestions = s.shuffleQuestions; shuffleOptions = s.shuffleOptions; staysOpen = s.staysOpen; guarded = s.guarded; attendance = s.countsAttendance; trust = s.trustAutoMarks
            column = if (s.practice) "none" else s.examId ?: "new"; newName = s.newColumn.orEmpty(); newOutOf = s.newColumnOutOf?.let(::number).orEmpty()
            only = s.onlyFor; extra = s.extraTime.associate { it.studentRecordId to it.minutes }
        }
        ready = true
        keptPaper = paperKey()
        kept = key()
    }

    val wrong get() = when {
        title.isBlank() -> "Give it a title"
        minutes.toIntOrNull() !in 1..600 -> "Set the minutes"
        opens != null && closes != null && Instant.parse(closes) <= Instant.parse(opens) -> "It has to close after it opens"
        column == "new" && newOutOf.isNotEmpty() && (typed(newOutOf) ?: 0.0) <= 0 -> "Check what the marks are out of"
        only?.isEmpty() == true -> "Choose who takes it"
        else -> null
    }

    fun paper() = QuickPaperInput(sets = Optional.present(sets.map { (name, list) -> QuickSetInput(name, list.map(Card::input)) }))

    fun input() = QuickExamInput(
        title = Optional.present(title.trim()), instructions = Optional.present(instructions.trim()),
        paper = if (locked || id != null && paperKey() == keptPaper) Optional.absent() else Optional.present(paper()),
        minutes = Optional.present(minutes.toInt()), opensAt = Optional.present(opens), closesAt = Optional.present(closes), shuffleQuestions = Optional.present(shuffleQuestions), shuffleOptions = Optional.present(shuffleOptions),
        staysOpen = Optional.present(staysOpen), guarded = Optional.present(guarded), countsAttendance = Optional.present(attendance), trustAutoMarks = Optional.present(trust), practice = Optional.present(column == "none"),
        everyone = Optional.present(only == null), onlyFor = Optional.presentIfNotNull(only), extraTime = Optional.present(extra.map { ExtraTimeInput(studentRecordId = it.key, minutes = it.value) }),
        examId = if (column != "new" && column != "none") Optional.present(column) else Optional.absent(),
        newColumn = if (column == "new") Optional.present(newName.trim().ifEmpty { title.trim() }) else Optional.absent(), newColumnOutOf = if (column == "new") Optional.present(typed(newOutOf)) else Optional.absent(),
    )
}

@Composable
fun QuickWritePage(courseId: String, quickId: String?, back: () -> Unit, saved: (String) -> Unit) {
    val api = App.of(LocalContext.current).api
    val say = LocalSay.current
    val act = rememberAct()
    val w = viewModel(key = "writing") { Writing() }
    val loaded = rememberLoaded("write") { a -> a.query(QuickChoicesQuery(courseId)) to quickId?.let { a.query(QuickSetupQuery(courseId, it)).course?.quickExam } }
    LaunchedEffect(loaded.data) { loaded.data?.let { (_, e) -> if (!w.ready) w.open(quickId, e?.status, e?.setup?.setup) } }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // A question's place in the set; -1: none open.
    var editing by rememberSaveable { mutableIntStateOf(-1) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var pasting by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var moving by rememberSaveable { mutableStateOf(false) }
    var savedColumn by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(w.ready) { if (w.ready && savedColumn == null) savedColumn = w.column }

    /** What the server says about the questions, put on their cards. */
    suspend fun check() { val r = api.query(QuickCheckQuery(w.paper())).quickPaperCheck.paperText; val said = cards(r); w.sets = w.sets.mapIndexed { i, (name, list) -> name to list.mapIndexed { k, c -> said.getOrNull(i)?.second?.getOrNull(k)?.let { c.copy(problems = it.problems, notes = it.notes) } ?: c } }; w.problems = r.problems }
    fun save() = act.run {
        val e = api.change(SaveQuickExamMutation(courseId, Optional.presentIfNotNull(w.id), w.input())).saveQuickExam
        w.open(e.id, e.status, e.setup.setup); savedColumn = w.column; say("Saved"); saved(e.id)
    }

    val topics = loaded.data?.first?.practicalTopics.orEmpty()
    if (editing >= 0 && editing < w.cards.size) return CardPage(w.cards[editing], editing + 1, topics, { c -> val at = editing; w.put(w.cards.mapIndexed { i, x -> if (i == at) c else x }) },
        remove = { w.put(w.cards.filterIndexed { i, _ -> i != editing }); editing = -1 }, copy = { w.put(w.cards.toMutableList().also { it.add(editing + 1, w.cards[editing]) }); editing++ },
        move = { by -> val to = editing + by; if (to in w.cards.indices) { w.put(w.cards.toMutableList().also { val x = it.removeAt(editing); it.add(to, x) }); editing = to } }, last = w.cards.lastIndex,
    ) { editing = -1; act.run { check() } }
    if (pasting) return PastePage({ pasting = false }) { p ->
        val new = cards(p)
        val empty = w.sets.all { it.second.isEmpty() }
        when {
            empty -> { w.sets = new; w.set = 0 }
            new.size == w.sets.size -> w.sets = w.sets.mapIndexed { i, s -> s.first to s.second + new[i].second }
            else -> w.put(w.cards + new.first().second)
        }
        pasting = false
        say("${count(new.sumOf { it.second.size }, "question")} added. Check the right answers.")
        act.run { check() }
    }

    androidx.activity.compose.BackHandler(w.changed) { leaving = true }
    Page(if (quickId == null) "Write a quick exam" else "Change the exam", { if (w.changed) leaving = true else back() }, bottom = {
        if (w.ready) SaveBar(w.wrong ?: if (w.published) "Save changes" else "Save", act.busy, w.wrong == null && (w.changed || w.id == null)) { if (w.published && w.column != savedColumn) moving = true else save() }
    }) { m ->
        LoadedPage(loaded, m) { (choices, _) ->
            if (!w.ready) return@LoadedPage Skeleton()
            CardList() {
                item { Field("Title", w.title, hint = if (w.title.isBlank()) "Like Quiz 2: Trees" else null) { w.title = it } }
                item { Choice(listOf(0 to "Questions", 1 to "Settings"), tab) { tab = it } }
                if (act.error != null) item { Wrong(act) }
                if (tab == 1) { settings(w, choices); return@CardList }
                if (w.locked) item { Quiet("Students have started, so the questions stay as they are.") }
                if (w.sets.size > 1) item { Choice(w.sets.mapIndexed { i, s -> i to "Set ${s.first}" }, w.set) { w.set = it } }
                w.problems.distinct().take(4).let { all -> if (all.isNotEmpty() && w.cards.isNotEmpty()) item { Block(color = MaterialTheme.colorScheme.warn.copy(alpha = 0.12f)) { Text("Before you can publish", fontWeight = FontWeight.SemiBold); all.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) } } } }
                if (w.cards.isEmpty()) item { Empty(Icons.Outlined.Quiz, "No questions yet", "Write them one by one, or paste many at once, also from a chatbot.") }
                else item { Quiet("${count(w.cards.size, "question")} · ${number(w.marks)} ${if (w.marks == 1.0) "mark" else "marks"}") }
                items(w.cards.size) { i ->
                    val c = w.cards[i]
                    Block(onClick = if (w.locked) null else ({ editing = i })) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            IconSpot(icon(c.type), size = 36)
                            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                                Text("${i + 1}. ${c.text.ifBlank { if (c.type == QuestionKind.PRACTICAL) topics.find { it.language == c.language && it.topic == c.topic }?.title ?: "Choose a topic" else "Nothing written yet" }}", fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                Quiet("${TYPES.first { it.first == c.type }.second} · ${number(c.points)} ${if (c.points == 1.0) "mark" else "marks"}")
                                c.right?.let { r -> c.options.getOrNull(r)?.let { Text("${'A' + r}. $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.good, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
                                c.problems.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                                c.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.warn) }
                            }
                        }
                    }
                }
                if (!w.locked) item {
                    Button({ adding = true }, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Add, null); Text("  Add a question") }
                    OutlinedButton({ pasting = true }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Paste many, or ask a chatbot") }
                    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        if (w.sets.size < 6 && w.cards.isNotEmpty()) Link("Add another set") { val name = ('A'..'Z').first { n -> w.sets.none { it.first == "$n" } }; w.sets = w.sets + ("$name" to w.cards); w.set = w.sets.lastIndex; say("Set $name starts as a copy. Each student gets one set.") }
                        if (w.sets.size > 1) Link("Delete set ${w.sets[w.set].first}") { val at = w.set; w.set = 0; w.sets = w.sets.filterIndexed { i, _ -> i != at } }
                    }
                }
            }
        }
    }
    if (adding) Sheet("Add a question", { adding = false }) {
        Items(*TYPES.map { (t, name, detail) -> Item(icon(t), name, detail) { adding = false; w.put(w.cards + fresh(t)); editing = w.cards.lastIndex } }.toTypedArray())
    }
    if (leaving) Ask("Leave without saving?", "What you changed in this exam is not saved.", "Leave", { leaving = false; back() }, { leaving = false })
    if (moving) Ask("Move the marks?", if (w.column == "none") "The scores leave their marks column now. Students keep seeing their score." else "Every paper handed in is written into the new column now and leaves the old one. A mark that is already there is put aside.", "Move them", { moving = false; save() }, { moving = false })
}

// ------------------------------------------------------------------ one question

/** Lines to type in, one for each, with one more always ready. */
@Composable
private fun Lines(label: String, all: List<String>, hint: String? = null, set: (List<String>) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val shown = all.dropLastWhile(String::isEmpty) + ""
    shown.forEachIndexed { i, t -> Field(if (i == 0) label else "Another", t, hint = if (i == shown.lastIndex) hint else null) { x -> set(shown.mapIndexed { k, was -> if (k == i) x else was }.dropLastWhile(String::isEmpty)) } }
}

@Composable
private fun CardPage(c: Card, n: Int, topics: List<QuickChoicesQuery.PracticalTopic>, set: (Card) -> Unit, remove: () -> Unit, copy: () -> Unit, move: (Int) -> Unit, last: Int, done: () -> Unit) {
    androidx.activity.compose.BackHandler { done() }
    var points by remember(n, c.type) { mutableStateOf(number(c.points)) }
    Page("Question $n", done, inner = true, actions = {
        IconButton({ move(-1) }, enabled = n > 1) { Icon(Icons.Outlined.ArrowUpward, "Move up") }
        IconButton({ move(1) }, enabled = n <= last) { Icon(Icons.Outlined.ArrowDownward, "Move down") }
    }, bottom = { SaveBar("Done", false) { done() } }) { m ->
        CardList(m) {
            item { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { IconSpot(icon(c.type), size = 36); Text(TYPES.first { it.first == c.type }.second, style = MaterialTheme.typography.titleMedium) } }
            if (c.type != QuestionKind.PRACTICAL) item { Field("Question", c.text, lines = 3, hint = "Maths between dollar signs: \$x^2\$") { set(c.copy(text = it)) } }
            item {
                Field("Marks", points, Modifier.width(140.dp), decimal = true, wrong = (typed(points) ?: 0.0) <= 0) { points = it; typed(it)?.takeIf { n -> n > 0 }?.let { n -> set(c.copy(points = n)) } }
            }
            when (c.type) {
                QuestionKind.CHOICE -> {
                    item { Quiet("Tap the circle of the right option.") }
                    items(c.options.size) { i ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(c.right == i, { set(c.copy(right = i)) }, Modifier.padding(end = 4.dp))
                            Field("Option ${'A' + i}", c.options[i], Modifier.weight(1f)) { x -> set(c.copy(options = c.options.mapIndexed { k, was -> if (k == i) x else was })) }
                            if (c.options.size > 2) IconButton({ set(c.copy(options = c.options.filterIndexed { k, _ -> k != i }, right = c.right?.let { r -> if (r == i) null else if (r > i) r - 1 else r })) }) { Icon(Icons.Outlined.Close, "Remove option ${'A' + i}") }
                        }
                    }
                    if (c.options.size < 8) item { Link("Add an option") { set(c.copy(options = c.options + "")) } }
                }
                QuestionKind.SHORT -> item { Lines("Accepted answer", c.accepted, "Every way of writing it that is right. Capitals don't matter.") { set(c.copy(accepted = it)) } }
                QuestionKind.WRITTEN -> {
                    item { Text("Key points", fontWeight = FontWeight.SemiBold); Quiet("What a good answer says, with marks for each. The website suggests a mark from them; you decide. Other ways to say it go after a |.") }
                    val rows = c.keys + ("" to 1.0)
                    items(rows.size) { i ->
                        val (text, p) = rows[i]
                        var mark by remember(n, i) { mutableStateOf(number(p)) }
                        fun put(t: String, x: Double) = set(c.copy(keys = rows.mapIndexed { k, was -> if (k == i) t to x else was }.filter { it.first.isNotBlank() }))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Field(if (i < c.keys.size) "Point ${i + 1}" else "Another point", text, Modifier.weight(1f)) { put(it, typed(mark) ?: 1.0) }
                            Field("Marks", mark, Modifier.width(92.dp), decimal = true, wrong = typed(mark) == null) { mark = it; typed(it)?.let { x -> put(text, x) } }
                        }
                    }
                    item { Field("A good answer (optional)", c.model, lines = 3, hint = "Students see it when the exam is over") { set(c.copy(model = it)) } }
                }
                QuestionKind.CODE -> {
                    item { Picker("Language", listOf("" to "The student chooses") + LANGUAGES, c.language.orEmpty()) { set(c.copy(language = it.ifEmpty { null })) } }
                    item { Field("A good answer (optional)", c.model, lines = 5) { set(c.copy(model = it)) } }
                    item { Lines("Must have", c.checks, "Parts of the code that earn the marks, like GROUP BY") { set(c.copy(checks = it)) } }
                    item { Lines("Must not have", c.avoid) { set(c.copy(avoid = it)) } }
                }
                else -> {
                    item { Choice(listOf("sql" to "SQL", "python" to "Python"), c.language ?: "sql") { if (it != c.language) set(c.copy(language = it, topic = null)) } }
                    item { Quiet("Everyone gets their own data. They can run their answer before handing in, and it is checked on data they don't see.") }
                    val mine = topics.filter { it.language == (c.language ?: "sql") }
                    items(mine.size, { mine[it].topic }) { i ->
                        val t = mine[i]
                        val on = c.topic == t.topic
                        Block(onClick = { set(c.copy(topic = t.topic, language = t.language)) }, color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) { Line(t.title, if (on) "Chosen" else "", detail = t.level.replaceFirstChar(Char::uppercase)) }
                    }
                }
            }
            item { Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { Link("Copy this question", copy); TextButton(remove, contentPadding = PaddingValues(0.dp)) { Text("Delete it", color = MaterialTheme.colorScheme.error) } } }
        }
    }
}

// ------------------------------------------------------------------ many at once

@Composable
private fun PastePage(back: () -> Unit, add: (PaperText) -> Unit) {
    val context = LocalContext.current
    val api = App.of(context).api
    val say = LocalSay.current
    val act = rememberAct()
    var text by rememberSaveable { mutableStateOf("") }
    var topic by rememberSaveable { mutableStateOf("") }
    val counts = rememberSaveable(saver = androidx.compose.runtime.saveable.listSaver({ it.toList() }, { it.toMutableStateList() })) { mutableStateListOf("10", "0", "0", "0") }
    var found by remember { mutableStateOf<PaperText?>(null) }
    var asking by rememberSaveable { mutableStateOf(false) }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    androidx.activity.compose.BackHandler { back() }
    fun read(t: String) { text = t; found = null; if (t.isNotBlank()) act.run { found = api.query(QuickCheckQuery(QuickPaperInput(text = Optional.present(t)))).quickPaperCheck.paperText } }
    val n = found?.sets?.sumOf { it.questions.size } ?: 0
    Page("Many at once", back, inner = true, bottom = {
        if (n > 0) SaveBar("Add ${count(n, "question")}", act.busy) { add(found!!) } else SaveBar("Read the questions", act.busy, text.isNotBlank()) { read(text) }
    }) { m ->
        CardList(m) {
            if (act.error != null) item { Wrong(act) }
            item {
                Block {
                    Text("1. Ask a chatbot", style = MaterialTheme.typography.titleMedium)
                    Quiet("Copy a request that makes ChatGPT, Claude or another chatbot answer in the form this page reads. Have your own questions already? Go to 2.")
                    if (!asking) Link("Write the request") { asking = true }
                    else {
                        Field("What about?", topic, lines = 2, hint = "Topics, chapter, or paste your syllabus") { topic = it }
                        listOf("Multiple choice", "Short", "Written", "Code").zip(counts.indices).chunked(2).forEach { pair -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { pair.forEach { (label, i) -> Field(label, counts[i], Modifier.weight(1f), decimal = true) { counts[i] = it.filter(Char::isDigit).take(2) } } } }
                        Button({ act.run { val k = counts.map { it.toIntOrNull() ?: 0 }; val ask = api.query(QuickPromptQuery(topic.trim(), k[0], k[1], k[2], k[3], Optional.absent(), 1)).quickExamPrompt; clipboard.setPrimaryClip(ClipData.newPlainText("Request", ask)); say("Copied. Paste it into your chatbot.") } }, Modifier.fillMaxWidth(), topic.isNotBlank() && !act.busy && counts.any { (it.toIntOrNull() ?: 0) > 0 }) { Text("Copy the request") }
                    }
                }
            }
            item {
                Block {
                    Text("2. Paste the questions", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton({ val t = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty(); if (t.isBlank()) say("Nothing is copied") else read(t) }, Modifier.fillMaxWidth(), !act.busy) { Icon(Icons.Outlined.ContentPaste, null); Text("  Paste") }
                    Field("Questions", text, lines = 8, hint = if (text.isEmpty()) "1. First in, first out?\nA. Stack\nB. Queue\nAnswer Key:\n1. B" else null) { text = it; found = null }
                }
            }
            found?.let { f ->
                item { Text(if (n == 0) "No questions were found in it" else "Found ${count(n, "question")}", style = MaterialTheme.typography.titleMedium); f.problems.forEach { Text(it, color = MaterialTheme.colorScheme.warn, style = MaterialTheme.typography.bodyMedium) } }
                val all = f.sets.flatMap { it.questions }
                items(all.size) { i -> val q = all[i]; Block { Text("${i + 1}. ${q.text}", fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis); q.right?.let { r -> Text("${'A' + r}. ${q.options.getOrNull(r)}", color = MaterialTheme.colorScheme.good) }; q.problems.forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) } } }
            }
        }
    }
}

// ------------------------------------------------------------------ settings

/** A day, then a time; empty means no limit. */
@Composable
private fun When(label: String, value: String?, none: String, set: (String?) -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(label, fontWeight = FontWeight.Medium); Quiet(value?.let(::moment) ?: none) }
        if (value != null) TextButton({ set(null) }) { Text("Clear") }
        TextButton({
            val zone = ZoneId.systemDefault()
            val at = value?.let { Instant.parse(it).atZone(zone).toLocalDateTime() } ?: LocalDateTime.now().plusHours(1).withMinute(0)
            DatePickerDialog(context, { _, y, mo, d -> TimePickerDialog(context, { _, h, mi -> set(LocalDateTime.of(y, mo + 1, d, h, mi).atZone(zone).toInstant().toString()) }, at.hour, at.minute, DateFormat.is24HourFormat(context)).show() }, at.year, at.monthValue - 1, at.dayOfMonth).show()
        }) { Text(if (value == null) "Set" else "Change") }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.settings(w: Writing, d: QuickChoicesQuery.Data) {
    val exams = d.course?.exams.orEmpty().filter { !it.inProject }
    val students = d.course?.students.orEmpty().map { it.student.studentFields }.filter { !it.withdrawn }
    item { Heading("Time") }
    item {
        Block {
            Field("Minutes", w.minutes, Modifier.width(140.dp), decimal = true, wrong = w.minutes.toIntOrNull() !in 1..600) { w.minutes = it.filter(Char::isDigit).take(3) }
            When("Opens", w.opens, "As soon as you publish it") { w.opens = it }
            When("Closes", w.closes, "When you close it") { w.closes = it }
        }
    }
    item { Heading("Marks") }
    item {
        Block {
            Picker("Marks go into", listOf("new" to "A new marks column") + exams.map { it.id to "${it.name} (/${number(it.outOf)})" } + ("none" to "Nowhere: practice"), w.column) { w.column = it }
            if (w.column == "new") Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Its name", w.newName, Modifier.weight(1.6f), hint = if (w.newName.isBlank()) w.title.ifBlank { "The title" } else null) { w.newName = it }
                Field("Out of", w.newOutOf, Modifier.weight(1f), decimal = true, hint = if (w.newOutOf.isBlank()) number(w.marks) else null) { w.newOutOf = it }
            }
            Quiet(if (w.column == "none") "Students see their score; it is not a mark." else "The score is scaled to what the column is out of.")
            Toggle("Count suggested marks at once", w.trust, "Written and code answers; otherwise they wait for you") { w.trust = it }
        }
    }
    item { Heading("Fair play") }
    item {
        Block {
            Toggle("Shuffle the questions", w.shuffleQuestions) { w.shuffleQuestions = it }
            Toggle("Shuffle the options", w.shuffleOptions) { w.shuffleOptions = it }
            Toggle("Stay in the exam", w.staysOpen, "Leaving the exam is recorded, with for how long") { w.staysOpen = it }
            Toggle("AI guard", w.guarded, "The paper tells an AI assistant shown a photo of it not to help") { w.guarded = it }
            Toggle("Counts as attendance", w.attendance, "Taking it marks them present that day") { w.attendance = it }
        }
    }
    item { Heading("Who takes it") }
    item { Choice(listOf(true to "Everyone", false to "Some students"), w.only == null) { all -> w.only = if (all) null else w.only ?: emptyList() } }
    item { Field("Instructions (optional)", w.instructions, lines = 3) { w.instructions = it } }
    item { Quiet(if (w.only == null) "Tap a student to give them extra time." else "${count(w.only!!.size, "student")} chosen. Tap the clock for extra time.") }
    items(students.size, { students[it].recordId }) { i ->
        val s = students[i]
        val extra = w.extra[s.recordId] ?: 0
        val more = { w.extra = when (extra) { 0 -> w.extra + (s.recordId to 5); 5 -> w.extra + (s.recordId to 10); 10 -> w.extra + (s.recordId to 15); 15 -> w.extra + (s.recordId to 30); else -> w.extra - s.recordId } }
        Row(Modifier.fillMaxWidth().then(w.only?.let { only -> Modifier.toggleable(s.recordId in only, role = Role.Checkbox) { w.only = if (it) only + s.recordId else only - s.recordId } } ?: Modifier), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            w.only?.let { Checkbox(s.recordId in it, null) }
            Column(Modifier.weight(1f)) { Text(s.name); Quiet(s.studentId) }
            TextButton(more) { Icon(Icons.Outlined.MoreTime, "Extra time for ${s.name}", Modifier.size(20.dp)); if (extra > 0) Text("  +$extra min") }
        }
    }
}
