package bd.edu.ulab.mms

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import bd.edu.ulab.mms.data.NotificationWorker
import bd.edu.ulab.mms.graphql.type.Role
import bd.edu.ulab.mms.ui.MmsTheme
import bd.edu.ulab.mms.ui.SignInPage
import bd.edu.ulab.mms.ui.UpdateGate
import bd.edu.ulab.mms.ui.student.StudentApp
import bd.edu.ulab.mms.ui.teacher.TeacherApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var signInError by mutableStateOf<String?>(null)
    private var signingIn by mutableStateOf(false)
    private var openAlerts by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        val app = App.of(this)
        setContent {
            MmsTheme {
                Surface {
                    val person by app.session.person.collectAsStateWithLifecycle()
                    LaunchedEffect(person?.role) { NotificationWorker.schedule(this@MainActivity, person?.role == Role.STUDENT) }
                    UpdateGate {
                        when (person?.role) {
                            Role.STUDENT -> StudentApp(openAlerts) { openAlerts = false }
                            Role.TEACHER -> TeacherApp()
                            else -> SignInPage(signInError, signingIn) { signInError = null; app.signIn.open(this) }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        if (intent.getBooleanExtra(NotificationWorker.OPEN_ALERTS, false)) openAlerts = true
        val back = intent.data?.takeIf { it.scheme == "ulabmms" && it.host == "signed-in" } ?: return
        signingIn = true
        lifecycleScope.launch {
            signInError = App.of(this@MainActivity).signIn.finish(back)
            signingIn = false
        }
    }
}
