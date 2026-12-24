package bd.edu.ulab.mms

import bd.edu.ulab.mms.data.readStudents
import bd.edu.ulab.mms.data.startMinutes
import bd.edu.ulab.mms.data.studentRoute
import bd.edu.ulab.mms.data.teacherRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoutesTest {
    private val id = "6b2ce54f7b2c9eb28e78d173"

    @Test fun `what is waiting opens in the app`() {
        assertEquals("course/$id/plan", teacherRoute("/course/$id?view=exams"))
        assertEquals("course/$id/classes", teacherRoute("/course/$id?view=attendance"))
        assertEquals("course/$id/marks", teacherRoute("/course/$id?view=marks"))
        assertEquals("course/$id/quick", teacherRoute("/course/$id?view=quickExam"))
        assertEquals("course/$id", teacherRoute("/course/$id"))
        assertEquals("group/$id", teacherRoute("/capstone/groups/$id"))
        assertEquals("capstone", teacherRoute("/capstone"))
        assertEquals("course/$id", studentRoute("/student/dashboard/courses/$id"))
        assertEquals("capstone", studentRoute("/student/dashboard/capstone"))
        assertEquals("exam/$id", studentRoute("/student/dashboard/quick-exams/$id"))
        assertEquals("group/$id", teacherRoute("/capstone/groups/$id?student=$id&tab=journal"))
    }

    @Test fun `anything else stays on the website`() {
        listOf("/settings", "/course/$id/extra", "/course/nope", "https://elsewhere.example/course/$id", "").forEach { assertNull(it, teacherRoute(it)) }
        listOf("/student/dashboard/quick-exams/$id/more", "/course/$id", "").forEach { assertNull(it, studentRoute(it)) }
    }

    @Test fun `classes sort by when they start`() {
        assertEquals(600, startMinutes("10:00 AM - 11:30 AM"))
        assertEquals(840, startMinutes("2:00 PM - 4:30 PM"))
        assertEquals(0, startMinutes("12:00 am"))
        assertEquals(750, startMinutes("12:30 PM"))
        assertEquals(870, startMinutes("14:30"))
        assertNull(startMinutes("TBA"))
        assertNull(startMinutes(null))
    }

    @Test fun `reads a pasted class list`() {
        val (good, bad) = readStudents("232014001 Ayesha  Rahman\n232014002\tMd. Karim\n\n232-014-003, Nadia Islam,\nno number here\n232014004\n232014001 Again")
        assertEquals(listOf("232014001" to "Ayesha Rahman", "232014002" to "Md. Karim", "232-014-003" to "Nadia Islam"), good)
        assertEquals(listOf("no number here", "232014004"), bad)
    }
}
