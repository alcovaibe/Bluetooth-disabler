package com.pulse.bluetoothdisable.cover.calendar

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal fun calendarSpeechIntent(language: String): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)

/** One editor dialog, main thread only. No generic recognizer, remote fallback or policy changes. */
internal class CalendarSpeechSession(
    private val context: Context,
    private var language: String,
    private val insert: (String) -> Unit,
) {
    var phase by mutableStateOf(SpeechPhase.CHECKING)
        private set
    var progress by mutableStateOf<Int?>(null)
        private set
    private var active: SpeechRecognizer? = null

    fun check() {
        close()
        phase = SpeechPhase.CHECKING
        if (Build.VERSION.SDK_INT < 31 ||
            !context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE) ||
            !runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
        ) {
            phase = SpeechPhase.UNSUPPORTED
        } else if (Build.VERSION.SDK_INT >= 33) {
            open { recognizer ->
                recognizer.checkRecognitionSupport(
                    calendarSpeechIntent(language), context.mainExecutor,
                    object : RecognitionSupportCallback {
                        override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                            if (active !== recognizer) return
                            val model = calendarSpeechModel(
                                language, recognitionSupport.installedOnDeviceLanguages,
                                recognitionSupport.pendingOnDeviceLanguages, recognitionSupport.supportedOnDeviceLanguages,
                            )
                            language = model.language
                            finish(model.phase)
                        }

                        override fun onError(error: Int) {
                            if (active === recognizer) handleError(error)
                        }
                    },
                )
            }
        } else {
            // Android 12 supports on-device listening but cannot query or fetch language packs.
            phase = SpeechPhase.UNVERIFIED
        }
    }

    fun download() {
        if (Build.VERSION.SDK_INT < 33 || phase != SpeechPhase.MISSING) return
        phase = SpeechPhase.DOWNLOADING
        progress = null
        open { recognizer ->
            val request = calendarSpeechIntent(language)
            if (Build.VERSION.SDK_INT >= 34) {
                recognizer.triggerModelDownload(request, context.mainExecutor, object : ModelDownloadListener {
                    override fun onProgress(completedPercent: Int) {
                        if (active === recognizer) progress = completedPercent.coerceIn(0, 100)
                    }
                    override fun onSuccess() {
                        if (active === recognizer) finish(SpeechPhase.READY)
                    }
                    override fun onScheduled() {
                        if (active === recognizer) finish(SpeechPhase.PENDING)
                    }
                    override fun onError(error: Int) {
                        if (active !== recognizer || phase != SpeechPhase.DOWNLOADING) return
                        if (error == SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS) {
                            // The default listener overload only reports this error and does no work.
                            requestWithoutListener(recognizer, request)
                        } else {
                            finish(SpeechPhase.FAILED)
                        }
                    }
                })
            } else {
                requestWithoutListener(recognizer, request)
            }
        }
    }

    @RequiresApi(33)
    private fun requestWithoutListener(recognizer: SpeechRecognizer, request: Intent) {
        try {
            // Keep the service bound until dismissal or a fresh check.
            phase = SpeechPhase.PENDING
            recognizer.triggerModelDownload(request)
        } catch (_: RuntimeException) {
            finish(SpeechPhase.FAILED)
        }
    }

    private fun microphoneAvailable(): Boolean = runCatching {
        context.getSystemService(UserManager::class.java)
            .hasUserRestriction(UserManager.DISALLOW_UNMUTE_MICROPHONE).not() &&
            !context.getSystemService(AudioManager::class.java).isMicrophoneMute
    }.getOrDefault(false)

    fun start(askForPermission: () -> Unit) {
        if (Build.VERSION.SDK_INT < 31 ||
            phase !in setOf(SpeechPhase.READY, SpeechPhase.UNVERIFIED, SpeechPhase.NO_MATCH, SpeechPhase.DENIED)
        ) return
        when {
            !microphoneAvailable() -> phase = SpeechPhase.BLOCKED
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
                askForPermission()
            else -> {
                phase = SpeechPhase.STARTING
                open { it.startListening(calendarSpeechIntent(language)) }
            }
        }
    }

    fun permissionResult(granted: Boolean) {
        // A permission sheet may pause or recreate the activity. Never start capturing from its callback.
        if (granted) check() else phase = SpeechPhase.DENIED
    }

    fun stop() {
        if (phase != SpeechPhase.LISTENING) return
        phase = SpeechPhase.PROCESSING
        try {
            active?.stopListening()
        } catch (_: RuntimeException) {
            finish(SpeechPhase.FAILED)
        }
    }

    fun timeout() {
        finish(when (phase) {
            SpeechPhase.CHECKING -> SpeechPhase.UNVERIFIED
            SpeechPhase.DOWNLOADING -> SpeechPhase.PENDING
            else -> SpeechPhase.FAILED
        })
    }

    private fun handleError(code: Int) {
        finish(when (code) {
            SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT -> SpeechPhase.UNVERIFIED
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                if (Build.VERSION.SDK_INT >= 33) SpeechPhase.MISSING else SpeechPhase.MANUAL_INSTALL
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> SpeechPhase.UNSUPPORTED
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechPhase.DENIED
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechPhase.NO_MATCH
            else -> SpeechPhase.FAILED
        })
    }

    @RequiresApi(31)
    private fun open(operation: (SpeechRecognizer) -> Unit) {
        close()
        try {
            val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            active = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (active === recognizer && phase == SpeechPhase.STARTING) phase = SpeechPhase.LISTENING
                }

                override fun onBeginningOfSpeech() = onReadyForSpeech(null)
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
                override fun onEndOfSpeech() {
                    if (active === recognizer && capturing) phase = SpeechPhase.PROCESSING
                }
                override fun onError(error: Int) {
                    if (active === recognizer) handleError(error)
                }
                override fun onResults(results: Bundle?) {
                    if (active !== recognizer || !capturing) return
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    if (text.isEmpty()) return finish(SpeechPhase.NO_MATCH)
                    if (!microphoneAvailable()) return finish(SpeechPhase.BLOCKED)
                    finish(SpeechPhase.READY)
                    insert(text)
                }
            })
            operation(recognizer)
        } catch (_: RuntimeException) {
            finish(SpeechPhase.FAILED)
        }
    }

    val capturing: Boolean
        get() = phase == SpeechPhase.STARTING || phase == SpeechPhase.LISTENING || phase == SpeechPhase.PROCESSING

    private fun finish(result: SpeechPhase) {
        close()
        phase = result
    }

    fun close() {
        val recognizer = active ?: return
        // Detach first. Some providers send final text or an error after cancel().
        active = null
        try {
            if (capturing) recognizer.cancel()
        } catch (_: RuntimeException) {
            // The service may already have disconnected. Still release its binding below.
        }
        try {
            recognizer.destroy()
        } catch (_: RuntimeException) {
            // The client is already detached and must not be used again.
        }
    }
}
