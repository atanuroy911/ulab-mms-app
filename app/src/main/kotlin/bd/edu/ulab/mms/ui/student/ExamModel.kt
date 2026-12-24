package bd.edu.ulab.mms.ui.student

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bd.edu.ulab.mms.data.Api
import bd.edu.ulab.mms.data.ApiException
import bd.edu.ulab.mms.data.ExamAnswers
import bd.edu.ulab.mms.data.MyAnswer
import bd.edu.ulab.mms.graphql.AnswerMyExamMutation
import bd.edu.ulab.mms.graphql.LeftMyExamMutation
import bd.edu.ulab.mms.graphql.MyExamQuery
import bd.edu.ulab.mms.graphql.StartMyExamMutation
import bd.edu.ulab.mms.graphql.SubmitMyExamMutation
import bd.edu.ulab.mms.graphql.fragment.Sitting
import java.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private const val PAUSE = 1_200L // Typing has stopped,
private const val AT_MOST = 8_000L // or has gone on for this long: save.
private const val RETRY = 4_000L
private const val PICTURE_TIME = 90_000L

private fun now() = SystemClock.elapsedRealtime()

/**
 * One student's quick exam. The server deals the paper, keeps the clock and decides what is accepted, exactly
 * as for the website; this saves every answer as it is given, hands the paper in when the time is up, and says
 * when the student left the exam and came back.
 */
class ExamModel(private val api: Api, private val store: ExamAnswers, private val id: String) : ViewModel() {
    var sitting by mutableStateOf<Sitting?>(null)
        private set
    /** Why there is nothing to show, or why the last button did not work. */
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
        private set
    /** Why the latest answers are not saved yet. */
    var trouble by mutableStateOf<String?>(null)
        private set
    var endsAt = 0L
        private set
    var at by mutableIntStateOf(0)
    val answers = mutableStateMapOf<Int, MyAnswer>()
    val flagged = mutableStateListOf<Int>()
    private val unsaved = mutableStateListOf<Int>()
    val allSaved get() = unsaved.isEmpty()

    /** Away from the paper since then: it waits under a "come back" page. */
    var away by mutableStateOf<Long?>(null)
        private set
    var timesAway by mutableIntStateOf(0)
        private set

    val writing get() = sitting?.paper?.let { !it.submitted && it.cancelled == null } == true
    val guardedPaper get() = writing && sitting?.let { it.staysOpen || it.guarded } == true

    private val typedAt = HashMap<Int, Long>()
    private val confirmed = HashMap<Int, MyAnswer>()
    private val workers = HashMap<Int, Job>()
    private var hurry = false
    private var clock: Job? = null
    private val telling = Mutex()
    private var untold = false
    private var pickingSince: Long? = null

    init { load() }

    fun load() = act { accept(api.query(MyExamQuery(id)).myQuickExam.sitting, resumed = true) }

    fun start() = act { accept(api.change(StartMyExamMutation(id)).startMyQuickExam.sitting, resumed = false) }

    private fun act(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch { try { block() } catch (e: ApiException) { error = e.message } finally { busy = false } }
    }

    private fun accept(s: Sitting, resumed: Boolean) {
        val before = writing
        sitting = s
        val p = s.paper ?: return
        timesAway = p.timesAway
        clock?.cancel()
        if (!writing) {
            away = null
            unsaved.clear()
            workers.values.forEach { it.cancel() }
            workers.clear()
            store.forget(id, s.studentId)
            answers.clear()
            return
        }
        val server = Instant.parse(p.serverNow).toEpochMilli()
        endsAt = now() + Instant.parse(p.deadline).toEpochMilli() - server
        if (!before) p.questions.forEach { q ->
            val saved = MyAnswer.of(q.answer)
            // Written here but never confirmed by the server: it was lost with the connection or the app.
            val kept = store.kept(id, s.studentId, q.position, saved)
            confirmed[q.position] = saved
            answers[q.position] = kept ?: saved
            if (kept != null) push(q.position)
        }
        // The exam was open and this app was not on it: that is having left, as on the website.
        if (resumed && !before && s.staysOpen) {
            val since = p.awaySince?.let { now() - (server - Instant.parse(it).toEpochMilli()) }
            if (since != null) away = since else left()
        }
        clock = viewModelScope.launch {
            while (now() < endsAt) delay((endsAt - now()).coerceIn(50, 1_000))
            timeUp()
        }
    }

