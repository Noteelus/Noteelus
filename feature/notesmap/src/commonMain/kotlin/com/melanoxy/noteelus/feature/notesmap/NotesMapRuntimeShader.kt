package com.melanoxy.noteelus.ui.screens.notesMap

import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * Platform-agnostic runtime fragment shader handle backed by Skia [org.jetbrains.skia.RuntimeEffect]
 * on Desktop/iOS and Android [android.graphics.RuntimeShader] (API 33+) on Android.
 *
 * Returns null when runtime shaders are unavailable (e.g. Android API < 33), allowing callers
 * to fall back smoothly to layered Compose Canvas brushes.
 */
internal interface NotesMapShaderHandle {
    val supportsOffscreenBitmap: Boolean get() = true
    fun setFloat(name: String, v0: Float)
    fun setFloat2(name: String, v0: Float, v1: Float)
    fun setFloat3(name: String, v0: Float, v1: Float, v2: Float)
    fun setFloat4(name: String, v0: Float, v1: Float, v2: Float, v3: Float)
    fun toBrush(): ShaderBrush?
}

internal expect fun compileNotesMapShader(sksl: String): NotesMapShaderHandle?

internal expect fun DrawScope.supportsRuntimeShaderOnCanvas(): Boolean
