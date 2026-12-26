package bd.edu.ulab.mms.ui.student

import bd.edu.ulab.mms.ui.Raw
import bd.edu.ulab.mms.data.tr
import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import bd.edu.ulab.mms.ui.Icon
import bd.edu.ulab.mms.ui.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.ApiException
import bd.edu.ulab.mms.data.MyAnswer
import bd.edu.ulab.mms.data.Piece
import bd.edu.ulab.mms.data.calculate
import bd.edu.ulab.mms.data.calculated
import bd.edu.ulab.mms.data.sharedFile
import bd.edu.ulab.mms.graphql.fragment.Sitting
import bd.edu.ulab.mms.ui.*
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.OutlinedButton
import bd.edu.ulab.mms.ui.TextBox
import bd.edu.ulab.mms.ui.typing
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject

val LANGUAGES = listOf("sql" to "SQL", "python" to "Python", "php" to "PHP", "c" to "C", "cpp" to "C++", "java" to "Java", "javascript" to "JavaScript")

/** What went in at once between two versions of a text. */
private fun added(old: String, new: String): String {
    val start = old.commonPrefixWith(new).length
    val end = old.drop(start).commonSuffixWith(new.drop(start)).length
    return new.substring(start, new.length - end)
}

/**
 * The teacher sees how often something was pasted, as on the website. A long piece at once can also be
 * dictation or a keyboard's suggestion, so it only counts when it is what was copied.
 */
private fun MyAnswer.pastedInto(context: Context, old: String, new: String): MyAnswer {
    val piece = added(old, new).trim()
    if (piece.length < 25) return this
    val copied = runCatching { (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() }.getOrNull().orEmpty()
    fun flat(s: String) = s.replace(Regex("\\s+"), " ").trim()
    return if (flat(piece).let { it.isNotEmpty() && it in flat(copied) }) copy(pastes = pastes + 1, pasted = pasted + piece.length) else this
}

private val Plain = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false)

@Composable
fun ShortAnswer(a: MyAnswer, change: (MyAnswer) -> Unit) {
    val context = LocalContext.current
    val now = a.text.orEmpty()
    TextBox(now, { new -> change(a.pastedInto(context, now, new).copy(text = new)) }, "Your answer", longest = 500, keyboardOptions = Plain)
}

private const val LONGEST_CODE = 50_000
private val SYMBOLS = listOf("Tab" to "    ", "( )" to "()", "[ ]" to "[]", "{ }" to "{}", "=" to "=", "'" to "'", "\"" to "\"", ":" to ":", ";" to ";", "<" to "<", ">" to ">", "*" to "*", "_" to "_")

@Composable
private fun CodeBox(a: MyAnswer, now: String, change: (MyAnswer) -> Unit) {
    val context = LocalContext.current
    val field = typing(now) { new -> change(a.pastedInto(context, now, new).copy(code = new)) }
    // What a phone's keyboard hides behind two taps, put where the cursor is. Above the code, so the keyboard doesn't cover it.
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
        SYMBOLS.forEach { (label, put) ->
            FilledTonalButton({
                val inside = put.length == 2
                if (field.text.length + put.length <= LONGEST_CODE) field.edit { val from = selection.min; replace(from, selection.max, put); selection = TextRange(from + if (inside) 1 else put.length) }
            }, contentPadding = PaddingValues(horizontal = 14.dp), shape = corner(10.dp)) { Text(label, fontFamily = FontFamily.Monospace) }
        }
    }
    OutlinedTextField(
        field, Modifier.fillMaxWidth(), label = { Text("Your code") }, lineLimits = TextFieldLineLimits.MultiLine(8), inputTransformation = InputTransformation.maxLength(LONGEST_CODE),
        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 20.sp), keyboardOptions = Plain,
    )
}

@Composable
fun CodeAnswer(a: MyAnswer, language: String?, change: (MyAnswer) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (language == null) Picker("Language", listOf("" to "Choose") + LANGUAGES, a.language.orEmpty()) { change(a.copy(language = it.ifEmpty { null })) }
    else Tag(LANGUAGES.find { it.first == language }?.second ?: language)
    CodeBox(a, a.code.orEmpty(), change)
    Quiet("Your code is read and marked, not run.")
}

