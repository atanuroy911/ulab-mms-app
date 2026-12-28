package bd.edu.ulab.mms

import bd.edu.ulab.mms.data.Judged
import bd.edu.ulab.mms.data.UnsentMark
import bd.edu.ulab.mms.data.Weekly
import bd.edu.ulab.mms.data.judge
import bd.edu.ulab.mms.data.next
import bd.edu.ulab.mms.data.plan
import bd.edu.ulab.mms.graphql.type.AttendanceStatus.ABSENT
import bd.edu.ulab.mms.graphql.type.AttendanceStatus.LATE
import bd.edu.ulab.mms.graphql.type.AttendanceStatus.PRESENT
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class UnsentTest {
    private fun mark(typed: String, was: String) = UnsentMark("r", "Ayesha", listOf(typed), listOf(was), was.toDoubleOrNull())
    private fun UnsentMark.now(is_: String) = judge(this, listOf(is_), is_.toDoubleOrNull(), 0, 20.0, 0)

    @Test fun `goes out when nothing changed meanwhile`() {
        assertEquals(Judged.SEND, mark("14", "").now(""))
        assertEquals(Judged.SEND, mark("14", "12").now("12"))
        assertEquals(Judged.SEND, mark("", "12").now("12"))
    }

    @Test fun `never over somebody else's mark`() {
        assertEquals(Judged.CLASH, mark("14", "").now("11"))
        assertEquals(Judged.CLASH, mark("14", "12").now("13"))
        assertEquals(Judged.CLASH, mark("14", "12").now(""))
        assertEquals(Judged.CLASH, mark("", "12").now("13"))
    }

    @Test fun `sent before, the answer was lost`() {
        assertEquals(Judged.DONE, mark("14.50", "").now("14.5"))
        assertEquals(Judged.DONE, mark("", "12").now(""))
    }

    @Test fun `with COs`() {
        val m = UnsentMark("r", "A", listOf("4", "5", ""), listOf("", "", ""), null)
        assertEquals(Judged.SEND, judge(m, listOf("", "", ""), null, 2, 20.0, 0))
        assertEquals(Judged.DONE, judge(m, listOf("4", "5", "0"), 9.0, 2, 20.0, 0))
        assertEquals(Judged.CLASH, judge(m, listOf("5", "4", "0"), 9.0, 2, 20.0, 0))
        // A total without COs looks like empty boxes, but is a mark.
        assertEquals(Judged.CLASH, judge(m, listOf("", "", ""), 9.0, 2, 20.0, 0))
        assertEquals(Judged.CLASH, judge(m.copy(boxes = listOf("", "", "")), listOf("", "", ""), 9.0, 2, 20.0, 0))
    }

    @Test fun `whoever is left out is absent`() {
        assertEquals(PRESENT to mapOf("c" to LATE, "d" to ABSENT), plan(listOf("a", "b", "c", "d"), mapOf("a" to PRESENT, "b" to PRESENT, "c" to LATE)))
        assertEquals(ABSENT to emptyMap<String, Any>(), plan(listOf("a", "b"), emptyMap()))
    }

    private fun weekly(name: String, time: String?, vararg days: String, held: Boolean = false) = Weekly(name, null, time, days.toList(), "/", held)
    /** A Monday. */
    private fun at(hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 12, 28, hour, minute)

    @Test fun `the next class`() {
        val all = listOf(weekly("A", "10:00 AM - 11:30 AM", "Monday", "Wednesday"), weekly("B", "8:30 AM", "Monday"), weekly("C", null, "Monday"), weekly("D", "10:00 AM", "Monday"))
        fun names(now: LocalDateTime) = next(all, now).map { it.what.name }
        assertEquals(listOf("B"), names(at(7)))
        assertEquals(listOf("A", "D"), names(at(8, 30)))
        assertEquals(listOf("A"), names(at(10)))
        assertEquals(at(10).plusDays(2), next(all, at(10))[0].at)
        assertEquals(at(8, 30).plusDays(7), next(all, at(10).plusDays(2))[0].at)
        assertEquals(at(10).plusDays(7), next(listOf(weekly("A", "10:00 AM", "Monday", held = true)), at(9))[0].at)
        assertEquals(emptyList<Any>(), next(emptyList(), at(9)))
    }
}
