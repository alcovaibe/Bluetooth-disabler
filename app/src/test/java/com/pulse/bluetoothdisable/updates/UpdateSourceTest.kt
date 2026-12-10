package com.pulse.bluetoothdisable.updates

import java.io.IOException
import java.util.Collections
import javax.net.ssl.SSLHandshakeException
import com.pulse.bluetoothdisable.BuildConfig
import kotlinx.coroutines.runBlocking
import okhttp3.CookieJar
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

class UpdateSourceTest {
    private val json = """{"schemaVersion":1,"platform":"android","channel":"stable","applicationId":"com.pulse.bluetoothdisable","release":null}"""
    private fun response(code: Int = 200, bytes: ByteArray = json.toByteArray(), type: String = "application/json") = Response.Builder()
        .request(Request.Builder().url(UpdateUrls.MANIFEST).build()).protocol(Protocol.HTTP_1_1)
        .code(code).message("Fixture").body(bytes.toResponseBody(type.toMediaType()))

    @Test fun clientDisablesRedirectsCookiesAuthenticationAndRetries() {
        assertEquals(BuildConfig.BUILD_TYPE != "internal", BuildConfig.PUBLIC_UPDATE_CHECKS)
        SiteUpdateSource().use { source ->
            assertFalse(source.client.followRedirects)
            assertFalse(source.client.followSslRedirects)
            assertFalse(source.client.retryOnConnectionFailure)
            assertSame(CookieJar.NO_COOKIES, source.client.cookieJar)
            assertNull(source.client.cache)
            assertEquals(15000, source.client.callTimeoutMillis)
        }
    }
    @Test fun redirectCannotChooseFallbackHostOrForwardCredentials() = runBlocking {
        val urls = Collections.synchronizedList(mutableListOf<String>())
        val client = SiteUpdateSource.newClient().newBuilder().addInterceptor { chain ->
            val request = chain.request()
            urls.add(request.url.toString())
            for (header in listOf("Authorization", "Cookie", "Referer")) assertNull(request.header(header))
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(302).message("Redirect")
                .header("Location", "http://evil.example/update.json").body("".toResponseBody()).build()
        }.build()
        SiteUpdateSource(client).use { source ->
            try { source.load(null); fail("Redirect accepted") } catch (_: InvalidUpdateResponse) { }
            assertEquals(2, urls.size)
            assertEquals(setOf(UpdateUrls.MANIFEST, UpdateUrls.MIRROR), urls.toSet())
        }
    }

    @Test fun tlsFailureOnBothHostsIsReturnedWithoutTrustOverride() = runBlocking {
        val urls = Collections.synchronizedList(mutableListOf<String>())
        val client = SiteUpdateSource.newClient().newBuilder().addInterceptor { chain ->
            urls.add(chain.request().url.toString())
            throw SSLHandshakeException("Untrusted fixture certificate")
        }.build()
        SiteUpdateSource(client).use { source ->
            try { source.load(null); fail("TLS error ignored") } catch (_: SSLHandshakeException) { }
            assertEquals(2, urls.size)
            assertEquals(setOf(UpdateUrls.MANIFEST, UpdateUrls.MIRROR), urls.toSet())
        }
    }

    @Test fun unavailableSiteUsesFixedMirrorWithoutSharingEtag() = runBlocking {
        val cached = response().header("ETag", "\"site\"").build().use { SiteUpdateSource.parseResponse(it, null) }
        val urls = Collections.synchronizedList(mutableListOf<String>())
        val client = SiteUpdateSource.newClient().newBuilder().addInterceptor { chain ->
            val request = chain.request()
            urls.add(request.url.toString())
            if (request.url.toString() == UpdateUrls.MANIFEST) {
                assertEquals(cached.etag, request.header("If-None-Match"))
                throw java.net.UnknownHostException("site unavailable")
            }
            assertNull(request.header("If-None-Match"))
            response(type = "text/plain").request(request).header("ETag", "\"mirror\"").build()
        }.build()
        SiteUpdateSource(client).use {
            assertNull(it.load(cached).etag)
            assertEquals(2, urls.size)
            assertEquals(setOf(UpdateUrls.MANIFEST, UpdateUrls.MIRROR), urls.toSet())
        }
    }
    @Test fun validJsonAndConditionalResponse() {
        val cached = response().header("ETag", "\"fixture\"").build().use { SiteUpdateSource.parseResponse(it, null) }
        assertNull(cached.manifest.release)
        response(304).build().use { assertSame(cached, SiteUpdateSource.parseResponse(it, cached)) }
        response(304).build().use { assertThrows(InvalidUpdateResponse::class.java) { SiteUpdateSource.parseResponse(it, null) } }
        val unsafe = response().header("ETag", "unquoted").build().use { SiteUpdateSource.parseResponse(it, null) }
        assertNull(unsafe.etag)
    }
    @Test fun redirectsHttpErrorsWrongTypeAndMalformedJsonAreRejected() {
        for (code in listOf(301, 302, 303, 307, 308)) response(code).header("Location", "https://evil.example/").build().use {
            assertThrows(InvalidUpdateResponse::class.java) { SiteUpdateSource.parseResponse(it, null) }
        }
        for (code in listOf(403, 404, 500)) response(code).build().use {
            assertThrows(IOException::class.java) { SiteUpdateSource.parseResponse(it, null) }
        }
        response(type = "text/html").build().use { assertThrows(InvalidUpdateResponse::class.java) { SiteUpdateSource.parseResponse(it, null) } }
        response(bytes = "{".toByteArray()).build().use { assertThrows(InvalidUpdateResponse::class.java) { SiteUpdateSource.parseResponse(it, null) } }
    }
    @Test fun declaredAndStreamedSizesAreBounded() {
        response(bytes = ByteArray(16385)).build().use { assertThrows(InvalidUpdateResponse::class.java) { SiteUpdateSource.parseResponse(it, null) } }
        val streamed = object : ResponseBody() {
            override fun contentType() = "application/json".toMediaType()
            override fun contentLength() = -1L
            override fun source() = Buffer().write(ByteArray(16385))
        }
        response().body(streamed).build().use { assertThrows(InvalidUpdateResponse::class.java) { SiteUpdateSource.parseResponse(it, null) } }
    }

