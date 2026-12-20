package com.david.iptvplayer.ui.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.david.iptvplayer.data.GuideStatus
import com.david.iptvplayer.data.LiveChannel
import com.david.iptvplayer.data.Programme
import com.david.iptvplayer.ui.common.FocusableSurface
import com.david.iptvplayer.ui.common.LogoTile
import com.david.iptvplayer.ui.common.Pill
import com.david.iptvplayer.ui.theme.LocalAppearance
import com.david.iptvplayer.ui.theme.Palette
import com.david.iptvplayer.ui.theme.rounded
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val DP_PER_MINUTE = 4f
private val LabelWidth = 220.dp
private val RowHeight = 56.dp

private fun clock(epochSeconds: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochSeconds * 1000))

/**
 * TV guide: channels down the side, time across the top. All rows scroll sideways together.
 * Press OK on a programme (or a channel name) to watch that channel.
 */
@Composable
fun GuideScreen(
    onPlay: () -> Unit,
    vm: GuideViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.ensureLoaded() }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.categories.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                items(state.categories) { category ->
                    Pill(
                        text = category.name,
                        selected = category.id == state.selected,
                        onClick = { vm.select(category.id) },
                    )
                }
            }
        }

        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Palette.Accent)
            }

            state.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(state.error.orEmpty(), color = Palette.Live)
                    Button(onClick = vm::reload) { Text("Retry") }
                }
            }

            state.status == GuideStatus.Loading && state.channels.isEmpty() ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = Palette.Accent)
                        Text("Loading the guide… this can take a minute the first time.", color = Palette.Muted)
                    }
                }

            state.status == GuideStatus.Failed && state.channels.isEmpty() ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Couldn't load the guide. Your provider may not offer one.", color = Palette.Muted)
                        Button(onClick = vm::retryGuide) { Text("Try again") }
                    }
                }

            state.channels.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No channels with guide data here.", color = Palette.Muted)
            }

            else -> GuideGrid(
                channels = state.channels,
                programmesOf = vm::programmes,
                onPlay = { index ->
                    vm.play(state.channels, index)
                    onPlay()
                },
            )
        }
    }
}

@Composable
private fun GuideGrid(
    channels: List<LiveChannel>,
    programmesOf: (LiveChannel) -> List<Programme>,
    onPlay: (Int) -> Unit,
) {
    val now = remember { System.currentTimeMillis() / 1000 }
    // The timeline starts at the half hour before "now" and runs for the 36 hours the guide covers.
    val start = remember { ((now - 1800) / 1800) * 1800 }
    val slots = 72
    val scroll = rememberScrollState()
    val nameLines = LocalAppearance.current.nameLines

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(LabelWidth + 8.dp))
            Row(Modifier.weight(1f).horizontalScroll(scroll)) {
                repeat(slots) { slot ->
                    Box(Modifier.width((30 * DP_PER_MINUTE).dp).height(24.dp)) {
                        Text(
                            text = clock(start + slot * 1800L),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Palette.Muted,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(bottom = 40.dp),
        ) {
            itemsIndexed(channels, key = { _, c -> c.id }) { index, channel ->
                Row(Modifier.fillMaxWidth().height(RowHeight)) {
                    FocusableSurface(
                        onClick = { onPlay(index) },
                        shape = rounded(10.dp),
                        idleColor = Palette.Surface,
                        focusScale = 1.0f,
                        modifier = Modifier.width(LabelWidth).height(RowHeight),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 8.dp).fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            LogoTile(name = channel.name, iconUrl = channel.icon, size = 36.dp)
                            Text(
                                text = channel.name,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = nameLines,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Row(Modifier.weight(1f).horizontalScroll(scroll)) {
                        var cursor = start
                        programmesOf(channel).sortedBy { it.start }.forEach { p ->
                            if (p.stop <= start) return@forEach
                            val from = maxOf(p.start, start, cursor)
                            if (p.stop <= from) return@forEach
                            if (from > cursor) {
                                Spacer(Modifier.width(((from - cursor) / 60f * DP_PER_MINUTE).dp))
                            }
                            val live = now in p.start until p.stop
                            val width = ((p.stop - from) / 60f * DP_PER_MINUTE).dp
                            FocusableSurface(
                                onClick = { onPlay(index) },
                                shape = rounded(8.dp),
                                idleColor = if (live) Palette.Selected else Palette.Surface,
                                focusScale = 1.0f,
                                modifier = Modifier
                                    .width((width - 3.dp).coerceAtLeast(20.dp))
                                    .height(RowHeight),
                            ) {
                                Column(Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                    Text(
                                        text = p.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = clock(p.start) + if (live) "  ·  on now" else "",
                                        fontSize = 11.sp,
                                        color = if (live) Palette.Accent else Palette.Muted,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Spacer(Modifier.width(3.dp))
                            cursor = p.stop + 0L
                        }
                    }
                }
            }
        }
    }
}
