package com.premraj.safeshake.tracking

import org.junit.Assert.*
import org.junit.Test

class TrackingPolicyTest {
    @Test fun releaseRequiresHttpsAndRejectsEmbeddedCredentialsAndRoutes() {
        assertEquals("https://example.com", TrackingPolicy.endpoint("https://example.com/", false))
        for (url in listOf("http://localhost:8787", "https://user:secret@example.com", "https://example.com/path", "https://example.com#token", "https://example.com?key=x", "file:///tmp/test", "https://example.com:0")) assertNull(url, TrackingPolicy.endpoint(url, false))
    }
    @Test fun debugAllowsOnlyNamedLocalHttpHosts() {
        assertEquals("http://localhost:8787", TrackingPolicy.endpoint("http://localhost:8787", true))
        assertEquals("http://10.0.2.2:8787", TrackingPolicy.endpoint("http://10.0.2.2:8787", true))
        assertNull(TrackingPolicy.endpoint("http://example.com", true))
    }
    @Test fun credentialsAreDistinct256BitUrlSafeTokens() {
        val tokens = (1..100).map { TrackingPolicy.token() }
        assertEquals(100, tokens.toSet().size)
        assertTrue(tokens.all { it.matches(Regex("[A-Za-z0-9_-]{43}")) })
    }
    @Test fun staleOrFutureFixesAreNotQueued() {
        assertTrue(TrackingPolicy.usableFix(1000000, 1000000))
        assertFalse(TrackingPolicy.usableFix(99999, 1000000))
        assertFalse(TrackingPolicy.usableFix(1060001, 1000000))
    }
}
