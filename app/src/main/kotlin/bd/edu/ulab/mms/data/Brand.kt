package bd.edu.ulab.mms.data

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** The institution's logo as the website shows it (Admin -> Settings), kept on the phone for the next start. */
class Brand(context: Context, private val session: SessionStore) {
    private val file = File(context.filesDir, "logo.png")
    private val _logo = MutableStateFlow<ImageBitmap?>(null)

    /** Null until there is one. */
    val logo: StateFlow<ImageBitmap?> = _logo
    private var from: String? = null

    /** What is kept first, then the website's own: once per start, and again for another server. */
    suspend fun load() = withContext(Dispatchers.IO) {
        if (_logo.value == null && file.exists()) _logo.value = read(file.readBytes())
        val server = session.server
        if (from == server) return@withContext
        try {
            val bytes = fetch("$server/api/branding/email-logo") ?: return@withContext
            val image = read(bytes) ?: return@withContext
            _logo.value = image
            from = server
            file.writeBytes(bytes)
        } catch (_: IOException) {
            // Offline: the kept one, or the app's own picture.
        }
    }

    private fun fetch(address: String): ByteArray? {
        val c = URL(address).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        return try {
            if (c.responseCode == 200 && c.contentLength <= MAX) c.inputStream.use { it.readBytes() }.takeIf { it.size <= MAX } else null
        } finally {
            c.disconnect()
        }
    }

    private fun read(bytes: ByteArray) = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()

    private companion object {
        const val MAX = 2_000_000
    }
}
