package bd.edu.ulab.mms.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.graphql.ClassDayRecordsQuery
import bd.edu.ulab.mms.graphql.CloseClassMutation
import bd.edu.ulab.mms.graphql.CourseClassesQuery
import bd.edu.ulab.mms.graphql.ExamMarksQuery
import bd.edu.ulab.mms.graphql.SaveMarksMutation
import bd.edu.ulab.mms.graphql.SetAttendanceForAllMutation
import bd.edu.ulab.mms.graphql.SetAttendanceMutation
import bd.edu.ulab.mms.graphql.StartClassMutation
import bd.edu.ulab.mms.graphql.type.AttendanceStatus
import bd.edu.ulab.mms.graphql.type.MarkInput
import bd.edu.ulab.mms.graphql.type.Role
import com.apollographql.apollo.api.Optional
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** A mark typed without a connection. [was]: what the server had then, so a mark changed by somebody else meanwhile is noticed. */
data class UnsentMark(
    val recordId: String, val name: String, val boxes: List<String>, val was: List<String>, val wasMark: Double?,
    /** Changed meanwhile: what is there now. The teacher decides. */
    val theirs: List<String>? = null, val theirMark: Double? = null,
    /** Refused, and why. */
    val problem: String? = null,
) {
    val stuck get() = theirs != null || problem != null
}

data class UnsentExam(val courseId: String, val examId: String, val name: String, val cos: Int, val outOf: Double, val questions: Int, val marks: List<UnsentMark>)

/** Attendance taken by hand without a connection. [statuses] by student record; whoever is missing is absent. */
data class UnsentClass(
    val courseId: String, val course: String, val day: String, val statuses: Map<String, AttendanceStatus>,
    /** The teacher is finished with it; until then it only stays on the phone. */
    val ready: Boolean = false,
    /** The class made for it on the server, if sending was cut off in between. */
    val classId: String? = null,
    /** That day is recorded already: true once the teacher said to replace it. */
    val taken: Boolean = false, val replace: Boolean = false,
    val problem: String? = null,
) {
    val stuck get() = taken && !replace || problem != null
}

data class UnsentAll(val exams: List<UnsentExam> = emptyList(), val classes: List<UnsentClass> = emptyList()) {
    val marks get() = exams.sumOf { it.marks.size }
    val empty get() = exams.isEmpty() && classes.isEmpty()
    val sendable get() = exams.any { e -> e.marks.any { !it.stuck } } || classes.any { it.ready && !it.stuck }
    val stuck get() = exams.sumOf { e -> e.marks.count { it.stuck } } + classes.count { it.stuck }
}

enum class Judged { DONE, SEND, CLASH }

/** What to do with a waiting mark, now that the server's own is known ([now], [nowMark]). */
fun judge(m: UnsentMark, now: List<String>, nowMark: Double?, cos: Int, outOf: Double, questions: Int): Judged {
    fun same(a: List<String>, b: List<String>): Boolean {
        val x = MarkEntry.read(a, cos, outOf, questions)
        return if (x is MarkEntry.Wrong) a == b else x == MarkEntry.read(b, cos, outOf, questions)
    }
    // Sent before, and only the answer was lost. An emptied box is done only when there really is no mark: some have a total without COs.
    if (same(m.boxes, now) && (MarkEntry.read(m.boxes, cos, outOf, questions) != MarkEntry.Clear || nowMark == null)) return Judged.DONE
    return if (m.wasMark == nowMark && same(m.was, now)) Judged.SEND else Judged.CLASH
}

fun markInput(recordId: String, x: MarkEntry): MarkInput? = when (x) {
    is MarkEntry.Mark -> MarkInput(studentRecordId = recordId, mark = Optional.present(x.total), coMarks = Optional.presentIfNotNull(x.cos), nonCoMark = Optional.presentIfNotNull(x.nonCo), questionMarks = Optional.presentIfNotNull(x.questions))
    MarkEntry.Clear -> MarkInput(studentRecordId = recordId, clear = Optional.present(true))
    is MarkEntry.Wrong -> null
}

