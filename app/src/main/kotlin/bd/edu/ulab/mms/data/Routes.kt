package bd.edu.ulab.mms.data

private const val ID = "([a-f0-9]{24})"
private val COURSE = Regex("/course/$ID")
private val GROUP = Regex("/capstone/groups/$ID")
private val MY_EXAM = Regex("/student/dashboard/quick-exams/$ID")
private val MY_COURSE = Regex("/student/dashboard/courses/$ID")

/**
 * The app's own page for a page of the website, or null when only the website has it. The website names
 * its pages in To do items and in students' updates; this is what keeps those inside the app.
 */
fun teacherRoute(path: String): String? {
    val at = path.substringBefore('?').trimEnd('/')
    COURSE.matchEntire(at)?.let { m ->
        val course = "course/${m.groupValues[1]}"
        return when (Regex("[?&]view=(\\w+)").find(path)?.groupValues?.get(1)) {
            "exams" -> "$course/plan"
            "copo" -> "$course/copo"
            "project" -> "$course/project"
            "quickExam" -> "$course/quick"
            "attendance" -> "$course/classes"
            "students" -> "$course/students"
            "marks" -> "$course/marks"
            // Only the app's own widget asks for it.
            "code" -> "$course/code"
            else -> course
        }
    }
    GROUP.matchEntire(at)?.let { return "group/${it.groupValues[1]}" }
    return when (at) {
        "/home" -> "home"
        "/capstone" -> "capstone"
        "/capstone/quick-grade" -> "quickgrade"
        "/capstone/overview" -> "overview"
        "/courses" -> "courses"
        "/search" -> "search"
        else -> null
    }
}

fun studentRoute(path: String): String? {
    val at = path.substringBefore('?').trimEnd('/')
    MY_COURSE.matchEntire(at)?.let { return "course/${it.groupValues[1]}" }
    MY_EXAM.matchEntire(at)?.let { return "exam/${it.groupValues[1]}" }
    return when (at) {
        "/student/dashboard" -> "home"
        "/student/dashboard/courses" -> "courses"
        "/student/dashboard/capstone" -> "capstone"
        "/student/dashboard/quick-exams" -> "exams"
        "/student/dashboard/attendance" -> "checkin"
        else -> null
    }
}

/** The website's addresses, whichever of them a link in an email has. */
val LINK_HOSTS = setOf("mms.ulab.edu.bd", "ulab-mms.netlify.app")

/** Classes on a weekday, by when they start: "10:00 AM - 11:30 AM" before "2:00 PM". Null: no time given. */
fun startMinutes(classTime: String?): Int? {
    val m = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*([AaPp][Mm])?").find(classTime ?: return null) ?: return null
    val hour = m.groupValues[1].toInt()
    if (hour > 23) return null
    val half = m.groupValues[3].lowercase()
    val h = when { half == "pm" && hour < 12 -> hour + 12; half == "am" && hour == 12 -> 0; else -> hour }
    return h * 60 + (m.groupValues[2].toIntOrNull() ?: 0)
}

/** "232014001 Ayesha Rahman", one student to a line; tabs and commas from a spreadsheet are fine too. */
fun readStudents(text: String): Pair<List<Pair<String, String>>, List<String>> {
    val good = mutableListOf<Pair<String, String>>()
    val bad = mutableListOf<String>()
    text.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
        val m = Regex("(\\S*\\d\\S*?)[\\s,;]+(\\D.*)").matchEntire(line)
        val name = m?.groupValues?.get(2)?.trim(' ', ',', ';', '\t')
        if (m == null || name.isNullOrEmpty()) bad += line else good += m.groupValues[1].trim(',', ';') to name.replace(Regex("\\s+"), " ")
    }
    return good.distinctBy { it.first } to bad
}
