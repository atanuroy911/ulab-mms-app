package bd.edu.ulab.mms.data

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import bd.edu.ulab.mms.MainActivity
import bd.edu.ulab.mms.R
import bd.edu.ulab.mms.graphql.type.Role

/** What a long press on the app's icon offers; nothing while nobody is signed in. */
fun shortcuts(context: Context, role: Role?) {
    val list = when (role) {
        Role.STUDENT -> listOf(Triple("Check in", R.drawable.ic_go_scan, "/student/dashboard/attendance"), Triple("Quick exams", R.drawable.ic_go_exam, "/student/dashboard/quick-exams"), Triple("My courses", R.drawable.ic_go_courses, "/student/dashboard/courses"))
        Role.TEACHER -> listOf(Triple("My courses", R.drawable.ic_go_courses, "/courses"), Triple("Search", R.drawable.ic_go_search, "/search"), Triple("Capstone", R.drawable.ic_go_exam, "/capstone"))
        else -> emptyList()
    }
    // Some phones' home screens refuse them; the app does without.
    runCatching {
        ShortcutManagerCompat.setDynamicShortcuts(context, list.map { (name, icon, path) ->
            ShortcutInfoCompat.Builder(context, path).setShortLabel(tr(name)).setIcon(IconCompat.createWithResource(context, icon))
                .setIntent(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(NotificationWorker.OPEN_PATH, path)).build()
        })
    }
}
