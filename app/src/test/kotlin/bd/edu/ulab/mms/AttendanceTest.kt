package bd.edu.ulab.mms

import bd.edu.ulab.mms.ui.classesToGo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AttendanceTest {
    @Test fun `the classes that bring attendance back`() {
        assertEquals(4, classesToGo(8, 5, 75)) // 9 of 12
        assertEquals(1, classesToGo(3, 2, 75)) // 3 of 4
        assertNull(classesToGo(4, 3, 75))
        assertNull(classesToGo(0, 0, 75))
        assertNull(classesToGo(5, 1, 100))
    }

    @Test fun `it is the fewest that do`() {
        for (min in listOf(60, 75, 80)) for (held in 1..30) for (came in 0..held) {
            val n = classesToGo(held, came, min) ?: continue
            assert((came + n) * 100 >= min * (held + n)) { "$came of $held needs more than $n" }
            assert((came + n - 1) * 100 < min * (held + n - 1)) { "$came of $held needs fewer than $n" }
        }
    }
}
