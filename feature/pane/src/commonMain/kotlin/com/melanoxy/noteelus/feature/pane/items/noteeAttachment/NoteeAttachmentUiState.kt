package com.melanoxy.noteelus.feature.pane.items.noteeAttachment

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.core.platform.AudioWaveform
import com.melanoxy.noteelus.core.platform.ComicBookInfo
import com.melanoxy.noteelus.core.platform.ComicBookSession
import com.melanoxy.noteelus.core.platform.ComicPageImage
import com.melanoxy.noteelus.core.platform.PdfDocumentInfo
import com.melanoxy.noteelus.core.platform.PdfPageImage
import com.melanoxy.noteelus.core.platform.Video
import com.melanoxy.noteelus.core.platform.VideoPoster
import com.melanoxy.noteelus.core.notee.NoteePictureLook
import com.melanoxy.noteelus.core.common.FileType
import com.melanoxy.noteelus.feature.comic.ComicCardProgress
import com.melanoxy.noteelus.feature.comic.ComicReaderPreferences
import com.melanoxy.noteelus.feature.comic.ComicReadingDirection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// What an embed, ![légende](nom.ext), or a run of picture embeds shows as
enum class NoteeAttachmentKind {
    Gallery, // pictures that follow each other, side by side
    Audio, // a sound, in a player
    Video, // a video, in a player
    Pdf, // a PDF document, in a preview card and built-in viewer
    Comic, // a comic book archive (.cbz, .cbr, .cb7, .cbt) with cover card and YACReader-style reader
    File, // any other file, in a chip that opens it
    Missing, // a file that is not on this device
    OnlineOnly, // stored on Google Drive only; click Play/Open for temporary load or Download locally
    Importing, // dropped/picked file currently being copied/sealed into the note
}

