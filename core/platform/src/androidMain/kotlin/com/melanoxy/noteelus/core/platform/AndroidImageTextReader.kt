package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.graphics.asAndroidBitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// The text of a picture, read by ML Kit with the models the app carries, so without Google Play
// services and without a network. It reads the Latin letters, and Chinese too in an app in Chinese;
// it has no model for the Cyrillic ones
class AndroidImageTextReader : ImageTextReader {

    override suspend fun read(picture: ByteArray): String {
        val upright = checkNotNull(AndroidMediaEditorEngine().decodeImagePreview(picture, MAX_IMAGE_TEXT_SIDE)) { "The picture does not decode" }
        val isInChinese = Locale.getDefault().language == Locale.CHINESE.language
        val recognizer = TextRecognition.getClient(
            if (isInChinese) ChineseTextRecognizerOptions.Builder().build() else TextRecognizerOptions.DEFAULT_OPTIONS
        )
        return try {
            suspendCancellableCoroutine { continuation ->
                recognizer.process(InputImage.fromBitmap(upright.bitmap.asAndroidBitmap(), 0))
                    .addOnSuccessListener { continuation.resume(it.text) }
                    .addOnFailureListener { continuation.resumeWithException(it) }
            }
        } finally {
            recognizer.close()
        }
    }
}
