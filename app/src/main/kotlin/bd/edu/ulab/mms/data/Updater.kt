package bd.edu.ulab.mms.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresPermission
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.BuildConfig
import bd.edu.ulab.mms.MainActivity
import bd.edu.ulab.mms.R
import bd.edu.ulab.mms.graphql.AppInfoQuery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/** Where a new version is on its way in. Failed says why. */
sealed interface Update {
    data object None : Update
    data class Downloading(val part: Float) : Update
    data class Ready(val file: File, val allowed: Boolean) : Update
    data class Failed(val why: String) : Update
}

/** Finds, downloads and hands over the app's own new versions. The phone's installer has the last word. */
class Updater(private val context: Context, private val api: Api, private val session: SessionStore) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _info = MutableStateFlow<AppInfoQuery.App?>(null)
    /** What the server says about itself; null until it has answered. */
    val info: StateFlow<AppInfoQuery.App?> = _info
    private val _state = MutableStateFlow<Update>(Update.None)
    val state: StateFlow<Update> = _state
    private var checkedAt = 0L
    private var job: Job? = null

    /** The released version, when it is newer than this one. */
    val newer get() = _info.value?.latestVersion?.takeIf { isNewer(it, BuildConfig.VERSION_NAME) }

    /** Asks the server, at most every half hour unless the person asked. */
    suspend fun check(now: Boolean = false) {
        if (!now && _info.value != null && System.currentTimeMillis() - checkedAt < 30 * 60_000) return
        _info.value = api.anonymous(AppInfoQuery()).app
        checkedAt = System.currentTimeMillis()
    }

    /** Downloads the new version (once) and opens the installer. */
    fun install() {
        val ready = (_state.value as? Update.Ready)?.file
        if (ready?.exists() == true) return hand(ready)
        if (job?.isActive == true) return
        _state.value = Update.Downloading(0f)
        job = scope.launch {
            val file = sharedFile(context, "ulab-mms.apk")
            _state.value = try {
                val status = fetch(BuildConfig.APK, file) { _state.value = Update.Downloading(it) }
                val why = if (status != 200) "The new version could not be downloaded ($status)." else withContext(Dispatchers.IO) { problem(file) }
                if (why == null) Update.Ready(file, allowed) else { file.delete(); Update.Failed(why) }
            } catch (e: ApiException) {
                Update.Failed(e.message.orEmpty())
            }
            (_state.value as? Update.Ready)?.let { hand(it.file) }
        }
    }

    /** Only this app, and only forward. That it comes from the same maker is Android's own check. */
    private fun problem(file: File): String? {
        val new = context.packageManager.getPackageArchiveInfo(file.path, 0) ?: return "The download is damaged. Try again."
        if (new.packageName != context.packageName) return "The download is not this app."
        if (new.code() <= BuildConfig.VERSION_CODE) return "This phone already has the newest version."
        return null
    }

    private fun PackageInfo.code() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) longVersionCode else @Suppress("DEPRECATION") versionCode.toLong()

    /** Whether the phone lets this app install its own updates. Android has people turn that on once. */
    private val allowed get() = context.packageManager.canRequestPackageInstalls()

    /** Opens the switch for that, over the app, so Back returns here. */
    fun allow(from: Context) {
        try {
            from.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()))
        } catch (_: ActivityNotFoundException) {
            (_state.value as? Update.Ready)?.let { open(it.file) }
        }
    }

    /** Back in the app: once the switch is on, goes on to the installer without another tap. */
    fun resumed() {
        val ready = _state.value as? Update.Ready ?: return
        if (!ready.allowed && allowed) hand(ready.file)
    }

    private fun hand(file: File) {
        _state.value = Update.Ready(file, allowed)
        if (allowed) open(file)
    }

    private fun open(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        try {
            context.startActivity(view)
        } catch (_: ActivityNotFoundException) {
            _state.value = Update.Failed("This phone doesn't let apps install updates. Get it from the website instead.")
        }
    }

    /** After an update: the file has done its work. */
    fun tidy() { if (_state.value == Update.None) sharedFile(context, "ulab-mms.apk").delete() }

    /** Once a day, also when the app isn't opened: tells of a new version, once. */
    class Worker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val app = App.of(applicationContext)
            try { app.updater.check(now = true) } catch (_: ApiException) { return Result.success() }
            val version = app.updater.newer ?: return Result.success()
            if (version == app.session.notifiedVersion || version == app.session.toldVersion || !NotificationWorker.canNotify(applicationContext)) return Result.success()
            app.session.notifiedVersion = version
            tell(applicationContext, version)
            return Result.success()
        }
    }

    companion object {
        const val OPEN_UPDATE = "openUpdate"
        private const val WORK = "update-check"
        private const val CHANNEL = "app"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<Worker>(1, TimeUnit.DAYS).setInitialDelay(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
        private fun notify(context: Context, n: android.app.Notification) = NotificationManagerCompat.from(context).notify(CHANNEL.hashCode(), n)

        private fun tell(context: Context, version: String) {
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, tr("New versions of this app"), NotificationManager.IMPORTANCE_LOW))
            val open = Intent(context, MainActivity::class.java).putExtra(OPEN_UPDATE, true)
            val n = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notify).setColor(context.getColor(R.color.brand))
                .setContentTitle(tr("Version $version is ready")).setContentText(tr("Tap to update the app."))
                .setContentIntent(PendingIntent.getActivity(context, 1, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                .setAutoCancel(true).build()
            try { notify(context, n) } catch (_: SecurityException) { /* Turned off a moment ago. */ }
        }
    }
}