// An attachment: one file, or the pictures of a gallery
data class NoteeAttachmentUiState(
    val kind: NoteeAttachmentKind,
    val files: List<NoteeAttachedFile>,
    // The one sound of the pane that plays or is paused: a player shows its time only when it is its
    // own file. Kept out of the items, so that the note is not read again at every tick
    val playback: StateFlow<NoteePlayback?> = noPlayback,
    val audio: StateFlow<NoteeAudioState> = defaultAudio,
    // False for a sound or a video the app cannot decode: its play button opens it in the system's player
    val playsItself: Boolean = true,
    val onOpen: (NoteeAttachedFile) -> Unit = {},
    val onPlayOrPause: (NoteeAttachedFile) -> Unit = {},
    val onSeek: (NoteeAttachedFile, Long) -> Unit = { _, _ -> },
    val onVolumeChange: (Float) -> Unit = {},
    val onToggleMute: () -> Unit = {},
    val onToggleLoop: () -> Unit = {},
    // Downsampled peak/RMS waveform + duration for an audio file, null when unavailable
    val waveformOf: suspend (NoteeAttachedFile) -> AudioWaveform? = { null },
    // A video's first picture, at most so many pixels wide, null when the device gives none
    val posterOf: suspend (NoteeAttachedFile, Int) -> VideoPoster? = { _, _ -> null },
    // Cache-busting version bumped whenever a video's persisted poster changes
    val posterVersion: StateFlow<Int> = noPosterVersion,
    // Bumped specifically when external Drive/LAN sync replaces local poster files on disk
    val externalPosterVersion: StateFlow<Int> = noPosterVersion,
    // Checks whether the cached disk poster already matches the embed's target posterMillis
    val isPosterUpToDate: (suspend (NoteeAttachedFile) -> Boolean)? = null,
    // Fast RAM cache lookup for a poster already decoded/committed in this session
    val cachedPosterOf: (NoteeAttachedFile, Int) -> VideoPoster? = { _, _ -> null },
    // Decodes a video frame at atMillis for scrubbing in the preview frame picker
    val posterAt: suspend (NoteeAttachedFile, Int, Long) -> VideoPoster? = { _, _, _ -> null },
    // Extracts evenly spaced thumbnails for the preview frame picker filmstrip
    val thumbnailsOf: suspend (NoteeAttachedFile, List<Long>, Int) -> List<ImageBitmap?> = { _, _, _ -> emptyList() },
    // Persists a chosen preview frame (or resets to frame 0 when null) to cache & Drive
    val onCommitPoster: ((NoteeAttachedFile, Long, VideoPoster?) -> Unit)? = null,
    // Stops active playback (used before entering preview frame picker)
    val onStopPlayback: () -> Unit = {},
    // Pauses this media only if it is currently playing (never starts or restarts it)
    val onPauseIfPlaying: ((NoteeAttachedFile) -> Unit)? = null,
    // Stops what plays and shows the video full window, in the system's player
    val onFullWindow: (NoteeAttachedFile) -> Unit = {},
    // What its menu's Modifier la légende and Supprimer do to one of its files, null when read-only
    val onEditCaption: ((NoteeAttachedFile) -> Unit)? = null,
    // Inline rename of the attachment's displayed name (its embed alt text). Null when read-only
    val onRenameCaption: ((NoteeAttachedFile, String) -> Unit)? = null,
    val onDelete: ((NoteeAttachedFile) -> Unit)? = null,
    // Reads the text of a picture and shows it before anything is written. Null for what is not a
    // picture, and where the app has nothing to read with, as on the web
    val onExtractText: ((NoteeAttachedFile) -> Unit)? = null,
    // What the controls of a picture or a video write into its {…}: key=value, or the key taken out
    // when value is null; and the whole {…} taken out. True when written. Null when read-only
    val onPictureKey: ((NoteeAttachedFile, key: String, value: String?) -> Boolean)? = null,
    val onPictureReset: ((NoteeAttachedFile) -> Boolean)? = null,
    // A gallery's pictures in a new order: the one at from goes to the rank to. Null when read-only
    val onPictureOrder: ((from: Int, to: Int) -> Boolean)? = null,
    // Where its pictures are in the note, for one of them that joins another gallery. Null when read-only
    val gallery: NoteeGalleryPlace? = null,
    // « Ajouter une image à côté »: what writes picture embeds beside that file, the picture and
    // the new ones then one gallery
    val onAddBeside: ((NoteeAttachedFile) -> ((embeds: List<String>) -> Boolean))? = null,
    // « Sortir de la galerie »: the picture at index alone under the gallery, or above it
    val onTakeOut: ((index: Int, above: Boolean) -> Boolean)? = null,
    // A picture alone dropped on the gallery: it joins it at the rank at
    val onJoin: ((picture: NoteeGalleryPlace, at: Int) -> Boolean)? = null,
    // For a file missing here: where its download from Drive stands, by stored name, kept out of
    // the items as playback is; and what asks Drive for it first, now, as when its note opens
    val transfers: StateFlow<Map<String, AttachmentTransfer>> = noTransfers,
    val onFetch: ((NoteeAttachedFile) -> Unit)? = null,
    // Réessayer of a file that failed to come
    val onRetry: ((NoteeAttachedFile) -> Unit)? = null,
    // Cancels an in-progress local file import (NoteeAttachmentKind.Importing)
    val onCancelImport: ((NoteeAttachedFile) -> Unit)? = null,
    // Temporary on-demand transfers for ONLINE_ONLY notes (into temp-media/)
    val tempTransfers: StateFlow<Map<String, AttachmentTransfer>> = noTransfers,
    val onFetchTemp: ((NoteeAttachedFile) -> Unit)? = null,
    // Individual permanent local download & pin from an ONLINE_ONLY card
    val onDownloadLocal: ((NoteeAttachedFile) -> Unit)? = null,
    // Saves a copy of the attachment to the user's device through the system save dialog; null in exports / when unavailable
    val onSaveCopy: ((NoteeAttachedFile) -> Unit)? = null,
    // Opens the platform's native Share / Open-in sheet with this attachment (e.g. AirDrop, WireGuard, Files); null when unavailable
    val onShareSystem: ((NoteeAttachedFile) -> Unit)? = null,
    // Opens the native email client with this attachment attached; null in exports / keychain notes / when unavailable
    val onEmailAttachment: ((NoteeAttachedFile) -> Unit)? = null,
    // Starts/toggles progressive HTTP Range streaming for an ONLINE_ONLY video card
    val onPlayStream: ((NoteeAttachedFile) -> Unit)? = null,
    // Fetches/looks up cached thumbnail poster path for an ONLINE_ONLY video card
    val onlinePosterPathOf: (suspend (NoteeAttachedFile) -> String?)? = null,
    // True when "Choisir l'aperçu" is supported for this video (local playable or Drive-streamable)
    val canChoosePoster: Boolean = false,
    // Releases any reusable Drive HTTP Range stream opened by the preview frame picker
    val onClosePosterSession: () -> Unit = {},
    // Opens the post-import video editor for an attached video file; null when read-only or unavailable
    val onEditVideo: ((NoteeAttachedFile) -> Unit)? = null,
    // Opens the post-import image editor (crop, rotate, Magic Eraser) for an attached picture
    val onEditImage: ((NoteeAttachedFile) -> Unit)? = null,
    // PDF document metadata, rendered page previews, and whether the device supports built-in PDF rendering
    val pdfInfoOf: suspend (NoteeAttachedFile) -> PdfDocumentInfo? = { null },
    val pdfPageOf: suspend (NoteeAttachedFile, Int, Int) -> PdfPageImage? = { _, _, _ -> null },
    val viewsPdfItself: Boolean = false,
    // Comic book metadata, cover previews, reading progress, and built-in comic reader callbacks
    val comicInfoOf: suspend (NoteeAttachedFile) -> ComicBookInfo? = { null },
    val comicCoverOf: suspend (NoteeAttachedFile, Int) -> ComicPageImage? = { _, _ -> null },
    val comicProgressOf: (NoteeAttachedFile) -> ComicCardProgress? = { null },
    val viewsComicItself: Boolean = false,
    val onOpenComicReader: ((NoteeAttachedFile, fullScreen: Boolean) -> Unit)? = null,
    val onTogglePdfInComicLibrary: ((NoteeAttachedFile) -> Unit)? = null,
    val openComicSession: (suspend (NoteeAttachedFile, onDownloadProgress: (Float?) -> Unit) -> ComicBookSession?)? = null,
    val onComicProgressChanged: ((
        NoteeAttachedFile,
        currentPage: Int,
        pageCount: Int,
        isRead: Boolean,
        bookmarks: List<Int>,
        directionOverride: ComicReadingDirection?,
        offsetOverride: Int?,
    ) -> Unit)? = null,
    val onInsertComicImageIntoNote: ((NoteeAttachedFile, ImageBitmap, normalizedCrop: Rect?) -> Unit)? = null,
    val onSaveComicPageImage: ((ImageBitmap, suggestedName: String) -> Unit)? = null,
    val comicReaderPreferences: ComicReaderPreferences? = null,
    // True when the open note belongs to a LAN Space (Drive-free network transfers)
    val isLanSpace: Boolean = false,
    // Discovered LAN peers for one-shot direct file sending from attachment context menus
    val lanPeers: List<LanPeer> = emptyList(),
    val onSendToLanPeer: ((NoteeAttachedFile, LanPeer) -> Unit)? = null,
    // Partager par lien / QR code, on the local network
    val onShareByLink: ((NoteeAttachedFile) -> Unit)? = null,
)

