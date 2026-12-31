package com.pulse.bluetoothdisable.cover.calendar

import java.util.Locale

internal enum class SpeechPhase {
    CHECKING, READY, UNVERIFIED, MISSING, DOWNLOADING, PENDING, UNSUPPORTED,
    BLOCKED, DENIED, STARTING, LISTENING, PROCESSING, NO_MATCH, FAILED, MANUAL_INSTALL,
}

internal data class CalendarSpeechModel(val phase: SpeechPhase, val language: String)

/** Only the local inventory participates. A provider may return e.g. "ru", "ru_RU" or "ru-RU". */
internal fun calendarSpeechModel(
    requested: String,
    installed: List<String>,
    pending: List<String>,
    supported: List<String>,
): CalendarSpeechModel {
    val locale = Locale.forLanguageTag(requested)
    fun List<String>.candidate(): String? {
        val tags = map { Locale.forLanguageTag(it.replace('_', '-')) }
            .filter { it.language.isNotEmpty() && it.language == locale.language }
        return (tags.firstOrNull { it == locale } ?: tags.firstOrNull { it.country.isEmpty() }
            ?: tags.firstOrNull())?.toLanguageTag()
    }
    installed.candidate()?.let { return CalendarSpeechModel(SpeechPhase.READY, it) }
    pending.candidate()?.let { return CalendarSpeechModel(SpeechPhase.PENDING, it) }
    supported.candidate()?.let { return CalendarSpeechModel(SpeechPhase.MISSING, it) }
    return CalendarSpeechModel(SpeechPhase.UNSUPPORTED, requested)
}
