package com.david.iptvplayer.ui.common

import com.david.iptvplayer.ui.theme.rounded
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.david.iptvplayer.ui.theme.Palette

/**
 * Number pad for the remote. When [length] digits are in, [onEntered] is called; return an
 * error message to show and clear the digits, or null when it's accepted (the caller then
 * closes the dialog).
 */
@Composable
fun PinDialog(
    title: String,
    subtitle: String? = null,
    length: Int = 4,
    onEntered: (String) -> String?,
    onDismiss: () -> Unit,
) {
    var digits by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .clip(rounded(20.dp))
                .background(Palette.SolidSurface)
                .padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = Palette.Muted)
            Text(
                text = List(length) { if (it < digits.length) "●" else "○" }.joinToString("  "),
                fontSize = 24.sp,
                color = Palette.Accent,
            )
            Text(
                text = error.orEmpty(),
                fontSize = 13.sp,
                color = Palette.Live,
                modifier = Modifier.height(18.dp),
            )
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "Clear", "0", "Cancel")
            keys.chunked(3).forEachIndexed { rowIndex, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEachIndexed { col, label ->
                        FocusableSurface(
                            onClick = {
                                when (label) {
                                    "Clear" -> {
                                        digits = ""
                                        error = null
                                    }

                                    "Cancel" -> onDismiss()
                                    else -> {
                                        error = null
                                        digits += label
                                        if (digits.length >= length) {
                                            val result = onEntered(digits)
                                            digits = ""
                                            error = result
                                        }
                                    }
                                }
                            },
                            shape = rounded(12.dp),
                            idleColor = Palette.Selected,
                            modifier = Modifier
                                .width(84.dp)
                                .then(if (rowIndex == 0 && col == 0) Modifier.focusRequester(first) else Modifier),
                        ) {
                            Box(Modifier.padding(vertical = 14.dp).width(84.dp)) {
                                Text(
                                    text = label,
                                    modifier = Modifier.align(Alignment.Center),
                                    textAlign = TextAlign.Center,
                                    fontSize = if (label.length > 1) 13.sp else 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** "Resume from 23:10" or start over. */
@Composable
fun ResumeDialog(
    title: String,
    position: String,
    onResume: () -> Unit,
    onStartOver: () -> Unit,
    onDismiss: () -> Unit,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .clip(rounded(20.dp))
                .background(Palette.SolidSurface)
                .padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            FocusableSurface(
                onClick = onResume,
                shape = rounded(12.dp),
                idleColor = Palette.Accent,
                modifier = Modifier.width(260.dp).focusRequester(first),
            ) {
                Text(
                    "Resume from $position",
                    modifier = Modifier.padding(vertical = 14.dp).width(260.dp),
                    textAlign = TextAlign.Center,
                    color = Palette.OnAccent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            FocusableSurface(
                onClick = onStartOver,
                shape = rounded(12.dp),
                idleColor = Palette.Selected,
                modifier = Modifier.width(260.dp),
            ) {
                Text(
                    "Start from the beginning",
                    modifier = Modifier.padding(vertical = 14.dp).width(260.dp),
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

fun formatPosition(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
