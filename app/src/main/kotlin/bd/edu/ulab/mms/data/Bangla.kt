package bd.edu.ulab.mms.data

import android.content.Context
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import bd.edu.ulab.mms.BuildConfig
import bd.edu.ulab.mms.R
import java.util.Locale

/** The Bangla of one text (res/raw/bn.txt says how the lines are written). Anything it doesn't know stays as it is. */
class Words(lines: Sequence<String>) {
    /** "{} of {} in": [fixed] are the texts between the holes. */
    private class Pattern(english: String, val bangla: String) {
        private val fixed = HOLE.split(english)
        private val holes = HOLE.findAll(english).map { it.value }.toList()
        val letters = fixed.sumOf { it.length }
        private val longest = fixed.maxBy { it.length }
        private val shape by lazy {
            Regex(fixed.zip(holes.map { if (it == "{#}") "([\\d.,]+)" else "(.+?)" } + "") { text, hole -> Regex.escape(text) + hole }.joinToString(""), RegexOption.DOT_MATCHES_ALL)
        }

        /** What stands in the holes. Nearly every line is ruled out by its fixed texts, which is much quicker than its shape. */
        fun holes(t: String): List<String>? =
            if (!t.startsWith(fixed.first()) || !t.endsWith(fixed.last()) || longest !in t) null else shape.matchEntire(t)?.groupValues?.drop(1)

        fun asWritten(hole: Int) = holes[hole] == "{!}"
    }

    private val exact = HashMap<String, String>()
    private val patterns: List<Pattern>

    init {
        val found = ArrayList<Pattern>()
        lines.map { it.trimEnd() }.filter { it.isNotBlank() && !it.startsWith("#") }.forEach { line ->
            val (english, bangla) = line.split(" = ", limit = 2)
            (if ("(s)" in english) listOf(english.replace("(s)", ""), english.replace("(s)", "s")) else listOf(english)).forEach { e ->
                if (!HOLE.containsMatchIn(e)) exact[e] = bangla
                else found += Pattern(e, bangla)
            }
        }
        // The one that says the most about the text wins.
        patterns = found.sortedByDescending { it.letters }
    }

    /** Null when there is no Bangla for it. */
    fun of(text: String): String? {
        val t = text.trim()
        if (t.none { it in 'a'..'z' || it in 'A'..'Z' }) return null
        val found = whole(t) ?: parts(t) ?: return null
        return text.substringBefore(t) + found + text.substringAfterLast(t)
    }

    private fun whole(t: String): String? {
        exact[t]?.let { return it }
        date(t)?.let { return it }
        for (p in patterns) {
            val holes = p.holes(t)?.mapIndexed { i, h -> if (p.asWritten(i)) h else of(h) ?: h } ?: continue
            var next = 0
            return HOLE_OUT.replace(p.bangla) { m -> holes[m.groupValues[1].toIntOrNull()?.minus(1) ?: next++] }
        }
        return null
    }

    /** "CSE 2101 · 3 left": each part by itself, a code or a name stays. Sentences only when all of them are known: half a sentence in Bangla helps nobody. */
    private fun parts(t: String): String? {
        for (between in listOf("\n", " · ")) if (between in t) {
            val all = t.split(between)
            val now = all.map { of(it) }
            return if (now.all { it == null }) null else all.indices.joinToString(between) { now[it] ?: all[it] }
        }
        val sentences = t.split(SENTENCE).takeIf { it.size > 1 } ?: return null
        return sentences.map { whole(it) ?: return null }.joinToString(" ")
    }

    private fun date(t: String): String? {
        // "Sun, Tue"
        t.split(", ").map { DAYS[it]?.removeSuffix("বার") }.let { days -> if (days.all { it != null }) return days.joinToString(", ") }
        val (day, number, month, rest) = DATE.matchEntire(t)?.destructured ?: return null
        val m = MONTHS[month.take(3)] ?: return null
        val d = if (day.isEmpty()) "" else (if (day.length == 3) DAYS[day]?.removeSuffix("বার") else DAYS[day.take(3)]) ?: return null
        return (if (d.isEmpty()) "" else "$d, ") + "$number $m$rest"
    }

    private companion object {
        val HOLE = Regex("\\{[#!]?\\}")
        val HOLE_OUT = Regex("\\{(\\d?)[#!]?\\}")
        val SENTENCE = Regex("(?<=[.?!]) +")
        val DATE = Regex("(?:([A-Z][a-z]{2,8}),? )?(\\d{1,2}) ([A-Z][a-z]{2,8})((?: \\d{4})?(?:, .*)?)")
        val DAYS = mapOf("Sat" to "শনিবার", "Sun" to "রবিবার", "Mon" to "সোমবার", "Tue" to "মঙ্গলবার", "Wed" to "বুধবার", "Thu" to "বৃহস্পতিবার", "Fri" to "শুক্রবার")
        val MONTHS = mapOf("Jan" to "জানুয়ারি", "Feb" to "ফেব্রুয়ারি", "Mar" to "মার্চ", "Apr" to "এপ্রিল", "May" to "মে", "Jun" to "জুন", "Jul" to "জুলাই", "Aug" to "আগস্ট", "Sep" to "সেপ্টেম্বর", "Oct" to "অক্টোবর", "Nov" to "নভেম্বর", "Dec" to "ডিসেম্বর")
    }
}

/** English or Bangla, for this phone: it stays when somebody signs out. A phone set to Bangla starts in Bangla. */
object Language {
    /** Pages that show a text have read this, so they change at once with it. */
    var bangla by mutableStateOf(false)
        private set
    private var words: Words? = null
    private val seen = LruCache<String, String>(3000)

    fun start(context: Context) {
        set(context, context.getSharedPreferences("language", Context.MODE_PRIVATE).getString("is", null)?.let { it == "bn" } ?: (Locale.getDefault().language == "bn"))
    }

    fun choose(context: Context, on: Boolean) {
        context.getSharedPreferences("language", Context.MODE_PRIVATE).edit { putString("is", if (on) "bn" else "en") }
        set(context, on)
    }

    private fun set(context: Context, on: Boolean) {
        if (on && words == null) words = context.resources.openRawResource(R.raw.bn).bufferedReader().useLines { Words(it) }
        bangla = on
    }

    fun of(text: String): String {
        if (!bangla) return text
        return seen[text] ?: (words?.of(text) ?: text.also { if (BuildConfig.DEBUG && it.any { c -> c in 'a'..'z' }) Log.d("Bangla", "missing: $it") }).also { seen.put(text, it) }
    }
}

/** What to show for one of the app's own texts, in the language chosen on this phone. Not for what people wrote themselves. */
fun tr(text: String) = Language.of(text)