/** The status most of them have goes to everyone at once, the rest one by one. */
fun plan(all: List<String>, statuses: Map<String, AttendanceStatus>): Pair<AttendanceStatus, Map<String, AttendanceStatus>> {
    val full = all.associateWith { statuses[it] ?: AttendanceStatus.ABSENT }
    val most = AttendanceStatus.entries.maxBy { s -> full.values.count { it == s } }
    return most to full.filterValues { it != most }
}

/**
 * Marks and attendance waiting for a connection: encrypted, on this phone only. They stay through an update, which signs out, and go
 * when the person signs out themselves or somebody else signs in.
 */
class Unsent(private val context: Context, private val session: SessionStore, private val api: Api) {
    private val file = File(context.noBackupFilesDir, "unsent")
    private val _all = MutableStateFlow(UnsentAll())
    val all: StateFlow<UnsentAll> = _all
    private var owner: String? = null
    private val sending = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Whoever is signed in now: their own work comes back, anybody else's is deleted. */
    @Synchronized
    fun belongsTo(person: Person?) {
        val name = person?.takeIf { it.role == Role.TEACHER }?.name
        // Renamed in the app: still the same person, who was never signed out in between.
        if (name != null && owner != null && owner != name) { owner = name; write(_all.value); return }
        if (person != null && name == null) { owner = null; forget(); return }
        if (name == owner) return
        owner = name
        if (person == null) { _all.value = UnsentAll(); return }
        val kept = runCatching { session.unseal(file.readText())?.let(::JSONObject) }.getOrNull()
        if (name != null && kept?.optString("owner") == name) { _all.value = read(kept); schedule() }
        else file.delete()
    }

    @Synchronized
    fun forget() { file.delete(); _all.value = UnsentAll() }

    @Synchronized
    private fun write(now: UnsentAll) {
        val name = owner ?: return
        _all.value = now
        if (now.empty) { file.delete(); return }
        val part = File(file.path + ".part")
        part.writeText(session.seal(json(now).put("owner", name).toString()))
        if (!part.renameTo(file)) { file.delete(); part.renameTo(file) }
    }

    @Synchronized
    private fun change(f: (UnsentAll) -> UnsentAll) = write(f(_all.value))

    private fun UnsentAll.tidy() = copy(exams = exams.filter { it.marks.isNotEmpty() })
    private fun changeMark(examId: String, recordId: String, f: (UnsentMark) -> UnsentMark?) =
        change { a -> a.copy(exams = a.exams.map { e -> if (e.examId != examId) e else e.copy(marks = e.marks.mapNotNull { if (it.recordId == recordId) f(it) else it }) }).tidy() }
    private fun changeClass(courseId: String, day: String, f: (UnsentClass) -> UnsentClass?) =
        change { a -> a.copy(classes = a.classes.mapNotNull { if (it.courseId == courseId && it.day == day) f(it) else it }) }

    fun keep(e: UnsentExam) {
        change { a ->
            val before = a.exams.find { it.examId == e.examId }?.marks.orEmpty().filter { b -> e.marks.none { it.recordId == b.recordId } }
            a.copy(exams = a.exams.filter { it.examId != e.examId } + e.copy(marks = before + e.marks))
        }
        schedule()
    }

    /** Saved directly after all, or the teacher takes what is there now. */
    fun drop(examId: String, recordIds: Set<String>) { if (_all.value.exams.any { it.examId == examId }) change { a -> a.copy(exams = a.exams.map { e -> if (e.examId != examId) e else e.copy(marks = e.marks.filter { it.recordId !in recordIds }) }).tidy() } }

    /** The teacher has seen what is there now and wants their own. */
    fun insist(examId: String, recordId: String) { changeMark(examId, recordId) { m -> if (m.theirs == null) m.copy(problem = null) else m.copy(was = m.theirs, wasMark = m.theirMark, theirs = null, theirMark = null) }; schedule() }

    fun sheet(courseId: String, day: String) = _all.value.classes.find { it.courseId == courseId && it.day == day }
    fun keep(c: UnsentClass) { change { a -> a.copy(classes = a.classes.filter { it.courseId != c.courseId || it.day != c.day } + c) }; if (c.ready) schedule() }
    fun drop(c: UnsentClass) = changeClass(c.courseId, c.day) { null }

