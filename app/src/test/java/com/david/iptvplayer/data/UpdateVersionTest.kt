package com.david.iptvplayer.data

import org.junit.Assert.*
import org.junit.Test

class UpdateVersionTest {
    @Test fun numericOrdering() {
        assertTrue(newer("v0.10.0","0.9.9"))
        assertTrue(newer("v0.5.1","0.5.0"))
        assertTrue(newer("v1.0.0","0.5.0"))
    }

    @Test fun skipsEqualOlderAndNonReleaseTags() {
        for(tag in listOf("v0.5.0","v0.4.9","v0.6.0-rc1","latest","v2.0","v0.6.0/other")) {
            assertFalse(tag,newer(tag,"0.5.0"))
        }
    }
}
