package com.example.tvbrave.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlUtilsTest {

    private val brave = "https://search.brave.com/search?q=%s"

    @Test
    fun `plain domains are recognized as urls`() {
        assertTrue(UrlUtils.isProbablyUrl("example.com"))
        assertTrue(UrlUtils.isProbablyUrl("https://example.com"))
        assertTrue(UrlUtils.isProbablyUrl("http://example.com/path"))
        assertTrue(UrlUtils.isProbablyUrl("sub.domain.co.uk/page?q=1"))
        assertTrue(UrlUtils.isProbablyUrl("localhost"))
        assertTrue(UrlUtils.isProbablyUrl("localhost:8080"))
    }

    @Test
    fun `search phrases are not urls`() {
        assertFalse(UrlUtils.isProbablyUrl("how to cook pasta"))
        assertFalse(UrlUtils.isProbablyUrl("kotlin"))
        assertFalse(UrlUtils.isProbablyUrl("what is android tv"))
        assertFalse(UrlUtils.isProbablyUrl(""))
        assertFalse(UrlUtils.isProbablyUrl("   "))
    }

    @Test
    fun `invalid host shapes are not urls`() {
        assertFalse(UrlUtils.isProbablyUrl("..."))
        assertFalse(UrlUtils.isProbablyUrl(".example.com"))
        assertFalse(UrlUtils.isProbablyUrl("example..com"))
        assertFalse(UrlUtils.isProbablyUrl("example.c")) // one-letter tld
    }

    @Test
    fun `normalize keeps explicit scheme urls`() {
        assertEquals(
            "https://example.com/x",
            UrlUtils.normalize("https://example.com/x", brave)
        )
        assertEquals(
            "http://example.com/x",
            UrlUtils.normalize("http://example.com/x", brave)
        )
    }

    @Test
    fun `normalize upgrades bare domains to https`() {
        assertEquals(
            "https://example.com",
            UrlUtils.normalize("example.com", brave)
        )
        assertEquals(
            "https://example.com/path",
            UrlUtils.normalize("  example.com/path  ", brave)
        )
    }

    @Test
    fun `normalize turns queries into search urls`() {
        assertEquals(
            "https://search.brave.com/search?q=kotlin%20coroutines",
            UrlUtils.normalize("kotlin coroutines", brave)
        )
    }

    @Test
    fun `search url encodes special characters`() {
        assertEquals(
            "https://search.brave.com/search?q=c%2B%2B%20%2B%20kotlin",
            UrlUtils.searchUrl("c++ + kotlin", brave)
        )
    }

    @Test
    fun `https upgrade only affects http urls`() {
        assertEquals("https://a.com", UrlUtils.upgradeToHttps("http://a.com"))
        assertEquals("https://a.com", UrlUtils.upgradeToHttps("https://a.com"))
        assertEquals("ftp://a.com", UrlUtils.upgradeToHttps("ftp://a.com"))
    }

    @Test
    fun `downgrade only affects https urls`() {
        assertEquals("http://a.com", UrlUtils.downgradeToHttp("https://a.com"))
        assertEquals("http://a.com", UrlUtils.downgradeToHttp("http://a.com"))
    }

    @Test
    fun `host extraction works`() {
        assertEquals("example.com", UrlUtils.hostOf("https://example.com/path"))
        assertEquals("example.com", UrlUtils.hostOf("http://example.com:8080/x"))
        assertEquals("sub.example.com", UrlUtils.hostOf("https://sub.example.com"))
    }

    @Test
    fun `base domain keeps simple hosts`() {
        assertEquals("bbc.co.uk", UrlUtils.baseDomain("news.bbc.co.uk"))
        assertEquals("example.com", UrlUtils.baseDomain("example.com"))
    }
}
