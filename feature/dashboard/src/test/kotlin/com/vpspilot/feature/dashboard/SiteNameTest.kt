package com.vpspilot.feature.dashboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SiteNameTest {
    @Test fun stripsPathAndQuery() {
        assertEquals("www.apple.com", siteName(" https://www.Apple.com/path?key=abc#test "))
        assertEquals("example.com", siteName("example.com"))
    }
    @Test fun xUsesBuiltInMark() {
        for (url in listOf("x.com", "https://www.x.com/home", "twitter.com", "mobile.x.com")) {
            assertEquals("X", siteName(url))
        }
        assertEquals("examplex.com", siteName("examplex.com"))
    }
    @Test fun restoreDefaults() {
        assertEquals("Google", siteName("google.com"))
        assertEquals("GitHub", siteName("https://www.github.com"))
        assertEquals("Gemini", siteName("gemini.google.com"))
    }
    @Test fun rejectsNonWebTargets() {
        listOf("", "localhost", "bad host", "https://127.0.0.1", "file:///tmp", "user@example.com",
            "printer.local", "https://example.com:8888").forEach { assertNull(siteName(it)) }
    }
}
