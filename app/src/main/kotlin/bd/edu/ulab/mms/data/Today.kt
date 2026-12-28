package bd.edu.ulab.mms.data

import bd.edu.ulab.mms.graphql.StudentHomeQuery
import bd.edu.ulab.mms.graphql.TeacherHomeQuery
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** The day as the server names it. */
private fun LocalDate.dayName() = dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

/** Without what was open or held then: that says nothing about another day. */
fun TeacherHomeQuery.Data.anotherDay() = copy(courses = courses.map { it.copy(openClass = null, todayClass = null) })
fun StudentHomeQuery.Data.anotherDay() = copy(myCourses = myCourses.map { it.copy(checkInOpen = false) })

/** Whether something from then ([at], or null for just now) is from today. */
fun fromToday(at: Long?) = at == null || Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate() == LocalDate.now()

/** A teacher's classes of the day: the one that is open first, those already held last. */
fun TeacherHomeQuery.Data.today(day: LocalDate) = courses.filter { !it.finished && (day.dayName() in it.classDays || it.openClass != null || it.todayClass != null) }
    .sortedWith(compareBy({ it.openClass == null }, { it.todayClass != null }, { startMinutes(it.classTime) ?: Int.MAX_VALUE }))

/** A student's classes of the day: where checking in is open first. */
fun StudentHomeQuery.Data.today(day: LocalDate) = myCourses.filter { !it.past && !it.withdrawn && (day.dayName() in it.meets || it.checkInOpen) }
    .sortedWith(compareBy({ !it.checkInOpen }, { startMinutes(it.classTime) ?: Int.MAX_VALUE }))

/** One class on the home screen. [path]: the website's page for it, which the app opens itself. */
data class TodayLine(val name: String, val detail: String, val state: String?, val open: Boolean, val path: String)

private fun detail(time: String?, room: String?, code: String) = listOfNotNull(time?.ifBlank { null }, room?.ifBlank { null }?.let { "Room $it" }).joinToString(" · ").ifEmpty { code }

/** [fresh]: loaded today. What was open or held on another day says nothing about this one. */
fun TeacherHomeQuery.Data.lines(day: LocalDate, fresh: Boolean) =
    (if (fresh) this else anotherDay()).today(day).map { c ->
        val open = c.openClass != null
        TodayLine(c.name, detail(c.classTime, c.classRoom, c.code), if (open) "Show the code" else if (c.todayClass != null) "Done" else null, open, "/course/${c.id}" + if (open) "?view=code" else "")
    }

fun StudentHomeQuery.Data.lines(day: LocalDate, fresh: Boolean) =
    (if (fresh) this else anotherDay()).today(day).map { c ->
        TodayLine(c.name, detail(c.classTime, c.classRoom, c.code), if (c.checkInOpen) "Check in" else null, c.checkInOpen, if (c.checkInOpen) "/student/dashboard/attendance" else "/student/dashboard/courses/${c.id}")
    }

/** How many classes a widget this high (dp) has room for, under the date and above "And 2 more". */
fun rowsIn(height: Int) = if (height <= 0) 3 else ((height - 72) / 60).coerceIn(1, 3)
