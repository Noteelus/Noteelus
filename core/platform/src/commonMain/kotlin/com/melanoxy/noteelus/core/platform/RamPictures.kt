package com.melanoxy.noteelus.data.services

import coil3.ComponentRegistry
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.map.Mapper
import coil3.request.Options
import okio.Buffer
import okio.Path.Companion.toPath

// On Web (wasmJs), Coil 3 has no local filesystem fetcher for our in-memory okio FileSystem.
// Register this component AFTER addSealedPictures(vault) so encrypted pictures remain handled
// exclusively by SealedPictureFetcher while plain/temp/poster RAM paths decode via Skia.
internal data class RamPicture(val path: String)

private class RamPictureMapper(
    private val isSealedPath: (String) -> Boolean,
) : Mapper<String, RamPicture> {
    override fun map(data: String, options: Options): RamPicture? {
        val normalized = when {
            data.startsWith("file:///") -> data.removePrefix("file://")
            data.startsWith("/") -> data
            else -> return null
        }
        if (isSealedPath(normalized)) return null
        return RamPicture(normalized)
    }
}

private object RamPictureKeyer : Keyer<RamPicture> {
    override fun key(data: RamPicture, options: Options): String = "ram:${data.path}"
}

private class RamPictureFetcher(private val picture: RamPicture) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val okioPath = picture.path.toPath()
        val bytes = platformFileSystem.read(okioPath) { readByteArray() }
        return SourceFetchResult(
            source = ImageSource(Buffer().write(bytes), platformFileSystem),
            mimeType = null,
            dataSource = DataSource.MEMORY,
        )
    }

    object Factory : Fetcher.Factory<RamPicture> {
        override fun create(data: RamPicture, options: Options, imageLoader: ImageLoader): Fetcher =
            RamPictureFetcher(data)
    }
}

fun ComponentRegistry.Builder.addRamPictures(isSealedPath: (String) -> Boolean = { false }) {
    add(RamPictureMapper(isSealedPath))
    add(RamPictureKeyer)
    add(RamPictureFetcher.Factory)
}
