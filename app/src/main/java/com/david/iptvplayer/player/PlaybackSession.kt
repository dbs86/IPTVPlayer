package com.david.iptvplayer.player

import javax.inject.Inject
import javax.inject.Singleton

data class PlayItem(
    val title: String,
    val url: String,
    /** Tried if [url] fails (e.g. .ts when .m3u8 isn't offered). */
    val fallbackUrl: String? = null,
    val subtitle: String? = null,
    /** Channel logo, shown in the player overlay for live TV. */
    val iconUrl: String? = null,
    /** Live channel id, so the player can record it under "Recently watched". */
    val liveId: Int? = null,
    /** For movies and episodes: lets the player save and resume progress. */
    val track: com.david.iptvplayer.data.WatchTrack? = null,
    /** Channel number, so it can be typed with the remote's number keys. */
    val number: Int? = null,
)

/**
 * Hands a playlist from whichever screen the user picked something on to the player screen.
 * For live TV the playlist is the channel list, so up/down zaps through it.
 * For series it is the season's episodes, so the next episode plays automatically.
 */
@Singleton
class PlaybackSession @Inject constructor() {
    var items: List<PlayItem> = emptyList()
        private set
    var startIndex: Int = 0
        private set
    var isLive: Boolean = false
        private set

    fun start(items: List<PlayItem>, index: Int, live: Boolean) {
        this.items = items
        this.startIndex = index.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        this.isLive = live
    }
}
