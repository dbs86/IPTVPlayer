package com.david.iptvplayer.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.PaddingValues
import coil.compose.AsyncImage
import com.david.iptvplayer.ui.common.FocusableSurface
import com.david.iptvplayer.ui.common.tileColor
import com.david.iptvplayer.ui.theme.Palette
import com.david.iptvplayer.ui.theme.rounded

/** One card in the Continue watching row. */
data class ContinueCard(
    val title: String,
    val subtitle: String?,
    val image: String?,
    val progress: Float?,
)

/** Picks the same title all day so the banner doesn't change every time you look at it. */
fun <T> pickFeatured(list: List<T>, rating: (T) -> Double): T? {
    if (list.isEmpty()) return null
    val good = list.filter { rating(it) >= 6.5 }.ifEmpty { list }
    val day = System.currentTimeMillis() / 86_400_000L
    return good[((day * 31) % good.size).toInt()]
}

fun ratingValue(rating: String?): Double = rating?.toDoubleOrNull() ?: 0.0

/** Big banner at the top of Movies and TV Shows. Press OK to open the title's page. */
@Composable
fun HeroBanner(
    title: String,
    plot: String?,
    meta: String?,
    image: String?,
    onOpen: () -> Unit,
) {
    FocusableSurface(
        onClick = onOpen,
        shape = rounded(18.dp),
        focusScale = 1.01f,
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp),
    ) {
        Box(Modifier.fillMaxSize().background(tileColor(title))) {
            if (image != null) {
                AsyncImage(
                    model = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xE6000000), Color(0x99000000), Color.Transparent),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(520.dp)
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                Text("FEATURED", fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold, color = Palette.Accent)
                Text(
                    title,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!meta.isNullOrBlank()) Text(meta, fontSize = 13.sp, color = Color(0xFFD0D5E0))
                if (!plot.isNullOrBlank()) {
                    Text(plot, fontSize = 13.sp, color = Color(0xFFD0D5E0), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** A row of started-but-unfinished titles with progress bars. */
@Composable
fun ContinueRow(cards: List<ContinueCard>, onOpen: (Int) -> Unit) {
    if (cards.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "Continue watching",
            modifier = Modifier.padding(start = 2.dp),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = Palette.Soft,
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 6.dp, horizontal = 4.dp),
        ) {
            itemsIndexed(cards) { index, card ->
                FocusableSurface(
                    onClick = { onOpen(index) },
                    shape = rounded(12.dp),
                    focusScale = 1.05f,
                    modifier = Modifier.width(230.dp).height(130.dp),
                ) {
                    Box(Modifier.fillMaxSize().background(tileColor(card.title))) {
                        if (card.image != null) {
                            AsyncImage(
                                model = card.image,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.TopCenter,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))),
                        )
                        Column(
                            Modifier.align(Alignment.BottomStart).padding(10.dp).padding(bottom = 6.dp),
                        ) {
                            Text(card.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (!card.subtitle.isNullOrBlank()) {
                                Text(card.subtitle, fontSize = 11.sp, color = Color(0xFFD0D5E0), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (card.progress != null && card.progress > 0f) {
                            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color(0x99000000))) {
                                Box(Modifier.fillMaxWidth(card.progress.coerceIn(0f, 1f)).height(5.dp).background(Palette.Accent))
                            }
                        }
                    }
                }
            }
        }
    }
}
