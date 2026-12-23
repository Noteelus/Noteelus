package com.melanoxy.noteelus.data.notes.vault

import com.melanoxy.noteelus.data.notes.services.SPACES_MANIFEST_FILE
import com.melanoxy.noteelus.data.notes.services.SpacesZipManifest
import com.melanoxy.noteelus.core.platform.ZipArchive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

// What Importer takes from a zip (docs/design/encrypted-containers.md, lot K6): the encrypted
// containers it holds, whole as folders, and the plain notes. A sealed container's folder is told by
// what it holds, never by its name: « Coffre (chiffré) » in French, « Coffre (encrypted) » in
// English, and any plain folder may be called either. A folder is one when its index.json is of kind
// « sealed-container »; its key file is then required by the import, which says when it is missing
class ZipContents internal constructor(
    val folders: List<SealedFolderSource>,
    // The .md and .txt entries that are not part of a sealed container's folder, in the zip's order
    val notes: List<ZipArchive.Entry>,
    val spacesManifest: SpacesZipManifest? = null,
)

private val NOTE_EXTENSIONS = listOf(".md", ".txt")
private const val INDEX_FILE = "index.json"
// An index of any container is a few lines per note: beyond this, it is not looked at for a kind
private const val LARGEST_INDEX_TO_LOOK_AT = 16L shl 20
private val NAME_SUFFIX = Regex(" \\((chiffré|encrypted)\\)$")

fun ZipArchive.contents(): ZipContents {
    val files = entries.filter { !it.isDirectory && !isLeftover(it.path) }
    val manifest = files.firstOrNull { it.path == SPACES_MANIFEST_FILE }?.let(::readSpacesManifest)
    // Only a folder whose index.json says « sealed-container » (the check of K6): a plain folder that
    // holds a file named « x.nnote » or « y.nkey » is a plain folder, its notes imported as notes
    val folderPaths = files.filter { entry -> entry.path.substringAfterLast('/') == INDEX_FILE && isSealedIndex(entry) }
        .map { it.path.substringBeforeLast('/', "") }.distinct().sorted().toSet()
    val folders = folderPaths.map { path ->
        val pieces = files.filter { it.path.substringBeforeLast('/', "") == path }.associate { entry ->
            entry.path.substringAfterLast('/') to SealedPieceSource(entry.size, { entry.bytes() }, { sink -> entry.copyTo(sink) })
        }
        val own = path.substringAfterLast('/').replace(NAME_SUFFIX, "")
        SealedFolderSource(own.ifEmpty { "Noteelus" }, pieces, zipDirPath = path)
    }
    val notes = files.filter { entry ->
        val name = entry.path.substringAfterLast('/').lowercase()
        entry.path != SPACES_MANIFEST_FILE && NOTE_EXTENSIONS.any { name.endsWith(it) } && !isInside(entry.path, folderPaths)
    }
    return ZipContents(folders, notes, manifest)
}

private val manifestJson = Json { ignoreUnknownKeys = true }

private fun readSpacesManifest(entry: ZipArchive.Entry): SpacesZipManifest? {
    if (entry.size > LARGEST_INDEX_TO_LOOK_AT) return null
    return try {
        val text = entry.bytes().decodeToString(throwOnInvalidSequence = true)
        manifestJson.decodeFromString(SpacesZipManifest.serializer(), text)
            .takeIf { it.kind == "noteelus-spaces" }
    } catch (_: Exception) {
        null
    }
}

// What the systems add to a zip beside what was in it: the resource forks of the Mac and the
// thumbnails of Windows. They are not the user's files
private fun isLeftover(path: String): Boolean {
    val parts = path.split('/')
    return parts.any { it == "__MACOSX" } || parts.last().let { it.startsWith("._") || it == ".DS_Store" || it == "Thumbs.db" || it == "desktop.ini" }
}

// Directly in one of the folders, or in a folder inside one (the root folder, where a zip made of a
// container's files without their folder keeps them, holds only what is directly in it)
private fun isInside(path: String, folderPaths: Set<String>): Boolean {
    var parent = path.substringBeforeLast('/', "")
    if (parent in folderPaths) return true
    while (parent.isNotEmpty()) {
        parent = parent.substringBeforeLast('/', "")
        if (parent.isNotEmpty() && parent in folderPaths) return true
    }
    return false
}

private fun isSealedIndex(entry: ZipArchive.Entry): Boolean {
    if (entry.size > LARGEST_INDEX_TO_LOOK_AT) return false
    return try {
        val text = entry.bytes().decodeToString(throwOnInvalidSequence = true)
        Json.parseToJsonElement(text).jsonObject["kind"]?.jsonPrimitive?.content == "sealed-container"
    } catch (e: Exception) {
        false
    }
}
