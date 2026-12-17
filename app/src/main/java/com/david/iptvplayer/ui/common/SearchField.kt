@file:OptIn(ExperimentalComposeUiApi::class)

package com.david.iptvplayer.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.david.iptvplayer.ui.theme.Palette

/** A small magnifying glass, drawn by hand so we don't need an icon library. */
@Composable
fun SearchIcon(modifier: Modifier = Modifier, color: Color = Palette.Muted) {
    Canvas(modifier.size(15.dp)) {
        val w = size.minDimension
        val stroke = w * 0.13f
        drawCircle(
            color = color,
            radius = w * 0.32f,
            center = Offset(w * 0.42f, w * 0.42f),
            style = Stroke(width = stroke),
        )
        drawLine(
            color = color,
            start = Offset(w * 0.66f, w * 0.66f),
            end = Offset(w * 0.94f, w * 0.94f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Search box that behaves like any other button until you press OK on it.
 *
 * Resting on it with the remote does NOT open the keyboard, so you can still move Left / Right
 * across the tabs and boxes. Press OK to start typing (keyboard opens). Press Search on the
 * keyboard to jump down to the results, Back to stop typing, or Up / Down to move away.
 */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf(false) }
    var hadFocus by remember { mutableStateOf(false) }
    var returnFocus by remember { mutableStateOf(false) }
    var moveDown by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val displayFocus = remember { FocusRequester() }
    val fieldFocus = remember { FocusRequester() }
    val shape = RoundedCornerShape(50)

    LaunchedEffect(editing) {
        if (editing) {
            hadFocus = false
            try {
                fieldFocus.requestFocus()
            } catch (e: IllegalStateException) {
                editing = false
                return@LaunchedEffect
            }
            keyboard?.show()
        } else if (returnFocus) {
            returnFocus = false
            try {
                displayFocus.requestFocus()
            } catch (e: IllegalStateException) {
                return@LaunchedEffect
            }
            if (moveDown) {
                moveDown = false
                focusManager.moveFocus(FocusDirection.Down)
            }
        }
    }

    if (!editing) {
        FocusableSurface(
            onClick = { editing = true },
            selected = value.isNotEmpty(),
            shape = shape,
            idleColor = Palette.Surface,
            focusScale = 1.03f,
            modifier = modifier.focusRequester(displayFocus),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SearchIcon(color = Palette.Muted)
                Text(
                    text = value.ifEmpty { hint },
                    color = if (value.isEmpty()) Palette.Muted else Color.Unspecified,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    } else {
        Row(
            modifier = modifier
                .clip(shape)
                .background(Palette.Raised)
                .border(3.dp, Palette.Text, shape)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchIcon(color = Palette.Text)
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(hint, color = Palette.Muted, fontSize = 13.sp, maxLines = 1)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = LocalTextStyle.current.merge(
                        TextStyle(color = Palette.Text, fontSize = 13.sp),
                    ),
                    cursorBrush = SolidColor(Palette.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            keyboard?.hide()
                            moveDown = true
                            returnFocus = true
                            editing = false
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(fieldFocus)
                        .onFocusChanged { state ->
                            if (state.isFocused) {
                                hadFocus = true
                            } else if (hadFocus) {
                                // Focus moved elsewhere (Up / Down): stop editing.
                                hadFocus = false
                                editing = false
                            }
                        }
                        .onPreviewKeyEvent { event ->
                            // Back with the keyboard already closed: stop typing, keep focus here.
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                                returnFocus = true
                                editing = false
                                true
                            } else {
                                false
                            }
                        },
                )
            }
        }
    }
}
