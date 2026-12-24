package bd.edu.ulab.mms

import bd.edu.ulab.mms.ui.firstName
import bd.edu.ulab.mms.ui.initials
import org.junit.Assert.assertEquals
import org.junit.Test

class LookTest {
    @Test fun `initials leave titles out`() {
        assertEquals("RH", initials("Md. Rafiq Hasan"))
        assertEquals("NK", initials("Dr. Nusrat Karim"))
        assertEquals("S", initials("Sadia"))
        assertEquals("M", initials("Md."))
        assertEquals("", initials("  "))
    }

    @Test fun `the first name leaves titles out`() = assertEquals(listOf("Rafiq", "Nusrat", "Sadia", "Md."), listOf("Md. Rafiq Hasan", "Dr. Nusrat Karim", "Sadia", "Md.").map(::firstName))
}
