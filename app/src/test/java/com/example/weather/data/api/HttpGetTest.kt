package com.example.weather.data.api

import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

class HttpGetTest {
    private val requests = mutableListOf<Request>()

    private fun client(code: Int, body: String = "") = OkHttpClient.Builder()
        .addInterceptor { chain ->
            requests += chain.request()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("")
                .body(body.toResponseBody())
                .build()
        }
        .build()

    @Test
    fun successfulBodyIsReturnedAndTheAppIdentifiesItself() {
        assertEquals("ok", client(200, "ok").getText("https://example.test/a", "Photon"))
        assertEquals("PersonalWeather/1.0", requests.single().header("User-Agent"))
    }

    @Test
    fun failureMessageNamesTheServiceAndStatus() {
        val error = assertFailsWith<IOException> { client(503).getText("https://example.test/a", "JMA AMeDAS") }

        assertEquals("JMA AMeDAS request failed: HTTP 503", error.message)
    }

    @Test
    fun unsuccessfulResponseIsNullWhenAskedFor() {
        assertNull(client(404, "missing").getTextOrNull("https://example.test/a"))
        assertEquals("", client(200).getTextOrNull("https://example.test/a"))
    }

    @Test
    fun aBuiltUrlIsRequestedUnchangedAfterBecomingText() {
        val url = "https://example.test/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", "東京 a+b&c=d%20#'\"<>")
            .addQueryParameter("models", "jma_seamless,gfs_seamless")
            .build()

        client(200).getText(url.toString(), "Photon")

        assertEquals(url.toString(), requests.single().url.toString())
    }

    @Test
    fun retryOnceRunsAFailedBlockOneMoreTime() {
        var calls = 0

        assertEquals("second", retryOnce { if (++calls == 1) throw IOException("first") else "second" })
        assertEquals(2, calls)
    }

    @Test
    fun retryOnceThrowsTheSecondFailure() {
        var calls = 0

        val error = assertFailsWith<IOException> { retryOnce<Unit> { throw IOException("failure ${++calls}") } }

        assertEquals("failure 2", error.message)
        assertEquals(2, calls)
    }
}
