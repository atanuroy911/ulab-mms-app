package bd.edu.ulab.mms.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.graphql.StudentHomeQuery
import bd.edu.ulab.mms.graphql.TeacherHomeQuery
import bd.edu.ulab.mms.graphql.type.Role
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** One class of the week, as far as a reminder needs it. */
data class Weekly(val name: String, val room: String?, val time: String?, val days: List<String>, val path: String, val heldToday: Boolean = false)

data class Coming(val what: Weekly, val at: LocalDateTime)

fun TeacherHomeQuery.Data.weekly(freshToday: Boolean) = courses.filter { !it.finished }.map { Weekly(it.name, it.classRoom, it.classTime, it.classDays, "/course/${it.id}?view=attendance", freshToday && it.todayClass != null) }
fun StudentHomeQuery.Data.weekly() = myCourses.filter { !it.past && !it.withdrawn }.map { Weekly(it.name, it.classRoom, it.classTime, it.meets, "/student/dashboard/courses/${it.id}") }

/** The classes that begin next after [now], all those at the same time together. One without a time or days has no reminder. */
fun next(all: List<Weekly>, now: LocalDateTime): List<Coming> {
    val coming = all.flatMap { w ->
        val start = startMinutes(w.time) ?: return@flatMap emptyList()
        (0L..7L).mapNotNull { ahead ->
            val day = now.toLocalDate().plusDays(ahead)
            val at = day.atStartOfDay().plusMinutes(start.toLong())
            if (day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH) !in w.days || !at.isAfter(now) || ahead == 0L && w.heldToday) null else Coming(w, at)
        }.take(1)
    }
    val first = coming.minOfOrNull { it.at } ?: return emptyList()
    return coming.filter { it.at == first }
}

/** "Your class starts at 10:00": from what the phone already has, so also without a connection. */
class Reminders : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = App.of(context)
        val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val now = LocalDateTime.now()
                // Late when the phone was asleep; once the class has begun nobody needs it.
                val soon = coming(app, now).filter { !it.at.isAfter(now.plusMinutes(AHEAD + 1)) }
                if (soon.isNotEmpty() && app.session.reminded != soon[0].at.toString()) {
                    app.session.reminded = soon[0].at.toString()
                    // Whoever has the app open sees today's classes anyway.
                    if (!app.inFront) soon.forEach { NotificationWorker.classSoon(app, it) }
                }
                plan(app)
            } finally {
                done.finish()
            }
        }
    }

    companion object {
        /** The phone may take ten minutes over it, so it comes 10 to 20 minutes before. To the minute would need a permission of its own. */
        const val AHEAD = 20L
        private const val WINDOW = 10 * 60_000L

        private suspend fun coming(app: App, now: LocalDateTime): List<Coming> {
            val today = { at: Long -> Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate() == LocalDate.now() }
            val all = when (app.session.person.value?.role) {
                Role.TEACHER -> app.kept.read(TeacherHomeQuery())?.let { (d, at) -> d.weekly(today(at)) }
                Role.STUDENT -> app.kept.read(StudentHomeQuery())?.first?.weekly()
                else -> null
            }
            return next(all.orEmpty(), now)
        }

        /** Sets the alarm for the next class, or takes it away. Done again at every start, look for news and reminder. */
        suspend fun plan(app: App) {
            val alarms = app.getSystemService(AlarmManager::class.java)
            val alarm = PendingIntent.getBroadcast(app, 0, Intent(app, Reminders::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            fun List<Coming>.new() = firstOrNull()?.takeIf { it.at.toString() != app.session.reminded }
            val now = LocalDateTime.now()
            val next = if (!app.session.remind || !NotificationWorker.canNotify(app)) null else coming(app, now).let { c -> c.new() ?: c.firstOrNull()?.let { coming(app, it.at).firstOrNull() } }
            if (next == null) alarms.cancel(alarm)
            else alarms.setWindow(AlarmManager.RTC_WAKEUP, next.at.minusMinutes(AHEAD).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), WINDOW, alarm)
        }
    }
}
