package com.santra.skor

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.santra.skor.data.ScoreRepository
import com.santra.skor.data.local.NoticeDao
import com.santra.skor.notify.Notifier
import com.santra.skor.notify.PushSync
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class SantraApp : Application(), ImageLoaderFactory {
    @Inject lateinit var notifier: Notifier
    @Inject lateinit var pushSync: PushSync
    @Inject lateinit var scores: ScoreRepository
    @Inject lateinit var notices: NoticeDao
    @Inject lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        notifier.createChannels()
        pushSync.start()
        scope.launch {
            delay(5_000) // açılışı yavaşlatmasın
            scores.trim()
            notices.deleteOlder(System.currentTimeMillis() - 30L * 86_400_000)
        }
    }

    /** Logolar değişmez; diskte uzun süre tutulur, bellekte küçük bir pay ayrılır. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components { add(SvgDecoder.Factory()) }
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.12).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("logos")).maxSizeBytes(60L * 1024 * 1024).build() }
        .respectCacheHeaders(false)
        .crossfade(120)
        .build()
}
