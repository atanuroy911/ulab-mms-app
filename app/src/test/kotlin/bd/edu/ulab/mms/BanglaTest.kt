package bd.edu.ulab.mms

import bd.edu.ulab.mms.data.Words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BanglaTest {
    private val lines = File("src/main/res/raw/bn.txt").readLines().filter { it.isNotBlank() && !it.startsWith("#") }
    private val words = Words(lines.asSequence())

    @Test fun everyLineIsComplete() {
        val hole = Regex("\\{\\d?[#!]?\\}")
        lines.forEach { line ->
            assertTrue(line, " = " in line)
            val (english, bangla) = line.split(" = ", limit = 2)
            assertTrue(line, bangla.isNotBlank() && english == english.trim())
            // Nothing in it may get lost on the way: no name, no number.
            assertEquals(line, hole.findAll(english).count(), hole.findAll(bangla).map { it.value }.toList().let { all -> if (all.any { it[1].isDigit() }) all.toSet().size else all.size })
        }
        val twice = lines.map { it.substringBefore(" = ") }.groupBy { it }.filter { it.value.size > 1 }.keys
        assertTrue("Twice: $twice", twice.isEmpty())
    }

    @Test fun wholeTexts() {
        assertEquals("সংরক্ষণ করুন", words.of("Save"))
        assertEquals("  আরও লেখা", words.of("  More text"))
        assertEquals("24 জনের 3 জন এসেছে", words.of("3 of 24 in"))
        assertEquals("গ্রুপ Alpha ছাড়বেন?", words.of("Leave group Alpha?"))
    }

    @Test fun parts() {
        assertEquals("CSE 2101 · সেকশন 1", words.of("CSE 2101 · Section 1"))
        assertEquals("কোড দেখান · 24 জনের 0 জন এসেছে", words.of("Show the code · 0 of 24 in"))
        assertEquals("এটি আর ফেরানো যাবে না। শিক্ষার্থীদের জানাবেন?", words.of("It can't be taken back. Tell students?"))
        assertEquals("24 জন শিক্ষার্থী", words.of("24 students"))
    }

    @Test fun dates() {
        assertEquals("শুক্র, 25 ডিসেম্বর", words.of("Fri 25 Dec"))
        assertEquals("শুক্রবার, 25 ডিসেম্বর", words.of("Friday, 25 December"))
        assertEquals("শেষ সময় শুক্র, 25 ডিসেম্বর, 11:44 PM", words.of("Due Fri 25 Dec, 11:44 PM"))
    }

    @Test fun whatPeopleWroteStays() {
        assertNull(words.of("Data Structures"))
        assertNull(words.of("232014001"))
        assertEquals("শিক্ষক: Next", words.of("Your teacher: Next"))
        // Half a sentence in Bangla helps nobody.
        assertNull(words.of("Try again. The cat sat on the mat."))
    }

    @Test fun optionsOfAnExamStay() = assertEquals("অপশন A: None", words.of("Option A: None"))

    /** A page has some fifty texts, each looked up once. */
    @Test fun quickEnough() {
        words.of("warm up")
        val start = System.nanoTime()
        repeat(200) { words.of("Nothing here is known, not number $it. Or this one.") }
        assertTrue("${(System.nanoTime() - start) / 200_000} us each", System.nanoTime() - start < 2_000_000_000)
        println("BANGLA ${(System.nanoTime() - start) / 200_000} us each")
    }

    @Test fun severalDays() = assertEquals("উপস্থিতি নেওয়া হয়নি: রবি, 27 ডিসেম্বর, সোম, 21 ডিসেম্বর ও আরও 1 দিন", words.of("No attendance for Sun 27 Dec, Mon 21 Dec and 1 more"))
}
