package com.david.iptvplayer.data

import com.david.iptvplayer.data.model.*
import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelQueueTest {
    @Test fun largePlaylistResolvesOnlyRequestedChannels() {
        val channels=List(20000) { LiveChannel(it.toString(),"News","","",it,"") }
        val resolved=mutableListOf<String>()
        val queue=ChannelQueue(channels) { ch ->
            resolved.add(ch.id)
            PlayItem(ch.id,ch.name,"https://example.org/${ch.id}")
        }
        assertEquals(20000,queue.size)
        assertEquals(0,resolved.size)
        assertEquals("19999",queue.last().id)
        assertEquals("0",queue.first().id)
        assertEquals(listOf("19999","0"),resolved)
    }
}
