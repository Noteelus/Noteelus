package com.melanoxy.noteelus.core.platform

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.cValue
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSOperatingSystemVersion
import platform.Foundation.NSProcessInfo
import platform.Foundation.create
import platform.Vision.VNImageRequestHandler
import platform.Vision.VNRecognizeTextRequest
import platform.Vision.VNRecognizedText
import platform.Vision.VNRecognizedTextObservation
import platform.Vision.VNRequestTextRecognitionLevelAccurate

// The text of a picture, read by Vision, which every iPhone and iPad has. It turns the picture as
// its Exif says, and finds the language of each text from iOS 16
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosImageTextReader : ImageTextReader {

    override suspend fun read(picture: ByteArray): String = withContext(Dispatchers.Default) {
        require(picture.isNotEmpty()) { "An empty picture" }
        val request = VNRecognizeTextRequest(completionHandler = null)
        request.recognitionLevel = VNRequestTextRecognitionLevelAccurate
        request.usesLanguageCorrection = true
        request.recognitionLanguages = listOf("fr-FR", "en-US")
        if (isFromIos16) request.automaticallyDetectsLanguage = true
        val data = picture.usePinned { NSData.create(bytes = it.addressOf(0), length = picture.size.toULong()) }
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            val isRead = VNImageRequestHandler(data = data, options = emptyMap<Any?, Any>()).performRequests(listOf(request), error.ptr)
            check(isRead) { error.value?.localizedDescription ?: "Vision could not read the picture" }
        }
        request.results.orEmpty()
            .mapNotNull { ((it as? VNRecognizedTextObservation)?.topCandidates(1u)?.firstOrNull() as? VNRecognizedText)?.string }
            .joinToString("\n")
    }

    private val isFromIos16: Boolean by lazy {
        NSProcessInfo.processInfo.isOperatingSystemAtLeastVersion(
            cValue<NSOperatingSystemVersion> {
                majorVersion = 16
                minorVersion = 0
                patchVersion = 0
            }
        )
    }
}
