package com.example

import android.app.Application
import android.util.Base64
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.disk.DiskCache
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.memory.MemoryCache
import coil.request.Options
import com.example.ui.components.DataUriModel
import okio.Buffer
import java.io.File

class BaristamaApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "coil_image_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .components {
                add(DataUriKeyer())
                add(DataUriFetcherFactory())
            }
            .allowHardware(true)
            .respectCacheHeaders(false)
            .build()
    }

    private class DataUriKeyer : Keyer<DataUriModel> {
        override fun key(data: DataUriModel, options: Options): String = data.key
    }

    private class DataUriFetcherFactory : Fetcher.Factory<DataUriModel> {
        override fun create(
            data: DataUriModel,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher = DataUriFetcher(data, options)
    }

    private class DataUriFetcher(
        private val model: DataUriModel,
        private val options: Options
    ) : Fetcher {
        override suspend fun fetch(): FetchResult {
            val bytes = Base64.decode(model.base64Payload, Base64.DEFAULT)
            val buffer = Buffer().write(bytes)
            return SourceResult(
                source = ImageSource(buffer, options.context),
                mimeType = model.mimeType.ifBlank { null },
                dataSource = DataSource.MEMORY
            )
        }
    }
}