@Composable
fun Mono(text: String, modifier: Modifier = Modifier) = Raw(text, modifier.fillMaxWidth().clip(corner(10.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(12.dp), fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp)

// ------------------------------------------------------------------ written answers

/** Words and pictures under each other. */
@Composable
fun WrittenAnswer(exam: String, a: MyAnswer, picking: () -> Unit, picked: () -> Unit, change: (MyAnswer, Boolean) -> Unit) {
    val context = LocalContext.current
    val app = App.of(context)
    val act = rememberAct()
    val latest by rememberUpdatedState(a)
    val send by rememberUpdatedState(change)
    val pieces = a.pieces?.ifEmpty { null } ?: listOf(Piece(text = ""))
    var asking by rememberSaveable { mutableStateOf(false) }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }

    fun add(uri: Uri) = act.run {
        val (bytes, type) = readPhoto(context, uri)
        val id = app.api.upload("/api/app/files?file=exam-picture&id=$exam", bytes, type).getString("id")
        val now = latest.pieces.orEmpty().dropLastWhile { it.text != null && it.kept == null && it.text.isBlank() }
        send(latest.copy(pieces = now + Piece(picture = id) + Piece(text = "")), false)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> picked(); uri?.let(::add) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> picked(); if (ok) photo?.let { add(Uri.parse(it)) } }
    fun shoot() {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", sharedFile(context, "exam-photo.jpg"))
        photo = uri.toString()
        picking()
        try { camera.launch(uri) } catch (_: android.content.ActivityNotFoundException) { picked(); act.error = ApiException("There is no camera app on this phone.") }
    }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> picked(); if (ok) shoot() else act.error = ApiException("The camera isn't allowed. Choose a picture instead.") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        pieces.forEachIndexed { i, p ->
            fun remove() = change(a.copy(pieces = pieces.filterIndexed { k, _ -> k != i }), false)
            when {
                p.kept != null -> Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) { Quiet("Written on the website"); Text(p.text.orEmpty()) }
                    IconButton({ remove() }) { Icon(Icons.Outlined.Close, "Remove this part") }
                }
                p.picture != null -> Box {
                    ExamPicture(p.picture)
                    FilledTonalIconButton({ remove() }, Modifier.align(Alignment.TopEnd).padding(6.dp)) { Icon(Icons.Outlined.Close, "Remove the picture") }
                }
                else -> TextBox(
                    p.text.orEmpty(), { new -> change(a.pastedInto(context, p.text.orEmpty(), new).copy(pieces = pieces.mapIndexed { k, x -> if (k == i) x.copy(text = new) else x }), true) },
                    if (i == 0) "Your answer" else "More text", lines = if (pieces.size == 1) 8 else 3, longest = 60_000, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
        }
        Wrong(act)
        val pictures = pieces.count { it.picture != null }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton({ asking = true }, enabled = !act.busy && pictures < 20) { Icon(Icons.Outlined.AddAPhoto, null, Modifier.size(20.dp)); Text(if (act.busy) "  Adding…" else "  Add a picture") }
            val words = pieces.sumOf { it.text.orEmpty().split(Regex("\\s+")).count(String::isNotEmpty) }
            Quiet(count(words, "word"))
        }
    }
    if (asking) Sheet("Add a picture", { asking = false }) {
        Quiet("Of a drawing or work on paper. This doesn't count as leaving the exam.")
        Button({
            asking = false
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) shoot() else { picking(); allow.launch(Manifest.permission.CAMERA) }
        }, Modifier.fillMaxWidth()) { Text("Take a photo") }
        OutlinedButton({ asking = false; picking(); gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth()) { Text("Choose from the phone") }
    }
}

// ------------------------------------------------------------------ practical questions

/** The website's code runner in a page nobody sees: it runs only what the student wrote, in a worker cut off from the network. */
class Runner(private val view: WebView) {
    private val waiting = HashMap<Int, (String) -> Unit>()
    private var last = 0

    // Not the view's own post(): that waits until a view is on the screen, and this one never is.
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    inner class Bridge {
        @JavascriptInterface
        fun done(id: Int, result: String) { main.post { waiting.remove(id)?.invoke(result) } }
    }

    suspend fun run(language: String, data: String, code: String): JSONObject = suspendCancellableCoroutine { go ->
        val id = ++last
        waiting[id] = { if (go.isActive) go.resume(JSONObject(it)) }
        go.invokeOnCancellation { main.post { waiting.remove(id) } }
        // JSON is also a JavaScript value; the strings are quoted as JSON strings.
        view.evaluateJavascript("run($id, ${JSONObject.quote(language)}, ${data.replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")}, ${JSONObject.quote(code)})", null)
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun rememberRunner(needed: Boolean): Runner? {
    val context = LocalContext.current
    if (!needed) return null
    val view = remember { WebView(context.applicationContext) }
    val runner = remember {
        view.settings.apply { javaScriptEnabled = true; allowFileAccess = false; allowContentAccess = false }
        Runner(view).also {
            view.addJavascriptInterface(it.Bridge(), "App")
            val page = context.assets.open("exam/runner.html").bufferedReader().use { r -> r.readText() }
            view.loadDataWithBaseURL("${App.of(context).session.server}/practical/", page, "text/html", "utf-8", null)
        }
    }
    DisposableEffect(Unit) { onDispose { view.destroy() } }
    return runner
}

@Composable
private fun Table(name: String?, columns: List<String>, rows: List<List<String?>>) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if (name != null) Raw(name, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
    Row(Modifier.fillMaxWidth().clip(corner(10.dp)).background(MaterialTheme.colorScheme.surfaceContainer).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 8.dp)) {
        columns.forEachIndexed { c, title ->
            Column(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                rows.forEach { r -> val v = r.getOrNull(c); Raw(v ?: "NULL", fontFamily = FontFamily.Monospace, fontSize = 13.sp, maxLines = 1, color = if (v == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface) }
            }
        }
    }
}

private fun JSONArray.strings() = List(length()) { if (isNull(it)) null else getString(it) }

