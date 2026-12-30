package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.AppPreferences
import com.example.player.AuraMediaCache
import com.example.player.AuraPlaybackHost
import com.example.ui.components.OfflineArtworkPathIndex
import kotlinx.coroutines.Dispatchers
import java.io.File

/**
 * Application entry point providing a single shared Coil [ImageLoader] backed by
 * [AuraMediaCache.sharedOkHttpClient] (DoH / connection pool reuse) and bounded memory/disk caches
 * tuned to the device's RAM/CPU tier, while pre-warming Media3 [AuraMediaCache] and HTTP/2
 * connections off the main thread.
 */
class AuraApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        AppPreferences.initializeDeviceTier(this)
        OfflineArtworkPathIndex.warmAsync(this)
        AuraMediaCache.prewarm(this)
        AuraPlaybackHost.sharedYouTubeService().prewarmConnections()
    }

    override fun newImageLoader(): ImageLoader {
        val isLowEnd = AppPreferences.isLowEndDevice(this)
        val memoryCachePercent = if (isLowEnd) LOW_END_MEMORY_CACHE_PERCENT else STANDARD_MEMORY_CACHE_PERCENT
        val diskCacheBytes = if (isLowEnd) LOW_END_DISK_CACHE_BYTES else STANDARD_DISK_CACHE_BYTES

        return ImageLoader.Builder(this)
            .okHttpClient(AuraMediaCache.sharedOkHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(memoryCachePercent)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "aura_artwork_cache_v1"))
                    .maxSizeBytes(diskCacheBytes)
                    .build()
            }
            .allowRgb565(isLowEnd)
            .fetcherDispatcher(Dispatchers.IO)
            .decoderDispatcher(Dispatchers.Default)
            .transformationDispatcher(Dispatchers.Default)
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }

    companion object {
        const val LOW_END_MEMORY_CACHE_PERCENT = 0.12
        const val STANDARD_MEMORY_CACHE_PERCENT = 0.20
        const val LOW_END_DISK_CACHE_BYTES = 64L * 1024L * 1024L
        const val STANDARD_DISK_CACHE_BYTES = 128L * 1024L * 1024L
    }
}

