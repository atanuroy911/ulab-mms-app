package bd.edu.ulab.mms

import bd.edu.ulab.mms.data.MarkEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkEntryTest {
    @Test fun `one plain mark`() {
        assertEquals(MarkEntry.Mark(7.5, null, null), MarkEntry.read(listOf(" 7.5 "), 0, 10.0))
        assertEquals(MarkEntry.Mark(7.5, null, null), MarkEntry.read(listOf("7,5"), 0, 10.0))
        assertEquals(MarkEntry.Wrong("More than 10"), MarkEntry.read(listOf("10.5"), 0, 10.0))
        listOf("-1", "abc", "1.2.3", "NaN", "Infinity").forEach { assertTrue(it, MarkEntry.read(listOf(it), 0, 10.0) is MarkEntry.Wrong) }
    }

    @Test fun `CO marks add up to the mark`() {
        assertEquals(MarkEntry.Mark(0.6, listOf(0.1, 0.2), 0.3), MarkEntry.read(listOf("0.1", "0.2", "0.3"), 2, 10.0))
        assertEquals(MarkEntry.Mark(3.0, listOf(1.0, 2.0), 0.0), MarkEntry.read(listOf("1", "2", ""), 2, 10.0))
        assertTrue(MarkEntry.read(listOf("1", "", "2"), 2, 10.0) is MarkEntry.Wrong)
        assertTrue(MarkEntry.read(listOf("5", "5", "1"), 2, 10.0) is MarkEntry.Wrong)
    }

    @Test fun `emptied boxes take the mark away, and a zero does not`() {
        assertEquals(MarkEntry.Clear, MarkEntry.read(listOf(" "), 0, 10.0))
        assertEquals(MarkEntry.Clear, MarkEntry.read(listOf("", "", ""), 2, 10.0))
        assertEquals(MarkEntry.Clear, MarkEntry.read(listOf("", ""), 0, 10.0, questions = 2))
        assertEquals(MarkEntry.Mark(0.0, null, null), MarkEntry.read(listOf("0"), 0, 10.0))
        assertTrue(MarkEntry.read(listOf("", "", "1"), 2, 10.0) is MarkEntry.Wrong)
        assertTrue(MarkEntry.read(listOf("1", ""), 0, 10.0, questions = 2) is MarkEntry.Wrong)
    }

    @Test fun `what is saved fills the boxes`() {
        assertEquals(listOf("7.25"), MarkEntry.boxes(0, 7.25, null, null))
        assertEquals(listOf("1", "2.5", ""), MarkEntry.boxes(2, 3.5, listOf(1.0, 2.5), null))
        assertEquals(listOf("", "", ""), MarkEntry.boxes(2, null, null, null))
    }
}
