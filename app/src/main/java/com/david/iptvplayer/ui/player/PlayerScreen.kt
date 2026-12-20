@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.david.iptvplayer.ui.player

import com.david.iptvplayer.ui.theme.rounded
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
import androidx.compose.foundation.layout.width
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
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.david.iptvplayer.data.USER_AGENT
import com.david.iptvplayer.data.UserStore
import com.david.iptvplayer.data.WatchStore
import com.david.iptvplayer.data.WatchTrack
import androidx.media3.common.C
import androidx.media3.common.Tracks
import androidx.media3.common.TrackSelectionOverride
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.focusRequester
import com.david.iptvplayer.ui.common.FocusableSurface
import com.david.iptvplayer.ui.common.Pill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import java.util.Locale
import com.david.iptvplayer.player.PlaybackSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    val session: PlaybackSession,
    private val userStore: UserStore,
    private val watchStore: WatchStore,
) : ViewModel() {
    /** Where you stopped last time in a movie or episode (0 if never). */
    suspend fun savedPosition(key: String): Long = watchStore.get(key)?.positionMs ?: 0L

    /** Remembers progress. Finished items are dropped from Continue Watching by the store. */
    fun saveProgress(track: WatchTrack, positionMs: Long, durationMs: Long) {
        viewModelScope.launch(NonCancellable + Dispatchers.IO) {
            watchStore.save(track, positionMs, durationMs)
        }
    }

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
    var optionsOpen by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var sleepMinutes by remember { mutableIntStateOf(0) }
    var lastIndex by remember { mutableStateOf<Int?>(null) }
    var channelEntry by remember { mutableStateOf("") }
    val viewHolder = remember { arrayOfNulls<PlayerView>(1) }

    fun change(newIndex: Int) {
        if (newIndex != index) lastIndex = index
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
    var tracks by remember { mutableStateOf(Tracks.EMPTY) }

    // Saves where you are in a movie or episode (no-op for live TV and unknown lengths).
    fun saveNow() {
        val track = items[index].track ?: return
        val duration = player.duration
        if (!live && duration > 0) vm.saveProgress(track, player.currentPosition, duration)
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

            override fun onTracksChanged(t: Tracks) {
                tracks = t
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) error = null
                if (state == Player.STATE_ENDED && !live) {
                    // Finished: saving at the very end clears it from Continue Watching.
                    val track = items[index].track
                    val duration = player.duration
                    if (track != null && duration > 0) vm.saveProgress(track, duration, duration)
                    if (index < items.lastIndex) change(index + 1)
                }
            }
        }
        player.addListener(listener)
        onDispose {
            saveNow()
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
        val start = if (!live) item.track?.let { vm.savedPosition(it.key) } ?: 0L else 0L
        player.setMediaItem(MediaItem.fromUri(url), start)
        player.prepare()
        player.play()
    }

    // Save progress every 10 seconds while a movie or episode plays.
    LaunchedEffect(index) {
        if (!live) {
            while (true) {
                delay(10_000)
                if (player.isPlaying) saveNow()
            }
        }
    }

    // Sleep timer: stop and leave the player when it runs out.
    LaunchedEffect(sleepMinutes) {
        if (sleepMinutes > 0) {
            delay(sleepMinutes * 60_000L)
            player.pause()
            onExit()
        }
    }

    // Typing a channel number with the remote jumps there after a short pause (or on OK).
    LaunchedEffect(channelEntry) {
        if (channelEntry.isNotEmpty()) {
            delay(2000)
            val target = channelEntry.toIntOrNull()
            val at = items.indexOfFirst { it.number == target }
            if (at >= 0) change(at)
            channelEntry = ""
        }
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
    val panelFocus = remember { FocusRequester() }

    // Focus follows the options panel: into it when it opens, back to the video when it closes.
    LaunchedEffect(optionsOpen) {
        if (optionsOpen) {
            panelFocus.requestFocus()
        } else if (live) {
            focusRequester.requestFocus()
        } else {
            viewHolder[0]?.requestFocus()
        }
    }

    BackHandler {
        if (optionsOpen) optionsOpen = false else onExit()
    }
    val openOptions by rememberUpdatedState { optionsOpen = !optionsOpen }

    val liveKeys = Modifier
        .onKeyEvent { event ->
            if (event.key == Key.Menu) {
                if (event.type == KeyEventType.KeyUp) optionsOpen = !optionsOpen
                return@onKeyEvent true
            }
            if (optionsOpen || event.type != KeyEventType.KeyDown) return@onKeyEvent false
            val digit = DigitKeys.indexOf(event.key).takeIf { it >= 0 }
                ?: NumPadKeys.indexOf(event.key).takeIf { it >= 0 }
            if (digit != null) {
                if (channelEntry.length < 4) channelEntry += digit
                return@onKeyEvent true
            }
            when (event.key) {
                Key.DirectionLeft -> {
                    lastIndex?.let { change(it) }
                    true
                }

                Key.DirectionRight -> {
                    optionsOpen = true
                    true
                }

                Key.DirectionUp, Key.ChannelUp -> {
                    change((index + 1) % items.size)
                    true
                }

                Key.DirectionDown, Key.ChannelDown -> {
                    change((index - 1 + items.size) % items.size)
                    true
                }

                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                    if (channelEntry.isNotEmpty()) {
                        val at = items.indexOfFirst { it.number == channelEntry.toIntOrNull() }
                        if (at >= 0) change(at)
                        channelEntry = ""
                    } else {
                        overlayTick++
                    }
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
            update = { view -> view.resizeMode = resizeMode },
            factory = { ctx ->
                PlayerView(ctx).apply {
                    viewHolder[0] = this
                    setPlayer(exoPlayer)
                    // Menu opens the options panel while a movie or episode is playing.
                    setOnKeyListener { _, keyCode, keyEvent ->
                        if (!live && keyCode == android.view.KeyEvent.KEYCODE_MENU) {
                            if (keyEvent.action == android.view.KeyEvent.ACTION_UP) openOptions()
                            true
                        } else {
                            false
                        }
                    }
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
                        .clip(rounded(18.dp))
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
                        KeyHint("Left", "Last channel")
                        KeyHint("Right", "Options")
                        KeyHint("0-9", "Channel number")
                        KeyHint("Back", "Exit")
                    }
                }
            }
        }

        if (channelEntry.isNotEmpty()) {
            Text(
                text = channelEntry,
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(40.dp)
                    .clip(rounded(14.dp))
                    .background(Color(0xCC000000))
                    .padding(horizontal = 22.dp, vertical = 10.dp),
            )
        }

        if (optionsOpen) {
            OptionsPanel(
                tracks = tracks,
                player = player,
                resizeMode = resizeMode,
                onResize = { resizeMode = it },
                sleepMinutes = sleepMinutes,
                onSleep = { sleepMinutes = it },
                firstFocus = panelFocus,
                onClose = { optionsOpen = false },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}


private val DigitKeys = listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
private val NumPadKeys = listOf(
    Key.NumPad0, Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4,
    Key.NumPad5, Key.NumPad6, Key.NumPad7, Key.NumPad8, Key.NumPad9,
)

private class TrackChoice(val label: String, val group: Tracks.Group, val index: Int, val selected: Boolean)

private fun trackChoices(tracks: Tracks, type: Int): List<TrackChoice> {
    val out = ArrayList<TrackChoice>()
    var number = 1
    for (group in tracks.groups) {
        if (group.type != type) continue
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val format = group.getTrackFormat(i)
            val language = format.language
                ?.takeIf { it.isNotBlank() && it != "und" }
                ?.let { Locale(it).displayLanguage.replaceFirstChar { c -> c.uppercase() } }
            val name = format.label ?: language ?: "Track $number"
            val extra = if (type == C.TRACK_TYPE_AUDIO && format.channelCount > 2) " ${format.channelCount - 1}.1" else ""
            out.add(TrackChoice(name + extra, group, i, group.isTrackSelected(i)))
            number++
        }
    }
    return out
}

/** Picture size, sleep timer, audio language and subtitles. Opened with Menu (or Right on live TV). */
@Composable
private fun OptionsPanel(
    tracks: Tracks,
    player: Player,
    resizeMode: Int,
    onResize: (Int) -> Unit,
    sleepMinutes: Int,
    onSleep: (Int) -> Unit,
    firstFocus: FocusRequester,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val audio = trackChoices(tracks, C.TRACK_TYPE_AUDIO)
    val text = trackChoices(tracks, C.TRACK_TYPE_TEXT)
    val subtitlesOn = text.any { it.selected } && !player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)

    Column(
        modifier = modifier
            .padding(end = 36.dp)
            .width(470.dp)
            .clip(rounded(20.dp))
            .background(Color(0xF0101319))
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Options", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)

        PanelRow("Picture") {
            val sizes = listOf(
                "Fit" to AspectRatioFrameLayout.RESIZE_MODE_FIT,
                "Zoom" to AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                "Stretch" to AspectRatioFrameLayout.RESIZE_MODE_FILL,
            )
            sizes.forEachIndexed { i, (label, mode) ->
                Box(if (i == 0) Modifier.focusRequester(firstFocus) else Modifier) {
                    Pill(label, selected = resizeMode == mode, onClick = { onResize(mode) })
                }
            }
        }

        PanelRow("Sleep timer") {
            listOf(0 to "Off", 15 to "15 min", 30 to "30 min", 60 to "1 hour", 90 to "90 min").forEach { (min, label) ->
                Pill(label, selected = sleepMinutes == min, onClick = { onSleep(min) })
            }
        }

        if (audio.size > 1) {
            PanelRow("Audio") {
                audio.forEach { choice ->
                    Pill(choice.label, selected = choice.selected, onClick = {
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setOverrideForType(TrackSelectionOverride(choice.group.mediaTrackGroup, choice.index))
                            .build()
                    })
                }
            }
        }

        if (text.isNotEmpty()) {
            PanelRow("Subtitles") {
                Pill("Off", selected = !subtitlesOn, onClick = {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                })
                text.forEach { choice ->
                    Pill(choice.label, selected = subtitlesOn && choice.selected, onClick = {
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(choice.group.mediaTrackGroup, choice.index))
                            .build()
                    })
                }
            }
        }

        FocusableSurface(
            onClick = onClose,
            shape = rounded(12.dp),
            idleColor = Color(0x33FFFFFF),
        ) {
            Text(
                "Close",
                color = Color.White,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PanelRow(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontSize = 13.sp, color = Color(0xFFB5BCCB))
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }
    }
}
