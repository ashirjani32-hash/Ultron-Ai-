package com.example.engine

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class WebPageResult(
    val url: String,
    val title: String,
    val cleanText: String,
    val success: Boolean,
    val error: String? = null
)

class WebReaderEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun resolveUrlOrSearch(input: String): String {
        val trimmed = input.trim()
        return when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://en.m.wikipedia.org/wiki/Special:Search?search=" +
                URLEncoder.encode(trimmed, "UTF-8")
        }
    }

    suspend fun fetchAndExtractPage(urlOrQuery: String): WebPageResult = withContext(Dispatchers.IO) {
        val targetUrl = resolveUrlOrSearch(urlOrQuery)
        try {
            val request = Request.Builder()
                .url(targetUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; UltronAI) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36"
                )
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext WebPageResult(
                        url = targetUrl,
                        title = "HTTP ${response.code}",
                        cleanText = "",
                        success = false,
                        error = "Server returned status ${response.code}"
                    )
                }
                val html = response.body?.string().orEmpty()
                val titleMatch = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(html)
                val title = decodeHtmlEntities(titleMatch?.groupValues?.getOrNull(1).orEmpty()).trim()
                    .ifBlank { targetUrl }

                val stripped = html
                    .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                    .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                    .replace(Regex("<noscript[^>]*>.*?</noscript>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                    .replace(Regex("<[^>]+>"), " ")
                    .let(::decodeHtmlEntities)
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(5500)

                WebPageResult(
                    url = response.request.url.toString(),
                    title = title,
                    cleanText = stripped,
                    success = true
                )
            }
        } catch (e: Exception) {
            Log.e("WebReaderEngine", "Failed fetching $targetUrl", e)
            WebPageResult(
                url = targetUrl,
                title = targetUrl,
                cleanText = "",
                success = false,
                error = e.localizedMessage ?: "Network read failed"
            )
        }
    }

    private fun decodeHtmlEntities(text: String): String {
        return text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
    }
}