    // ------------------------------------------------------------------ answers

    /** typing: more is probably coming, so wait for a pause. */
    fun answer(position: Int, a: MyAnswer, typing: Boolean) {
        if (!writing || answers[position] == a) return
        answers[position] = a
        store.keep(id, sitting!!.studentId, position, a, confirmed[position] ?: MyAnswer())
        typedAt[position] = if (typing) now() else 0
        push(position)
    }

    private fun push(position: Int) {
        if (position !in unsaved) unsaved += position
        if (workers[position]?.isActive != true) workers[position] = viewModelScope.launch { save(position) }
    }

    private suspend fun save(position: Int) {
        var first = now()
        while (true) {
            while (!hurry && now() - (typedAt[position] ?: 0) < PAUSE && now() - first < AT_MOST) delay(100)
            val a = answers[position] ?: return
            try {
                api.change(AnswerMyExamMutation(id, position, a.input()))
                trouble = null
                confirmed[position] = a
                if (answers[position] == a) {
                    unsaved -= position
                    store.saved(id, sitting?.studentId.orEmpty(), position)
                    return
                }
                first = now()
            } catch (e: ApiException) {
                // In already, or cancelled: show what the server says about the paper.
                if (e.code == "CONFLICT") { viewModelScope.launch { look() }; return }
                trouble = e.message
                // Refused rather than not reached: the same again would be refused too. The next change tries again.
                if (e.code != null && !e.offline) return
                delay(RETRY)
            }
        }
    }

    private suspend fun look() { try { accept(api.query(MyExamQuery(id)).myQuickExam.sitting, resumed = false) } catch (e: ApiException) { trouble = e.message } }

    private suspend fun flush(ms: Long) {
        hurry = true
        unsaved.toList().forEach(::push)
        withTimeoutOrNull(ms) { workers.values.toList().joinAll() }
        hurry = false
    }

    /** Going back from an exam that allows it, with the last words saved. */
    fun leave(then: () -> Unit) { viewModelScope.launch { if (!allSaved) flush(3_000); then() } }

    // ------------------------------------------------------------------ handing in

    fun handIn() = act {
        flush(20_000)
        if (writing && unsaved.isNotEmpty()) throw ApiException("Not every answer is saved yet: ${trouble ?: "no answer from the website"} Try again in a moment.")
        if (writing) accept(api.change(SubmitMyExamMutation(id)).submitMyQuickExam.sitting, resumed = false)
    }

    private suspend fun timeUp() {
        while (busy) delay(200)
        busy = true
        try {
            // The server still takes an answer for a few seconds after the end.
            flush(12_000)
            // Without a connection: the server closes the paper by itself with what it has; keep asking for the result.
            while (writing) {
                try { return accept(api.change(SubmitMyExamMutation(id)).submitMyQuickExam.sitting, resumed = false) } catch (e: ApiException) {
                    trouble = e.message
                    if (e.code == "CONFLICT") look()
                    if (writing) delay(RETRY)
                }
            }
        } finally {
            busy = false
        }
    }

    // ------------------------------------------------------------------ leaving

    fun left() {
        if (!writing || sitting?.staysOpen != true || away != null) return
        if (pickingSince != null) return
        away = now()
        timesAway++
        untold = true
        viewModelScope.launch { tell(back = false) }
    }

    fun comeBack() {
        if (away == null) return
        away = null
        viewModelScope.launch {
            // Never in the way of writing: said as soon as there is a connection.
            while (writing && away == null && !tell(back = true)) delay(RETRY)
        }
    }

    private suspend fun tell(back: Boolean): Boolean = telling.withLock {
        try {
            if (untold) { api.change(LeftMyExamMutation(id, false)); untold = false }
            if (back) api.change(LeftMyExamMutation(id, true))
            true
        } catch (e: ApiException) {
            !e.offline
        }
    }

    /** Choosing a picture is another app too, but not leaving - unless it takes far too long. */
    fun picking() { pickingSince = now() }
    fun picked() {
        val since = pickingSince ?: return
        pickingSince = null
        if (now() - since > PICTURE_TIME) left()
    }
}
