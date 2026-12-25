package bd.edu.ulab.mms.data

import bd.edu.ulab.mms.graphql.AttentionQuery

/** What to remember of something that waits for a teacher: which it is, and how many ("10 journal entries to review"). */
fun waitingKey(id: String, text: String) = "$id ${Regex("\\d+").find(text)?.value ?: "0"}"

/** What has begun to wait since [seen], or has become more. */
fun <T> newlyWaiting(seen: Set<String>, now: List<T>, key: (T) -> String): List<T> {
    val before = seen.associate { it.substringBeforeLast(' ') to (it.substringAfterLast(' ').toLongOrNull() ?: 0) }
    return now.filter { x -> val k = key(x); before[k.substringBeforeLast(' ')].let { it == null || (k.substringAfterLast(' ').toLongOrNull() ?: 0) > it } }
}

fun AttentionQuery.Attention.key() = waitingKey(id, text)
