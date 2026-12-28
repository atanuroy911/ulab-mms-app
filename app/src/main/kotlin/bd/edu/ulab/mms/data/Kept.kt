package bd.edu.ulab.mms.data

import android.content.Context
import com.apollographql.apollo.api.CustomScalarAdapters
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.Query
import com.apollographql.apollo.api.composeJsonResponse
import com.apollographql.apollo.api.json.buildJsonString
import com.apollographql.apollo.api.json.jsonReader
import com.apollographql.apollo.api.parseResponse
import com.apollographql.apollo.api.variables
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Buffer

/**
 * Whoever loads with this is fine with an older answer when there is no connection, and learns from [at] how old it is.
 * [only]: just what is on the phone, without asking the server - to show something while the newest is on its way.
 */
class OldIsFine(val only: Boolean = false) : AbstractCoroutineContextElement(OldIsFine) {
    var at: Long? = null

    companion object Key : CoroutineContext.Key<OldIsFine>
}

/**
 * The last answers of the pages that only show something, for when there is no connection: encrypted, on this phone only, and gone
 * after signing out. Pages with a form are not among them, or old settings could be saved over newer ones;
 * marks are, because Unsent looks at what is there before it sends one.
 */
class Kept(context: Context, private val session: SessionStore) {
    private val dir = File(context.noBackupFilesDir, "kept")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    init {
        session.onClear = ::clear
        if (session.person.value == null) clear()
    }

    fun <D : Query.Data> save(query: Query<D>, data: D) {
        if (query.name() !in PAGES) return
        val whose = session.signIns
        scope.launch {
            runCatching {
                val text = buildJsonString { query.composeJsonResponse(this, data) }
                if (text.length > LONGEST) return@launch
                val sealed = session.seal(text)
                synchronized(this@Kept) {
                    // Signed out while the answer was on its way: it is nobody's any more.
                    if (whose != session.signIns) return@launch
                    dir.mkdirs()
                    val part = File(dir, "part")
                    part.writeText(sealed)
                    part.renameTo(file(query).also { it.delete() })
                    dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(MOST).forEach { it.delete() }
                }
            }
        }
    }

    /** When it came; 0 when there is none. */
    suspend fun at(query: Query<*>): Long = withContext(Dispatchers.IO) { if (query.name() in PAGES) file(query).lastModified() else 0 }

    /** The answer and when it came, or null. */
    suspend fun <D : Query.Data> read(query: Query<D>): Pair<D, Long>? = withContext(Dispatchers.IO) {
        val file = file(query)
        val at = file.lastModified()
        if (query.name() !in PAGES || at < System.currentTimeMillis() - OLDEST) return@withContext null
        // Kept by an older version of the page, say: as good as nothing.
        runCatching { session.unseal(file.readText())?.let { query.parseResponse(Buffer().writeUtf8(it).jsonReader()).data }?.let { it to at } }.getOrNull()
    }

    private fun clear() { synchronized(this) { dir.deleteRecursively() } }

    private fun file(query: Operation<*>): File {
        val what = "${session.server} ${query.name()} ${query.variables(CustomScalarAdapters.Empty).valueMap.toSortedMap()}"
        return File(dir, MessageDigest.getInstance("SHA-256").digest(what.toByteArray()).joinToString("") { "%02x".format(it) })
    }

    companion object {
        private const val MOST = 60
        private const val LONGEST = 1_500_000
        private const val OLDEST = 14L * 24 * 60 * 60 * 1000
        private val PAGES = setOf(
            "TeacherHome", "Courses", "CourseOverview", "CourseClasses", "CourseStudents", "CourseExams", "ExamMarks", "CourseStudentPage", "CoPoPage", "QuickExams", "CapstoneGroups", "CapstoneOverview",
            "StudentHome", "MyCourse", "MyNotifications", "ClassName", "MyClassName", "GroupName", "MyGroupNames",
        )
    }
}
