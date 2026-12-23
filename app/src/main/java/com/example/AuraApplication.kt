package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.player.AuraMediaCache
import com.example.player.AuraPlaybackHost
import java.io.File

/**
 * Application entry point providing a single shared Coil [ImageLoader] backed by
 * [AuraMediaCache.sharedOkHttpClient] (DoH / connection pool reuse) and bounded memory/disk caches,
 * while pre-warming Media3 [AuraMediaCache] and HTTP/2 connections off the main thread.
 */
class AuraApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        AuraMediaCache.prewarm(this)
        AuraPlaybackHost.sharedYouTubeService().prewarmConnections()
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(AuraMediaCache.sharedOkHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.22)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "aura_artwork_cache_v1"))
                    .maxSizeBytes(128L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }
}
