package bd.edu.ulab.mms.ui.student

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.MaterialTheme
import bd.edu.ulab.mms.ui.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.data.ApiException
import bd.edu.ulab.mms.data.NotificationWorker
import bd.edu.ulab.mms.data.studentRoute
import bd.edu.ulab.mms.data.openInBrowser
import bd.edu.ulab.mms.graphql.MarkNotificationsReadMutation
import bd.edu.ulab.mms.graphql.MyNotificationsQuery
import bd.edu.ulab.mms.ui.Block
import bd.edu.ulab.mms.ui.Button
import bd.edu.ulab.mms.ui.CardList
import bd.edu.ulab.mms.ui.Empty
import bd.edu.ulab.mms.ui.IconSpot
import bd.edu.ulab.mms.ui.LoadedPage
import bd.edu.ulab.mms.ui.Page
import bd.edu.ulab.mms.ui.Quiet
import bd.edu.ulab.mms.ui.moment
import bd.edu.ulab.mms.ui.rememberLoaded

@Composable
fun AlertsPage(back: () -> Unit, open: (String) -> Unit, onRead: () -> Unit) = Page("Updates", back) { m ->
    val context = LocalContext.current
    val app = App.of(context)
    val notes = rememberLoaded("alerts", keptFirst = false) { it.query(MyNotificationsQuery()).myNotifications }
    var allowed by remember { mutableStateOf(NotificationWorker.canNotify(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(notes.data) {
        val d = notes.data ?: return@LaunchedEffect
        app.session.lastNotified = maxOf(app.session.lastNotified.orEmpty(), d.items.maxOfOrNull { it.notificationFields.at }.orEmpty())
        // Seen here is read; which ones were new stays visible until the page is left.
        if (d.unread > 0) try { app.api.change(MarkNotificationsReadMutation()); onRead() } catch (_: ApiException) { }
    }
    LoadedPage(notes, m) { d ->
        CardList {
            if (!allowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) item {
                Block(color = MaterialTheme.colorScheme.primaryContainer) {
                    Text("Get these on your phone", fontWeight = FontWeight.SemiBold)
                    Text("New marks, classes and deadlines, even when the app is closed.")
                    Button(onClick = { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Turn on") }
                }
            }
            if (d.items.isEmpty()) item { Empty(Icons.Outlined.Notifications, "Nothing yet", "New marks, quick exams and deadlines show up here.") }
            items(d.items.size, { d.items[it].notificationFields.id }) { i ->
                val n = d.items[i].notificationFields
                Block(onClick = n.path?.let { path -> { val to = studentRoute(path); if (to != null) open(to) else openInBrowser(context, "${app.session.server}$path".toUri()) } }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (n.read) IconSpot(Icons.Outlined.Notifications, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant, 40) else IconSpot(Icons.Filled.Notifications, size = 40)
                        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                            Text(n.title, fontWeight = if (n.read) FontWeight.Normal else FontWeight.Bold)
                            if (n.body.isNotBlank()) Text(n.body, style = MaterialTheme.typography.bodyMedium)
                            Quiet(moment(n.at))
                        }
                    }
                }
            }
        }
    }
}
