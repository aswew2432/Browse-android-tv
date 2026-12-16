package com.example.tvbrave.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterParserTest {

    @Test
    fun `parses easylist and hosts syntax`() {
        val filters = FilterParser.parse(
            listOf(
                "||doubleclick.net^",
                "0.0.0.0 ads.example.org",
                "127.0.0.1 tracker.example.net",
                "bare.example.com",
                "! comment",
                "# comment",
                "",
                "||path.example.com^/ignored/path",
                "|| spaced .bad ^"
            )
        )
        assertEquals(
            setOf(
                "doubleclick.net",
                "ads.example.org",
                "tracker.example.net",
                "bare.example.com",
                "path.example.com"
            ),
            filters
        )
    }

    @Test
    fun `matches covers domain and subdomains only`() {
        assertTrue(FilterParser.matches("doubleclick.net", "doubleclick.net"))
        assertTrue(FilterParser.matches("ad.doubleclick.net", "doubleclick.net"))
        assertTrue(FilterParser.matches("a.b.doubleclick.net", "doubleclick.net"))
        assertFalse(FilterParser.matches("notdoubleclick.net", "doubleclick.net"))
        assertFalse(FilterParser.matches("doubleclick.net.evil.io", "doubleclick.net"))
    }

    @Test
    fun `host extraction strips scheme port and path`() {
        assertEquals("ads.example.com", FilterParser.hostOf("https://ads.example.com:8443/x?y=1"))
        assertEquals("ads.example.com", FilterParser.hostOf("http://ads.example.com"))
        assertEquals("localhost", FilterParser.hostOf("http://localhost:8080/x"))
    }
}
