package bd.edu.ulab.mms.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.BuildConfig
import bd.edu.ulab.mms.data.NEWS
import bd.edu.ulab.mms.data.News
import bd.edu.ulab.mms.data.newsSince

/** Once after an update: what is new since the version this phone had. */
@Composable
fun NewsOnce(teacher: Boolean) {
    val session = App.of(LocalContext.current).session
    var news by remember { mutableStateOf(session.newsSince?.let { newsSince(it, teacher) }.orEmpty()) }
    if (news.isNotEmpty()) NewsSheet(news, teacher) { session.newsSince = null; news = emptyList() }
}

/** All there is to tell, from Account. */
@Composable
fun NewsAll(teacher: Boolean, onClose: () -> Unit) = NewsSheet(NEWS.filter { it.build <= BuildConfig.VERSION_CODE && it.lines(teacher).isNotEmpty() }, teacher, onClose)

@Composable
private fun NewsSheet(news: List<News>, teacher: Boolean, onClose: () -> Unit) = Sheet("What's new", onClose) {
    news.forEach { n ->
        Text("Version ${n.version}", style = MaterialTheme.typography.titleMedium)
        n.lines(teacher).forEach { line ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                IconSpot(Icons.Outlined.AutoAwesome, size = 32)
                Text(line, Modifier.weight(1f))
            }
        }
    }
    Button(onClose, Modifier.fillMaxWidth()) { Text("Got it") }
}
