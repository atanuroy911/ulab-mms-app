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
import bd.edu.ulab.mms.graphql.MyNotificationsQuery
import bd.edu.ulab.mms.graphql.type.Role
import java.util.concurrent.TimeUnit

/** Looks for new notifications now and then, and shows them on the phone. Students only: teachers have To do. */
class NotificationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = App.of(applicationContext)
        if (app.session.person.value?.role != Role.STUDENT || !canNotify(applicationContext)) return Result.success()
        val items = try {
            app.api.query(MyNotificationsQuery()).myNotifications.items.map { it.notificationFields }
        } catch (e: ApiException) {
            return Result.success() // Next time.
        }
        // ISO times in UTC, so they sort as text. The first look only remembers where to start ("": nothing yet).
        val since = app.session.lastNotified
        app.session.lastNotified = maxOf(since.orEmpty(), items.maxOfOrNull { it.at }.orEmpty())
        if (since != null) {
            items.filter { !it.read && it.at > since }.take(5).forEach { show(applicationContext, it.id, it.title, it.body) }
        }
        return Result.success()
    }

    companion object {
        private const val WORK = "notifications"
        private const val CHANNEL = "updates"
        const val OPEN_ALERTS = "openAlerts"

        fun canNotify(context: Context) =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        fun schedule(context: Context, on: Boolean) {
            val work = WorkManager.getInstance(context)
            if (!on) {
                work.cancelUniqueWork(WORK)
                NotificationManagerCompat.from(context).cancelAll()
                return
            }
            val request = PeriodicWorkRequestBuilder<NotificationWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        private fun show(context: Context, id: String, title: String, body: String) {
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, "Marks, classes and deadlines", NotificationManager.IMPORTANCE_DEFAULT))
            val open = Intent(context, MainActivity::class.java).putExtra(OPEN_ALERTS, true)
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notify)
                .setColor(context.getColor(R.color.brand))
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                // Marks are nobody else's business: a locked screen shows only that there is something.
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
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