val NoteeAttachmentUiState.isOnlineVideo: Boolean
    get() = kind == NoteeAttachmentKind.OnlineOnly &&
        files.size == 1 &&
        FileType.fromExtension(files[0].name.substringAfterLast('.', "")) == FileType.VIDEO

internal val NoteeAttachmentUiState.hasOnlineVideo: Boolean
    get() = kind == NoteeAttachmentKind.OnlineOnly &&
        files.any { FileType.fromExtension(it.name.substringAfterLast('.', "")) == FileType.VIDEO }

val NoteeAttachmentUiState.isVideoCard: Boolean
    get() = kind == NoteeAttachmentKind.Video || isOnlineVideo

private val noTransfers: StateFlow<Map<String, AttachmentTransfer>> = MutableStateFlow(emptyMap())

// Where the pictures of a gallery are in the note it was read from, found again in the note as it
// is now: each embed's span, in the gallery's order, or null when it no longer holds them there.
// Equal when its function is, as a gallery built again that the pane keeps
data class NoteeGalleryPlace(val bufferId: Long, val spansIn: (note: String) -> List<IntRange>?)

private val noPlayback: StateFlow<NoteePlayback?> = MutableStateFlow(null)

private val defaultAudio: StateFlow<NoteeAudioState> = MutableStateFlow(NoteeAudioState())

