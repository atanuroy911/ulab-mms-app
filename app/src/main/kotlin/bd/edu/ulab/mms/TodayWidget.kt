package bd.edu.ulab.mms

import bd.edu.ulab.mms.data.tr
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import bd.edu.ulab.mms.data.ApiException
import bd.edu.ulab.mms.data.Look
import bd.edu.ulab.mms.data.NotificationWorker
import bd.edu.ulab.mms.data.TodayLine
import bd.edu.ulab.mms.data.lines
import bd.edu.ulab.mms.data.rowsIn
import bd.edu.ulab.mms.graphql.StudentHomeQuery
import bd.edu.ulab.mms.graphql.TeacherHomeQuery
import bd.edu.ulab.mms.graphql.type.Role
import bd.edu.ulab.mms.ui.SKINS
import bd.edu.ulab.mms.ui.scheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Today's classes on the home screen, for teachers and students; a tap goes to the class, or straight to its code or checking in.
 * Anybody who picks up the phone can read it, so it has courses, times and rooms only: no names, no marks.
 */
class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = refresh(context)

    override fun onEnabled(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(EVERY, ExistingPeriodicWorkPolicy.UPDATE, PeriodicWorkRequestBuilder<Worker>(30, TimeUnit.MINUTES).build())
    }

    override fun onDisabled(context: Context) {
        WorkManager.getInstance(context).run { cancelUniqueWork(EVERY); cancelUniqueWork(NOW) }
    }

    /** Shows what the phone has at once, then what the server says. */
    class Worker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val app = App.of(applicationContext)
            show(app)
            val role = app.session.person.value?.role ?: return Result.success()
            // Nobody has a class at night.
            if (!inputData.getBoolean(NOW, false) && LocalTime.now().hour !in 6..21) return Result.success()
            try {
                if (role == Role.TEACHER) show(app, app.api.query(TeacherHomeQuery()).lines(LocalDate.now(), true))
                else show(app, app.api.query(StudentHomeQuery()).lines(LocalDate.now(), true))
            } catch (_: ApiException) {
                // Offline, or the sign-in ended: what is there stays, or App notices.
            }
            return Result.success()
        }
    }

    companion object {
        private const val EVERY = "widget"
        private const val NOW = "widget-now"
        private val ROWS = listOf(R.id.row1, R.id.row2, R.id.row3)
        private val NAMES = listOf(R.id.name1, R.id.name2, R.id.name3)
        private val DETAILS = listOf(R.id.detail1, R.id.detail2, R.id.detail3)
        private val STATES = listOf(R.id.state1, R.id.state2, R.id.state3)
        private val PLATES = listOf(R.id.plate1, R.id.plate2, R.id.plate3)

        private fun ids(context: Context) = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, TodayWidget::class.java))

        /** After something changed: somebody signed in or out, a class was opened, the colours. Nothing to do without a widget. */
        fun refresh(context: Context) {
            if (ids(context).isEmpty()) return
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<Worker>().setInputData(workDataOf(NOW to true)).build())
        }

        /** Without [now]: what the app last had. */
        private suspend fun show(app: App, now: List<TodayLine>? = null) {
            val ids = ids(app)
            if (ids.isEmpty()) return
            val day = LocalDate.now()
            fun fresh(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate() == day
            val role = app.session.person.value?.role
            val lines = now ?: when (role) {
                Role.TEACHER -> app.kept.read(TeacherHomeQuery())?.let { (d, at) -> d.lines(day, fresh(at)) }
                Role.STUDENT -> app.kept.read(StudentHomeQuery())?.let { (d, at) -> d.lines(day, fresh(at)) }
                else -> null
            }
            // Signed out while the answer was on its way: not theirs to show any more.
            val signedIn = app.session.person.value != null
            val manager = AppWidgetManager.getInstance(app)
            ids.forEach { id ->
                // Upright, this is how high it is; 0 where the home screen doesn't say.
                val height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                manager.updateAppWidget(id, views(app, role, if (signedIn) lines else null, signedIn, day, rowsIn(height)))
            }
        }

        private fun views(app: App, role: Role?, lines: List<TodayLine>?, signedIn: Boolean, day: LocalDate, most: Int): RemoteViews {
            val dark = when (app.session.look.value) {
                Look.DARK -> true
                Look.LIGHT -> false
                Look.PHONE -> app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            }
            val a = app.session.appearance.value
            val skin = SKINS.find { it.id == a.shown } ?: SKINS[0]
            val now = scheme(skin, dark, a)
            val light = scheme(skin, false, a)
            val night = scheme(skin, true, a)
            val v = RemoteViews(app.packageName, R.layout.widget_today)
            // As the phone: from Android 12 the home screen has both colours and changes with it; before, at the next refresh.
            fun paint(id: Int, how: String, color: ColorScheme.() -> Color) =
                if (Build.VERSION.SDK_INT >= 31 && app.session.look.value == Look.PHONE) v.setColorInt(id, how, light.color().toArgb(), night.color().toArgb())
                else v.setInt(id, how, now.color().toArgb())
            fun ink(id: Int, color: ColorScheme.() -> Color) = paint(id, "setTextColor", color)
            // Some designs have see-through parts; on a home screen anything could be behind them.
            paint(R.id.back, "setColorFilter") { background.copy(alpha = 1f) }
            v.setTextViewText(R.id.day, tr(day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH))))
            ink(R.id.day) { onBackground }
            v.setOnClickPendingIntent(R.id.root, open(app, if (role == Role.STUDENT) "/student/dashboard" else "/home"))
            val rows = lines.orEmpty().take(most)
            val rest = lines.orEmpty().size - rows.size
            val note = when {
                !signedIn -> "Sign in to see today's classes"
                lines == null -> "Open the app once to load your classes"
                lines.isEmpty() -> "No classes today"
                rest > 0 -> "And $rest more"
                else -> null
            }
            v.setViewVisibility(R.id.note, if (note == null) View.GONE else View.VISIBLE)
            v.setTextViewText(R.id.note, tr(note.orEmpty()))
            ink(R.id.note) { onSurfaceVariant }
            ROWS.forEachIndexed { i, row ->
                val line = rows.getOrNull(i)
                v.setViewVisibility(row, if (line == null) View.GONE else View.VISIBLE)
                if (line == null) return@forEachIndexed
                paint(PLATES[i], "setColorFilter") { (if (line.open) primary else surfaceContainer).copy(alpha = 1f) }
                v.setTextViewText(NAMES[i], line.name)
                ink(NAMES[i]) { if (line.open) onPrimary else onSurface }
                v.setTextViewText(DETAILS[i], tr(line.detail))
                ink(DETAILS[i]) { if (line.open) onPrimary else onSurfaceVariant }
                v.setViewVisibility(STATES[i], if (line.state == null) View.GONE else View.VISIBLE)
                v.setTextViewText(STATES[i], tr(line.state.orEmpty()))
                ink(STATES[i]) { if (line.open) onPrimary else onSurfaceVariant }
                v.setOnClickPendingIntent(row, open(app, line.path))
            }
            return v
        }

        private fun open(context: Context, path: String) = PendingIntent.getActivity(
            context, path.hashCode(), Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(NotificationWorker.OPEN_PATH, path),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /** Whether the phone's home screen lets an app offer its widget. */
        fun canOffer(context: Context) = AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported && ids(context).isEmpty()
        fun offer(context: Context) = AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, TodayWidget::class.java), null, null)
    }
}
