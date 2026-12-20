@file:OptIn(ExperimentalComposeUiApi::class)

package com.david.iptvplayer.ui.common

import com.david.iptvplayer.ui.theme.rounded
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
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

private const val EXIT_NONE = 0
private const val EXIT_STAY = 1
private const val EXIT_DOWN = 2

/**
 * Search box that behaves like any other button until you press OK on it.
 *
 * Resting on it with the remote does NOT open the keyboard, so you can still move Left / Right
 * across the tabs and boxes. Press OK to start typing (keyboard opens). Press Search on the
 * keyboard to jump down to the results, Back to stop typing, or Up / Down to move away.
 *
 * Both the button and the text field stay in the layout the whole time and focus is handed from
 * one to the other. Swapping one composable for the other would drop focus for a moment, and
 * Android would then give it to the first tab (Live TV).
 */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf(false) }
    var fieldFocusable by remember { mutableStateOf(false) }
    var rowFocused by remember { mutableStateOf(false) }
    var hadFieldFocus by remember { mutableStateOf(false) }
    var exitRequest by remember { mutableIntStateOf(EXIT_NONE) }

    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val rowFocus = remember { FocusRequester() }
    val fieldFocus = remember { FocusRequester() }
    val clicks = remember { MutableInteractionSource() }
    val shape = rounded(50)
    val highlighted = rowFocused || editing

    // OK pressed: let the text field take focus, then show it and open the keyboard.
    LaunchedEffect(fieldFocusable) {
        if (fieldFocusable) {
            try {
                fieldFocus.requestFocus()
            } catch (e: IllegalStateException) {
                fieldFocusable = false
                return@LaunchedEffect
            }
            editing = true
            keyboard?.show()
        }
    }

    // Search or Back pressed: hand focus back to the button first, then tidy up.
    LaunchedEffect(exitRequest) {
        if (exitRequest != EXIT_NONE) {
            val moveDown = exitRequest == EXIT_DOWN
            keyboard?.hide()
            try {
                rowFocus.requestFocus()
            } catch (e: IllegalStateException) {
                // Nothing to hand focus to; fall through and just reset.
            }
            editing = false
            fieldFocusable = false
            hadFieldFocus = false
            exitRequest = EXIT_NONE
            if (moveDown) focusManager.moveFocus(FocusDirection.Down)
        }
    }

    Row(
        modifier = modifier
            .scale(if (highlighted) 1.03f else 1f)
            .clip(shape)
            .background(
                when {
                    highlighted -> Palette.Raised
                    value.isNotEmpty() -> Palette.Selected
                    else -> Palette.Surface
                },
            )
            .then(if (highlighted) Modifier.border(3.dp, Palette.Text, shape) else Modifier)
            .focusRequester(rowFocus)
            .onFocusChanged { rowFocused = it.isFocused }
            .clickable(interactionSource = clicks, indication = null) { fieldFocusable = true }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SearchIcon(color = if (highlighted) Palette.Text else Palette.Muted)
        Box(Modifier.weight(1f)) {
            // What you see when not typing (and the hint while the typed box is still empty).
            if (!editing || value.isEmpty()) {
                Text(
                    text = value.ifEmpty { hint },
                    color = if (value.isEmpty()) Palette.Muted else Color.Unspecified,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Always in the layout so it can take focus; invisible until you start typing.
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = LocalTextStyle.current.merge(
                    TextStyle(color = Palette.Text, fontSize = 13.sp),
                ),
                cursorBrush = SolidColor(Palette.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { exitRequest = EXIT_DOWN }),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (editing) 1f else 0f)
                    .focusRequester(fieldFocus)
                    .focusProperties { canFocus = fieldFocusable }
                    .onFocusChanged { state ->
                        if (state.isFocused) {
                            hadFieldFocus = true
                        } else if (hadFieldFocus) {
                            // Focus moved on (Up / Down): stop editing.
                            hadFieldFocus = false
                            editing = false
                            fieldFocusable = false
                        }
                    }
                    .onPreviewKeyEvent { event ->
                        // Back with the keyboard already closed: stop typing, keep focus on the box.
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                            exitRequest = EXIT_STAY
                            true
                        } else {
                            false
                        }
                    },
            )
        }
    }
}
