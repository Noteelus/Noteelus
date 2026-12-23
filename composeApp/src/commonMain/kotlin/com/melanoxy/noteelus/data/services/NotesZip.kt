package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.notee.attachmentNamesOf
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.model.ContainerBranch
import com.melanoxy.noteelus.core.database.model.FolderBranch
import com.melanoxy.noteelus.core.database.model.NotesTree
import com.melanoxy.noteelus.core.notee.isNoteeSpace
import com.melanoxy.noteelus.core.notee.noteeEmbedSpansOf
import com.melanoxy.noteelus.core.notee.noteeBoardKindOf
import com.melanoxy.noteelus.core.notee.noteeMapKindOf
import com.melanoxy.noteelus.core.notee.rewriteBoardFenceLineStoredNames
import com.melanoxy.noteelus.core.notee.trimNoteeSpaces
import com.melanoxy.noteelus.core.platform.UniqueFileNames
import com.melanoxy.noteelus.core.platform.ZipEntry
import com.melanoxy.noteelus.core.platform.localOffsetAt
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Instant

private const val EXPORT_FILE_PREFIX = "Noteelus-"
const val SPACES_MANIFEST_FILE = ".noteelus-spaces.json"

@Serializable
data class SpaceContainerZipMeta(
    val folder: String,
    val name: String,
    val color: String,
)

@Serializable
data class SpaceZipEntryMeta(
    val folder: String,
    val uuid: String,
    val name: String,
    val accentColor: String? = null,
    val position: Int = 0,
    val containers: List<SpaceContainerZipMeta> = emptyList(),
)

@Serializable
data class SpacesZipManifest(
    val kind: String = "noteelus-spaces",
    val spaces: List<SpaceZipEntryMeta> = emptyList(),
)

// The files of a folder in a zip, as Télécharger dossier writes them: « <folderName>/<titre>.md »
// per note, its text as it is and its date. In the order of creation, so that the same twin
// always gets « (2) »
fun zipEntriesOfFolder(folderName: String, notes: List<NoteEntity>, untitled: String): List<ZipEntry> {
    val fileNames = UniqueFileNames(untitled, "md")
    return notes.sortedBy { it.id }.map { note ->
        ZipEntry(
            path = "$folderName/${fileNames.next(note.title)}.md",
            bytes = note.content.encodeToByteArray(),
            modifiedAt = note.updatedInstant,
        )
    }
}

// Tout exporter: each container and each folder of the root with what it holds, under the name
// its own download gives it. Finder and Windows would write two folders of one name, or of one
// name but for the case, into one: the second gets « (2) », in the order of creation, the
// containers before the folders. A folder or a container with nothing in it is an empty folder
fun zipEntriesOfTree(tree: NotesTree, untitled: String, prefix: String = ""): List<ZipEntry> {
    val names = UniqueFileNames(untitled, "zip") // the extension of the download's name
    return tree.containers.sortedBy { it.container.id }.flatMap { zipEntriesOfContainer(prefix + names.next(it.container.name), it, untitled) } +
        zipEntriesOfFolders(tree.folders, prefix, names, untitled)
}

// Télécharger of a container, and its part of Tout exporter: « <name>/ » holding a folder per
// folder of it and its own notes beside them
fun zipEntriesOfContainer(name: String, branch: ContainerBranch, untitled: String): List<ZipEntry> {
    val entries = zipEntriesOfFolders(branch.folders, "$name/", UniqueFileNames(untitled, "zip"), untitled) +
        zipEntriesOfFolder(name, branch.notes, untitled)
    return entries.ifEmpty { listOf(ZipEntry("$name/", ByteArray(0), branch.container.updatedInstant)) }
}

private fun zipEntriesOfFolders(folders: List<FolderBranch>, prefix: String, names: UniqueFileNames, untitled: String): List<ZipEntry> {
    return folders.sortedBy { it.folder.id }.flatMap { (folder, notes) ->
        val folderName = prefix + names.next(folder.name)
        zipEntriesOfFolder(folderName, notes, untitled)
            .ifEmpty { listOf(ZipEntry("$folderName/", ByteArray(0), folder.updatedInstant)) }
    }
}

