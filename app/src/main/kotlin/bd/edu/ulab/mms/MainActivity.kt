package bd.edu.ulab.mms

import bd.edu.ulab.mms.data.Language
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import bd.edu.ulab.mms.data.LINK_HOSTS
import bd.edu.ulab.mms.data.NotificationWorker
import bd.edu.ulab.mms.data.Proof
import bd.edu.ulab.mms.data.Reminders
import bd.edu.ulab.mms.data.Updater
import bd.edu.ulab.mms.data.hideFromRecents
import bd.edu.ulab.mms.data.openInBrowser
import bd.edu.ulab.mms.data.shortcuts
import bd.edu.ulab.mms.data.studentRoute
import bd.edu.ulab.mms.data.teacherRoute
import bd.edu.ulab.mms.graphql.type.Role
import bd.edu.ulab.mms.ui.Backdrop
import bd.edu.ulab.mms.ui.LocalProof
import bd.edu.ulab.mms.ui.LockGate
import bd.edu.ulab.mms.ui.MmsTheme
import bd.edu.ulab.mms.ui.NewsOnce
import bd.edu.ulab.mms.ui.SignInPage
import bd.edu.ulab.mms.ui.UpdateGate
import bd.edu.ulab.mms.ui.student.StudentApp
import bd.edu.ulab.mms.ui.teacher.TeacherApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val proof = Proof(this)
    private var signInError by mutableStateOf<String?>(null)
    private var signingIn by mutableStateOf(false)
    private var openAlerts by mutableStateOf(false)
    private var openUpdate by mutableStateOf(false)
    /** A page of the website from an email or a message, until it has been opened - after signing in, if need be. */
    private var link by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handle(intent)
        val app = App.of(this)
        lifecycleScope.launch { app.brand.load() }
        lifecycleScope.launch { app.api.retire() }
        app.updater.tidy()
        Updater.schedule(this)
        hideFromRecents(this, app.session.lock)
        setContent {
            CompositionLocalProvider(LocalProof provides proof) { MmsTheme {
                Backdrop {
                    val person by app.session.person.collectAsStateWithLifecycle()
                    LaunchedEffect(person?.role) { if (person != null) app.looks.refresh() }
                    LaunchedEffect(person?.role) { NotificationWorker.schedule(this@MainActivity, person?.role); Reminders.plan(app) }
                    LaunchedEffect(person?.role, Language.bangla) { shortcuts(this@MainActivity, person?.role); TodayWidget.refresh(this@MainActivity) }
                    // No page here for it, or it is for the other kind of account: the website shows it.
                    val route = link?.let { if (person?.role == Role.TEACHER) teacherRoute(it.pathAndQuery()) else studentRoute(it.pathAndQuery()) }
                    LaunchedEffect(link, person?.role) { link?.let { if (person != null && route == null) { link = null; openInBrowser(this@MainActivity, it) } } }
                    UpdateGate(openUpdate, { openUpdate = false }) {
                        when (person?.role) {
                            Role.STUDENT -> { StudentApp(openAlerts, { openAlerts = false }, route) { link = null }; NewsOnce(teacher = false) }
                            Role.TEACHER -> LockGate { TeacherApp(route) { link = null }; NewsOnce(teacher = true) }
                            else -> SignInPage(signInError, signingIn) { signInError = null; app.signIn.open(this@MainActivity) }
                        }
                    }
                }
            } }
        }
    }

    /** Whatever was done here (a class opened, say) shows on the home screen by the time they are back there. */
    override fun onStart() {
        super.onStart()
        App.of(this).inFront = true
        App.of(this).lock.back()
        App.of(this).unsent.now()
    }

    override fun onStop() {
        super.onStop()
        App.of(this).inFront = false
        if (!isChangingConfigurations) App.of(this).lock.left()
        lifecycleScope.launch { Reminders.plan(App.of(this@MainActivity)) }
        TodayWidget.refresh(this)
    }

    override fun onResume() {
        super.onResume()
        App.of(this).updater.resumed()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        if (intent.getBooleanExtra(NotificationWorker.OPEN_ALERTS, false)) openAlerts = true
        if (intent.getBooleanExtra(Updater.OPEN_UPDATE, false)) openUpdate = true
        // Only a path of our own website, never an address: other apps can start this page too.
        intent.getStringExtra(NotificationWorker.OPEN_PATH)?.takeIf { Regex("/(?!/)[\\w/?&=.-]*").matches(it) }?.let { link = (App.of(this).session.server + it).toUri() }
        intent.data?.takeIf { it.scheme in setOf("https", "http") && it.host in LINK_HOSTS }?.let { link = it.buildUpon().scheme("https").build() }
        val back = intent.data?.takeIf { it.scheme == "ulabmms" && it.host == "signed-in" } ?: return
        signingIn = true
        lifecycleScope.launch {
            signInError = App.of(this@MainActivity).signIn.finish(back)
            signingIn = false
        }
    }
}

private fun Uri.pathAndQuery() = path.orEmpty() + query?.let { "?$it" }.orEmpty()
