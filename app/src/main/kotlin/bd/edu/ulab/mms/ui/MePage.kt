package bd.edu.ulab.mms.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.BuildConfig
import bd.edu.ulab.mms.data.ApiException
import bd.edu.ulab.mms.data.openInBrowser
import bd.edu.ulab.mms.graphql.MeQuery
import bd.edu.ulab.mms.graphql.SignOutMutation
import bd.edu.ulab.mms.graphql.SignOutPhoneMutation

/** Who is signed in, and where else. */
@Composable
fun MePage(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = App.of(context)
    val person by app.session.person.collectAsStateWithLifecycle()
    val phones = rememberLoaded("me") { it.query(MeQuery()).me.phones.map { p -> p.phoneFields } }
    val act = rememberAct()
    val newer = newVersion(LocalAppInfo.current?.latestVersion)
    var leaving by remember { mutableStateOf(false) }
    CardList(modifier) {
        item {
            Block {
                Text(person?.name.orEmpty(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Quiet(person?.studentId?.let { "Student $it" } ?: "Teacher")
            }
        }
        act.error?.let { item { Notice(it.message.orEmpty()) } }
        item { Heading("Signed in on") }
        item {
            Block {
                val list = phones.data
                if (list == null) Quiet(phones.error ?: "Loading…")
                list?.forEach { p ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Line(p.device, if (p.current) "This phone" else "", Modifier.weight(1f), detail = "Last used ${moment(p.lastUsedAt)}")
                        if (!p.current) TextButton(enabled = !act.busy, onClick = { act.run { phones.set(app.api.change(SignOutPhoneMutation(p.id)).signOutPhone.map { it.phoneFields }) } }) { Text("Sign out") }
                    }
                }
            }
        }
        item { OutlinedButton(onClick = { openInBrowser(context, app.session.server.toUri()) }, modifier = Modifier.fillMaxWidth()) { Text("Open the website") } }
        item { OutlinedButton(onClick = { leaving = true }, enabled = !act.busy, modifier = Modifier.fillMaxWidth()) { Text("Sign out", color = MaterialTheme.colorScheme.error) } }
        if (newer != null) item { Button(onClick = { openUpdatePage(context) }, modifier = Modifier.fillMaxWidth()) { Text("Get version $newer") } }
        item { Quiet("Version ${BuildConfig.VERSION_NAME}") }
    }
    if (leaving) {
        Ask("Sign out?", "You will need to sign in again to use the app on this phone.", "Sign out", onNo = { leaving = false }, onYes = {
            leaving = false
            act.run {
                // Without a connection the phone still forgets everything; the server's side runs out on its own.
                try { app.api.change(SignOutMutation()) } catch (e: ApiException) { if (!e.offline && e.code != ApiException.SIGNED_OUT) throw e }
                app.session.clear()
            }
        })
    }
}