    fun schedule() {
        if (!_all.value.sendable) return
        WorkManager.getInstance(context).enqueueUniqueWork(
            "unsent", ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<Worker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build(),
        )
    }

    /** The app has just been opened: no need to wait for the phone's own next try. */
    fun now() {
        if (_all.value.sendable) scope.launch { try { send() } catch (_: ApiException) { /* The worker goes on trying. */ } }
    }

    /** How much went out. Throws without a connection; what could not go for another reason stays, with the reason. */
    suspend fun send(): UnsentAll = sending.withLock {
        val exams = mutableListOf<UnsentExam>()
        val classes = mutableListOf<UnsentClass>()
        for (e in _all.value.exams) sendMarks(e)?.let(exams::add)
        for (c in _all.value.classes) if (c.ready && !c.stuck && sendClass(c)) classes += c
        UnsentAll(exams, classes)
    }

    private suspend fun sendMarks(e: UnsentExam): UnsentExam? {
        val waiting = e.marks.filter { !it.stuck }
        if (waiting.isEmpty()) return null
        fun stop(why: String): UnsentExam? { waiting.forEach { m -> changeMark(e.examId, m.recordId) { if (it == m) it.copy(problem = why) else it } }; return null }
        val x = try { api.query(ExamMarksQuery(e.courseId, e.examId)).course?.exam?.examMarksFields } catch (f: ApiException) { if (f.passing) throw f; return stop(f.message.orEmpty()) }
            ?: return stop("This exam was not found.")
        x.onlyOnWebsite?.let { return stop("$it Marks are entered on the website.") }
        if (x.cos != e.cos || x.questions != e.questions) return stop("The exam has been changed since. Enter this mark again.")
        val now = x.marks.associateBy { it.student.studentFields.recordId }
        val out = mutableListOf<Pair<UnsentMark, MarkInput>>()
        val done = mutableListOf<UnsentMark>()
        waiting.forEach { m ->
            val n = now[m.recordId] ?: return@forEach changeMark(e.examId, m.recordId) { it.copy(problem = "This student is no longer in the class.") }
            val boxes = MarkEntry.boxes(x.cos, n.mark, n.coMarks, n.nonCoMark, x.questions, n.questionMarks)
            when (judge(m, boxes, n.mark, x.cos, x.outOf, x.questions)) {
                Judged.DONE -> done += m
                Judged.CLASH -> changeMark(e.examId, m.recordId) { if (it == m) it.copy(theirs = boxes, theirMark = n.mark) else it }
                Judged.SEND -> when (val entry = MarkEntry.read(m.boxes, x.cos, x.outOf, x.questions)) {
                    is MarkEntry.Wrong -> changeMark(e.examId, m.recordId) { if (it == m) it.copy(problem = entry.why) else it }
                    else -> out += m to markInput(m.recordId, entry)!!
                }
            }
        }
        if (out.isNotEmpty()) {
            val refused = try { api.change(SaveMarksMutation(e.courseId, e.examId, out.map { it.second })).saveMarks.refused.associate { it.studentRecordId to it.reason } }
            catch (f: ApiException) { if (f.passing) throw f; return stop(f.message.orEmpty()) }
            out.forEach { (m, _) -> val why = refused[m.recordId]; if (why == null) done += m else changeMark(e.examId, m.recordId) { if (it == m) it.copy(problem = why) else it } }
        }
        // Typed again while this one was on its way: the new one still has to go, over what was just saved.
        done.forEach { m -> changeMark(e.examId, m.recordId) { if (it == m) null else it.copy(was = m.boxes, wasMark = (MarkEntry.read(m.boxes, x.cos, x.outOf, x.questions) as? MarkEntry.Mark)?.total) } }
        return if (done.isEmpty()) null else e.copy(marks = done)
    }

