package bd.edu.ulab.mms.data

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Where downloads wait to be opened. Android may empty it; nothing here is the only copy. */
fun sharedFile(context: Context, name: String): File =
    File(context.cacheDir, "shared").apply { mkdirs() }.let { File(it, name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim('.', ' ').take(120).ifEmpty { "file" }) }

/**
 * Downloads to a file and returns the answer's status; anything but 200 leaves no file. What the server
 * says is wrong is thrown in its own words. `progress`: 0 to 1, when the size is known.
 */
suspend fun fetch(url: String, to: File, token: String? = null, progress: (Float) -> Unit = {}): Int = withContext(Dispatchers.IO) {
    val part = File(to.path + ".part")
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 20_000
        c.readTimeout = 90_000 // A course file is made while we wait.
        if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
        val status = c.responseCode
        if (status == 401) return@withContext status
        if (status != 200) {
            val said = c.errorStream?.bufferedReader()?.use { it.readText() }?.let { runCatching { JSONObject(it).getString("error") }.getOrNull() }
            if (said != null) throw ApiException(said)
            return@withContext status
        }
        val size = c.contentLengthLong
        var done = 0L
        c.inputStream.use { from ->
            part.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    ensureActive()
                    val n = from.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    done += n
                    if (size > 0) progress(done / size.toFloat())
                }
            }
        }
        if (size > 0 && done != size) throw IOException("Cut off")
        to.delete()
        if (!part.renameTo(to)) throw IOException("Not saved")
        status
    } catch (e: IOException) {
        throw ApiException("The download didn't finish. Check your internet and try again.", ApiException.OFFLINE)
    } finally {
        c.disconnect()
        part.delete()
    }
}

/** Posts a file and returns the JSON answer; null: the token has run out. */
suspend fun send(url: String, bytes: ByteArray, type: String, token: String): JSONObject? = withContext(Dispatchers.IO) {
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 20_000
        c.readTimeout = 90_000
        c.setFixedLengthStreamingMode(bytes.size)
        c.setRequestProperty("Authorization", "Bearer $token")
        c.setRequestProperty("Content-Type", type)
        c.outputStream.use { it.write(bytes) }
        val status = c.responseCode
        if (status == 401) return@withContext null
        val said = (if (status in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (status !in 200..299) throw ApiException(said?.optString("error")?.ifEmpty { null } ?: "It could not be sent ($status). Try again in a moment.")
        said ?: throw ApiException("The server isn't answering properly. Try again in a moment.")
    } catch (e: IOException) {
        throw ApiException("It could not be sent. Check your internet and try again.", ApiException.OFFLINE)
    } finally {
        c.disconnect()
    }
}

/** Opens a file in the phone's app for it, or offers to send it somewhere when there is none. */
fun openFile(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "application/octet-stream"
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    } catch (_: ActivityNotFoundException) {
        shareFile(context, file)
    }
}

/** Save to Drive, send by mail, print...: whatever the phone offers. */
fun shareFile(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "application/octet-stream"
    val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(file.name, uri)
    try {
        context.startActivity(Intent.createChooser(send, file.name))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, tr("No app on this phone opens this file."), Toast.LENGTH_LONG).show()
    }
}
