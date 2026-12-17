package com.retrobit.app

import android.app.ActivityManager
import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.retrobit.app.data.AppContainer
import coil.size.Precision
import kotlinx.coroutines.Dispatchers
import okhttp3.Dispatcher

internal fun artworkDispatcher(constrained: Boolean) = Dispatcher().apply {
    maxRequests = if (constrained) 16 else 48
    maxRequestsPerHost = if (constrained) 6 else 12
}

class RetrobitApplication : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader {
        // TV boxes often ship 1-2 GB of RAM. Crossfade keeps two extra bitmaps alive per card
        // and the default cache can eat a fourth of the heap, which shows up as launcher jank.
        val activityManager = getSystemService(ActivityManager::class.java)
        val constrained = container.constrained
        val lowRam = activityManager?.isLowRamDevice == true ||
            (activityManager?.memoryClass ?: 256) <= 128
        return ImageLoader.Builder(this)
            .crossfade(!constrained)
            .respectCacheHeaders(false)
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes((if (constrained) 48L else 96L) * 1024 * 1024)
                    .build()
            }
            .apply {
                if (constrained) {
                    // Coil 2.7 uses RGB_565 for JPEG only when the requested config is
                    // software ARGB_8888. Transparent PNG/WebP retain their alpha channel.
                    allowHardware(false)
                    allowRgb565(true)
                    precision(Precision.INEXACT)
                    bitmapFactoryMaxParallelism(2)
                    fetcherDispatcher(Dispatchers.IO.limitedParallelism(4))
                    decoderDispatcher(Dispatchers.IO.limitedParallelism(2))
                }
                if (lowRam || constrained) {
                    memoryCache {
                        MemoryCache.Builder(this@RetrobitApplication)
                            .maxSizePercent(0.12)
                            .build()
                    }
                }
            }
            .okHttpClient {
                container.httpClient.newBuilder()
                    // Keep queued artwork independent of catalog/API traffic, sharing the TLS pool.
                    .dispatcher(artworkDispatcher(constrained))
                    .addInterceptor { chain ->
                        chain.proceed(
                            chain.request().newBuilder()
                                .header(
                                    "User-Agent",
                                    "Retrobit/1.0 (Android; retro game library; +https://harbidenyazilim.github.io/Retrobit/)"
                                )
                                .build()
                        )
                    }
                    .build()
            }
            .build()
    }
}
