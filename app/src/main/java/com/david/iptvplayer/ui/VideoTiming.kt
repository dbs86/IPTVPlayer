package com.david.iptvplayer.ui

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory

// Media3 owns the audio clock. Change only the position supplied to the video
// renderer. Positive values hold the picture back when sound arrives late.
@OptIn(UnstableApi::class)
internal class VideoTiming {
    @Volatile var delayMs=0
    fun factory(context:Context):RenderersFactory {
        val base=DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        return RenderersFactory { handler, video, audio, subtitles, metadata ->
            val renderers=base.createRenderers(handler,video,audio,subtitles,metadata)
            for(i in renderers.indices) {
                val original=renderers[i]
                if(original.trackType==C.TRACK_TYPE_VIDEO) {
                    renderers[i]=object: Renderer by original {
                        override fun render(positionUs:Long,elapsedRealtimeUs:Long) {
                            original.render(positionUs-delayMs*1000L,elapsedRealtimeUs)
                        }
                    }
                }
            }
            renderers
        }
    }
}
