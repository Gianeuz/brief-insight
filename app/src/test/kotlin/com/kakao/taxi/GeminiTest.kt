// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import org.junit.Assert.*
import org.junit.Test

class GeminiTest {
    @Test fun rejectIncompleteAndUnsafeHeaderValues() {
        listOf("", "short", "a".repeat(513), "a".repeat(20) + "\r\n", "some key with spaces").forEach {
            assertFalse(validGeminiInput(it))
        }
    }
    @Test fun acceptDifferentKeyFormats() {
        assertTrue(validGeminiInput("AQ." + "x".repeat(50)))
        assertTrue(validGeminiInput("example-key_0123456789"))
    }
    @Test fun failuresUseSafeMessages() {
        assertTrue(geminiMessage(403).contains("permissions"))
        assertTrue(geminiMessage(429).contains("quota"))
        assertTrue(geminiMessage(503).contains("later"))
    }
}
