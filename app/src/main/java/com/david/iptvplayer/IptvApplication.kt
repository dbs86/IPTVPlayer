package com.david.iptvplayer

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.david.iptvplayer.data.USER_AGENT
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

@HiltAndroidApp
class IptvApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient {
            OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(90,TimeUnit.SECONDS)
                .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("User-Agent",USER_AGENT).build()) }
                .build()
        }.crossfade(true).build()
}
