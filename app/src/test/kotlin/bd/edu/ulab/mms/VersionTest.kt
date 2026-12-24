package bd.edu.ulab.mms

import bd.edu.ulab.mms.data.isNewer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {
    @Test fun `only a later version is news`() {
        listOf("1.1" to "1.0", "1.10" to "1.9", "2.0" to "1.9.9", "1.0.1" to "1.0", "1.1" to "1.0-debug").forEach { (a, b) -> assertTrue("$a > $b", isNewer(a, b)) }
        listOf("1.0" to "1.0", "1.0" to "1.0-debug", "1.0" to "1.0.0", "1.9" to "1.10", "1.0" to "2.0", "" to "1.0").forEach { (a, b) -> assertFalse("$a <= $b", isNewer(a, b)) }
    }
}
