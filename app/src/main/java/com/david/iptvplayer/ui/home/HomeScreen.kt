package com.david.iptvplayer.ui.home

import com.david.iptvplayer.ui.theme.rounded
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.david.iptvplayer.ui.account.AccountScreen
import com.david.iptvplayer.ui.appearance.AppearanceScreen
import com.david.iptvplayer.ui.browse.LiveTvScreen
import com.david.iptvplayer.ui.browse.MoviesScreen
import com.david.iptvplayer.ui.browse.SeriesScreen
import com.david.iptvplayer.ui.common.FocusableSurface
import com.david.iptvplayer.ui.guide.GuideScreen
import com.david.iptvplayer.ui.theme.Palette
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TABS = listOf("Live TV", "Guide", "Movies", "TV Shows", "Appearance", "Account")

@Composable
fun HomeScreen(
    onPlay: () -> Unit,
    onOpenSeries: (Int) -> Unit,
    onOpenMovie: (Int) -> Unit,
    onLogout: () -> Unit,
    onOpenCategories: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabFocus = remember { List(TABS.size) { FocusRequester() } }

    // After coming back from the player, put focus on the tab that was open
    // (otherwise the first tab grabs it and select-on-focus would switch tabs).
    LaunchedEffect(Unit) { tabFocus[tab].requestFocus() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 42.dp, vertical = 22.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LogoMark()
            Text(
                text = "IPTV",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(18.dp))
            TABS.forEachIndexed { index, title ->
                FocusableSurface(
                    onClick = { tab = index },
                    onFocused = { tab = index },
                    shape = rounded(10.dp),
                    focusScale = 1.04f,
                    modifier = Modifier.focusRequester(tabFocus[index]),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (tab == index) Palette.Text else Palette.Muted,
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .height(3.dp)
                                .width(28.dp)
                                .clip(rounded(2.dp))
                                .background(if (tab == index) Palette.Accent else Color.Transparent),
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Clock()
        }
        Spacer(Modifier.height(14.dp))

        when (tab) {
            0 -> LiveTvScreen(onPlay = onPlay)
            1 -> GuideScreen(onPlay = onPlay)
            2 -> MoviesScreen(onOpenMovie = onOpenMovie)
            3 -> SeriesScreen(onOpenSeries = onOpenSeries)
            4 -> AppearanceScreen()
            else -> AccountScreen(onLogout = onLogout, onOpenCategories = onOpenCategories)
        }
    }
}

@Composable
private fun LogoMark() {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(rounded(8.dp))
            .background(Palette.Accent),
    ) {
        Canvas(Modifier.fillMaxSize().padding(7.dp)) {
            val triangle = Path().apply {
                moveTo(size.width * 0.2f, 0f)
                lineTo(size.width, size.height / 2f)
                lineTo(size.width * 0.2f, size.height)
                close()
            }
            drawPath(triangle, Palette.OnAccent)
        }
    }
    Spacer(Modifier.width(4.dp))
}

@Composable
private fun Clock() {
    var now by remember { mutableStateOf(currentTime()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = currentTime()
            delay(15_000)
        }
    }
    Text(text = now, fontSize = 14.sp, color = Palette.Muted)
}

private fun currentTime(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
