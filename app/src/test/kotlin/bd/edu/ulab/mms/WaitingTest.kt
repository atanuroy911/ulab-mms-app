package bd.edu.ulab.mms

import bd.edu.ulab.mms.data.newlyWaiting
import bd.edu.ulab.mms.data.waitingKey
import org.junit.Assert.assertEquals
import org.junit.Test

class WaitingTest {
    private val journals = { n: Int -> waitingKey("journals", "$n journal entries to review") }
    private fun new(seen: Set<String>, vararg now: String) = newlyWaiting(seen, now.toList()) { it }

    @Test fun `new things and more of them, but not the same or fewer`() {
        assertEquals("journals 10", journals(10))
        assertEquals(listOf(journals(1)), new(emptySet(), journals(1)))
        assertEquals(listOf(journals(12)), new(setOf(journals(9)), journals(12)))
        assertEquals(emptyList<String>(), new(setOf(journals(10)), journals(10)))
        assertEquals(emptyList<String>(), new(setOf(journals(10)), journals(3)))
        assertEquals(listOf("weights-1 90"), new(setOf(journals(10)), journals(10), "weights-1 90"))
        assertEquals("finish-1 0", waitingKey("finish-1", "Ready to finish"))
    }
}
