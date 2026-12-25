package bd.edu.ulab.mms

import android.app.Application
import android.content.Context
import bd.edu.ulab.mms.data.Api
import bd.edu.ulab.mms.data.Brand
import bd.edu.ulab.mms.data.Kept
import bd.edu.ulab.mms.data.Looks
import bd.edu.ulab.mms.data.SessionStore
import bd.edu.ulab.mms.data.SignIn
import bd.edu.ulab.mms.data.Updater

class App : Application() {
    val session by lazy { SessionStore(this) }
    private val kept by lazy { Kept(this, session) }
    val api by lazy { Api(session, kept) }
    val brand by lazy { Brand(this, session) }
    val looks by lazy { Looks(session, api) }
    val signIn by lazy { SignIn(session, api) }
    val updater by lazy { Updater(this, api, session) }

    companion object {
        fun of(context: Context) = context.applicationContext as App
    }
}
