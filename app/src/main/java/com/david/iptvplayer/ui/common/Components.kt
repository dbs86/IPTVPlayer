package com.david.iptvplayer.ui.common

import com.david.iptvplayer.ui.theme.rounded
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.david.iptvplayer.data.Category
import com.david.iptvplayer.ui.theme.Palette

/**
 * Basic D-pad friendly button/row. Focus fills it with the raised colour, draws a white ring and
 * scales it up. [onFocused] fires when it receives focus (used for select-on-focus tabs).
 */
@Composable
fun FocusableSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    shape: Shape = rounded(12.dp),
    idleColor: Color = Color.Transparent,
    selectedColor: Color = Palette.Selected,
    selectedContentColor: Color = Color.Unspecified,
    focusScale: Float = 1.03f,
    onFocused: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) focusScale else 1f, label = "focusScale")
    val background = when {
        focused -> Palette.Raised
        selected -> selectedColor
        else -> idleColor
    }
    val contentColor = when {
        focused -> Palette.Text
        selected && selectedContentColor != Color.Unspecified -> selectedContentColor
        else -> LocalContentColor.current
    }
    Box(
        modifier = modifier
            .scale(scale)
            // Must come before clickable so it observes the focus target created by clickable.
            .onFocusChanged { state ->
                focused = state.isFocused
                if (state.isFocused) onFocused?.invoke()
            }
            .clip(shape)
            .background(background)
            .then(if (focused) Modifier.border(3.dp, Palette.Text, shape) else Modifier)
            .clickable(onClick = onClick),
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

@Composable
fun CenterMessage(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            content()
        }
    }
}

// ---- Small pieces -----------------------------------------------------------------------------

private fun initialsOf(name: String): String =
    name.split(' ', '-', '_')
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "?" }

fun tileColor(name: String): Color =
    Palette.Tiles[(name.hashCode() and 0x7fffffff) % Palette.Tiles.size]

/** Channel logo: the provider's icon if it loads, otherwise coloured initials. */
@Composable
fun LogoTile(name: String, iconUrl: String?, size: Dp, modifier: Modifier = Modifier) {
    val shape = rounded(size / 4)
    var loaded by remember(iconUrl) { mutableStateOf(false) }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(if (loaded) Palette.Selected else tileColor(name)),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) {
            Text(
                text = initialsOf(name),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.34f).sp,
            )
        }
        if (!iconUrl.isNullOrBlank()) {
            AsyncImage(
                model = iconUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onSuccess = { loaded = true },
                modifier = Modifier
                    .size(size)
                    .padding(size / 10),
            )
        }
    }
}

@Composable
fun LiveBadge(modifier: Modifier = Modifier) {
    Text(
        text = "LIVE",
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = modifier
            .clip(rounded(6.dp))
            .background(Palette.Live)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** "OK  Watch full screen" style remote-control hint. */
@Composable
fun KeyHint(key: String, label: String) {
    Row(
        modifier = Modifier
            .clip(rounded(50))
            .background(Palette.Surface)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(key, color = Palette.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = Palette.Muted, fontSize = 12.sp)
    }
}

/**
 * Calls [onLongPress] when OK is held down (or the Menu key is pressed). A normal short press
 * still clicks as usual.
 */
@Composable
fun Modifier.longPressable(onLongPress: () -> Unit): Modifier {
    var fired by remember { mutableStateOf(false) }
    val current by rememberUpdatedState(onLongPress)
    return onPreviewKeyEvent { e ->
        val select = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
        when {
            e.key == Key.Menu -> {
                if (e.type == KeyEventType.KeyUp) current()
                true
            }

            !select -> false

            e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount > 0 -> {
                if (!fired) {
                    fired = true
                    current()
                }
                true
            }

            e.type == KeyEventType.KeyUp && fired -> {
                fired = false
                true
            }

            else -> false
        }
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, locked: Boolean = false) {
    FocusableSurface(
        onClick = onClick,
        selected = selected,
        shape = rounded(50),
        idleColor = Palette.Surface,
        selectedColor = Palette.Text,
        selectedContentColor = Palette.Ink,
        focusScale = 1.05f,
    ) {
        Text(
            text = if (locked) "🔒 $text" else text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

// ---- Lists and grids --------------------------------------------------------------------------

@Composable
fun CategoryRail(
    categories: List<Category>,
    counts: Map<String, Int>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
    ) {
        items(categories) { category ->
            FocusableSurface(
                onClick = { onSelect(category.id) },
                selected = category.id == selectedId,
                shape = rounded(10.dp),
                focusScale = 1.02f,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (category.locked) "🔒 ${category.name}" else category.name,
                        modifier = Modifier.weight(1f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${counts[category.id] ?: 0}",
                        fontSize = 11.sp,
                        color = Palette.Muted,
                    )
                }
            }
        }
    }
}

@Composable
fun PosterCard(
    title: String,
    imageUrl: String?,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    inList: Boolean = false,
    progress: Float? = null,
    onLongPress: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "posterScale")
    val shape = rounded(10.dp)
    Column(
        modifier = modifier
            .scale(scale)
            .onFocusChanged { focused = it.isFocused }
            .then(if (onLongPress != null) Modifier.longPressable(onLongPress) else Modifier)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(tileColor(title))
                .then(if (focused) Modifier.border(3.dp, Palette.Text, shape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initialsOf(title),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
            )
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (inList) {
                Text(
                    text = "★",
                    color = Color(0xFFFFC857),
                    fontSize = 16.sp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(rounded(50))
                        .background(Color(0x99000000))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
            if (progress != null && progress > 0f) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(5.dp)
                        .background(Color(0x99000000)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(5.dp)
                            .background(Palette.Accent),
                    )
                }
            }
        }
        Column(Modifier.padding(horizontal = 2.dp)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(text = subtitle, fontSize = 11.sp, color = Palette.Muted)
            }
        }
    }
}

@Composable
fun <T> PosterGrid(
    data: List<T>,
    title: (T) -> String,
    image: (T) -> String?,
    subtitle: (T) -> String?,
    onClick: (T) -> Unit,
    inList: (T) -> Boolean = { false },
    progress: (T) -> Float? = { null },
    onLongPress: ((T) -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(140.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (header != null) {
            item(span = { GridItemSpan(maxLineSpan) }) { header() }
        }
        items(data) { item ->
            PosterCard(
                title = title(item),
                imageUrl = image(item),
                subtitle = subtitle(item),
                onClick = { onClick(item) },
                inList = inList(item),
                progress = progress(item),
                onLongPress = onLongPress?.let { action -> { action(item) } },
            )
        }
    }
}

/** A big button for detail pages. [primary] fills it with the accent colour. */
@Composable
fun ActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
) {
    FocusableSurface(
        onClick = onClick,
        shape = rounded(12.dp),
        idleColor = if (primary) Palette.Accent else Palette.Selected,
        focusScale = 1.05f,
        modifier = modifier,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (primary) Palette.OnAccent else Palette.Text,
            maxLines = 1,
        )
    }
}
