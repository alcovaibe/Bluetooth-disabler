package com.pulse.bluetoothdisable.cover.calendar

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** All HTTP responses are synthetic. No network, speech libraries, audio or model files are needed. */
class CalendarSpeechModelTest {
    @get:Rule val folder = TemporaryFolder()
    private val payload = ByteArray(150_000) { (it % 251).toByte() }
    private val descriptor = CalendarSpeechModel(
        "https://example.invalid/fixture".toHttpUrl(), payload.size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) },
    )
    private val requests = AtomicInteger()

    private fun store(bytes: ByteArray = payload, code: Int = 200): CalendarSpeechModelStore {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests.incrementAndGet()
            check(request.url == descriptor.url && request.body == null && request.method == "GET")
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(code).message("fixture").body(bytes.toResponseBody()).build()
        }.build()
        return CalendarSpeechModelStore(folder.root, client)
    }

    private fun provider(supported: Boolean = true, result: String = "  text  ") = object : CalendarSpeechProvider {
        override val model = descriptor
        override fun supportsDevice() = supported
        override suspend fun transcribe(verifiedModel: File): String {
            assertArrayEquals(payload, verifiedModel.readBytes())
            return result
        }
    }

    @Test fun descriptorRejectsUnsafeOrAmbiguousMetadata() {
        for (url in listOf("http://example.invalid/", "https://user:pass@example.invalid/", "https://example.invalid/#x")) {
            assertThrows(IllegalArgumentException::class.java) { descriptor.copy(url = url.toHttpUrl()) }
        }
        assertThrows(IllegalArgumentException::class.java) { descriptor.copy(sha256 = "../fixture") }
        assertThrows(IllegalArgumentException::class.java) { descriptor.copy(bytes = 0) }
    }

    @Test fun checkIsLocalAndOnlyExplicitInstallMakesARequest() = runBlocking {
        val cache = store()
        val session = CalendarSpeechSession(provider(), cache)
        assertEquals(SpeechPhase.MISSING, session.check())
        assertTrue(runCatching { session.transcribe() }.exceptionOrNull() is IOException)
        assertEquals(0, requests.get())
        val progress = mutableListOf<Int>()
        session.download { progress.add(it) }
        assertEquals(100, progress.last())
        assertTrue(progress.zipWithNext().all { it.first < it.second })
        assertEquals(SpeechPhase.READY, session.check())
        assertEquals("text", session.transcribe())
        session.download { fail("Already installed") }
        assertEquals(1, requests.get())
        assertTrue(runCatching { CalendarSpeechSession(provider(result = "  "), cache).transcribe() }.isFailure)
    }

    @Test fun unsupportedDeviceCannotDownloadOrStartTheProvider() = runBlocking {
        val session = CalendarSpeechSession(provider(supported = false), store())
        assertEquals(SpeechPhase.UNAVAILABLE, session.check())
        assertTrue(runCatching { session.download {} }.isFailure)
        assertTrue(runCatching { session.transcribe() }.isFailure)
        assertEquals(0, requests.get())
        assertTrue(folder.root.listFiles()!!.isEmpty())
    }

    @Test fun redirectsErrorsWrongLengthsAndBadDigestsLeaveNoFiles() = runBlocking {
        for (cache in listOf(store(code = 302), store(code = 404), store(payload + 1.toByte()),
            store(payload.dropLast(1).toByteArray()), store(payload.reversedArray()))) {
            assertTrue(runCatching { cache.install(descriptor) {} }.exceptionOrNull() is IOException)
            assertNull(cache.cached(descriptor))
            assertTrue(folder.root.listFiles()!!.isEmpty())
        }
    }

    @Test fun corruptedCacheIsNeverConsumedAndCanBeReplaced() = runBlocking {
        val cache = store()
        val target = cache.install(descriptor) {}
        target.writeBytes(payload.reversedArray())
        assertNull(cache.cached(descriptor))
        assertTrue(runCatching { CalendarSpeechSession(provider(), cache).transcribe() }.isFailure)
        File(folder.root, "model-interrupted.part").writeText("incomplete")
        val repaired = cache.install(descriptor) {}
        assertEquals(2, requests.get())
        assertArrayEquals(payload, repaired.readBytes())
        assertEquals(listOf(target), folder.root.listFiles()!!.toList())
    }

    @Test fun concurrentRequestsShareOneInstallation() = runBlocking {
        val first = async(Dispatchers.IO) { store().install(descriptor) {} }
        val second = async(Dispatchers.IO) { store().install(descriptor) {} }
        assertEquals(first.await(), second.await())
        assertEquals(1, requests.get())
    }

    @Test fun cancellationRemovesPartialFileAndAllowsRetry() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            started.complete(Unit)
            while (!chain.call().isCanceled()) Thread.sleep(5)
            throw IOException("cancelled")
        }.build()
        val cache = CalendarSpeechModelStore(folder.root, client)
        val transfer = async(Dispatchers.IO) { cache.install(descriptor) {} }
        withTimeout(5_000) { started.await() }
        transfer.cancelAndJoin()
        assertTrue(folder.root.listFiles()!!.isEmpty())
        assertArrayEquals(payload, store().install(descriptor) {}.readBytes())
    }
}
