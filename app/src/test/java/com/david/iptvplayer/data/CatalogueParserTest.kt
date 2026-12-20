package com.david.iptvplayer.data

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class CatalogueParserTest {
    @Test fun acceptsStringAndNumericIdsAndKeyedLists() {
        val map=mapOf(
            "get_live_categories" to """{"0":{"category_id":4,"category_name":"News"}}""",
            "get_live_streams" to """[{"stream_id":"22","name":"News HD","category_id":4,"num":"7"},{"stream_id":22,"name":"Duplicate"},{"name":"Missing id"}]""",
            "get_vod_streams" to """{"1":{"stream_id":"33","name":"Film","rating":8.5}}""",
            "get_series" to """[{"series_id":44,"name":"Series","cover":"https://example.com/a.jpg"}]"""
        ).mapValues { Json.parseToJsonElement(it.value) }
        val c=parseCatalogue { map[it] }
        assertEquals("4",c.liveCategories.single().id)
        assertEquals("22",c.liveChannels.single().id)
        assertEquals(7,c.liveChannels.single().number)
        assertEquals("mp4",c.movies.single().extension)
        assertEquals("8.5",c.movies.single().rating)
        assertEquals("44",c.series.single().id)
    }

    @Test fun missingListsAreEmpty() {
        val c=parseCatalogue { null }
        assertTrue(c.liveChannels.isEmpty())
        assertTrue(c.movies.isEmpty())
        assertTrue(c.series.isEmpty())
    }
}
