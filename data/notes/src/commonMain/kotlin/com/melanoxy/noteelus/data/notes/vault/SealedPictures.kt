package com.melanoxy.noteelus.data.notes.vault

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
import com.melanoxy.noteelus.core.platform.platformFileSystem
import okio.Buffer
import okio.FileSystem

// A picture of a note of an encrypted container, as the pane asks Coil for it: by the path
// SealedFiles.shownPath gave, which no file has. It is opened in memory from its .nfile, only once
// the whole file is checked, and handed to Coil from there: never a file in clear (§3). Coil's
// memory cache keeps it decoded until the lock empties it
internal data class SealedPicture(val path: String)

private class SealedPictureMapper(private val vault: ContainerVault) : Mapper<String, SealedPicture> {
    override fun map(data: String, options: Options): SealedPicture? = if (vault.isSealedPath(data)) SealedPicture(data) else null
}

private object SealedPictureKeyer : Keyer<SealedPicture> {
    override fun key(data: SealedPicture, options: Options): String = "sealed:${data.path}"
}

private class SealedPictureFetcher(private val vault: ContainerVault, private val picture: SealedPicture) : Fetcher {
    // Locked or damaged, the picture fails to load as a missing file would
    override suspend fun fetch(): FetchResult {
        val (bytes, reason) = vault.openPictureWithReason(picture.path)
        val opened = bytes ?: throw IllegalStateException("the picture does not open ($reason)")
        return SourceFetchResult(ImageSource(Buffer().write(opened), platformFileSystem), null, DataSource.MEMORY)
    }

    class Factory(private val vault: ContainerVault) : Fetcher.Factory<SealedPicture> {
        override fun create(data: SealedPicture, options: Options, imageLoader: ImageLoader): Fetcher = SealedPictureFetcher(vault, data)
    }
}

// The components the app's image loader adds, before Coil's own, so that a sealed path never
// reaches the file fetcher
fun ComponentRegistry.Builder.addSealedPictures(vault: ContainerVault) {
    add(SealedPictureMapper(vault))
    add(SealedPictureKeyer)
    add(SealedPictureFetcher.Factory(vault))
}
