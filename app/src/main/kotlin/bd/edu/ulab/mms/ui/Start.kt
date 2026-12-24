package bd.edu.ulab.mms.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.BuildConfig
import bd.edu.ulab.mms.data.ApiException
import bd.edu.ulab.mms.data.isNewer
import bd.edu.ulab.mms.data.openInBrowser
import bd.edu.ulab.mms.graphql.AppInfoQuery

/** What the server says about itself; null until it has answered. */
val LocalAppInfo = staticCompositionLocalOf<AppInfoQuery.App?> { null }

/** The released version, when it is newer than this one. */
fun newVersion(latest: String?) = latest?.takeIf { isNewer(it, BuildConfig.VERSION_NAME) }

/** The website's page with the newest app and how to install it. */
fun openUpdatePage(context: Context) = openInBrowser(context, "${App.of(context).session.server}/app".toUri())

/** Everything, unless this build is too old for the server. */
@Composable
fun UpdateGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val app = App.of(context)
    var info by remember { mutableStateOf<AppInfoQuery.App?>(null) }
    LaunchedEffect(Unit) {
        // Offline is no reason to stop here; the pages say so themselves.
        try { info = app.api.anonymous(AppInfoQuery()).app } catch (_: ApiException) { }
    }
    CompositionLocalProvider(LocalAppInfo provides info) {
        if ((info?.minimumBuild ?: 0) > BuildConfig.VERSION_CODE) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Text("Time to update", style = MaterialTheme.typography.headlineSmall)
                Text("This version of the app no longer works with the website. Install the new one to go on.", textAlign = TextAlign.Center)
                Button(onClick = { openUpdatePage(context) }) { Text("Get the new version") }
            }
        } else {
            content()
            val newer = newVersion(info?.latestVersion)
            var told by remember { mutableStateOf(app.session.toldVersion) }
            if (newer != null && newer != told) {
                val done = { app.session.toldVersion = newer; told = newer }
                AlertDialog(
                    onDismissRequest = done,
                    title = { Text("Version $newer is out") },
                    text = { Text("Install it over this one; you stay signed in. You can also do it later, from Me.") },
                    confirmButton = { TextButton(onClick = { done(); openUpdatePage(context) }) { Text("Get it") } },
                    dismissButton = { TextButton(onClick = done) { Text("Later") } },
                )
            }
        }
    }
}

@Composable
fun SignInPage(error: String?, busy: Boolean, onSignIn: () -> Unit) {
    val context = LocalContext.current
    val app = App.of(context)
    val info = LocalAppInfo.current
    var editServer by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().safeDrawingPadding(), Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Logo(88)
            Text(info?.name ?: "ULAB MMS", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text("Marks, attendance and capstone, for students and teachers.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Block {
                listOf(
                    Icons.Outlined.Assessment to "Marks and grades as they come in",
                    Icons.Outlined.QrCodeScanner to "Attendance with one scan",
                    Icons.Outlined.Notifications to "Updates and deadlines on your phone",
                ).forEach { (icon, text) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { IconSpot(icon, size = 36); Text(text, style = MaterialTheme.typography.bodyMedium) }
                }
            }
            if (error != null) Notice(error)
            Button(onClick = onSignIn, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text("Sign in", style = MaterialTheme.typography.titleMedium)
            }
            Quiet("Your browser opens so you can sign in with the account you use on the website, then brings you back here.", Modifier.fillMaxWidth(), TextAlign.Center)
            TextButton(onClick = { openInBrowser(context, app.session.server.toUri()) }) { Text("Open the website") }
            if (BuildConfig.DEBUG) TextButton(onClick = { editServer = true }) { Text("Server: ${app.session.server}") }
        }
    }
    if (editServer) {
        var server by rememberSaveable { mutableStateOf(app.session.server) }
        AlertDialog(
            onDismissRequest = { editServer = false },
            title = { Text("Test server") },
            text = { OutlinedTextField(server, { server = it }, singleLine = true, label = { Text("Address") }) },
            confirmButton = { TextButton(onClick = { app.session.server = server; editServer = false }) { Text("Use it") } },
        )
    }
}
