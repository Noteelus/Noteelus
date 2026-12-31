package com.melanoxy.noteelus.core.filekit.core

import com.melanoxy.noteelus.core.filekit.core.util.DocumentPickerDelegate
import com.melanoxy.noteelus.core.filekit.core.util.PhPickerDelegate
import com.melanoxy.noteelus.core.filekit.core.util.PhPickerDismissDelegate
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSData
import platform.Foundation.NSDataReadingUncached
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.temporaryDirectory
import platform.Foundation.writeToURL
import platform.Photos.PHPhotoLibrary.Companion.sharedPhotoLibrary
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UISceneActivationStateForegroundInactive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import platform.UIKit.presentationController
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeContent
import platform.UniformTypeIdentifiers.UTTypeFolder
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.UniformTypeIdentifiers.UTTypeMovie
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

actual object FileKit {
    // Retain active picker delegates until their picker completes or is dismissed
    private val activeDocumentDelegates = mutableSetOf<DocumentPickerDelegate>()
    private val activePhPickerDelegates = mutableSetOf<Pair<PhPickerDelegate, PhPickerDismissDelegate>>()

    actual suspend fun <Out> pickFile(
        type: PickerType,
        mode: PickerMode<Out>,
        title: String?,
        initialDirectory: String?,
        platformSettings: FileKitPlatformSettings?,
    ): Out? = when (type) {
        // Use PHPickerViewController for images and videos
        is PickerType.Image,
        is PickerType.ImageWithMetadata,
        is PickerType.Video,
        is PickerType.ImageAndVideo -> callPhPicker(
            mode = mode,
            type = type
        )?.map { PlatformFile(it) }?.let { mode.parseResult(it) }

        // Use UIDocumentPickerViewController for other types
        else -> callPicker(
            mode = when (mode) {
                is PickerMode.Single -> Mode.Single
                is PickerMode.Multiple -> Mode.Multiple
            },
            contentTypes = type.contentTypes,
            initialDirectory = initialDirectory
        )?.map { PlatformFile(it) }?.let { mode.parseResult(it) }
    }

    actual suspend fun pickDirectory(
        title: String?,
        initialDirectory: String?,
        platformSettings: FileKitPlatformSettings?,
    ): PlatformDirectory? = callPicker(
        mode = Mode.Directory,
        contentTypes = listOf(UTTypeFolder),
        initialDirectory = initialDirectory
    )?.firstOrNull()?.let { PlatformDirectory(it) }

    actual fun isDirectoryPickerSupported(): Boolean = true

    @OptIn(ExperimentalForeignApi::class)
    actual suspend fun saveFile(
        bytes: ByteArray?,
        baseName: String,
        extension: String,
        initialDirectory: String?,
        platformSettings: FileKitPlatformSettings?,
    ): PlatformFile? = withContext(Dispatchers.Main) {
        suspendCoroutine { continuation ->
            val presenter = topViewController()
            if (presenter == null) {
                continuation.resume(null)
                return@suspendCoroutine
            }

            var resumed = false
            lateinit var delegate: DocumentPickerDelegate
            val finish: (PlatformFile?) -> Unit = { result ->
                if (!resumed) {
                    resumed = true
                    activeDocumentDelegates.remove(delegate)
                    continuation.resume(result)
                }
            }

            delegate = DocumentPickerDelegate(
                onFilesPicked = { urls ->
                    finish(urls.firstOrNull()?.let { PlatformFile(it) })
                },
                onPickerCancelled = {
                    finish(null)
                },
            )

            val fileName = "$baseName.$extension"
            val fileManager = NSFileManager.defaultManager
            val fileComponents = fileManager.temporaryDirectory.pathComponents?.plus(fileName)
                ?: run {
                    continuation.resume(null)
                    return@suspendCoroutine
                }
            val fileUrl = NSURL.fileURLWithPathComponents(fileComponents)
                ?: run {
                    continuation.resume(null)
                    return@suspendCoroutine
                }

            writeBytesArrayToNsUrl(bytes, fileUrl)

            val pickerController = UIDocumentPickerViewController(
                forExportingURLs = listOf(fileUrl),
            )
            initialDirectory?.let { pickerController.directoryURL = NSURL.fileURLWithPath(it) }
            pickerController.delegate = delegate
            pickerController.presentationController?.delegate = delegate
            configurePopover(pickerController, presenter)

            activeDocumentDelegates.add(delegate)
            presenter.presentViewController(
                pickerController,
                animated = true,
                completion = null,
            )
        }
    }

    actual suspend fun isSaveFileWithoutBytesSupported(): Boolean = true

    @OptIn(ExperimentalForeignApi::class)
    private suspend fun callPicker(
        mode: Mode,
        contentTypes: List<UTType>,
        initialDirectory: String?,
    ): List<NSURL>? = withContext(Dispatchers.Main) {
        suspendCoroutine { continuation ->
            val presenter = topViewController()
            if (presenter == null) {
                continuation.resume(null)
                return@suspendCoroutine
            }

            var resumed = false
            lateinit var delegate: DocumentPickerDelegate
            val finish: (List<NSURL>?) -> Unit = { result ->
                if (!resumed) {
                    resumed = true
                    activeDocumentDelegates.remove(delegate)
                    continuation.resume(result)
                }
            }

            delegate = DocumentPickerDelegate(
                onFilesPicked = { urls -> finish(urls) },
                onPickerCancelled = { finish(null) },
            )

            val pickerController = UIDocumentPickerViewController(
                forOpeningContentTypes = contentTypes,
            )
            initialDirectory?.let { pickerController.directoryURL = NSURL.fileURLWithPath(it) }
            pickerController.allowsMultipleSelection = mode == Mode.Multiple
            pickerController.delegate = delegate
            pickerController.presentationController?.delegate = delegate
            configurePopover(pickerController, presenter)

            activeDocumentDelegates.add(delegate)
            presenter.presentViewController(
                pickerController,
                animated = true,
                completion = null,
            )
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private suspend fun <Out> callPhPicker(
        mode: PickerMode<Out>,
        type: PickerType,
    ): List<NSURL>? = withContext(Dispatchers.Main) {
        val pickerResults: List<PHPickerResult> = suspendCoroutine { continuation ->
            val presenter = topViewController()
            if (presenter == null) {
                continuation.resume(emptyList())
                return@suspendCoroutine
            }

            var resumed = false
            lateinit var delegatePair: Pair<PhPickerDelegate, PhPickerDismissDelegate>
            val finish: (List<PHPickerResult>) -> Unit = { results ->
                if (!resumed) {
                    resumed = true
                    activePhPickerDelegates.remove(delegatePair)
                    continuation.resume(results)
                }
            }

            val pickerDelegate = PhPickerDelegate(onFilesPicked = finish)
            val dismissDelegate = PhPickerDismissDelegate(onFilesPicked = finish)
            delegatePair = pickerDelegate to dismissDelegate

            // Define configuration
            val configuration = PHPickerConfiguration(sharedPhotoLibrary())

            // Number of medias to select
            configuration.selectionLimit = when (mode) {
                is PickerMode.Multiple -> mode.maxItems?.toLong() ?: 0
                PickerMode.Single -> 1
            }

            // Filter configuration
            configuration.filter = when (type) {
                is PickerType.Image,
                is PickerType.ImageWithMetadata -> PHPickerFilter.imagesFilter
                is PickerType.Video -> PHPickerFilter.videosFilter
                is PickerType.ImageAndVideo -> PHPickerFilter.anyFilterMatchingSubfilters(
                    listOf(
                        PHPickerFilter.imagesFilter,
                        PHPickerFilter.videosFilter
                    )
                )

                else -> throw IllegalArgumentException("Unsupported type: $type")
            }

            // Create a picker controller
            val controller = PHPickerViewController(configuration = configuration)
            controller.delegate = pickerDelegate
            controller.presentationController?.delegate = dismissDelegate
            configurePopover(controller, presenter)

            activePhPickerDelegates.add(delegatePair)
            presenter.presentViewController(
                controller,
                animated = true,
                completion = null,
            )
        }

        return@withContext withContext(Dispatchers.IO) {
            val fileManager = NSFileManager.defaultManager

            pickerResults.mapNotNull { result ->
                suspendCoroutine<NSURL?> { continuation ->
                    result.itemProvider.loadFileRepresentationForTypeIdentifier(
                        typeIdentifier = when (type) {
                            is PickerType.Image,
                            is PickerType.ImageWithMetadata -> UTTypeImage.identifier
                            is PickerType.Video -> UTTypeMovie.identifier
                            is PickerType.ImageAndVideo -> UTTypeContent.identifier
                            else -> throw IllegalArgumentException("Unsupported type: $type")
                        }
                    ) { url, _ ->
                        val tmpUrl = url?.let {
                            // Get the temporary directory
                            val fileComponents =
                                fileManager.temporaryDirectory.pathComponents?.plus(it.lastPathComponent)
                                    ?: throw IllegalStateException("Failed to get temporary directory")

                            // Create a file URL
                            val fileUrl = NSURL.fileURLWithPathComponents(fileComponents)
                                ?: throw IllegalStateException("Failed to create file URL")

                            // Read the data from the URL
                            val data = NSData.dataWithContentsOfURL(it, NSDataReadingUncached, null)
                                ?: throw IllegalStateException("Failed to read data from $it")

                            // Write the data to the temp file
                            data.writeToURL(fileUrl, true)

                            // Return the temporary
                            fileUrl
                        }

                        continuation.resume(tmpUrl)
                    }
                }
            }.takeIf { it.isNotEmpty() }
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun configurePopover(controller: UIViewController, presenter: UIViewController) {
        controller.popoverPresentationController?.let { popover ->
            popover.sourceView = presenter.view
            popover.sourceRect = presenter.view.bounds.useContents {
                CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0)
            }
            popover.permittedArrowDirections = 0u
        }
    }

    // Finds the topmost presented view controller in the active foreground scene (falling back
    // to foreground-inactive/any scene and window list for iPad multi-scene/sheet transitions).
    private fun topViewController(): UIViewController? {
        val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
        val orderedScenes = listOfNotNull(
            scenes.firstOrNull { it.activationState == UISceneActivationStateForegroundActive },
            scenes.firstOrNull { it.activationState == UISceneActivationStateForegroundInactive },
        ) + scenes
        var root: UIViewController? = null
        for (scene in orderedScenes) {
            val sceneWindows = scene.windows.filterIsInstance<UIWindow>()
            val candidateWindow = scene.keyWindow
                ?: sceneWindows.firstOrNull { it.isKeyWindow() && it.rootViewController != null }
                ?: sceneWindows.lastOrNull { !it.hidden && it.rootViewController != null }
                ?: sceneWindows.firstOrNull { it.rootViewController != null }
            if (candidateWindow?.rootViewController != null) {
                root = candidateWindow.rootViewController
                break
            }
        }
        var current = root ?: return null
        while (true) {
            val next = current.presentedViewController ?: break
            if (next.isBeingDismissed()) break
            current = next
        }
        return current
    }

    private val PickerType.contentTypes: List<UTType>
        get() = when (this) {
            is PickerType.Image,
            is PickerType.ImageWithMetadata -> listOf(UTTypeImage)
            is PickerType.Video -> listOf(UTTypeMovie)
            is PickerType.ImageAndVideo -> listOf(UTTypeImage, UTTypeMovie)
            is PickerType.File -> extensions
                ?.mapNotNull { UTType.typeWithFilenameExtension(it) }
                .ifNullOrEmpty { listOf(UTTypeContent) }
        }

    private fun <R> List<R>?.ifNullOrEmpty(block: () -> List<R>): List<R> =
        if (this.isNullOrEmpty()) block() else this

    private enum class Mode {
        Single,
        Multiple,
        Directory
    }
}
