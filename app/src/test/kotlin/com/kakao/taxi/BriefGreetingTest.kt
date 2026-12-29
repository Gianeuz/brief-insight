// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import org.junit.Assert.*
import org.junit.Test

class BriefGreetingTest {
    @Test fun blankRestoresAutomaticGreeting() {
        assertNull(namedGreeting(Edition.Evening, "English", "   "))
    }

    @Test fun usesCurrentEditionAndPreservesPreferredAddress() {
        val expected = listOf("Good morning", "Good afternoon", "Good evening", "Good night")
        Edition.entries.forEachIndexed { index, edition ->
            assertEquals("${expected[index]}, Dr. Reyes.", namedGreeting(edition, "English", " Dr. Reyes "))
        }
    }

    @Test fun respectsLanguageAndFinalPunctuation() {
        assertEquals("Magandang gabi, Kuya Niño!", namedGreeting(Edition.Evening, "Filipino", "Kuya Niño!"))
        assertEquals("Magandang hapon, Jo.", namedGreeting(Edition.Midday, "Taglish", "Jo"))
    }
}
