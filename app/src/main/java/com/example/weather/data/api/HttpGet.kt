package com.example.weather.data.api

import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Request

private const val USER_AGENT = "PersonalWeather/1.0"

internal fun getRequest(url: String): Request = Request.Builder()
    .url(url)
    .header("User-Agent", USER_AGENT)
    .build()

/** Body of a successful response. [source] names the service in the failure messages, which the app can show. */
internal fun OkHttpClient.getText(url: String, source: String): String =
    newCall(getRequest(url)).execute().use { response ->
        if (!response.isSuccessful) throw IOException("$source request failed: HTTP ${response.code}")
        response.body?.string() ?: throw IOException("$source response was empty")
    }

internal fun OkHttpClient.getBytes(url: String, source: String): ByteArray =
    newCall(getRequest(url)).execute().use { response ->
        if (!response.isSuccessful) throw IOException("$source request failed: HTTP ${response.code}")
        response.body?.bytes() ?: throw IOException("$source response was empty")
    }

/** Null for an unsuccessful response; network errors still throw. */
internal fun OkHttpClient.getTextOrNull(url: String): String? =
    newCall(getRequest(url)).execute().use { response ->
        if (response.isSuccessful) response.body?.string().orEmpty() else null
    }

/** Runs [block] again after any exception; the second failure is thrown. */
internal inline fun <T> retryOnce(block: () -> T): T =
    try {
        block()
    } catch (_: Exception) {
        block()
    }
