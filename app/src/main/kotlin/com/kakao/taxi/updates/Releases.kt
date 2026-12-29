// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.updates

import com.google.gson.JsonParser
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal const val PROJECT = "https://github.com/Gianeuz/brief-insight"
internal const val DAY = 86_400_000L
internal const val CURRENT = "You’re up to date."
internal const val EMPTY = "No stable APK has been published yet."
internal const val RETRY = "Couldn’t check GitHub. Check your connection and try again."
internal const val LIMITED = "GitHub’s request limit was reached. Try again later."

internal data class Release(val version: String, val highlights: List<String>)
internal data class Check(val message: String = "", val update: Release? = null)

internal fun due(enabled: Boolean, last: Long?, now: Long) =
    enabled && (last == null || now < last || now - last >= DAY)

internal fun shouldShow(version: String, skipped: String?, manual: Boolean) =
    manual || version != skipped

private fun parts(s: String): List<Int> {
    val values = s.split('.')
    require(values.size == 3 && values.all { it.matches(Regex("0|[1-9][0-9]*")) })
    return values.map { it.toInt() }
}

internal fun evaluate(json: String, installed: String): Check {
    val release = JsonParser.parseString(json).asJsonObject
    if (release.get("draft").asBoolean || release.get("prerelease").asBoolean) return Check(EMPTY)
    val tag = release.get("tag_name").asString
    val version = tag.removePrefix("v")
    val available = parts(version)
    val current = parts(installed)
    if (available.zip(current).firstOrNull { (a,b) -> a != b }?.let { (a,b) -> a > b } != true)
        return Check(CURRENT)
    val apk = release.getAsJsonArray("assets").any {
        val asset = it.asJsonObject
        val name = asset.get("name").asString
        name.endsWith(".apk", ignoreCase = true) &&
            asset.get("state").asString == "uploaded" && asset.get("size").asLong > 0 &&
            asset.get("browser_download_url").asString.startsWith("$PROJECT/releases/download/$tag/")
    }
    if (!apk) return Check("The latest release has no APK available yet.")
    val body = release.get("body")?.takeUnless { it.isJsonNull }?.asString.orEmpty()
    val lines = body.lineSequence().map { it.trim() }.filter { it.startsWith("- ") || it.startsWith("* ") }
        .take(4).map { it.drop(2).take(150) }.toList()
    return Check(update = Release(tag, lines))
}

internal fun fetchRelease(installed: String): Check {
    val connection = URL("https://api.github.com/repos/Gianeuz/brief-insight/releases/latest")
        .openConnection() as HttpsURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 6000
        connection.readTimeout = 8000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "Brief-Insight-Android")
        return checkResponse(connection.responseCode, installed) {
            val body = connection.inputStream.bufferedReader().use { reader ->
                buildString {
                    val buf = CharArray(8192)
                    while (true) {
                        val n = reader.read(buf)
                        if (n < 0) break
                        require(length + n <= 524288)
                        append(buf, 0, n)
                    }
                }
            }
            body
        }
    } finally {
        connection.disconnect()
    }
}

internal fun checkResponse(status: Int, installed: String, body: () -> String): Check =
    when (status) {
        404 -> Check(EMPTY)
        403, 429 -> Check(LIMITED)
        200 -> try {
            evaluate(body(), installed)
        } catch (_: java.io.IOException) {
            Check(RETRY)
        } catch (_: RuntimeException) {
            Check(RETRY)
        }
        else -> Check(RETRY)
    }
