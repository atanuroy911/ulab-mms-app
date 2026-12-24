package bd.edu.ulab.mms.data

import java.net.URI
import java.net.URLDecoder

/** What an attendance QR says: which course, and the live code's token. */
data class CheckInLink(val courseId: String, val token: String?) {
    companion object {
        private val PATH = Regex("^/attendance/checkin/([a-f0-9]{24})/?$", RegexOption.IGNORE_CASE)

        /**
         * Null for anything that isn't a check-in address. Which site it names doesn't matter (the website has more
         * than one name): it is never opened, and only the app's own server is asked about the class.
         */
        fun parse(text: String): CheckInLink? {
            val uri = runCatching { URI(text.trim()) }.getOrNull() ?: return null
            if (uri.scheme != "https" && uri.scheme != "http") return null
            val courseId = PATH.find(uri.path.orEmpty())?.groupValues?.get(1) ?: return null
            val token = uri.rawQuery.orEmpty().split('&').firstOrNull { it.startsWith("t=") }?.drop(2)?.let { URLDecoder.decode(it, "UTF-8") }
            return CheckInLink(courseId, token?.takeIf { it.isNotEmpty() && it.length <= 500 })
        }
    }
}
