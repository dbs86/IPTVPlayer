package com.david.iptvplayer.data

data class XtreamCredentials(
    val server: String,
    val username: String,
    val password: String,
)

data class AccountInfo(
    val status: String,
    /** Expiry as epoch seconds, or null when the account doesn't expire. */
    val expiresAt: Long?,
    val activeConnections: Int?,
    val maxConnections: Int?,
)

data class Category(
    val id: String,
    val name: String,
    /** Locked behind the PIN and not opened yet. */
    val locked: Boolean = false,
)

data class LiveChannel(
    val id: Int,
    val name: String,
    val icon: String?,
    val categoryId: String,
    val number: Int,
    /** Id this channel uses in the XMLTV guide, if the provider supplies one. */
    val epgId: String? = null,
    /** Direct stream address (M3U playlists). Xtream channels build theirs from the id. */
    val url: String? = null,
)

/** A TV programme. Times are epoch seconds. */
data class Programme(
    val title: String,
    val description: String?,
    val start: Long,
    val stop: Long,
)

data class ProgrammeHit(
    val programme: Programme,
    val channel: LiveChannel,
)

data class Movie(
    val id: Int,
    val name: String,
    val poster: String?,
    val categoryId: String,
    val rating: String?,
    val extension: String,
    val url: String? = null,
)

data class Series(
    val id: Int,
    val name: String,
    val cover: String?,
    val categoryId: String,
    val rating: String?,
)

data class Episode(
    val id: String,
    val season: Int,
    val number: Int,
    val title: String,
    val extension: String,
    val plot: String?,
    val url: String? = null,
)

data class SeriesDetail(
    val name: String,
    val cover: String?,
    val plot: String?,
    val rating: String?,
    val seasons: Map<Int, List<Episode>>,
    val backdrop: String? = null,
    val cast: String? = null,
    val genre: String? = null,
    val year: String? = null,
    val trailer: String? = null,
)

/** Extra film information from the provider (get_vod_info). Every field may be missing. */
data class MovieDetail(
    val backdrop: String? = null,
    val plot: String? = null,
    val cast: String? = null,
    val director: String? = null,
    val genre: String? = null,
    val year: String? = null,
    val duration: String? = null,
    val rating: String? = null,
    val trailer: String? = null,
)
