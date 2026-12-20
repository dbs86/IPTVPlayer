package com.david.iptvplayer.ui.browse

import com.david.iptvplayer.ui.theme.rounded
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.ExoPlayer
import com.david.iptvplayer.data.GuideStatus
import com.david.iptvplayer.data.LiveChannel
import com.david.iptvplayer.data.Programme
import com.david.iptvplayer.data.ProgrammeHit
import com.david.iptvplayer.player.PlayItem
import com.david.iptvplayer.ui.common.FocusableSurface
import com.david.iptvplayer.ui.common.KeyHint
import com.david.iptvplayer.ui.common.LogoTile
import com.david.iptvplayer.ui.common.SearchField
import com.david.iptvplayer.ui.common.longPressable
import com.david.iptvplayer.ui.theme.LocalAppearance
import com.david.iptvplayer.ui.theme.Palette
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Gold = Color(0xFFFFC857)

@Composable
fun LiveTvScreen(
    onPlay: () -> Unit,
    vm: LiveViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val favourites by vm.favourites.collectAsStateWithLifecycle()
    val programmes by vm.programmes.collectAsStateWithLifecycle()
    val guideStatus by vm.guideStatus.collectAsStateWithLifecycle()
    val appearance = LocalAppearance.current
    LaunchedEffect(Unit) {
        vm.ensureLoaded()
        vm.ensureGuide()
    }

    // One muted player for the preview pane. It must be stopped before the full-screen player
    // starts, because many providers only allow one connection at a time.
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val preview = remember { buildPreviewPlayer(context) }
    DisposableEffect(preview) { onDispose { preview.release() } }
    DisposableEffect(lifecycleOwner, preview) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) preview.stop()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BrowseScaffold(state, onSelectCategory = vm::select, onUnlock = vm::unlock, onRetry = vm::reload) { channels ->
        // Whichever channel the remote last rested on is shown in the pane on the right.
        var focusedChannel by remember(state.selected, state.query) { mutableStateOf<LiveChannel?>(null) }
        var channelText by remember { mutableStateOf(state.query) }
        var programmeText by remember { mutableStateOf(programmes.query) }
        val programmeMode = programmeText.isNotBlank()

        val shownChannel = focusedChannel ?: channels.firstOrNull()
        val previewItem = remember(shownChannel?.id) { shownChannel?.let { vm.previewItem(it) } }
        val epg by produceState<List<Programme>?>(null, shownChannel?.id) {
            value = null
            val channel = shownChannel
            if (channel != null) {
                delay(350)
                value = vm.nowAndNext(channel)
            }
        }

        val emptyMessage = when {
            state.query.isNotBlank() -> "No channels match “${state.query.trim()}”."
            state.selected == FAVOURITES ->
                "No favourites yet.\nHighlight a channel, press Right, then choose Favourite."

            state.selected == RECENT -> "Channels you watch will show up here."
            else -> "Nothing in this category."
        }

        fun watch(block: () -> Unit) {
            preview.stop()
            block()
            onPlay()
        }

        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SearchField(
                    value = channelText,
                    onValueChange = {
                        channelText = it
                        programmeText = ""
                        vm.setQuery(it)
                        vm.searchProgrammes("")
                    },
                    hint = "Search channels",
                    modifier = Modifier.width(210.dp),
                )
                SearchField(
                    value = programmeText,
                    onValueChange = {
                        programmeText = it
                        if (it.isNotBlank()) {
                            channelText = ""
                            vm.setQuery("")
                        }
                        vm.searchProgrammes(it)
                    },
                    hint = "Search programmes",
                    modifier = Modifier.width(230.dp),
                )
            }

            Row(Modifier.weight(1f).fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .width(appearance.listWidth.dp)
                        .fillMaxHeight(),
                ) {
                    when {
                        programmeMode -> ProgrammeResults(
                            query = programmes.query,
                            hits = programmes.hits,
                            status = guideStatus,
                            onFocused = { focusedChannel = it },
                            onPlay = { channel -> watch { vm.playChannel(channel) } },
                        )

                        channels.isEmpty() -> Text(
                            text = emptyMessage,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            color = Palette.Muted,
                            textAlign = TextAlign.Center,
                        )

                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            itemsIndexed(channels) { index, channel ->
                                ChannelRow(
                                    channel = channel,
                                    favourite = channel.id in favourites,
                                    onFocused = { focusedChannel = channel },
                                    onLongPress = { vm.toggleFavourite(channel) },
                                    onClick = { watch { vm.play(channels, index) } },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(18.dp))
                ChannelPane(
                    channel = shownChannel,
                    previewItem = previewItem,
                    previewPlayer = preview,
                    favourite = shownChannel != null && shownChannel.id in favourites,
                    onToggleFavourite = { shownChannel?.let(vm::toggleFavourite) },
                    epg = epg,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ChannelRow(
    channel: LiveChannel,
    favourite: Boolean,
    onFocused: () -> Unit,
    onLongPress: () -> Unit,
    onClick: () -> Unit,
) {
    FocusableSurface(
        onClick = onClick,
        onFocused = onFocused,
        focusScale = 1.02f,
        modifier = Modifier.fillMaxWidth().longPressable(onLongPress),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = channel.number.toString(),
                modifier = Modifier.width(34.dp),
                textAlign = TextAlign.End,
                fontSize = 12.sp,
                color = Palette.Muted,
            )
            LogoTile(name = channel.name, iconUrl = channel.icon, size = 40.dp)
            Text(
                text = channel.name,
                modifier = Modifier.weight(1f),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = LocalAppearance.current.nameLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (favourite) {
                Text("★", color = Gold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun ProgrammeResults(
    query: String,
    hits: List<ProgrammeHit>,
    status: GuideStatus,
    onFocused: (LiveChannel) -> Unit,
    onPlay: (LiveChannel) -> Unit,
) {
    val q = query.trim()
    when {
        q.length < 2 -> CenteredNote("Type at least two letters.")
        hits.isNotEmpty() -> {
            val now = System.currentTimeMillis() / 1000
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                items(hits) { hit ->
                    ProgrammeRow(
                        hit = hit,
                        onNow = hit.programme.start <= now,
                        onFocused = { onFocused(hit.channel) },
                        onClick = { onPlay(hit.channel) },
                    )
                }
            }
        }

        status == GuideStatus.Failed -> CenteredNote("Your provider didn't supply a TV guide.")
        status != GuideStatus.Ready ->
            CenteredNote("Loading the TV guide…\nThis can take a minute the first time.")

        else -> CenteredNote("No programmes match “$q”.")
    }
}

@Composable
private fun CenteredNote(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            modifier = Modifier.padding(24.dp),
            color = Palette.Muted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ProgrammeRow(
    hit: ProgrammeHit,
    onNow: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    FocusableSurface(
        onClick = onClick,
        onFocused = onFocused,
        focusScale = 1.02f,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LogoTile(name = hit.channel.name, iconUrl = hit.channel.icon, size = 40.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    text = hit.programme.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = LocalAppearance.current.nameLines,
                    overflow = TextOverflow.Ellipsis,
                )
                val time = "${formatClock(hit.programme.start)} – ${formatClock(hit.programme.stop)}"
                Text(
                    text = "$time · ${hit.channel.name}",
                    fontSize = 12.sp,
                    color = Palette.Muted,
                    maxLines = LocalAppearance.current.nameLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onNow) {
                Text("NOW", color = Palette.Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ChannelPane(
    channel: LiveChannel?,
    previewItem: PlayItem?,
    previewPlayer: ExoPlayer,
    favourite: Boolean,
    onToggleFavourite: () -> Unit,
    epg: List<Programme>?,
    modifier: Modifier = Modifier,
) {
    if (channel == null || previewItem == null) {
        Box(modifier)
        return
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PreviewBox(
            player = previewPlayer,
            channel = channel,
            item = previewItem,
            enabled = LocalAppearance.current.livePreview,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = LocalAppearance.current.nameLines,
                    overflow = TextOverflow.Ellipsis,
                )
                Text("Channel ${channel.number}", fontSize = 12.sp, color = Palette.Muted)
            }
            Spacer(Modifier.width(8.dp))
            FavouriteButton(favourite, onToggleFavourite)
        }
        OnNowPanel(epg)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyHint("OK", "Watch")
        }
    }
}

@Composable
private fun FavouriteButton(favourite: Boolean, onClick: () -> Unit) {
    FocusableSurface(
        onClick = onClick,
        shape = rounded(50),
        idleColor = Palette.Surface,
        focusScale = 1.05f,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (favourite) "★" else "☆",
                color = if (favourite) Gold else Color.Unspecified,
                fontSize = 14.sp,
            )
            Text("Favourite", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** "On now" with a progress bar, and what's on next. [epg] is null while it's being fetched. */
@Composable
private fun OnNowPanel(epg: List<Programme>?) {
    val now = System.currentTimeMillis() / 1000
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rounded(12.dp))
            .background(Palette.Surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        when {
            epg == null -> {
                Label("ON NOW", Palette.Muted)
                Text("…", color = Palette.Muted, fontSize = 14.sp)
            }

            epg.isEmpty() -> {
                Label("ON NOW", Palette.Muted)
                Text("No guide information for this channel", color = Palette.Muted, fontSize = 13.sp)
            }

            else -> {
                val current = epg.first().takeIf { it.start <= now }
                val next = if (current != null) epg.getOrNull(1) else epg.first()
                if (current != null) {
                    Label("ON NOW", Palette.Accent)
                    Text(
                        text = current.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = LocalAppearance.current.nameLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${formatClock(current.start)} – ${formatClock(current.stop)}",
                        fontSize = 12.sp,
                        color = Palette.Muted,
                    )
                    val span = (current.stop - current.start).coerceAtLeast(1)
                    val progress = ((now - current.start).toFloat() / span).coerceIn(0f, 1f)
                    Box(
                        Modifier
                            .padding(vertical = 3.dp)
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(rounded(2.dp))
                            .background(Palette.Line),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .background(Palette.Accent),
                        )
                    }
                }
                if (next != null) {
                    Label("NEXT", Palette.Muted)
                    Text(
                        text = "${formatClock(next.start)}  ${next.title}",
                        fontSize = 13.sp,
                        maxLines = LocalAppearance.current.nameLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun Label(text: String, color: Color) {
    Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
}

private fun formatClock(epochSeconds: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochSeconds * 1000))
