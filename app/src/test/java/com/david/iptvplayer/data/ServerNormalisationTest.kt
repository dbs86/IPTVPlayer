package com.david.iptvplayer.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ServerNormalisationTest {
    @Test fun addsHttpScheme() {
        assertEquals("http://example.com:8080",normaliseXtreamServer("  example.com:8080/ "))
    }
    @Test fun preservesHttpsAndSubdirectory() {
        assertEquals("https://example.com/iptv",normaliseXtreamServer("https://example.com/iptv/player_api.php?username=old&password=old"))
    }
    @Test fun stripsQueryAndFragment() {
        assertEquals("https://example.com",normaliseXtreamServer("https://example.com/?x=1#test"))
    }
    @Test(expected=IllegalArgumentException::class)
    fun rejectsEmpty() { normaliseXtreamServer("   ") }
    @Test(expected=IllegalArgumentException::class)
    fun rejectsEmbeddedCredentials() { normaliseXtreamServer("https://foo:bar@example.com") }
}
