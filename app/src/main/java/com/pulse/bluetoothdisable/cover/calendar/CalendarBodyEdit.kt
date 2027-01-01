package com.pulse.bluetoothdisable.cover.calendar

/** The editor and Compose selections use UTF-16 offsets. Never trim existing text or truncate speech. */
internal data class CalendarBodyEdit(val text: String, val cursor: Int)

internal fun insertCalendarDictation(
    text: String,
    selectionStart: Int,
    selectionEnd: Int,
    recognized: String,
): CalendarBodyEdit? {
    val words = recognized.trim()
    if (words.isEmpty()) return null
    val left = minOf(selectionStart, selectionEnd)
    val right = maxOf(selectionStart, selectionEnd)
    if (left < 0 || right > text.length) return null
    val before = text.take(left)
    val after = text.drop(right)
    val spaceBefore = before.isNotEmpty() && !before.last().isWhitespace() &&
        before.last() !in "([«#" && words.first() !in ",.!?:;)]»"
    val spaceAfter = after.isNotEmpty() && !after.first().isWhitespace() &&
        after.first() !in ",.!?:;)]»" && words.last() !in "([«#"
    val inserted = (if (spaceBefore) " " else "") + words + (if (spaceAfter) " " else "")
    return CalendarBodyEdit(before + inserted + after, left + inserted.length)
}
