package com.melanoxy.noteelus.ui.components.fileKit.core

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.VideoOnly
import androidx.annotation.RequiresApi
import com.melanoxy.noteelus.notee.readMapPhotoExif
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

        if (type == PickerType.ImageWithMetadata) {
            val pickedUris: List<Uri>? = when {
                mode is PickerMode.Single || mode is PickerMode.Multiple && mode.maxItems == 1 -> {
                    launchForResult(
                        registry = registry,
                        contract = ActivityResultContracts.OpenDocument(),
                        input = arrayOf("image/*"),
                    )?.let { listOf(it) }
                }

                mode is PickerMode.Multiple -> {
                    launchForResult(
                        registry = registry,
                        contract = ActivityResultContracts.OpenMultipleDocuments(),
                        input = arrayOf("image/*"),
                    )
                }

                else -> throw IllegalArgumentException("Unsupported mode: $mode")
            }
            var askedPermission = false
            val resolved = pickedUris?.map { uri ->
                resolveImageWithOriginalMetadata(
                    context = context,
                    registry = registry,
                    uri = uri,
                    canRequestPermission = {
                        if (askedPermission) false
                        else {
                            askedPermission = true
                            true
                        }
                    },
                )
            }
            return@withContext mode.parseResult(resolved)
        }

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

                PickerType.ImageWithMetadata -> {
                    // Handled above before suspendCoroutine
                    continuation.resume(null)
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

    private suspend fun <I, O> launchForResult(
        registry: ActivityResultRegistry,
        contract: ActivityResultContract<I, O>,
        input: I,
    ): O = withContext(Dispatchers.Main) {
        suspendCoroutine { continuation ->
            val key = UUID.randomUUID().toString()
            var launcher: ActivityResultLauncher<I>? = null
            launcher = registry.register(key, contract) { output ->
                runCatching { launcher?.unregister() }
                continuation.resume(output)
            }
            launcher.launch(input)
        }
    }

    private suspend fun resolveImageWithOriginalMetadata(
        context: Context,
        registry: ActivityResultRegistry,
        uri: Uri,
        canRequestPermission: () -> Boolean,
    ): PlatformFile {
        // 1. Fast path: already permitted or direct stream already preserves unredacted GPS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && hasMediaLocationAccess(context)) {
            val originalBytes = findMediaStoreUri(context, uri)?.let { readOriginalMediaBytes(context, it) }
            if (originalBytes != null && readMapPhotoExif(originalBytes).hasCoordinates) {
                return PlatformFile(uri, context).apply { preloadedBytes = originalBytes }
            }
        }

        val directBytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
        if (directBytes != null && readMapPhotoExif(directBytes).hasCoordinates) {
            return PlatformFile(uri, context).apply { preloadedBytes = directBytes }
        }

        // 2. On Android 10+, MediaDocumentsProvider / gallery providers strip GPS unless
        // ACCESS_MEDIA_LOCATION (+ READ_MEDIA_IMAGES / READ_EXTERNAL_STORAGE) is granted
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            (!hasMediaLocationAccess(context) || !hasFullMediaImageAccess(context))
        ) {
            if (canRequestPermission()) {
                val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.ACCESS_MEDIA_LOCATION,
                    )
                } else {
                    arrayOf(
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.ACCESS_MEDIA_LOCATION,
                    )
                }
                launchForResult(
                    registry = registry,
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                    input = permissions,
                )
            }
            if (hasMediaLocationAccess(context)) {
                val resolvedBytes = findMediaStoreUri(context, uri)?.let { readOriginalMediaBytes(context, it) }
                    ?.takeIf { readMapPhotoExif(it).hasCoordinates }
                    ?: readOriginalMediaBytes(context, uri)?.takeIf { readMapPhotoExif(it).hasCoordinates }
                if (resolvedBytes != null) {
                    return PlatformFile(uri, context).apply { preloadedBytes = resolvedBytes }
                }
            }
        }

        // 3. Fallback: photo genuinely lacks GPS or user declined permission
        return PlatformFile(uri, context).apply { preloadedBytes = directBytes }
    }

    private fun hasMediaLocationAccess(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            context.checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun hasFullMediaImageAccess(context: Context): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
            context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        else -> true
    }

    private fun hasAnyMediaImageAccess(context: Context): Boolean =
        hasFullMediaImageAccess(context) || (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                context.checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
            )

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun readOriginalMediaBytes(context: Context, targetUri: Uri): ByteArray? = runCatching {
        context.contentResolver.openInputStream(MediaStore.setRequireOriginal(targetUri))?.use { it.readBytes() }
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun findMediaStoreUri(context: Context, uri: Uri): Uri? {
        if (uri.authority == MediaStore.AUTHORITY) return uri
        runCatching { MediaStore.getMediaUri(context, uri) }.getOrNull()?.let { return it }
        if (uri.authority == "com.android.providers.media.documents") {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
            val parts = docId?.split(':', limit = 2)
            if (parts != null && parts.size == 2) {
                val id = parts[1].toLongOrNull()
                if (id != null && id >= 0L) {
                    val baseUri = when (parts[0]) {
                        "image" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        else -> null
                    }
                    if (baseUri != null) {
                        return ContentUris.withAppendedId(baseUri, id)
                    }
                }
            }
        }
        if (!hasAnyMediaImageAccess(context)) return null
        val (displayName, fileSize) = queryOpenableNameAndSize(context, uri) ?: return null
        if (displayName.isNullOrBlank()) return null
        val matches = mutableListOf<Pair<Long, Long>>()
        val projection = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.SIZE)
        val selection = "${MediaStore.Images.Media.DISPLAY_NAME} = ?"
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                arrayOf(displayName),
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                if (idCol < 0) return@use
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else -1L
                    matches += id to size
                }
            }
        }
        if (matches.isEmpty()) return null
        val exactSizeMatch = if (fileSize > 0L) matches.filter { it.second == fileSize } else emptyList()
        val chosenId = when {
            exactSizeMatch.size == 1 -> exactSizeMatch.single().first
            matches.size == 1 -> matches.single().first
            else -> null
        } ?: return null
        return ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, chosenId)
    }

    private fun queryOpenableNameAndSize(context: Context, uri: Uri): Pair<String?, Long>? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else null
            val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else -1L
            name to size
        }
    }.getOrNull()
}