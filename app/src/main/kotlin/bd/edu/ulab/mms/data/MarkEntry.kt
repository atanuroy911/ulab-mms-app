package bd.edu.ulab.mms.data

/** What was typed for one student, understood - or why not. */
sealed interface MarkEntry {
    /** cos and nonCo are null for an exam with one plain mark. */
    data class Mark(val total: Double, val cos: List<Double>?, val nonCo: Double?, val questions: List<Int>? = null) : MarkEntry
    /** Every box emptied: not marked, rather than 0. */
    data object Clear : MarkEntry
    data class Wrong(val why: String) : MarkEntry

    companion object {
        private fun text(n: Double?) = n?.let { bd.edu.ulab.mms.ui.number(it) }.orEmpty()

        /** The boxes as saved: one, or one per CO and then Non-CO. */
        fun boxes(cos: Int, mark: Double?, coMarks: List<Double>?, nonCo: Double?, questions: Int = 0, questionMarks: List<Int>? = null): List<String> =
            if (questions > 0) List(questions) { questionMarks?.getOrNull(it)?.toString().orEmpty() } else if (cos == 0) listOf(text(mark)) else List(cos) { text(coMarks?.getOrNull(it)) } + text(nonCo)

        fun read(boxes: List<String>, cos: Int, outOf: Double, questions: Int = 0): MarkEntry {
            val numbers = boxes.map { b ->
                // Some keyboards type a comma.
                val t = b.trim().replace(',', '.')
                if (t.isEmpty()) null else t.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return Wrong("Numbers only")
            }
            // Only reached with a saved mark deleted from its box.
            if (numbers.all { it == null }) return Clear
            if (questions > 0) {
                if (numbers.any { it == null }) return Wrong("Fill in every question (0 if none)")
                if (numbers.any { it!! < 0 || it % 1 != 0.0 }) return Wrong("Whole marks only, 0 or more")
                val sum = numbers.sumOf { it!! }
                return if (sum > outOf) Wrong("More than ${text(outOf)}") else Mark(sum, null, null, numbers.map { it!!.toInt() })
            }
            if (numbers.any { it != null && it < 0 }) return Wrong("Marks can't be below 0")
            if (cos > 0 && numbers.take(cos).any { it == null }) return Wrong("Fill in every CO (0 if none)")
            val total = Math.round(numbers.sumOf { it ?: 0.0 } * 100) / 100.0
            if (total > outOf) return Wrong("More than ${text(outOf)}")
            return if (cos == 0) Mark(total, null, null) else Mark(total, numbers.take(cos).map { it!! }, numbers[cos] ?: 0.0)
        }
    }
}
