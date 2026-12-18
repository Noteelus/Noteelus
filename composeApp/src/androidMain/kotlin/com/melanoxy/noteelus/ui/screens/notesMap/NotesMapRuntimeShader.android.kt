package com.melanoxy.noteelus.ui.screens.notesMap

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class AndroidNotesMapShaderHandle(
    sksl: String,
) : NotesMapShaderHandle {
    // Ping-pong two compiled RuntimeShader instances so consecutive ShaderBrush(shader) calls
    // have distinct Shader identities in Compose's ShaderBrush.applyTo without recompiling AGSL.
    private val shaders = arrayOf(RuntimeShader(sksl), RuntimeShader(sksl))
    private var activeIndex = 0

    override val supportsOffscreenBitmap: Boolean = false

    override fun setFloat(name: String, v0: Float) {
        shaders[activeIndex].setFloatUniform(name, v0)
    }

    override fun setFloat2(name: String, v0: Float, v1: Float) {
        shaders[activeIndex].setFloatUniform(name, v0, v1)
    }

    override fun setFloat3(name: String, v0: Float, v1: Float, v2: Float) {
        shaders[activeIndex].setFloatUniform(name, v0, v1, v2)
    }

    override fun setFloat4(name: String, v0: Float, v1: Float, v2: Float, v3: Float) {
        shaders[activeIndex].setFloatUniform(name, v0, v1, v2, v3)
    }

    override fun toBrush(): ShaderBrush {
        val shader = shaders[activeIndex]
        activeIndex = 1 - activeIndex
        return ShaderBrush(shader)
    }
}

internal actual fun compileNotesMapShader(sksl: String): NotesMapShaderHandle? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return runCatching {
        AndroidNotesMapShaderHandle(sksl)
    }.getOrNull()
}

internal actual fun DrawScope.supportsRuntimeShaderOnCanvas(): Boolean =
    drawContext.canvas.nativeCanvas.isHardwareAccelerated
