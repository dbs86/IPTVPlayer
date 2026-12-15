@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.david.iptvplayer.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.david.iptvplayer.ui.common.KeyHint
import com.david.iptvplayer.ui.common.LiveBadge
import com.david.iptvplayer.ui.common.LogoTile
import com.david.iptvplayer.ui.theme.Palette
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.david.iptvplayer.data.USER_AGENT
import com.david.iptvplayer.data.UserStore
import com.david.iptvplayer.player.PlaybackSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    val session: PlaybackSession,
    private val userStore: UserStore,
) : ViewModel() {
    /** Adds a live channel to "Recently watched". */
    fun watched(channelId: Int) {
        viewModelScope.launch { userStore.addRecent(channelId) }
    }
}

/**
 * Full-screen playback.
 *
 * Live: Up / Channel+ = next channel, Down / Channel- = previous, OK = show info.
 * VOD / episodes: standard Media3 controller (OK shows it), next episode starts automatically.
 */
@Composable
fun PlayerScreen(
    onExit: () -> Unit,
    vm: PlayerViewModel = hiltViewModel(),
) {
    val session = vm.session
    val items = session.items
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onExit() }
        return
    }

    val live = session.isLive
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var index by rememberSaveable { mutableIntStateOf(session.startIndex.coerceIn(0, items.lastIndex)) }
    var useFallback by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var overlayVisible by remember { mutableStateOf(true) }
    var overlayTick by remember { mutableIntStateOf(0) }

    fun change(newIndex: Int) {
        index = newIndex
        useFallback = false
        error = null
    }

    val player = remember {
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent(USER_AGENT)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .build()
            .apply { playWhenReady = true }
    }

    // Player events: errors (try the fallback URL once), recovery and auto-next for VOD.
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                val current = items[index]
                if (!useFallback && current.fallbackUrl != null) {
                    useFallback = true
                } else {
                    error = "Stream unavailable (${e.errorCodeName})"
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) error = null
                if (state == Player.STATE_ENDED && !live && index < items.lastIndex) {
                    change(index + 1)
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // Pause when the app goes to the background, resume when it comes back.
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> player.pause()
                Lifecycle.Event.ON_START -> player.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Load whatever is current whenever the channel/episode (or the URL variant) changes.
    LaunchedEffect(index, useFallback) {
        val item = items[index]
        val url = if (useFallback) item.fallbackUrl ?: item.url else item.url
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.play()
    }

    // Title overlay: shown briefly on every change, and again when OK is pressed on live TV.
    LaunchedEffect(index, overlayTick) {
        overlayVisible = true
        delay(4000)
        overlayVisible = false
    }

    // A live channel counts as "watched" once you've stayed on it for a few seconds,
    // so flicking through channels doesn't fill the list.
    LaunchedEffect(index) {
        val channelId = items[index].liveId
        if (live && channelId != null) {
            delay(3000)
            vm.watched(channelId)
        }
    }

    val focusRequester = remember { FocusRequester() }
    if (live) {
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
    }

    BackHandler { onExit() }

    val liveKeys = Modifier
        .onKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
            when (event.key) {
                Key.DirectionUp, Key.ChannelUp -> {
                    change((index + 1) % items.size)
                    true
                }

                Key.DirectionDown, Key.ChannelDown -> {
                    change((index - 1 + items.size) % items.size)
                    true
                }

                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                    overlayTick++
                    true
                }

                else -> false
            }
        }
        .focusRequester(focusRequester)
        .focusable()

    // Separate name so it can't be confused with PlayerView.player inside apply { }.
    val exoPlayer = player

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(if (live) liveKeys else Modifier),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    setPlayer(exoPlayer)
                    keepScreenOn = true
                    useController = !live
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                    if (live) {
                        // Key handling happens in Compose for live TV.
                        isFocusable = false
                        isFocusableInTouchMode = false
                    } else {
                        isFocusable = true
                        isFocusableInTouchMode = true
                        post { requestFocus() }
                    }
                }
            },
        )

        val current = items[index]
        if (overlayVisible || error != null) {
            // Live: bottom panel like a TV channel banner. Movies/episodes: top, so it never
            // sits under the Media3 transport controls.
            Column(
                modifier = Modifier
                    .align(if (live) Alignment.BottomStart else Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(horizontal = 42.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xDB0A0D13))
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (live) {
                        LogoTile(name = current.title, iconUrl = current.iconUrl, size = 56.dp)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val sub = listOfNotNull(
                            current.subtitle,
                            if (items.size > 1) "${index + 1} of ${items.size}" else null,
                        ).joinToString("  ·  ")
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (live) LiveBadge()
                            if (sub.isNotBlank()) {
                                Text(sub, fontSize = 13.sp, color = Palette.Soft)
                            }
                        }
                        Text(
                            text = current.title,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                if (live) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KeyHint("Up / Down", "Change channel")
                        KeyHint("Back", "Exit")
                    }
                }
            }
        }
    }
}
