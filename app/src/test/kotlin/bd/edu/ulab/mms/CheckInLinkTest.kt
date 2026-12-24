package bd.edu.ulab.mms

import bd.edu.ulab.mms.data.CheckInLink
import bd.edu.ulab.mms.data.Pkce
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CheckInLinkTest {
    private val site = "https://mms.ulab.edu.bd"
    private val id = "65f0c0ffee65f0c0ffee65f0"

    @Test fun `live and printed codes`() {
        assertEquals(CheckInLink(id, "ab.c-d_1"), CheckInLink.parse("$site/attendance/checkin/$id?attendance=1&t=ab.c-d_1"))
        assertEquals(CheckInLink(id, "a+b"), CheckInLink.parse("$site/attendance/checkin/$id?t=a%2Bb"))
        assertEquals(CheckInLink(id, null), CheckInLink.parse(" $site/attendance/checkin/$id?attendance=1 "))
    }

    @Test fun `anything else is not a check-in`() {
        listOf(
            "ftp://mms.ulab.edu.bd/attendance/checkin/$id", "javascript:/attendance/checkin/$id", "https://mms.ulab.edu.bd/x/attendance/checkin/$id",
            "$site/student/dashboard", "$site/attendance/checkin/short", "WIFI:S:campus;;", "",
        ).forEach { assertNull(it, CheckInLink.parse(it)) }
    }

    @Test fun `sign-in secret`() {
        // The example in RFC 7636, appendix B.
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", Pkce("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk", "s").challenge)
        val p = Pkce.create()
        assertEquals(43, p.challenge.length)
        assertNotEquals(p.verifier, Pkce.create().verifier)
    }
}
