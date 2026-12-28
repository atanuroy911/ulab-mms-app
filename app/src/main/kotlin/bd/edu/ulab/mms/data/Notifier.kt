package bd.edu.ulab.mms.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.MainActivity
import bd.edu.ulab.mms.R
import bd.edu.ulab.mms.graphql.AttentionQuery
import bd.edu.ulab.mms.graphql.MyNotificationsQuery
import bd.edu.ulab.mms.graphql.type.Role
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Looks now and then for what is new, and says so on the phone: a student's updates, or what has started waiting for a teacher. */
class NotificationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = App.of(applicationContext)
        Reminders.plan(app)
        app.unsent.schedule()
        if (!canNotify(applicationContext)) return Result.success()
        if (app.session.person.value?.role == Role.TEACHER) return waiting(app)
        if (app.session.person.value?.role != Role.STUDENT) return Result.success()
        val items = try {
            app.api.query(MyNotificationsQuery()).myNotifications.items.map { it.notificationFields }
        } catch (e: ApiException) {
            return Result.success() // Next time.
        }
        // ISO times in UTC, so they sort as text. The first look only remembers where to start ("": nothing yet).
        val since = app.session.lastNotified
        app.session.lastNotified = maxOf(since.orEmpty(), items.maxOfOrNull { it.at }.orEmpty())
        if (since != null) {
            items.filter { !it.read && it.at > since }.take(5).forEach { show(applicationContext, it.id, tr(it.title), tr(it.body), CHANNEL) { putExtra(OPEN_ALERTS, true) } }
        }
        return Result.success()
    }

    private suspend fun waiting(app: App): Result {
        // What starts waiting at night can wait until morning.
        if (LocalTime.now().hour !in 7..21) return Result.success()
        val now = try { app.api.query(AttentionQuery()).attention } catch (e: ApiException) { return Result.success() }
        val seen = app.session.seenWaiting
        app.session.seenWaiting = now.map { it.key() }.toSet()
        val new = if (seen == null) emptyList() else newlyWaiting(seen, now) { it.key() }
        if (new.size in 1..3) new.forEach { show(applicationContext, it.id, tr(it.where), tr(it.text), WAITING) { putExtra(OPEN_PATH, it.path) } }
        else if (new.isNotEmpty()) show(applicationContext, WAITING, tr("${new.size} things are waiting for you"), new.joinToString("\n") { "${tr(it.where)}: ${tr(it.text)}" }, WAITING) { putExtra(OPEN_PATH, "/home") }
        return Result.success()
    }

    companion object {
        private const val WORK = "notifications"
        private const val CHANNEL = "updates"
        private const val WAITING = "waiting"
        private const val SOON = "soon"
        const val OPEN_ALERTS = "openAlerts"
        /** A page of the website, opened here when the app has it. */
        const val OPEN_PATH = "openPath"

        fun canNotify(context: Context) =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        fun schedule(context: Context, role: Role?) {
            val work = WorkManager.getInstance(context)
            if (role == null) {
                work.cancelUniqueWork(WORK)
                NotificationManagerCompat.from(context).cancelAll()
                return
            }
            val request = PeriodicWorkRequestBuilder<NotificationWorker>(if (role == Role.TEACHER) 120 else 30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        /** "Data Structures at 10:00 AM". */
        fun classSoon(app: App, c: Coming) {
            if (!canNotify(app)) return
            val at = c.at.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
            show(app, "soon" + c.what.path, c.what.name, listOfNotNull(tr("Class at $at"), c.what.room?.ifBlank { null }?.let { tr("Room $it") }).joinToString(" · "), SOON) { putExtra(OPEN_PATH, c.what.path) }
        }

        /** What waited for a connection has gone out, or needs a decision. */
        fun sent(app: App, sent: UnsentAll, stuck: Int) {
            if (!canNotify(app) || sent.empty && stuck == 0) return
            val what = listOfNotNull(sent.marks.takeIf { it > 0 }?.let { tr(if (it == 1) "1 mark sent" else "$it marks sent") }, sent.classes.takeIf { it.isNotEmpty() }?.let { tr("Attendance sent") }, if (stuck > 0) tr("$stuck waiting for your decision") else null)
            show(app, "unsent", tr(if (stuck > 0) "Not everything could be sent" else "Sent"), what.joinToString(" · "), WAITING) { putExtra(OPEN_PATH, "/home") }
        }

        private fun show(context: Context, id: String, title: String, body: String, channel: String, extra: Intent.() -> Unit) {
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(
                    when (channel) {
                        WAITING -> NotificationChannel(WAITING, tr("Waiting for you"), NotificationManager.IMPORTANCE_LOW)
                        SOON -> NotificationChannel(SOON, tr("Class reminders"), NotificationManager.IMPORTANCE_DEFAULT)
                        else -> NotificationChannel(CHANNEL, tr("Marks, classes and deadlines"), NotificationManager.IMPORTANCE_DEFAULT)
                    },
                )
            val open = Intent(context, MainActivity::class.java).apply(extra)
            val notification = NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_notify)
                .setColor(context.getColor(R.color.brand))
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                // Marks are nobody else's business: a locked screen shows only that there is something.
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(PendingIntent.getActivity(context, id.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                .setAutoCancel(true)
                .build()
            try {
                NotificationManagerCompat.from(context).notify(id.hashCode(), notification)
            } catch (_: SecurityException) {
                // Turned off a moment ago.
            }
        }
    }
}
