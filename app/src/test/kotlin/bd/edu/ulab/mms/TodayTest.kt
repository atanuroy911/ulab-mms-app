package bd.edu.ulab.mms

import bd.edu.ulab.mms.data.lines
import bd.edu.ulab.mms.data.rowsIn
import bd.edu.ulab.mms.data.teacherRoute
import bd.edu.ulab.mms.data.today
import bd.edu.ulab.mms.graphql.StudentHomeQuery
import bd.edu.ulab.mms.graphql.TeacherHomeQuery
import bd.edu.ulab.mms.graphql.type.CourseType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TodayTest {
    private val sunday = LocalDate.of(2026, 12, 27)

    private fun teaches(id: String, time: String?, vararg days: String, open: Boolean = false, held: Boolean = false, finished: Boolean = false) = TeacherHomeQuery.Course(
        id, "CSE $id", "Course $id", "1", CourseType.THEORY, finished, 24, time, "503", days.toList(),
        if (open) TeacherHomeQuery.OpenClass("c", 3, 0) else null, if (open || held) TeacherHomeQuery.TodayClass("c", open, 3, 0, 21) else null,
    )
    private fun home(vararg c: TeacherHomeQuery.Course) = TeacherHomeQuery.Data(c.toList(), emptyList())

    @Test fun `open first, then by time, held last, and only today's`() {
        val d = home(teaches("1", "8:30 AM", "Sunday", held = true), teaches("2", "2:00 PM", "Sunday"), teaches("3", "10:00 AM", "Sunday"), teaches("4", null, open = true), teaches("5", "9:00 AM", "Monday"), teaches("6", "9:00 AM", "Sunday", finished = true))
        assertEquals(listOf("4", "3", "2", "1"), d.today(sunday).map { it.id })
        assertEquals(listOf("Show the code", null, null, "Done"), d.lines(sunday, true).map { it.state })
        val id = "6b2ce54f7b2c9eb28e78d173"
        assertEquals("course/$id/code", teacherRoute(home(teaches(id, null, open = true)).lines(sunday, true)[0].path))
    }

    @Test fun `yesterday's open class is not open today`() {
        val d = home(teaches("1", "8:30 AM", "Saturday", open = true), teaches("2", "2:00 PM", "Sunday", held = true))
        val lines = d.lines(sunday, false)
        assertEquals(listOf("Course 2"), lines.map { it.name })
        assertEquals(null, lines[0].state)
        assertEquals("/course/2", lines[0].path)
        assertEquals("2:00 PM · Room 503", lines[0].detail)
    }

    @Test fun `a student checks in from an open class`() {
        fun c(id: String, open: Boolean, withdrawn: Boolean = false) = StudentHomeQuery.MyCourse(id, "CSE $id", "Course $id", "1", "Fall 2026", CourseType.THEORY, null, withdrawn, false, null, null, listOf("Sunday"), open, StudentHomeQuery.Attendance(1, 1, 100.0))
        val d = StudentHomeQuery.Data(listOf(c("1", false), c("2", true), c("3", true, withdrawn = true)), emptyList(), emptyList(), StudentHomeQuery.MyNotifications(0))
        val lines = d.lines(sunday, true)
        assertEquals(listOf("Check in", null), lines.map { it.state })
        assertEquals("/student/dashboard/attendance", lines[0].path)
        assertEquals("CSE 1", lines[1].detail)
    }

    @Test fun `as many rows as fit`() = assertEquals(listOf(3, 1, 1, 2, 3, 3), listOf(0, 90, 140, 200, 260, 500).map(::rowsIn))
}
