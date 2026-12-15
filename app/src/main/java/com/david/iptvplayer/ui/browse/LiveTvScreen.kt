package com.david.iptvplayer.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.david.iptvplayer.data.LiveChannel
import com.david.iptvplayer.ui.common.FocusableSurface
import com.david.iptvplayer.ui.common.KeyHint
import com.david.iptvplayer.ui.common.LiveBadge
import com.david.iptvplayer.ui.common.LogoTile
import com.david.iptvplayer.ui.theme.Palette

@Composable
fun LiveTvScreen(
    onPlay: () -> Unit,
    vm: LiveViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.ensureLoaded() }

    BrowseScaffold(state, onSelectCategory = vm::select, onRetry = vm::reload) { channels ->
        // Whichever channel the remote is resting on is shown in the pane on the right.
        var focusedChannel by remember(channels) { mutableStateOf<LiveChannel?>(null) }

        Row(Modifier.fillMaxHeight().fillMaxWidth()) {
            LazyColumn(
                modifier = Modifier
                    .width(380.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            ) {
                itemsIndexed(channels) { index, channel ->
                    ChannelRow(
                        channel = channel,
                        onFocused = { focusedChannel = channel },
                        onClick = {
                            vm.play(channels, index)
                            onPlay()
                        },
                    )
                }
            }
            Spacer(Modifier.width(18.dp))
            ChannelPane(
                channel = focusedChannel ?: channels.first(),
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun ChannelRow(channel: LiveChannel, onFocused: () -> Unit, onClick: () -> Unit) {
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
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ChannelPane(channel: LiveChannel, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(Palette.Surface),
            contentAlignment = Alignment.Center,
        ) {
            LogoTile(name = channel.name, iconUrl = channel.icon, size = 84.dp)
            LiveBadge(Modifier.align(Alignment.TopStart).padding(12.dp))
        }
        Text("Channel ${channel.number}", fontSize = 12.sp, color = Palette.Muted)
        Text(
            text = channel.name,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyHint("OK", "Watch")
            KeyHint("Up / Down", "Change channel")
        }
    }
}
