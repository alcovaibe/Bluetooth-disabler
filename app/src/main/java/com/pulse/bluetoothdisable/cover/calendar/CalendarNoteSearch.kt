package com.pulse.bluetoothdisable.cover.calendar

/** Search is local, case-insensitive, and includes the visible category names. */
internal fun CalendarNote.matchesSearch(query: String): Boolean {
    val needle = query.trim()
    if (needle.isEmpty()) return true
    val names = when (category) {
        "work" -> "work работа"
        "important" -> "important важное"
        "ideas" -> "ideas идеи"
        else -> "personal личное"
    }
    return listOf(title, text, category, names, tags.joinToString(" "))
        .any { it.contains(needle, ignoreCase = true) }
}
