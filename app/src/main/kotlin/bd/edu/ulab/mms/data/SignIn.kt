package bd.edu.ulab.mms.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import bd.edu.ulab.mms.App
import android.os.Build
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import bd.edu.ulab.mms.graphql.SignInMutation
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** The app's secret for one sign-in: the browser only ever sees its hash, so a caught code is useless. */
data class Pkce(val verifier: String, val state: String) {
    val challenge: String get() = encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

    companion object {
        private val encoder = Base64.getUrlEncoder().withoutPadding()
        private fun encode(bytes: ByteArray): String = encoder.encodeToString(bytes)
        private fun random(bytes: Int) = encode(ByteArray(bytes).also(SecureRandom()::nextBytes))
        fun create() = Pkce(random(32), random(16))
    }
}

/**
 * Opens a page of the website over the app, in the phone's own browser. The browser is named, because
 * the app itself opens many of the website's links (MainActivity) and would be handed them back.
 */
fun openInBrowser(context: Context, uri: Uri) {
    try {
        // The browser's bar in the app's own colours.
        val look = App.of(context).session.look.value
        val phoneDark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val dark = look == Look.DARK || look == Look.PHONE && phoneDark
        val bar = CustomTabColorSchemeParams.Builder().setToolbarColor(if (dark) 0xFF111827.toInt() else 0xFFF8F8F8.toInt()).build()
        CustomTabsIntent.Builder().setShowTitle(true).setDefaultColorSchemeParams(bar)
            .setColorScheme(if (dark) CustomTabsIntent.COLOR_SCHEME_DARK else CustomTabsIntent.COLOR_SCHEME_LIGHT).build()
            .run {
                // So that the website doesn't offer this app to someone who is in it.
                intent.putExtra(Intent.EXTRA_REFERRER, Uri.parse("android-app://${context.packageName}"))
                val browser = CustomTabsClient.getPackageName(context, null)
                if (browser != null) { intent.setPackage(browser); launchUrl(context, uri) }
                else context.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER).setData(uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, tr("No browser is installed on this phone."), Toast.LENGTH_LONG).show()
    }
}

/** Signing in happens on the website, with the person's own account; the app never sees a password. */
class SignIn(private val session: SessionStore, private val api: Api) {
    fun open(context: Context) {
        val pkce = Pkce.create()
        session.startSignIn(pkce)
        val uri = "${session.server}/app-signin".toUri().buildUpon()
            .appendQueryParameter("challenge", pkce.challenge)
            .appendQueryParameter("state", pkce.state)
            .appendQueryParameter("device", "${Build.MANUFACTURER.replaceFirstChar(Char::uppercase)} ${Build.MODEL}")
            .build()
        openInBrowser(context, uri)
    }

    /** ulabmms://signed-in?state=...&code=... - null when all is well, else what to tell the person. */
    suspend fun finish(back: Uri): String? {
        val verifier = session.takeVerifier(back.getQueryParameter("state")) ?: return "That sign-in has expired. Please try again."
        val code = back.getQueryParameter("code") ?: return null // They pressed Cancel.
        return try {
            val r = api.anonymous(SignInMutation(code, verifier)).signIn
            session.signedIn(Person(r.me.role, r.me.name, r.me.studentId), Tokens(r.tokens.accessToken, r.tokens.refreshToken))
            null
        } catch (e: ApiException) {
            e.message
        }
    }
}
