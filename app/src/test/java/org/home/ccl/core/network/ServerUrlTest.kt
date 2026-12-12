package org.home.ccl.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ServerUrlTest {
    @Test
    fun `adds http scheme and trailing slash`() {
        assertEquals("http://192.0.2.10/", ServerUrl.normalize("192.0.2.10"))
        assertEquals("http://192.0.2.10/", ServerUrl.normalize("http://192.0.2.10"))
    }

    @Test
    fun `preserves reverse proxy path`() {
        assertEquals("https://example.test/cwng/", ServerUrl.normalize("https://example.test/cwng"))
    }

    @Test
    fun `resolves server supplied relative urls`() {
        assertEquals(
            "http://192.0.2.10/cover/2/sm?c=123",
            ServerUrl.resolve("http://192.0.2.10/", "/cover/2/sm?c=123"),
        )
        assertEquals(
            "https://example.test/cwng/cover/2/sm",
            ServerUrl.resolve("https://example.test/cwng/", "cover/2/sm"),
        )
    }

    @Test
    fun `rejects unsupported or embedded credential urls`() {
        assertThrows(IllegalArgumentException::class.java) {
            ServerUrl.normalize("ftp://192.0.2.10")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ServerUrl.normalize("http://user:secret@192.0.2.10")
        }
    }
}
