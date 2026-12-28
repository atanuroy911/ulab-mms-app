package bd.edu.ulab.mms

import bd.edu.ulab.mms.data.Lock
import bd.edu.ulab.mms.data.NEWS
import bd.edu.ulab.mms.data.News
import bd.edu.ulab.mms.data.fromToday
import bd.edu.ulab.mms.data.newsSince
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsTest {
    private val all = listOf(News(5, "1.5", teachers = listOf("t5")), News(4, "1.4", everybody = listOf("e4")), News(3, "1.3", students = listOf("s3")))

    @Test fun `tells only what is newer, and only what concerns them`() {
        assertEquals(listOf("1.5", "1.4"), newsSince(3, true, all).map { it.version })
        assertEquals(listOf("1.4", "1.3"), newsSince(0, false, all).map { it.version })
        assertEquals(emptyList<String>(), newsSince(4, false, all).map { it.version })
        assertEquals(emptyList<String>(), newsSince(5, true, all).map { it.version })
    }

    @Test fun `this version says what it brought, newest first`() {
        assertEquals(BuildConfig.VERSION_CODE, NEWS.first().build)
        assertEquals(NEWS.map { it.build }.sortedDescending(), NEWS.map { it.build })
        assertTrue(BuildConfig.VERSION_NAME.startsWith(NEWS.first().version))
    }

    @Test fun `locks after a minute away, not before`() {
        assertFalse(Lock.due(null, 500_000))
        assertFalse(Lock.due(100_000, 159_999))
        assertTrue(Lock.due(100_000, 160_000))
    }

    @Test fun `knows today from another day`() {
        assertTrue(fromToday(null))
        assertTrue(fromToday(System.currentTimeMillis()))
        assertFalse(fromToday(System.currentTimeMillis() - 25 * 60 * 60_000L))
    }
}
