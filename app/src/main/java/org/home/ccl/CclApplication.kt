package org.home.ccl

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class CclApplication : Application(), ImageLoaderFactory {
    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient { container.okHttpClient }
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.20)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizePercent(0.05)
                .build()
        }
        .crossfade(true)
        .build()
}
