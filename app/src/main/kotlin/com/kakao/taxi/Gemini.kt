// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection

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
        } catch (e: Exception) {
            f.failWrite(out)
            throw e
        }
    }

    @Synchronized fun remove(c: Context) {
        file(c).delete()
        check(!file(c).baseFile.exists())
    }

    fun generate(key: String, body: String): String {
        require(validGeminiInput(key))
        val conn = URL(endpoint).openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 10000
            conn.readTimeout = 20000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-goog-api-key", key)
            conn.outputStream.use { it.write(body.encodeToByteArray()) }
            val status = conn.responseCode
            if (status !in 200..299) throw GeminiFailure(status)
            val result = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val parts = result.getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
            return (0 until parts.length()).map { parts.getJSONObject(it) }
                .filterNot { it.optBoolean("thought") }.joinToString("") { it.optString("text") }
                .trim().also { check(it.isNotBlank()) }
        } finally {
            conn.disconnect()
        }
    }

    fun test(value: String) {
        generate(value, """{"contents":[{"parts":[{"text":"Reply with OK."}]}],"generationConfig":{"maxOutputTokens":128,"thinkingConfig":{"thinkingLevel":"minimal"}}}""")
    }
}