// « Noteelus-2026-11-05 », the day of the export where the user is. Instant writes itself in UTC,
// so it is moved by the local offset first, as for the dates of the zip
fun exportFileBaseName(at: Instant = Clock.System.now()): String {
    return EXPORT_FILE_PREFIX + (at + localOffsetAt(at)).toString().substring(0, 10)
}

typealias AttachmentBytesReader = suspend (storedName: String, noteId: Long?) -> ByteArray?

private data class PendingNoteZipEntry(
    val dir: String,
    val path: String,
    val note: NoteEntity,
    val attachments: Set<String>,
)

private sealed interface CollectionZipItem {
    data class PendingNote(val pending: PendingNoteZipEntry) : CollectionZipItem
    data class Fixed(val entry: ZipEntry) : CollectionZipItem
}

/**
 * Rewrites attachment destinations in [content] using [rewrites], preserving exact line endings,
 * `{attributes}`, and both plain embed lines and ```map / ```map-2d / ```map-3d widget blocks.
 */
internal fun rewriteNoteEmbedDestinations(content: String, rewrites: Map<String, String>): String {
    if (rewrites.isEmpty() || ("![" !in content && "```board" !in content.lowercase())) return content
    val out = StringBuilder(content.length + rewrites.size * 16)
    var inMapFence = false
    var inBoardFence = false
    var fenceTicks = 0
    var pos = 0
    while (pos <= content.length) {
        var lineEnd = pos
        while (lineEnd < content.length && content[lineEnd] != '\n' && content[lineEnd] != '\r') {
            lineEnd++
        }
        val sepEnd = when {
            lineEnd >= content.length -> lineEnd
            content[lineEnd] == '\r' && lineEnd + 1 < content.length && content[lineEnd + 1] == '\n' -> lineEnd + 2
            else -> lineEnd + 1
        }
        val line = content.substring(pos, lineEnd)
        val trimmed = line.trimStart { it.isNoteeSpace() }
        val rewrittenLine = when {
            !inMapFence && !inBoardFence -> {
                if (trimmed.startsWith("```")) {
                    var ticks = 0
                    while (ticks < trimmed.length && trimmed[ticks] == '`') ticks++
                    val rest = trimmed.substring(ticks).trimStart { it.isNoteeSpace() }
                    val lang = rest.takeWhile { !it.isNoteeSpace() }
                    when {
                        noteeMapKindOf(lang) != null -> {
                            inMapFence = true
                            fenceTicks = ticks
                            line
                        }
                        noteeBoardKindOf(lang) != null -> {
                            inBoardFence = true
                            fenceTicks = ticks
                            rewriteBoardFenceLineStoredNames(line, rewrites)
                        }
                        else -> line
                    }
                } else {
                    rewritePlainEmbedLine(line, rewrites)
                }
            }
            inBoardFence -> {
                if (trimmed.startsWith("```")) {
                    var ticks = 0
                    while (ticks < trimmed.length && trimmed[ticks] == '`') ticks++
                    if (ticks >= fenceTicks && trimmed.substring(ticks).trimNoteeSpaces().isEmpty()) {
                        inBoardFence = false
                        line
                    } else {
                        rewriteBoardFenceLineStoredNames(line, rewrites)
                    }
                } else {
                    rewriteBoardFenceLineStoredNames(line, rewrites)
                }
            }
            else -> {
                if (trimmed.startsWith("```")) {
                    var ticks = 0
                    while (ticks < trimmed.length && trimmed[ticks] == '`') ticks++
                    if (ticks >= fenceTicks && trimmed.substring(ticks).trimNoteeSpaces().isEmpty()) {
                        inMapFence = false
                        line
                    } else {
                        rewriteMapEmbedLine(line, rewrites)
                    }
                } else {
                    rewriteMapEmbedLine(line, rewrites)
                }
            }
        }
        out.append(rewrittenLine)
        if (sepEnd > lineEnd) out.append(content, lineEnd, sepEnd)
        if (lineEnd == content.length) break
        pos = sepEnd
    }
    return out.toString()
}

