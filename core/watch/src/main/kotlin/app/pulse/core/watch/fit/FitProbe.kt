package app.pulse.core.watch.fit

/**
 * Debug aid: a one-line description of what a FIT file holds (which message numbers, how many, which fields, and the
 * first values of each), so files the app does not decode yet can be identified from the log.
 */
internal object FitProbe {
    private const val SAMPLE_FIELDS = 8

    fun describe(bytes: ByteArray): String {
        val messages = FitParser.parse(bytes)
        if (messages.isEmpty()) return "no FIT messages (${bytes.size} bytes)"
        return messages.groupBy { it.globalNumber }.entries.sortedBy { it.key }.joinToString("; ") { (number, group) ->
            val fields = group.flatMap { it.fields.keys }.toSortedSet()
            val sample = group.first().fields.entries.sortedBy { it.key }.take(SAMPLE_FIELDS).joinToString(",") { (field, value) ->
                "$field=" + when (value) {
                    is LongArray -> value.take(SAMPLE_FIELDS).joinToString("/")
                    else -> value.toString().take(SAMPLE_FIELDS * 3)
                }
            }
            "mesg $number x${group.size} fields=$fields first=[$sample]"
        }
    }
}
