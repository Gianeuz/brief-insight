// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.Context
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import androidx.core.content.edit
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal enum class GeminiMode { Local, Paused, Enabled }

internal fun validGeminiInput(key: String) = key.length in 16..512 && key.all { it.code in 33..126 }

internal class GeminiFailure(val status: Int) : IOException("Gemini HTTP $status")

internal fun geminiMessage(status: Int) = when (status) {
    400, 401, 403 -> "Google rejected the request. Check your key and Gemini API permissions."
    404 -> "This Gemini model is unavailable for your project."
    429 -> "Gemini quota reached. Check your usage or try again later."
    else -> "Gemini is unavailable. Try again later."
}

// Only the encrypted key and enable flag live on disk. Exclude both from Android backup.
internal object Gemini {
    private const val alias = "brief.gemini.v1"
    private const val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent"
    private fun file(c: Context) = AtomicFile(File(c.noBackupFilesDir, alias))
    private fun wrappingKey(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        check(create)
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    @Synchronized fun mode(c: Context): GeminiMode {
        val f = file(c)
        if (!f.baseFile.exists()) return GeminiMode.Local
        return f.openRead().use { if (it.read() == 1) GeminiMode.Enabled else GeminiMode.Paused }
    }

    @Synchronized fun key(c: Context, forTest: Boolean = false): String? {
        val mode = mode(c)
        if (mode == GeminiMode.Local || (!forTest && mode != GeminiMode.Enabled)) return null
        val bytes = file(c).readFully()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, wrappingKey(false), GCMParameterSpec(128, bytes, 1, 12))
        return cipher.doFinal(bytes, 13, bytes.size - 13).decodeToString()
    }

    @Synchronized fun save(c: Context, value: String, enabled: Boolean) {
        require(validGeminiInput(value))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey(true))
        val encrypted = cipher.doFinal(value.encodeToByteArray())
        check(cipher.iv.size == 12)
        val f = file(c)
        val out = f.startWrite()
        try {
            out.write(if (enabled) 1 else 0)
            out.write(cipher.iv)
            out.write(encrypted)
            f.finishWrite(out)
            invalidate()
        } catch (e: Exception) {
            f.failWrite(out)
            throw e
        }
    }

    @Synchronized fun remove(c: Context) {
        file(c).delete()
        invalidate()
        c.routinePrefs.edit {
            remove("aiCalendar")
            remove("aiBattery")
            remove("aiActivity")
            Insight.entries.forEach { remove(it.key) }
        }
        check(!file(c).baseFile.exists())
    }

    private val answers = AnswerCache<JsonObject>()
    private val locks = Request.entries.associateWith { Mutex() }
    enum class Request(val tokens: Int) {
        Summary(2500), Personal(1200), News(600), Ask(800);

        fun accepts(result: JsonObject, facts: Map<String, Any>) = when (this) {
            Summary -> result.line("daySummary").isNotBlank()
            Personal -> personalCards(result, facts).hasContent
            Ask -> result.line("answer").isNotBlank()
            News -> result.line("explanation").isNotBlank()
        }
    }

    @Volatile private var revision = 0L
    @Synchronized fun invalidate() {
        revision++
        answers.clear()
    }

    suspend fun answer(c: Context, type: Request, prompt: String, options: AiOptions,
                       facts: Map<String, Any> = emptyMap()): JsonObject? =
        withContext(Dispatchers.IO) {
            val version = revision
            locks.getValue(type).withLock {
                val key = key(c) ?: return@withLock null
                if (version != revision || options != c.aiOptions()) return@withLock null
                answers.get(prompt, SystemClock.elapsedRealtime())?.let {
                    c.countGemini(reused = 1)
                    return@withLock it
                }
                val config = JSONObject().put("temperature", 0.45).put("responseMimeType", "application/json")
                    .put("maxOutputTokens", type.tokens)
                    .put("thinkingConfig", JSONObject().put("thinkingLevel", "minimal"))
                val body = JSONObject().put("generationConfig", config)
                    .put("contents", org.json.JSONArray().put(JSONObject().put("parts",
                        org.json.JSONArray().put(JSONObject().put("text", prompt)))))
                ensureActive()
                val raw = generate(c, key, body.toString()).removePrefix("```json").removeSuffix("```").trim()
                val result = JsonParser.parseString(raw).asJsonObject
                check(type.accepts(result, facts))
                synchronized(this@Gemini) {
                    if (version != revision || options != c.aiOptions()) null
                    else result.also { answers.put(prompt, it, SystemClock.elapsedRealtime()) }
                }
            }
        }

    private fun generate(c: Context, key: String, body: String): String {
        require(validGeminiInput(key))
        val conn = URL(endpoint).also { com.kakao.taxi.BriefControls.checkNetwork() }.openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 10000
            conn.readTimeout = 20000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-goog-api-key", key)
            if (!c.reserveGeminiRequest()) throw IOException("Offline or daily request limit reached")
            conn.outputStream.use { it.write(body.encodeToByteArray()) }
            val status = conn.responseCode
            if (status !in 200..299) throw GeminiFailure(status)
            val result = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            c.countGemini(tokens = result.optJSONObject("usageMetadata")?.optLong("totalTokenCount") ?: 0L)
            val parts = result.getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
            return (0 until parts.length()).map { parts.getJSONObject(it) }
                .filterNot { it.optBoolean("thought") }.joinToString("") { it.optString("text") }
                .trim().also { check(it.isNotBlank()) }
        } finally {
            conn.disconnect()
        }
    }

    fun test(c: Context, value: String) {
        generate(c, value, """{"contents":[{"parts":[{"text":"Reply with OK."}]}],"generationConfig":{"maxOutputTokens":128,"thinkingConfig":{"thinkingLevel":"minimal"}}}""")
    }
}
