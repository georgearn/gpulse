package app.pulse.feature.device

internal fun suggestionTitleRes(id: String): Int = when (id) {
    "strides" -> R.string.suggestion_strides_title
    "short-intervals" -> R.string.suggestion_short_intervals_title
    else -> R.string.suggestion_tempo_title
}

internal fun suggestionBodyRes(id: String): Int = when (id) {
    "strides" -> R.string.suggestion_strides_body
    "short-intervals" -> R.string.suggestion_short_intervals_body
    else -> R.string.suggestion_tempo_body
}