    private fun releaseJson(code: Int, name: String, minSdk: Int = 26): ByteArray =
        """{"schemaVersion":1,"platform":"android","channel":"stable","applicationId":"com.pulse.bluetoothdisable","release":{"versionCode":$code,"versionName":"$name","minSdk":$minSdk,"releaseUrl":"https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v$name","notes":{"ru":"Обновление","en":"Update"}}}""".toByteArray()

    private fun dualClient(reply: (Request) -> Response): okhttp3.OkHttpClient =
        SiteUpdateSource.newClient().newBuilder().addInterceptor { reply(it.request()) }.build()

    @Test fun staleSiteDoesNotHideNewerMirror() = runBlocking {
        val client = dualClient { request ->
            if (request.url.toString() == UpdateUrls.MANIFEST)
                response(bytes = releaseJson(39, "1.5.0")).request(request).header("ETag", "\"site\"").build()
            else response(bytes = releaseJson(40, "1.5.1"), type = "text/plain").request(request).build()
        }
        SiteUpdateSource(client).use {
            val result = it.load(null)
            assertEquals(40, result.manifest.release!!.versionCode)
            assertNull(result.etag)
        }
    }

    @Test fun newerSiteWinsEvenWithReachableOlderMirror() = runBlocking {
        val client = dualClient { request ->
            val site = request.url.toString() == UpdateUrls.MANIFEST
            response(bytes = if (site) releaseJson(40, "1.5.1") else releaseJson(39, "1.5.0"))
                .request(request).header("ETag", "\"site\"").build()
        }
        SiteUpdateSource(client).use {
            val result = it.load(null)
            assertEquals(40, result.manifest.release!!.versionCode)
            assertEquals("\"site\"", result.etag)
        }
    }

    @Test fun notModifiedSiteDoesNotHideNewerMirror() = runBlocking {
        val cached = response(bytes = releaseJson(39, "1.5.0")).header("ETag", "\"old\"").build()
            .use { SiteUpdateSource.parseResponse(it, null) }
        val client = dualClient { request ->
            if (request.url.toString() == UpdateUrls.MANIFEST) {
                assertEquals("\"old\"", request.header("If-None-Match"))
                response(code = 304).request(request).build()
            } else {
                assertNull(request.header("If-None-Match"))
                response(bytes = releaseJson(40, "1.5.1")).request(request).build()
            }
        }
        SiteUpdateSource(client).use {
            assertEquals(40, it.load(cached).manifest.release!!.versionCode)
        }
    }

    @Test fun nullOrMalformedSiteDoesNotHideValidMirror() = runBlocking {
        for (siteBytes in listOf(json.toByteArray(), "{".toByteArray())) {
            val client = dualClient { request ->
                response(bytes = if (request.url.toString() == UpdateUrls.MANIFEST) siteBytes else releaseJson(40, "1.5.1"))
                    .request(request).build()
            }
            SiteUpdateSource(client).use {
                assertEquals(40, it.load(null).manifest.release!!.versionCode)
            }
        }
    }

    @Test fun unavailableMirrorDoesNotHideNewerSite() = runBlocking {
        val client = dualClient { request ->
            if (request.url.toString() == UpdateUrls.MIRROR) throw IOException("Mirror unavailable")
            response(bytes = releaseJson(40, "1.5.1")).request(request).build()
        }
        SiteUpdateSource(client).use {
            assertEquals(40, it.load(null).manifest.release!!.versionCode)
        }
    }

    @Test fun equalVersionCodeWithConflictingIdentityFailsClosed() = runBlocking {
        for (mirrorBytes in listOf(releaseJson(40, "1.5.2"), releaseJson(40, "1.5.1", 29))) {
            val client = dualClient { request ->
                response(bytes = if (request.url.toString() == UpdateUrls.MANIFEST) releaseJson(40, "1.5.1") else mirrorBytes)
                    .request(request).build()
            }
            SiteUpdateSource(client).use {
                try { it.load(null); fail("Conflicting APK identity accepted") } catch (_: InvalidUpdateResponse) { }
            }
        }
    }

    @Test fun bothSourcesCannotRollBackPreviouslyVerifiedCode() = runBlocking {
        val cached = response(bytes = releaseJson(40, "1.5.1")).build()
            .use { SiteUpdateSource.parseResponse(it, null) }
        val client = dualClient { request ->
            response(bytes = releaseJson(39, "1.5.0")).request(request).build()
        }
        SiteUpdateSource(client).use {
            try { it.load(cached); fail("Rollback accepted") } catch (_: InvalidUpdateResponse) { }
        }
    }
}
