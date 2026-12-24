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
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bd.edu.ulab.mms.App
import bd.edu.ulab.mms.BuildConfig
import bd.edu.ulab.mms.data.ApiException
import bd.edu.ulab.mms.data.Update
import bd.edu.ulab.mms.data.openInBrowser
import bd.edu.ulab.mms.graphql.AppInfoQuery
import kotlinx.coroutines.launch

/** What the server says about itself; null until it has answered. */
val LocalAppInfo = staticCompositionLocalOf<AppInfoQuery.App?> { null }

/** The website's page with the newest app and how to install it: when installing from here doesn't work. */
fun openUpdatePage(context: Context) = openInBrowser(context, "${App.of(context).session.server}/app".toUri())

/** Looks for a new version whenever the app comes to the front. Everything else, unless this build is too old for the server. */
@Composable
fun UpdateGate(asked: Boolean, onAsked: () -> Unit, content: @Composable () -> Unit) {
    val app = App.of(LocalContext.current)
    val info by app.updater.info.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(Unit) {
        // Offline is no reason to stop here; the pages say so themselves.
        scope.launch { try { app.updater.check() } catch (_: ApiException) { } }
        onPauseOrDispose {}
    }
    CompositionLocalProvider(LocalAppInfo provides info) {
        if ((info?.minimumBuild ?: 0) > BuildConfig.VERSION_CODE) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Logo(72)
                Text("Time to update", style = MaterialTheme.typography.headlineSmall)
                Text("This version no longer works with the website. The new one takes a minute.", textAlign = TextAlign.Center)
                UpdateSteps()
            }
        } else {
            content()
            val newer = app.updater.newer
            var told by remember { mutableStateOf(app.session.toldVersion) }
            if (newer != null && (newer != told || asked)) {
                val done = { app.session.toldVersion = newer; told = newer; onAsked() }
                AlertDialog(
                    onDismissRequest = done,
                    title = { Text("Version $newer is ready") },
                    text = { Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { Text("It installs over this one. You sign in again afterwards; nothing you saved is lost."); UpdateSteps() } },
                    confirmButton = {},
                    dismissButton = { TextButton(onClick = done) { Text("Later") } },
                )
            }
        }
    }
}

/** One button from "there is a new version" to the phone's installer, and what to do when that fails. */
@Composable
fun UpdateSteps() {
    val context = LocalContext.current
    val updater = App.of(context).updater
    val state by updater.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        when (val s = state) {
            is Update.Downloading -> { Quiet(if (s.part > 0) "Downloading, ${(s.part * 100).toInt()}%" else "Downloading"); Bar(s.part) }
            is Update.Failed -> { Notice(s.why); Button({ updater.install() }, Modifier.fillMaxWidth()) { Text("Try again") }; OutlinedButton({ openUpdatePage(context) }, Modifier.fillMaxWidth()) { Text("Get it from the website") } }
            is Update.Ready ->
                if (s.allowed) { Quiet("Your phone asks once more before it installs."); Button({ updater.install() }, Modifier.fillMaxWidth()) { Text("Install") } }
                else { Quiet("One time only: turn on \"Allow from this source\", then come back here."); Button({ updater.allow(context) }, Modifier.fillMaxWidth()) { Text("Allow updates") } }
            Update.None -> Button({ updater.install() }, Modifier.fillMaxWidth()) { Text("Update now") }
        }
    }
}

/** On the first page until the new version is in. */
@Composable
fun UpdateBanner() {
    val app = App.of(LocalContext.current)
    app.updater.info.collectAsStateWithLifecycle().value
    val newer = app.updater.newer ?: return
    Block(color = MaterialTheme.colorScheme.primaryContainer) {
        Text("Version $newer is ready", style = MaterialTheme.typography.titleMedium)
        UpdateSteps()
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
                    Icons.Outlined.Bolt to "Quick exams, written and answered here",
                    Icons.Outlined.Notifications to "Updates and deadlines on your phone",
                ).forEach { (icon, text) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { IconSpot(icon, size = 36); Text(text, style = MaterialTheme.typography.bodyMedium) }
                }
            }
            if (app.session.signedOutByUpdate && error == null) Block(color = MaterialTheme.colorScheme.primaryContainer) {
                Text("You're on version ${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.SemiBold)
                Text("Please sign in again to finish the update.", style = MaterialTheme.typography.bodyMedium)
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
            text = { TextBox(server, { server = it }, "Address") },
            confirmButton = { TextButton(onClick = { app.session.server = server; editServer = false }) { Text("Use it") } },
        )
    }
}
