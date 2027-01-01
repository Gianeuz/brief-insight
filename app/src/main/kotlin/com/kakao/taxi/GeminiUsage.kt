// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.Context
import androidx.core.content.edit
import java.time.LocalDate

internal data class Usage(val requests: Long = 0, val tokens: Long = 0, val reused: Long = 0)

internal fun Context.geminiUsage(): Usage = with(getSharedPreferences("geminiUsage", 0)) {
    if (getString("day", "") != LocalDate.now().toString()) Usage()
    else Usage(getLong("requests", 0), getLong("tokens", 0), getLong("reused", 0))
}

@Synchronized
internal fun Context.countGemini(requests: Long = 0, tokens: Long = 0, reused: Long = 0) {
    val usage = geminiUsage()
    getSharedPreferences("geminiUsage", 0).edit {
        putString("day", LocalDate.now().toString())
        putLong("requests", usage.requests + requests)
        putLong("tokens", usage.tokens + tokens.coerceAtLeast(0))
        putLong("reused", usage.reused + reused)
    }
}

internal fun allowGeminiRequest(offline: Boolean, limit: Int, used: Long) =
    !offline && (limit == 0 || used < limit)

@Synchronized
internal fun Context.reserveGeminiRequest(): Boolean {
    val limit = BriefControls.number("budget",0)
    if (!allowGeminiRequest(BriefControls.offline, limit, geminiUsage().requests)) return false
    countGemini(requests = 1)
    return true
}

// In-memory only. A new key, pause or sharing change invalidates previous entries.
internal class AnswerCache<T>(private val maxEntries: Int = 12) {
    private val entries = linkedMapOf<String, Pair<Long, T>>()
    @Synchronized fun get(prompt: String, now: Long): T? {
        entries.entries.removeAll { now - it.value.first !in 0 until 30 * 60_000L }
        return entries[prompt]?.second
    }
    @Synchronized fun put(prompt: String, value: T, now: Long) {
        entries[prompt] = now to value
        if (entries.size > maxEntries) entries.remove(entries.keys.first())
    }
    @Synchronized fun clear() = entries.clear()
}
