package bd.edu.ulab.mms.data

/** What was typed for one student, understood - or why not. */
sealed interface MarkEntry {
    /** cos and nonCo are null for an exam with one plain mark. */
    data class Mark(val total: Double, val cos: List<Double>?, val nonCo: Double?) : MarkEntry
    data class Wrong(val why: String) : MarkEntry

    companion object {
        private fun text(n: Double?) = n?.let { bd.edu.ulab.mms.ui.number(it) }.orEmpty()

        /** The boxes as saved: one, or one per CO and then Non-CO. */
        fun boxes(cos: Int, mark: Double?, coMarks: List<Double>?, nonCo: Double?): List<String> =
            if (cos == 0) listOf(text(mark)) else List(cos) { text(coMarks?.getOrNull(it)) } + text(nonCo)

        fun read(boxes: List<String>, cos: Int, outOf: Double): MarkEntry {
            val numbers = boxes.map { b ->
                // Some keyboards type a comma.
                val t = b.trim().replace(',', '.')
                if (t.isEmpty()) null else t.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return Wrong("Numbers only")
            }
            if (numbers.any { it != null && it < 0 }) return Wrong("Marks can't be below 0")
            // Only reached with a saved mark deleted from its box.
            if (numbers.all { it == null }) return Wrong("Type the new mark. To remove one, use the website.")
            if (cos > 0 && numbers.take(cos).any { it == null }) return Wrong("Fill in every CO (0 if none)")
            val total = Math.round(numbers.sumOf { it ?: 0.0 } * 100) / 100.0
            if (total > outOf) return Wrong("More than ${text(outOf)}")
            return if (cos == 0) Mark(total, null, null) else Mark(total, numbers.take(cos).map { it!! }, numbers[cos] ?: 0.0)
        }
    }
}