    private suspend fun sendClass(c: UnsentClass): Boolean {
        fun stop(why: String): Boolean { changeClass(c.courseId, c.day) { it.copy(problem = why) }; return false }
        try {
            val course = api.query(CourseClassesQuery(c.courseId)).course ?: return stop("This course was not found.")
            if (course.archived) return stop("This course is archived.")
            val there = course.classes.map { it.classSummary }.find { it.day == c.day }
            // An empty one may be ours, made just before the connection went.
            var id = c.classId?.takeIf { it == there?.id } ?: there?.takeIf { c.replace || it.present + it.late + it.absent == 0 }?.id
            if (id == null && there != null) { changeClass(c.courseId, c.day) { it.copy(taken = true) }; return false }
            val made = id == null || c.classId != null || there?.open == true && !c.replace
            if (id == null) id = api.change(StartClassMutation(c.courseId, Optional.present(c.day))).startClass.classSummary.id
            if (made) changeClass(c.courseId, c.day) { it.copy(classId = id) }
            val records = api.query(ClassDayRecordsQuery(c.courseId, id)).course?.`class`?.classRecords ?: return stop("This class was not found.")
            val (most, rest) = plan(records.records.map { it.student.studentFields.recordId }, c.statuses)
            api.change(SetAttendanceForAllMutation(c.courseId, id, most))
            rest.forEach { (student, status) -> api.change(SetAttendanceMutation(c.courseId, id, student, status)) }
            // Only the one this opened; somebody else's open class stays open.
            if (made && records.open) api.change(CloseClassMutation(c.courseId))
        } catch (f: ApiException) {
            if (f.passing) throw f
            return stop(f.message.orEmpty())
        }
        changeClass(c.courseId, c.day) { null }
        return true
    }

    /** Sends what waits as soon as there is a connection, and says how it went. */
    class Worker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val app = App.of(applicationContext)
            val sent = try { app.unsent.send() } catch (e: ApiException) {
                // The hour or the sign-in is over: signing in starts it again.
                return if (e.code == ApiException.SIGNED_OUT) Result.success() else Result.retry()
            }
            NotificationWorker.sent(app, sent, app.unsent.all.value.stuck)
            return Result.success()
        }
    }

    private companion object {
        fun List<String>.array() = JSONArray(this)
        fun JSONArray.strings() = List(length()) { getString(it) }
        fun JSONObject.number(name: String) = if (has(name)) getDouble(name) else null
        fun JSONObject.word(name: String) = if (has(name)) getString(name) else null
        fun JSONArray.all() = List(length()) { getJSONObject(it) }

        fun json(a: UnsentAll): JSONObject = JSONObject()
            .put("exams", JSONArray(a.exams.map { e ->
                JSONObject().put("course", e.courseId).put("exam", e.examId).put("name", e.name).put("cos", e.cos).put("outOf", e.outOf).put("questions", e.questions).put("marks", JSONArray(e.marks.map { m ->
                    JSONObject().put("id", m.recordId).put("name", m.name).put("boxes", m.boxes.array()).put("was", m.was.array()).putOpt("wasMark", m.wasMark).putOpt("theirs", m.theirs?.array()).putOpt("theirMark", m.theirMark).putOpt("problem", m.problem)
                }))
            }))
            .put("classes", JSONArray(a.classes.map { c ->
                JSONObject().put("course", c.courseId).put("name", c.course).put("day", c.day).put("statuses", JSONObject(c.statuses.mapValues { it.value.rawValue })).put("ready", c.ready)
                    .putOpt("class", c.classId).put("taken", c.taken).put("replace", c.replace).putOpt("problem", c.problem)
            }))

        fun read(j: JSONObject) = UnsentAll(
            j.getJSONArray("exams").all().map { e ->
                UnsentExam(e.getString("course"), e.getString("exam"), e.getString("name"), e.getInt("cos"), e.getDouble("outOf"), e.getInt("questions"), e.getJSONArray("marks").all().map { m ->
                    UnsentMark(m.getString("id"), m.getString("name"), m.getJSONArray("boxes").strings(), m.getJSONArray("was").strings(), m.number("wasMark"), m.optJSONArray("theirs")?.strings(), m.number("theirMark"), m.word("problem"))
                })
            },
            j.getJSONArray("classes").all().map { c ->
                val s = c.getJSONObject("statuses")
                UnsentClass(c.getString("course"), c.getString("name"), c.getString("day"), s.keys().asSequence().associateWith { AttendanceStatus.safeValueOf(s.getString(it)) }, c.getBoolean("ready"), c.word("class"), c.getBoolean("taken"), c.getBoolean("replace"), c.word("problem"))
            },
        )
    }
}
