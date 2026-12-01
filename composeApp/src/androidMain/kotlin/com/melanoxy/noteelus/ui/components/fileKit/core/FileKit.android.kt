package com.melanoxy.noteelus.ui.components.fileKit.core

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.VideoOnly
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.io.IOException
import java.lang.ref.WeakReference
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

actual object FileKit {
    private var registry: ActivityResultRegistry? = null
    private var context: WeakReference<Context?> = WeakReference(null)

    fun init(activity: ComponentActivity) {
        context = WeakReference(activity.applicationContext)
        registry = activity.activityResultRegistry
    }

    fun init(context: Context, registry: ActivityResultRegistry) {
        this.context = WeakReference(context)
        this.registry = registry
    }

    // The activity InitFileKit was given, which Partager opens the share sheet from
    internal val currentContext: Context?
        get() = context.get()

    actual suspend fun <Out> pickFile(
        type: PickerType,
        mode: PickerMode<Out>,
        title: String?,
        initialDirectory: String?,
        platformSettings: FileKitPlatformSettings?,
    ): Out? = withContext(Dispatchers.IO) {
        // Throw exception if registry is not initialized
        val registry = registry ?: throw FileKitNotInitializedException()

        // It doesn't really matter what the key is, just that it is unique
        val key = UUID.randomUUID().toString()

        // Get context
        val context = FileKit.context.get()
            ?: throw FileKitNotInitializedException()

        val result: PlatformFiles? = suspendCoroutine { continuation ->
            when (type) {
                PickerType.Image,
                PickerType.Video,
                PickerType.ImageAndVideo -> {
                    val request = when (type) {
                        PickerType.Image -> PickVisualMediaRequest(ImageOnly)
                        PickerType.Video -> PickVisualMediaRequest(VideoOnly)
                        PickerType.ImageAndVideo -> PickVisualMediaRequest(ImageAndVideo)
                        else -> throw IllegalArgumentException("Unsupported type: $type")
                    }

                    val launcher = when {
                        mode is PickerMode.Single || mode is PickerMode.Multiple && mode.maxItems == 1 -> {
                            val contract = PickVisualMedia()
                            registry.register(key, contract) { uri ->
                                val result = uri?.let { listOf(PlatformFile(it, context)) }
                                continuation.resume(result)
                            }
                        }

                        mode is PickerMode.Multiple -> {
                            val contract = when {
                                mode.maxItems != null -> PickMultipleVisualMedia(mode.maxItems)
                                else -> PickMultipleVisualMedia()
                            }
                            registry.register(key, contract) { uri ->
                                val result = uri.map { PlatformFile(it, context) }
                                continuation.resume(result)
                            }
                        }

                        else -> throw IllegalArgumentException("Unsupported mode: $mode")
                    }
                    launcher.launch(request)
                }

                // PickVisualMedia strips GPS EXIF by design on Android; OpenDocument with image/* preserves original EXIF bytes
                PickerType.ImageWithMetadata -> {
                    when {
                        mode is PickerMode.Single || mode is PickerMode.Multiple && mode.maxItems == 1 -> {
                            val contract = ActivityResultContracts.OpenDocument()
                            val launcher = registry.register(key, contract) { uri ->
                                val result = uri?.let { listOf(PlatformFile(it, context)) }
                                continuation.resume(result)
                            }
                            launcher.launch(arrayOf("image/*"))
                        }

                        mode is PickerMode.Multiple -> {
                            val contract = ActivityResultContracts.OpenMultipleDocuments()
                            val launcher = registry.register(key, contract) { uris ->
                                val result = uris.map { PlatformFile(it, context) }
                                continuation.resume(result)
                            }
                            launcher.launch(arrayOf("image/*"))
                        }

                        else -> throw IllegalArgumentException("Unsupported mode: $mode")
                    }
                }

                // Every type, whatever the extensions: a document provider may give a .md file any
                // MIME type, and an older Android may not know md at all. The caller keeps the
                // extensions it wants
                is PickerType.File -> {
                    when (mode) {
                        is PickerMode.Single -> {
                            val contract = ActivityResultContracts.OpenDocument()
                            val launcher = registry.register(key, contract) { uri ->
                                val result = uri?.let { listOf(PlatformFile(it, context)) }
                                continuation.resume(result)
                            }
                            launcher.launch(arrayOf("*/*"))
                        }

                        is PickerMode.Multiple -> {
                            // TODO there might be a way to limit the amount of documents, but
                            //  I haven't found it yet.
                            val contract = ActivityResultContracts.OpenMultipleDocuments()
                            val launcher = registry.register(key, contract) { uris ->
                                val result = uris.map { PlatformFile(it, context) }
                                continuation.resume(result)
                            }
                            launcher.launch(arrayOf("*/*"))
                        }
                    }
                }
            }
        }

        mode.parseResult(result)
    }

    actual suspend fun pickDirectory(
        title: String?,
        initialDirectory: String?,
        platformSettings: FileKitPlatformSettings?,
    ): PlatformDirectory? = withContext(Dispatchers.IO) {
        // Throw exception if registry is not initialized
        val registry = registry ?: throw FileKitNotInitializedException()

        // It doesn't really matter what the key is, just that it is unique
        val key = UUID.randomUUID().toString()

        suspendCoroutine { continuation ->
            val contract = ActivityResultContracts.OpenDocumentTree()
            val launcher = registry.register(key, contract) { uri ->
                val platformDirectory = uri?.let { PlatformDirectory(it) }
                continuation.resume(platformDirectory)
            }
            val initialUri = initialDirectory?.let { Uri.parse(it) }
            launcher.launch(initialUri)
        }
    }

    actual fun isDirectoryPickerSupported(): Boolean = true

    actual suspend fun saveFile(
        bytes: ByteArray?,
        baseName: String,
        extension: String,
        initialDirectory: String?,
        platformSettings: FileKitPlatformSettings?,
    ): PlatformFile? = withContext(Dispatchers.IO) {
        // Throw exception if registry is not initialized
        val registry = registry ?: throw FileKitNotInitializedException()

        // It doesn't really matter what the key is, just that it is unique
        val key = UUID.randomUUID().toString()

        // Get context
        val context = FileKit.context.get()
            ?: throw FileKitNotInitializedException()

        // Get MIME type
        val mimeType = getMimeType(extension)

        // The file chosen, null for a screen closed without saving. The callback runs on the main
        // thread, outside this coroutine: it only hands the file over
        val uri: Uri = suspendCoroutine<Uri?> { continuation ->
            val contract = ActivityResultContracts.CreateDocument(mimeType)
            val launcher = registry.register(key, contract) { uri -> continuation.resume(uri) }
            launcher.launch("$baseName.$extension")
        } ?: return@withContext null

        // Written here, on Dispatchers.IO: a big zip does not hold the screen, and a failure, a
        // full disk or a provider that refuses the write, reaches the caller instead of crashing
        // the app. A provider that gives no stream fails too, rather than saving nothing
        if (bytes != null) {
            val output = context.contentResolver.openOutputStream(uri)
                ?: throw IOException("No stream to write $uri")
            output.use {
                if (output is FileOutputStream) {
                    // If we are overriding a file we want to make sure that we remove
                    // any extra bytes. Eg. if file was originally 250kb and new file
                    // would only be 200kb we need to truncate the size, if not the file
                    // will contain 50kb of garbage which uses space unnecessarily and
                    // can cause other issues.
                    output.channel.truncate(bytes.size.toLong())
                }
                output.write(bytes)
            }
        }

        PlatformFile(uri, context)
    }

    actual suspend fun isSaveFileWithoutBytesSupported(): Boolean = true

    private fun getMimeType(fileExtension: String): String {
        val mimeTypeMap = MimeTypeMap.getSingleton()
        // An older Android may not know md, the extension of a downloaded note
        return mimeTypeMap.getMimeTypeFromExtension(fileExtension)
            ?: if (fileExtension == "md") "text/markdown" else "*/*"
    }
}