package com.melanoxy.noteelus.ui.screens.notesMap

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ShaderBrush

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class AndroidNotesMapShaderHandle(
    private val shader: RuntimeShader,
) : NotesMapShaderHandle {
    override fun setFloat(name: String, v0: Float) {
        shader.setFloatUniform(name, v0)
    }

    override fun setFloat2(name: String, v0: Float, v1: Float) {
        shader.setFloatUniform(name, v0, v1)
    }

    override fun setFloat3(name: String, v0: Float, v1: Float, v2: Float) {
        shader.setFloatUniform(name, v0, v1, v2)
    }

    override fun setFloat4(name: String, v0: Float, v1: Float, v2: Float, v3: Float) {
        shader.setFloatUniform(name, v0, v1, v2, v3)
    }

    override fun toBrush(): ShaderBrush = ShaderBrush(shader)
}

internal actual fun compileNotesMapShader(sksl: String): NotesMapShaderHandle? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return runCatching {
        AndroidNotesMapShaderHandle(RuntimeShader(sksl))
    }.getOrNull()
}