private fun rewritePlainEmbedLine(line: String, rewrites: Map<String, String>): String {
    if ("![" !in line) return line
    val spans = noteeEmbedSpansOf(line) ?: return line
    val edits = mutableListOf<Triple<Int, Int, String>>()
    for (span in spans) {
        val replacement = rewrites[span.embed.dest] ?: continue
        if (!line.startsWith("](${span.embed.dest})", span.altEnd)) continue
        val destStart = span.altEnd + 2
        edits += Triple(destStart, destStart + span.embed.dest.length, replacement)
    }
    return applyLineEdits(line, edits)
}

private fun rewriteMapEmbedLine(line: String, rewrites: Map<String, String>): String {
    if ("![" !in line) return line
    var leadStart = 0
    while (leadStart < line.length && line[leadStart].isNoteeSpace()) leadStart++
    var contentStart = leadStart
    if (line.startsWith("- ", contentStart) || line.startsWith("* ", contentStart) || line.startsWith("• ", contentStart)) {
        contentStart += 2
    }
    val edits = mutableListOf<Triple<Int, Int, String>>()
    var segStart = contentStart
    var i = contentStart
    while (i <= line.length) {
        val atEnd = i == line.length
        if (!atEnd && line[i] == '\\' && i + 1 < line.length && line[i + 1] == '|') {
            i += 2
            continue
        }
        if (atEnd || line[i] == '|') {
            var trimStart = segStart
            while (trimStart < i && line[trimStart].isNoteeSpace()) trimStart++
            var trimEnd = i
            while (trimEnd > trimStart && line[trimEnd - 1].isNoteeSpace()) trimEnd--
            if (trimEnd > trimStart) {
                val seg = line.substring(trimStart, trimEnd)
                if ("![" in seg) {
                    val spans = noteeEmbedSpansOf(seg)
                    if (spans != null) {
                        for (span in spans) {
                            val replacement = rewrites[span.embed.dest] ?: continue
                            if (!seg.startsWith("](${span.embed.dest})", span.altEnd)) continue
                            val destStart = trimStart + span.altEnd + 2
                            edits += Triple(destStart, destStart + span.embed.dest.length, replacement)
                        }
                    }
                }
            }
            segStart = i + 1
        }
        i++
    }
    return applyLineEdits(line, edits)
}

private fun applyLineEdits(line: String, edits: List<Triple<Int, Int, String>>): String {
    if (edits.isEmpty()) return line
    val sb = StringBuilder(line.length + edits.size * 12)
    var cursor = 0
    for ((start, end, replacement) in edits) {
        if (start < cursor) continue
        sb.append(line, cursor, start)
        sb.append(replacement)
        cursor = end
    }
    sb.append(line, cursor, line.length)
    return sb.toString()
}

private fun relativeMediaPrefix(noteDir: String, mediaDir: String): String {
    val noteParts = if (noteDir.isEmpty()) emptyList() else noteDir.split('/')
    val mediaParts = if (mediaDir.isEmpty()) emptyList() else mediaDir.split('/')
    var common = 0
    while (common < noteParts.size && common < mediaParts.size && noteParts[common] == mediaParts[common]) {
        common++
    }
    val up = noteParts.size - common
    val down = mediaParts.drop(common)
    val parts = List(up) { ".." } + down
    return if (parts.isEmpty()) "" else parts.joinToString("/") + "/"
}

private fun pickMediaDirName(existingTopChildren: Set<String>): String {
    val lower = existingTopChildren.mapTo(HashSet()) { it.lowercase() }
    if ("media" !in lower) return "media"
    if ("_media" !in lower) return "_media"
    var n = 2
    while ("_media-$n" in lower) n++
    return "_media-$n"
}

