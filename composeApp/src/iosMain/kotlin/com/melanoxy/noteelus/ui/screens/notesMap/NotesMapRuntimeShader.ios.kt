package com.melanoxy.noteelus.ui.screens.notesMap

import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.drawscope.DrawScope
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

private class IosSkikoNotesMapShaderHandle(
    effect: RuntimeEffect,
) : NotesMapShaderHandle {
    private val builder = RuntimeShaderBuilder(effect)

    override fun setFloat(name: String, v0: Float) {
        builder.uniform(name, v0)
    }

    override fun setFloat2(name: String, v0: Float, v1: Float) {
        builder.uniform(name, v0, v1)
    }

    override fun setFloat3(name: String, v0: Float, v1: Float, v2: Float) {
        builder.uniform(name, v0, v1, v2)
    }

    override fun setFloat4(name: String, v0: Float, v1: Float, v2: Float, v3: Float) {
        builder.uniform(name, v0, v1, v2, v3)
    }

    override fun toBrush(): ShaderBrush? = runCatching {
        ShaderBrush(builder.makeShader().asComposeShader())
    }.getOrNull()
}

internal actual fun compileNotesMapShader(sksl: String): NotesMapShaderHandle? = runCatching {
    IosSkikoNotesMapShaderHandle(RuntimeEffect.makeForShader(sksl))
}.getOrNull()

internal actual fun DrawScope.supportsRuntimeShaderOnCanvas(): Boolean = true