@Composable
fun PracticalAnswer(p: Sitting.Practical, a: MyAnswer, runner: Runner?, change: (MyAnswer) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val act = rememberAct()
    var result by remember { mutableStateOf<JSONObject?>(null) }
    RichText(p.prompt.rich, style = MaterialTheme.typography.bodyLarge)
    p.tables.forEach { Table(it.name, it.columns, it.rows) }
    if (p.examples.isNotEmpty()) Mono(p.examples.joinToString("\n") { "${it.call}  →  ${it.expected}" })
    val code = a.code ?: p.starter
    CodeBox(a, code, change)
    Button({ act.run { result = null; result = runner?.run(p.language, p.run, code) } }, Modifier.fillMaxWidth(), !act.busy && code.isNotBlank() && runner != null) {
        Icon(Icons.Outlined.PlayArrow, null); Text(if (act.busy) "  Running… the first time takes a while" else if (p.language == "sql") "  Run the query" else "  Run the examples")
    }
    Quiet("Try it as often as you like. It is marked after you hand in, also on data you don't see.")
    result?.let { r ->
        val error = r.optString("error")
        when {
            error.isNotEmpty() -> Mono(error, Modifier.semantics { contentDescription = tr("It did not run: $error") })
            r.has("columns") -> {
                val columns = r.getJSONArray("columns").strings().map { it.orEmpty() }
                if (columns.isEmpty()) Quiet("The query ran, but returned no table.")
                else { val rows = r.getJSONArray("rows").let { all -> List(all.length()) { all.getJSONArray(it).strings() } }; Table("Your result", columns, rows); val n = r.getInt("count"); Quiet(if (n > rows.size) "The first ${rows.size} of $n rows" else count(n, "row")) }
            }
            else -> {
                val all = r.getJSONArray("results").let { x -> List(x.length()) { x.getJSONObject(it) } }
                val right = all.count { it.getBoolean("right") }
                Text("$right of ${all.size} examples right", fontWeight = FontWeight.SemiBold, color = if (right == all.size) MaterialTheme.colorScheme.good else MaterialTheme.colorScheme.warn)
                all.forEachIndexed { i, x -> val e = p.examples[i]; Mono("${if (x.getBoolean("right")) "✓" else "✗"} ${e.call} → ${x.getString("gave")}${if (x.getBoolean("right") || x.getBoolean("raised")) "" else "\n  expected ${e.expected}"}") }
            }
        }
        r.optString("printed").takeIf { it.isNotBlank() }?.let { Quiet("What it printed"); Mono(it.take(5000)) }
    }
}

// ------------------------------------------------------------------ calculator

private val KEYS = listOf(
    listOf("sin(", "cos(", "tan(", "π", "e"), listOf("ln(", "log(", "√", "^", "!"), listOf("(", ")", "%", "⌫", "C"),
    listOf("7", "8", "9", "÷", "asin("), listOf("4", "5", "6", "×", "acos("), listOf("1", "2", "3", "−", "atan("), listOf("0", ".", "ans", "+", "="),
)

/** In the exam because leaving it for the phone's own would count. */
@Composable
fun Calculator() {
    var text by rememberSaveable { mutableStateOf("") }
    var degrees by rememberSaveable { mutableStateOf(true) }
    var answer by rememberSaveable { mutableDoubleStateOf(0.0) }
    var done by rememberSaveable { mutableStateOf(false) }
    val now = calculate(text, degrees, answer)
    Column(Modifier.fillMaxWidth().clip(corner(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp), horizontalAlignment = Alignment.End) {
        Text(text.ifEmpty { "0" }, fontSize = 22.sp, lineHeight = 28.sp, textAlign = TextAlign.End)
        Text(if (now != null) "= ${calculated(now)}" else if (done) "Not a sum" else " ", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
    }
    Choice(listOf(true to "Degrees", false to "Radians"), degrees) { degrees = it }
    KEYS.forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { k ->
                val strong = k == "="
                Surface(
                    onClick = {
                        val was = done
                        done = false
                        when (k) {
                            "C" -> text = ""
                            "⌫" -> text = text.replace(Regex("(asin\\(|acos\\(|atan\\(|sin\\(|cos\\(|tan\\(|log\\(|ln\\(|ans|.)$"), "")
                            "=" -> { done = true; if (now != null) { answer = now; text = calculated(now) } }
                            // After "=", a number starts the next sum and an operator goes on with this one.
                            else -> text = (if (was && (k[0].isLetterOrDigit() || k == "." || k == "√")) "" else text) + k
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp).semantics { contentDescription = when (k) { "⌫" -> tr("Delete"); "C" -> tr("Clear"); "=" -> tr("Equals"); else -> k.trimEnd('(') } },
                    shape = corner(12.dp), color = if (strong) MaterialTheme.colorScheme.primary else if (k[0].isDigit() || k == ".") MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = if (strong) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                ) { Box(contentAlignment = Alignment.Center) { Text(if (k == "ans") "Ans" else if (k.length > 1) k.trimEnd('(') else k, fontWeight = FontWeight.Medium) } }
            }
        }
    }
}
