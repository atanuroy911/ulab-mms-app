package bd.edu.ulab.mms

import bd.edu.ulab.mms.data.Language
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import bd.edu.ulab.mms.data.Api
import bd.edu.ulab.mms.data.Brand
import bd.edu.ulab.mms.data.Kept
import bd.edu.ulab.mms.data.Lock
import bd.edu.ulab.mms.data.Looks
import bd.edu.ulab.mms.data.SessionStore
import bd.edu.ulab.mms.data.SignIn
import bd.edu.ulab.mms.data.Unsent
import bd.edu.ulab.mms.data.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Language.start(this)
        unsent.belongsTo(session.person.value)
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch { session.person.collect { unsent.belongsTo(it) } }
        // The widget shows whoever is signed in now, in their colours - also when the server ended the sign-in in the background.
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            combine(session.person, session.appearance, session.look) { p, a, l -> Triple(p?.role, a, l) }.distinctUntilChanged().drop(1).collect { TodayWidget.refresh(this@App) }
        }
    }

    /** The app is on the screen. */
    @Volatile var inFront = false

    val session by lazy { SessionStore(this) }
    val kept by lazy { Kept(this, session) }
    val api by lazy { Api(session, kept) }
    val unsent by lazy { Unsent(this, session, api) }
    val brand by lazy { Brand(this, session) }
    val looks by lazy { Looks(session, api) }
    val signIn by lazy { SignIn(session, api) }
    val lock by lazy { Lock(session, getSystemService(KeyguardManager::class.java)) }
    val updater by lazy { Updater(this, api, session) }

    companion object {
        fun of(context: Context) = context.applicationContext as App
    }
}
