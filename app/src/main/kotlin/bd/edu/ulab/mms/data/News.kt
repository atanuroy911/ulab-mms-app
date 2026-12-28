package bd.edu.ulab.mms.data

/** What a version brought, in the words of whoever uses it. Texts are in English here and in Bangla in res/raw/bn.txt. */
class News(val build: Int, val version: String, val everybody: List<String> = emptyList(), val teachers: List<String> = emptyList(), val students: List<String> = emptyList()) {
    fun lines(teacher: Boolean) = (if (teacher) teachers else students) + everybody
}

/** Newest first. A version without a line for somebody is not mentioned to them. */
val NEWS = listOf(
    News(
        10, "1.8",
        everybody = listOf("Pages open at once with what was there last time, and the newest follows a moment later."),
        teachers = listOf("Lock the app with your fingerprint or the phone's own lock. Turn it on under Account."),
    ),
    News(
        9, "1.7",
        everybody = listOf("A reminder before each class. Turn it off under Account if you don't want it."),
        teachers = listOf("Enter marks and take attendance without a connection. They go out by themselves later."),
    ),
    News(7, "1.5", everybody = listOf("The whole app in Bangla. Choose the language under Account.")),
)

/** What came after build [since], up to this one. */
fun newsSince(since: Int, teacher: Boolean, all: List<News> = NEWS) = all.filter { it.build > since && it.lines(teacher).isNotEmpty() }