private suspend fun resolvePendingAttachments(
    pending: List<PendingNoteZipEntry>,
    readAttachment: AttachmentBytesReader,
): Map<String, Pair<ByteArray, Instant>> {
    val refsByName = linkedMapOf<String, MutableList<Pair<Long, Instant>>>()
    for (entry in pending) {
        for (name in entry.attachments) {
            refsByName.getOrPut(name) { mutableListOf() }.add(entry.note.id to entry.note.updatedInstant)
        }
    }
    if (refsByName.isEmpty()) return emptyMap()
    val resolved = linkedMapOf<String, Pair<ByteArray, Instant>>()
    for ((name, refs) in refsByName) {
        for ((noteId, modifiedAt) in refs) {
            val bytes = readAttachment(name, noteId)
            if (bytes != null) {
                resolved[name] = bytes to modifiedAt
                break
            }
        }
    }
    return resolved
}

private fun buildCollectionZipEntries(
    items: List<CollectionZipItem>,
    mediaDir: String,
    resolvedMedia: Map<String, Pair<ByteArray, Instant>>,
): List<ZipEntry> {
    val noteAndDirEntries = items.map { item ->
        when (item) {
            is CollectionZipItem.Fixed -> item.entry
            is CollectionZipItem.PendingNote -> {
                val p = item.pending
                val rewrites = if (resolvedMedia.isEmpty() || p.attachments.isEmpty()) {
                    emptyMap()
                } else {
                    val prefix = relativeMediaPrefix(p.dir, mediaDir)
                    p.attachments.mapNotNull { name ->
                        if (name in resolvedMedia) name to "$prefix$name" else null
                    }.toMap()
                }
                val content = rewriteNoteEmbedDestinations(p.note.content, rewrites)
                ZipEntry(
                    path = p.path,
                    bytes = content.encodeToByteArray(),
                    modifiedAt = p.note.updatedInstant,
                )
            }
        }
    }
    if (resolvedMedia.isEmpty()) return noteAndDirEntries
    val mediaEntries = resolvedMedia.entries.map { (name, pair) ->
        ZipEntry(path = "$mediaDir/$name", bytes = pair.first, modifiedAt = pair.second)
    }
    return noteAndDirEntries + mediaEntries
}

private fun collectFolderItems(
    folderName: String,
    notes: List<NoteEntity>,
    untitled: String,
): List<CollectionZipItem> {
    val fileNames = UniqueFileNames(untitled, "md")
    return notes.sortedBy { it.id }.map { note ->
        CollectionZipItem.PendingNote(
            PendingNoteZipEntry(
                dir = folderName,
                path = "$folderName/${fileNames.next(note.title)}.md",
                note = note,
                attachments = attachmentNamesOf(note.content),
            )
        )
    }
}

private fun collectFoldersItems(
    folders: List<FolderBranch>,
    prefix: String,
    names: UniqueFileNames,
    untitled: String,
    takenTopNames: MutableSet<String>? = null,
): List<CollectionZipItem> {
    return folders.sortedBy { it.folder.id }.flatMap { (folder, notes) ->
        val leafName = names.next(folder.name)
        takenTopNames?.add(leafName)
        val folderName = prefix + leafName
        collectFolderItems(folderName, notes, untitled)
            .ifEmpty { listOf(CollectionZipItem.Fixed(ZipEntry("$folderName/", ByteArray(0), folder.updatedInstant))) }
    }
}

private fun collectContainerItems(
    name: String,
    branch: ContainerBranch,
    untitled: String,
    takenSubNames: MutableSet<String>? = null,
): List<CollectionZipItem> {
    val items = collectFoldersItems(
        folders = branch.folders,
        prefix = "$name/",
        names = UniqueFileNames(untitled, "zip"),
        untitled = untitled,
        takenTopNames = takenSubNames,
    ) + collectFolderItems(name, branch.notes, untitled)
    return items.ifEmpty { listOf(CollectionZipItem.Fixed(ZipEntry("$name/", ByteArray(0), branch.container.updatedInstant))) }
}

