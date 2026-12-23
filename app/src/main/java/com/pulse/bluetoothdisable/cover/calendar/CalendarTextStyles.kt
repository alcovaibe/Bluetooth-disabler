package com.pulse.bluetoothdisable.cover.calendar

/** UTF-16 offsets refer to the unformatted note body, never to the access verifier. */
data class CalendarTextSpan(val start: Int, val end: Int, val style: String, val url: String = "")

internal object CalendarTextStyles {
    val supported = setOf("bold", "italic", "underline", "strike")

    fun validUrl(value: String): Boolean {
        if (value.length !in 1..2048) return false
        val uri = runCatching { java.net.URI(value) }.getOrNull() ?: return false
        return uri.scheme?.lowercase() in setOf("https", "http") && uri.host != null && uri.userInfo == null
    }

    fun valid(spans: List<CalendarTextSpan>, length: Int): List<CalendarTextSpan> =
        spans.filter { (it.style in supported || (it.style == "link" && validUrl(it.url))) && it.start >= 0 && it.end <= length && it.start < it.end }

    /** Keep spans wholly outside an edit; discard intersecting spans rather than misapply style. */
    fun afterEdit(old: String, new: String, spans: List<CalendarTextSpan>): List<CalendarTextSpan> {
        if (old == new) return valid(spans, new.length)
        var prefix = 0
        while (prefix < old.length && prefix < new.length && old[prefix] == new[prefix]) prefix++
        var suffix = 0
        while (suffix < old.length - prefix && suffix < new.length - prefix &&
            old[old.length - 1 - suffix] == new[new.length - 1 - suffix]) suffix++
        val oldEnd = old.length - suffix
        val delta = new.length - old.length
        return valid(spans.mapNotNull { span ->
            when {
                span.end <= prefix -> span
                span.start >= oldEnd -> span.copy(start = span.start + delta, end = span.end + delta)
                else -> null
            }
        }, new.length)
    }

    fun trim(original: String, spans: List<CalendarTextSpan>): List<CalendarTextSpan> {
        val trimmed = original.trim()
        val start = original.length - original.trimStart().length
        val end = start + trimmed.length
        return valid(spans.mapNotNull { span ->
            val left = maxOf(span.start, start)
            val right = minOf(span.end, end)
            if (left < right) span.copy(start = left - start, end = right - start) else null
        }, trimmed.length)
    }
}
