package com.pulse.bluetoothdisable.cover.calendar

import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarSpeechModelTest {
    @Test fun installedExactTagWinsEvenWhenDownloadIsAlsoAdvertised() {
        assertEquals(
            CalendarSpeechModel(SpeechPhase.READY, "ru-RU"),
            calendarSpeechModel("ru-RU", listOf("ru", "RU_ru"), listOf("ru-RU"), listOf("ru")),
        )
    }

    @Test fun usesAnInstalledRegionalVariantWithoutFetchingAnotherPack() {
        assertEquals(
            CalendarSpeechModel(SpeechPhase.READY, "en-GB"),
            calendarSpeechModel("en-US", listOf("ru-RU", "en_GB"), emptyList(), listOf("en-US")),
        )
    }

    @Test fun queuedLanguageDoesNotPromptForAnotherDownload() {
        assertEquals(
            CalendarSpeechModel(SpeechPhase.PENDING, "ru"),
            calendarSpeechModel("ru-RU", listOf("en-US"), listOf("ru"), listOf("ru-RU")),
        )
    }

    @Test fun offersDownloadOnlyForMatchingLocalLanguage() {
        assertEquals(
            CalendarSpeechModel(SpeechPhase.MISSING, "ru-RU"),
            calendarSpeechModel("ru-RU", listOf("en"), emptyList(), listOf("en-US", "ru_RU")),
        )
        assertEquals(SpeechPhase.UNSUPPORTED,
            calendarSpeechModel("ru-RU", listOf("en"), listOf("uk"), listOf("en-US")).phase)
        assertEquals(SpeechPhase.UNSUPPORTED,
            calendarSpeechModel("en-US", emptyList(), emptyList(), emptyList()).phase)
    }
}
