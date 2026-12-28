package bd.edu.ulab.mms.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import bd.edu.ulab.mms.BuildConfig
import bd.edu.ulab.mms.graphql.type.Role
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Person(val role: Role, val name: String, val studentId: String?)
/** Dark like the website, light, or as the phone is set. */
enum class Look { DARK, LIGHT, PHONE }

data class Tokens(val access: String, val refresh: String)

/** Who is signed in on this phone, and their tokens - encrypted with a key that never leaves the phone. */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val _person = MutableStateFlow(readPerson())
    val person: StateFlow<Person?> = _person

    // Before init, which may sign out and so put the look back to the standard one.
    private val _appearance = MutableStateFlow(Appearance.of(prefs.getString("appearance", null)))
    val appearance: StateFlow<Appearance> = _appearance

    @Volatile
    var tokens: Tokens? = if (_person.value == null) null else readTokens()
        private set

    /** Goes up when somebody signs out, so that what was on its way for them is not kept for the next. */
    @Volatile
    var signIns = 0
        private set
    var onClear: () -> Unit = {}

    init {
        // Restored without its key (or damaged): sign in again.
        if (_person.value != null && tokens == null) clear()
        afterUpdate()
    }

    /** A new version starts with a fresh sign-in, so nothing an older one kept is carried on. */
    private fun afterUpdate() {
        // 0: a version from before this was kept (1.1).
        val before = prefs.getInt("build", 0)
        if (before == BuildConfig.VERSION_CODE) return
        val old = tokens
        if (old != null) {
            prefs.edit(commit = true) { putString("retired", encrypt("${old.access}\n${old.refresh}")); putBoolean("updated", true) }
            clear()
        }
        prefs.edit(commit = true) {
            putInt("build", BuildConfig.VERSION_CODE)
            // Not after a first install; and somebody who skipped a version hears about that one too.
            if ((before > 0 || old != null) && !prefs.contains("newsSince")) putInt("newsSince", before)
        }
    }

    /** The sign-in from before the update, until the server has been told it is over (Api.retire). */
    var retired: Tokens?
        get() = readTokens("retired")
        set(value) = prefs.edit(commit = true) { if (value == null) remove("retired") else putString("retired", encrypt("${value.access}\n${value.refresh}")) }

    /** Signed out by an update: the sign-in page says so, until someone signs in. */
    val signedOutByUpdate get() = prefs.getBoolean("updated", false)

    private val _look = MutableStateFlow(Look.entries.find { it.name == prefs.getString("look", null) } ?: Look.DARK)
    val look: StateFlow<Look> = _look
    fun setLook(look: Look) {
        prefs.edit { putString("look", look.name) }
        _look.value = look
    }

    /** False while a choice made here still has to reach the account. */
    val appearanceSent get() = prefs.getBoolean("appearanceSent", true)
    fun setAppearance(a: Appearance, sent: Boolean) {
        prefs.edit { putString("appearance", a.json()); putBoolean("appearanceSent", sent) }
        _appearance.value = a
    }

    /** The website. Only debug builds can point elsewhere. */
    var server: String
        get() = (if (BuildConfig.DEBUG) prefs.getString("server", null) else null) ?: BuildConfig.SERVER
        set(value) = prefs.edit { putString("server", value.trim().trimEnd('/')) }

    /** The build whose news the person has not seen anything newer of; null: nothing to tell. */
    var newsSince: Int?
        get() = if (prefs.contains("newsSince")) prefs.getInt("newsSince", 0) else null
        set(value) = prefs.edit { if (value == null) remove("newsSince") else putInt("newsSince", value) }

    /** Teachers: the app opens with the phone's own lock. About this phone, so it stays after signing out. */
    var lock: Boolean
        get() = prefs.getBoolean("lock", false)
        set(value) = prefs.edit(commit = true) { putBoolean("lock", value) }

    /** A reminder before each class. */
    var remind: Boolean
        get() = prefs.getBoolean("remind", true)
        set(value) = prefs.edit { putBoolean("remind", value) }

    /** The class a reminder was last shown for, by its start. */
    var reminded: String?
        get() = prefs.getString("reminded", null)
        set(value) = prefs.edit { putString("reminded", value) }

    /** The newest notification already shown outside the app. */
    var lastNotified: String?
        get() = prefs.getString("lastNotified", null)
        set(value) = prefs.edit { putString("lastNotified", value) }

    /** Teachers: what was already waiting for them the last time anybody looked, here or in the background. Null: not looked yet. */
    var seenWaiting: Set<String>?
        get() = prefs.getStringSet("seenWaiting", null)?.toSet()
        set(value) = prefs.edit { putStringSet("seenWaiting", value) }

    /** The new version the person has already been told about. */
    var toldVersion: String?
        get() = prefs.getString("toldVersion", null)
        set(value) = prefs.edit { putString("toldVersion", value) }

    /** Android shows its question only so often; after the first, its settings page is the way. */
    var askedNotify: Boolean
        get() = prefs.getBoolean("askedNotify", false)
        set(value) = prefs.edit { putBoolean("askedNotify", value) }

    /** The new version a notification has already told about. */
    var notifiedVersion: String?
        get() = prefs.getString("notifiedVersion", null)
        set(value) = prefs.edit { putString("notifiedVersion", value) }

    fun signedIn(person: Person, tokens: Tokens) {
        save(tokens)
        prefs.edit {
            putString("role", person.role.rawValue)
            putString("name", person.name)
            putString("studentId", person.studentId)
            remove("updated")
        }
        _person.value = person
    }

    /** Renamed in the app. */
    fun rename(name: String) {
        prefs.edit { putString("name", name) }
        _person.value = _person.value?.copy(name = name)
    }

    fun save(tokens: Tokens) {
        prefs.edit(commit = true) { putString("tokens", encrypt("${tokens.access}\n${tokens.refresh}")) }
        this.tokens = tokens
    }

    fun seal(text: String) = encrypt(text)
    fun unseal(text: String) = decrypt(text)

    fun clear() {
        tokens = null
        signIns++
        prefs.edit { listOf("tokens", "role", "name", "studentId", "lastNotified", "seenWaiting", "appearance", "appearanceSent").forEach(::remove) }
        _appearance.value = Appearance()
        _person.value = null
        onClear()
    }

    // The half-finished sign-in: the browser may outlive the app.
    fun startSignIn(p: Pkce) = prefs.edit(commit = true) { putString("verifier", encrypt(p.verifier)); putString("state", p.state) }

    /** The secret of the sign-in with this state; it can be taken once. */
    fun takeVerifier(state: String?): String? {
        val verifier = prefs.getString("verifier", null)
        val ours = prefs.getString("state", null)
        if (state == null || state != ours || verifier == null) return null
        prefs.edit { remove("verifier"); remove("state") }
        return decrypt(verifier)
    }

    private fun readPerson(): Person? {
        val role = prefs.getString("role", null)?.let(Role::safeValueOf) ?: return null
        return Person(role, prefs.getString("name", "").orEmpty(), prefs.getString("studentId", null))
    }

    private fun readTokens(name: String = "tokens"): Tokens? {
        val parts = prefs.getString(name, null)?.let(::decrypt)?.split("\n") ?: return null
        return if (parts.size == 2) Tokens(parts[0], parts[1]) else null
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generateKey()
        }
    }

    private fun encrypt(text: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(text: String): String? = runCatching {
        val bytes = Base64.decode(text, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV)) }
        String(cipher.doFinal(bytes, IV, bytes.size - IV))
    }.getOrNull()

    private companion object {
        const val KEY = "mms_session"
        const val IV = 12
    }
}
