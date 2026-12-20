package com.david.iptvplayer.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/** Opens a YouTube trailer (a video id or a full address) in whatever app can play it. */
fun openTrailer(context: Context, trailer: String) {
    val address = if (trailer.startsWith("http")) trailer else "https://www.youtube.com/watch?v=$trailer"
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No app on this TV can play the trailer", Toast.LENGTH_LONG).show()
    }
}