/**
 * Builds zip entries for a single note and its attachments under `<folderName>/media/<storedName>`.
 * Returns `null` if no referenced attachments could be resolved (so the caller can save a plain `.md`).
 */
suspend fun zipEntriesOfNoteWithMedia(
    folderName: String,
    mdFileName: String,
    noteId: Long?,
    content: String,
    modifiedAt: Instant,
    readAttachment: AttachmentBytesReader,
): List<ZipEntry>? {
    val names = attachmentNamesOf(content)
    if (names.isEmpty()) return null
    val resolved = linkedMapOf<String, ByteArray>()
    for (name in names) {
        readAttachment(name, noteId)?.let { resolved[name] = it }
    }
    if (resolved.isEmpty()) return null
    val rewrites = resolved.keys.associateWith { "media/$it" }
    val rewritten = rewriteNoteEmbedDestinations(content, rewrites)
    val noteEntry = ZipEntry(
        path = "$folderName/$mdFileName.md",
        bytes = rewritten.encodeToByteArray(),
        modifiedAt = modifiedAt,
    )
    val mediaEntries = resolved.entries.map { (name, bytes) ->
        ZipEntry(path = "$folderName/media/$name", bytes = bytes, modifiedAt = modifiedAt)
    }
    return listOf(noteEntry) + mediaEntries
}

suspend fun zipEntriesOfFolderWithMedia(
    folderName: String,
    notes: List<NoteEntity>,
    untitled: String,
    readAttachment: AttachmentBytesReader,
): List<ZipEntry> {
    val items = collectFolderItems(folderName, notes, untitled)
    val pending = items.filterIsInstance<CollectionZipItem.PendingNote>().map { it.pending }
    val resolved = resolvePendingAttachments(pending, readAttachment)
    return buildCollectionZipEntries(items, mediaDir = "$folderName/media", resolvedMedia = resolved)
}

suspend fun zipEntriesOfContainerWithMedia(
    name: String,
    branch: ContainerBranch,
    untitled: String,
    readAttachment: AttachmentBytesReader,
): List<ZipEntry> {
    val takenSubNames = mutableSetOf<String>()
    val items = collectContainerItems(name, branch, untitled, takenSubNames = takenSubNames)
    val pending = items.filterIsInstance<CollectionZipItem.PendingNote>().map { it.pending }
    val resolved = resolvePendingAttachments(pending, readAttachment)
    val mediaLeaf = pickMediaDirName(takenSubNames)
    return buildCollectionZipEntries(items, mediaDir = "$name/$mediaLeaf", resolvedMedia = resolved)
}

suspend fun zipEntriesOfTreeWithMedia(
    tree: NotesTree,
    untitled: String,
    readAttachment: AttachmentBytesReader,
): List<ZipEntry> {
    val names = UniqueFileNames(untitled, "zip")
    val takenTopNames = mutableSetOf<String>()
    val containerItems = tree.containers.sortedBy { it.container.id }.flatMap { branch ->
        val cName = names.next(branch.container.name)
        takenTopNames.add(cName)
        collectContainerItems(cName, branch, untitled)
    }
    val folderItems = collectFoldersItems(
        folders = tree.folders,
        prefix = "",
        names = names,
        untitled = untitled,
        takenTopNames = takenTopNames,
    )
    val items = containerItems + folderItems
    val pending = items.filterIsInstance<CollectionZipItem.PendingNote>().map { it.pending }
    val resolved = resolvePendingAttachments(pending, readAttachment)
    val mediaLeaf = pickMediaDirName(takenTopNames)
    return buildCollectionZipEntries(items, mediaDir = mediaLeaf, resolvedMedia = resolved)
}
