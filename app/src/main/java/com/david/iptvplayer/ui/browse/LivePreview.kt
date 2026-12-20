@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.david.iptvplayer.ui.browse

import com.david.iptvplayer.ui.theme.rounded
import android.content.Context
import android.view.LayoutInflater
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.david.iptvplayer.R
import com.david.iptvplayer.data.LiveChannel
import com.david.iptvplayer.data.USER_AGENT
import com.david.iptvplayer.player.PlayItem
import com.david.iptvplayer.ui.common.LiveBadge
import com.david.iptvplayer.ui.common.LogoTile
import com.david.iptvplayer.ui.theme.Palette
import kotlinx.coroutines.delay

/** A muted, low-resolution player for the Live TV pane. */
fun buildPreviewPlayer(context: Context): ExoPlayer {
    val http = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setUserAgent(USER_AGENT)
    val player = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(http))
        .build()
    player.volume = 0f
    player.playWhenReady = true
    // It's a thumbnail: no need to pull the HD variant.
    player.trackSelectionParameters = player.trackSelectionParameters
        .buildUpon()
        .setMaxVideoSize(854, 480)
        .build()
    return player
}

/**
 * Shows the channel's logo straight away, then fades the live video in once it has a picture.
 * The stream only starts after the remote has rested on a channel for a moment, so flicking
 * down the list doesn't open a connection per channel.
 */
@Composable
fun PreviewBox(
    player: ExoPlayer,
    channel: LiveChannel,
    item: PlayItem,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var useFallback by remember(channel.id) { mutableStateOf(false) }
    var showing by remember(channel.id) { mutableStateOf(false) }

    DisposableEffect(player, channel.id) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                showing = true
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!useFallback && item.fallbackUrl != null) useFallback = true
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(channel.id, useFallback, enabled) {
        if (!enabled) {
            // Preview switched off in Appearance: just show the logo, open no stream.
            player.stop()
            player.clearMediaItems()
            return@LaunchedEffect
        }
        if (!useFallback) {
            player.stop()
            player.clearMediaItems()
            delay(900)
        }
        val url = if (useFallback) item.fallbackUrl ?: item.url else item.url
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.play()
    }

    // Separate name so it can't be confused with PlayerView.player inside the factory.
    val exo = player

    Box(
        modifier = modifier
            .clip(rounded(12.dp))
            .background(if (showing) Color.Black else Palette.Surface),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { ctx ->
                val view = LayoutInflater.from(ctx)
                    .inflate(R.layout.preview_player, null, false) as PlayerView
                view.player = exo
                view
            },
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (showing) 1f else 0f),
        )
        if (!showing) {
            LogoTile(name = channel.name, iconUrl = channel.icon, size = 72.dp)
        }
        LiveBadge(Modifier.align(Alignment.TopStart).padding(8.dp))
    }
}
