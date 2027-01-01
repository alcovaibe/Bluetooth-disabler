package com.pulse.bluetoothdisable.cover.calendar

import java.io.File
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Implementations must check device compatibility without loading native code on unsupported
 * devices. Only final text crosses the editor boundary. No note or access phrase is passed in.
 */
internal interface CalendarSpeechProvider {
    val model: CalendarSpeechModel
    fun supportsDevice(): Boolean
    suspend fun transcribe(verifiedModel: File): String
}

internal enum class SpeechPhase { UNAVAILABLE, CHECKING, MISSING, DOWNLOADING, READY, PROCESSING, FAILED }

internal class CalendarSpeechSession(
    private val provider: CalendarSpeechProvider,
    private val store: CalendarSpeechModelStore,
) {
    suspend fun check(): SpeechPhase = when {
        !provider.supportsDevice() -> SpeechPhase.UNAVAILABLE
        store.cached(provider.model) == null -> SpeechPhase.MISSING
        else -> SpeechPhase.READY
    }

    suspend fun download(progress: (Int) -> Unit) {
        check(provider.supportsDevice())
        store.install(provider.model, progress)
    }

    suspend fun transcribe(): String {
        check(provider.supportsDevice())
        val file = store.cached(provider.model) ?: throw IOException("No verified model")
        val text = provider.transcribe(file).trim()
        currentCoroutineContext().ensureActive()
        if (text.isEmpty()) throw IOException("No transcription")
        return text
    }
}
