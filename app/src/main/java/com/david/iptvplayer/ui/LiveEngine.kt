package com.david.iptvplayer.ui

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.*
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.david.iptvplayer.data.USER_AGENT
import com.david.iptvplayer.data.model.PlayItem

@OptIn(UnstableApi::class)
internal class Engine(context:Context,val live:Boolean) {
    val timing=VideoTiming()
    private val network=DefaultHttpDataSource.Factory().setUserAgent(USER_AGENT)
        .setAllowCrossProtocolRedirects(true)
    val player=ExoPlayer.Builder(context.applicationContext,timing.factory(context.applicationContext))
        .setMediaSourceFactory(DefaultMediaSourceFactory(network))
        .apply {
            if(live) setLoadControl(DefaultLoadControl.Builder()
                .setBufferDurationsMs(10000,30000,750,2500)
                .setPrioritizeTimeOverSizeThresholds(true).build())
        }.build()
    private val normal=player.trackSelectionParameters
    var previewListener:Player.Listener?=null
    var previewId:String?=null
    var ts=false
    var promoted=false

    fun fullQuality(maximum:Boolean) {
        player.trackSelectionParameters=normal.buildUpon()
            .clearVideoSizeConstraints().clearViewportSizeConstraints()
            .setForceHighestSupportedBitrate(maximum).build()
        player.setAudioAttributes(AudioAttributes.DEFAULT,true)
        player.volume=1f
    }
    fun detachPreview() {
        previewListener?.let { player.removeListener(it) }
        previewListener=null
    }
}

// One owner at a time. A matching preview keeps its socket, buffer and decoder.
@OptIn(UnstableApi::class)
class LiveHandoff {
    internal var preview:Engine?=null
    internal var pending:Engine?=null
    fun select(item:PlayItem) {
        val e=preview ?: return
        preview=null
        e.detachPreview()
        if(e.previewId==item.id && e.player.playerError==null &&
            e.player.playbackState in listOf(Player.STATE_BUFFERING,Player.STATE_READY)) {
            e.promoted=true
            pending=e
        } else e.player.release()
    }
    internal fun take():Engine?=pending.also { pending=null }
    fun clear() {
        pending?.player?.release()
        pending=null
        preview?.player?.release()
        preview=null
    }
}
