package bd.edu.ulab.mms

import android.app.Application
import android.content.Context
import bd.edu.ulab.mms.data.Api
import bd.edu.ulab.mms.data.Brand
import bd.edu.ulab.mms.data.SessionStore
import bd.edu.ulab.mms.data.SignIn

class App : Application() {
    val session by lazy { SessionStore(this) }
    val api by lazy { Api(session) }
    val brand by lazy { Brand(this, session) }
    val signIn by lazy { SignIn(session, api) }

    companion object {
        fun of(context: Context) = context.applicationContext as App
    }
}
