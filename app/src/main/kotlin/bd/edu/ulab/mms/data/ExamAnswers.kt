package bd.edu.ulab.mms.data

import android.content.Context
import androidx.core.content.edit
import bd.edu.ulab.mms.graphql.fragment.Sitting
import bd.edu.ulab.mms.graphql.type.AnswerBlockInput
import bd.edu.ulab.mms.graphql.type.ExamAnswerInput
import com.apollographql.apollo.api.Optional
import org.json.JSONArray
import org.json.JSONObject

/** Part of a written answer: words, a picture, or formatting made on the website, which goes back as it came. */
data class Piece(val text: String? = null, val picture: String? = null, val kept: String? = null)

/** A student's answer to one question, of whichever kind it is. */
data class MyAnswer(
    val choice: Int? = null, val text: String? = null, val code: String? = null, val language: String? = null, val pieces: List<Piece>? = null,
    val pastes: Int = 0, val pasted: Int = 0,
) {
    val empty get() = choice == null && text.isNullOrBlank() && code.isNullOrBlank() && pieces.orEmpty().all { it.text.isNullOrBlank() && it.picture == null && it.kept == null }

    /** The same answer, however the pieces are cut and whatever was counted. */
    fun sameAs(o: MyAnswer) = says() == o.says()
    private fun says() = listOf(choice, text?.trim().orEmpty(), code?.trim().orEmpty(), pieces.orEmpty().joinToString("\n") { it.kept ?: it.picture ?: it.text.orEmpty() }.trim())

    fun input(): Optional<ExamAnswerInput?> = if (empty) Optional.present(null) else Optional.present(
        ExamAnswerInput(
            choice = Optional.presentIfNotNull(choice), text = Optional.presentIfNotNull(text), code = Optional.presentIfNotNull(code), language = Optional.presentIfNotNull(language),
            blocks = Optional.presentIfNotNull(pieces?.map { AnswerBlockInput(Optional.presentIfNotNull(it.text), Optional.presentIfNotNull(it.picture), Optional.presentIfNotNull(it.kept)) }),
            pastes = Optional.present(pastes), pasted = Optional.present(pasted),
        ),
    )

    fun json(): JSONObject = JSONObject().putOpt("choice", choice).putOpt("text", text).putOpt("code", code).putOpt("language", language).put("pastes", pastes).put("pasted", pasted)
        .putOpt("pieces", pieces?.let { all -> JSONArray(all.map { JSONObject().putOpt("text", it.text).putOpt("picture", it.picture).putOpt("kept", it.kept) }) })

    companion object {
        fun of(a: Sitting.Answer?) = if (a == null) MyAnswer() else MyAnswer(a.choice, a.text, a.code, a.language, a.blocks?.map { Piece(it.text, it.picture, it.kept) })

        private fun JSONObject.word(name: String) = if (has(name)) getString(name) else null
        fun of(j: JSONObject) = MyAnswer(
            if (j.has("choice")) j.getInt("choice") else null, j.word("text"), j.word("code"), j.word("language"),
            j.optJSONArray("pieces")?.let { all -> List(all.length()) { i -> all.getJSONObject(i).let { Piece(it.word("text"), it.word("picture"), it.word("kept")) } } }, j.optInt("pastes"), j.optInt("pasted"),
        )
    }
}

/**
 * Answers the server has not confirmed yet, kept on the phone in case the app or the connection is lost
 * in the middle of an exam. An answer leaves as soon as it is saved, and all of them once the paper is in.
 */
class ExamAnswers(context: Context) {
    private val prefs = context.getSharedPreferences("exam-answers", Context.MODE_PRIVATE)
    private fun key(exam: String, student: String, position: Int) = "$exam/$student/$position"

    /** `before`: what the server had when this was written. */
    fun keep(exam: String, student: String, position: Int, answer: MyAnswer, before: MyAnswer) = prefs.edit { putString(key(exam, student, position), JSONObject().put("now", answer.json()).put("before", before.json()).toString()) }
    fun saved(exam: String, student: String, position: Int) = prefs.edit { remove(key(exam, student, position)) }
    /** What was lost on its way - unless the answer has been changed somewhere else since. */
    fun kept(exam: String, student: String, position: Int, saved: MyAnswer): MyAnswer? = prefs.getString(key(exam, student, position), null)
        ?.let { runCatching { JSONObject(it).let { j -> MyAnswer.of(j.getJSONObject("now")) to MyAnswer.of(j.getJSONObject("before")) } }.getOrNull() }
        ?.takeIf { (now, before) -> !now.sameAs(saved) && (saved.empty || before.sameAs(saved)) }?.first
    fun forget(exam: String, student: String) = prefs.edit { prefs.all.keys.filter { it.startsWith("$exam/$student/") }.forEach(::remove) }
}
