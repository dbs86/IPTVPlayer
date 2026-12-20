package com.david.iptvplayer.ui.movie

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.david.iptvplayer.ui.common.ActionButton
import com.david.iptvplayer.ui.common.CenterMessage
import com.david.iptvplayer.ui.common.formatPosition
import com.david.iptvplayer.ui.common.openTrailer
import com.david.iptvplayer.ui.common.tileColor
import com.david.iptvplayer.ui.theme.Palette
import com.david.iptvplayer.ui.theme.rounded

@Composable
fun MovieDetailScreen(
    onPlay: () -> Unit,
    vm: MovieDetailViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val movie = state.movie
    val context = LocalContext.current

    when {
        state.loading -> CenterMessage {
            CircularProgressIndicator(color = Palette.Accent)
            Text("Loading…", color = Palette.Muted)
        }

        state.error != null -> CenterMessage {
            Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error)
            Button(onClick = vm::load) { Text("Retry") }
        }

        movie != null -> {
            val detail = state.detail
            val progress = state.progress
            val firstButton = remember { FocusRequester() }
            LaunchedEffect(Unit) { firstButton.requestFocus() }

            Box(Modifier.fillMaxSize()) {
                val backdrop = detail.backdrop ?: movie.poster
                if (backdrop != null) {
                    AsyncImage(
                        model = backdrop,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.55f,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // Darken the left side so the text is always readable.
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Palette.Ink.copy(alpha = 0.96f), Palette.Ink.copy(alpha = 0.6f), Color.Transparent),
                            ),
                        ),
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 56.dp, vertical = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(34.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(220.dp)
                            .aspectRatio(2f / 3f)
                            .clip(rounded(14.dp))
                            .background(tileColor(movie.name)),
                    ) {
                        AsyncImage(
                            model = movie.poster,
                            contentDescription = movie.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            movie.name,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOfNotNull(
                            detail.year,
                            detail.duration,
                            detail.genre,
                            (detail.rating ?: movie.rating)?.takeIf { it != "0" && it != "0.0" }?.let { "★ $it" },
                        ).joinToString("  ·  ")
                        if (meta.isNotBlank()) Text(meta, fontSize = 14.sp, color = Palette.Soft)
                        detail.plot?.let {
                            Text(it, fontSize = 14.sp, color = Palette.Soft, maxLines = 5, overflow = TextOverflow.Ellipsis)
                        }
                        detail.director?.let { Text("Director: $it", fontSize = 13.sp, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        detail.cast?.let { Text("Cast: $it", fontSize = 13.sp, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ActionButton(
                                label = if (progress != null) "▶  Resume ${formatPosition(progress.positionMs)}" else "▶  Play",
                                primary = true,
                                modifier = Modifier.focusRequester(firstButton),
                                onClick = { vm.play(fromStart = false, onStarted = onPlay) },
                            )
                            if (progress != null) {
                                ActionButton("Start over", onClick = { vm.play(fromStart = true, onStarted = onPlay) })
                            }
                            ActionButton(
                                label = if (state.inList) "★  In My List" else "☆  My List",
                                onClick = vm::toggleList,
                            )
                            detail.trailer?.let { key ->
                                ActionButton("Trailer", onClick = { openTrailer(context, key) })
                            }
                        }
                    }
                }
            }
        }
    }
}