private val noPosterVersion: StateFlow<Int> = MutableStateFlow(0)

data class NoteeAudioState(
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val isLooping: Boolean = false,
) {
    val effectiveVolume: Float get() = if (isMuted) 0f else volume
}

// One file of a note
data class NoteeAttachedFile(
    val alt: String,
    val name: String, // the storage name, as the note holds it
    val path: String, // where the file is on this device
    // Whether the {…} after the embed holds what this file ignores: all of it for a sound or a
    // file, a key that does not read for a picture. It stays in the note
    val hasIgnoredAttributes: Boolean,
    // The size, alignment, crop and rotation of a picture, the size and alignment of a video. In a
    // gallery, the first picture's size and alignment are the whole gallery's
    val look: NoteePictureLook = NoteePictureLook(),
    // Where its embed is in the paragraph that holds it, for the menu's writes
    val place: NoteeEmbedPlace? = null,
    // True when loaded from temp-media/ for an ONLINE_ONLY note
    val isTemporary: Boolean = false,
    // True when missing image of an ONLINE_ONLY note should auto-fetch into temp-media/
    val isTempFetch: Boolean = false,
    // Known byte size (from Google Drive metadata) for online-only cards
    val sizeBytes: Long? = null,
    // Locally cached poster path (plain video-posters/ or encrypted .poster.jpg) when available
    val posterPath: String? = null,
    // Owning encrypted container UUID when rendered from an encrypted note (avoids note-switch races)
    val sealedContainerUuid: String? = null,
) {
    // Unique key identifying playback state for both local files (`path`) and online-only streams (`stream:<name>`)
    val playbackKey: String get() = path.ifEmpty { "stream:$name" }
}

// An embed of a paragraph: the line that holds it, from lineStart until lineEnd in the paragraph's
// text, and its rank among the embeds of that line
data class NoteeEmbedPlace(val lineStart: Int, val lineEnd: Int, val index: Int)

// The sound loaded in the pane, playing or paused
data class NoteePlayback(
    val path: String,
    val isPlaying: Boolean,
    val positionMillis: Long,
    val durationMillis: Long,
    // The pictures of the video loaded, null for a sound
    val video: Video? = null,
    // Read from the disk still, off the main thread: a long sound takes a moment
    val isLoading: Boolean = false,
    // Stored attachment filename so playback stays matched even if sync transitions stream <-> local disk
    val storedName: String = "",
) {
    // Played to its end: it shows its length, and the next tap plays it again from the start
    val hasEnded: Boolean get() = !isPlaying && durationMillis > 0 && positionMillis >= durationMillis - ENDED_MARGIN_MILLIS

    fun matches(file: NoteeAttachedFile): Boolean =
        path == file.playbackKey || (storedName.isNotEmpty() && storedName == file.name)
}

private const val ENDED_MARGIN_MILLIS = 50L
