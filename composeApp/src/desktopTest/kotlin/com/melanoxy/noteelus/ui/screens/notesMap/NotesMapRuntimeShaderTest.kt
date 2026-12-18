package com.melanoxy.noteelus.ui.screens.notesMap

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NotesMapRuntimeShaderTest {

    private class FakeDirectCanvasShaderHandle : NotesMapShaderHandle {
        override val supportsOffscreenBitmap: Boolean = false
        val uniforms = LinkedHashMap<String, Any>()

        override fun setFloat(name: String, v0: Float) {
            uniforms[name] = v0
        }

        override fun setFloat2(name: String, v0: Float, v1: Float) {
            uniforms[name] = listOf(v0, v1)
        }

        override fun setFloat3(name: String, v0: Float, v1: Float, v2: Float) {
            uniforms[name] = listOf(v0, v1, v2)
        }

        override fun setFloat4(name: String, v0: Float, v1: Float, v2: Float, v3: Float) {
            uniforms[name] = listOf(v0, v1, v2, v3)
        }

        override fun toBrush(): ShaderBrush =
            Brush.linearGradient(listOf(Color.Red, Color.Blue)) as ShaderBrush
    }

    @Test
    fun desktopShaderKitSupportsOffscreenBitmap() {
        val kit = NotesMapShaderKit()
        assertTrue(kit.isAvailable)
        assertTrue(kit.supportsOffscreenBitmap)
    }

    @Test
    fun nullShaderKitReportsUnavailableAndNoOffscreenBitmap() {
        val kit = NotesMapShaderKit(null)
        assertFalse(kit.isAvailable)
        assertFalse(kit.supportsOffscreenBitmap)
    }

    @Test
    fun directCanvasShaderHandleWritesAllUniformsAndProducesBrush() {
        val handle = FakeDirectCanvasShaderHandle()
        val kit = NotesMapShaderKit(handle)

        assertTrue(kit.isAvailable)
        assertFalse(kit.supportsOffscreenBitmap)

        val brush = kit.topographicClusterBrush(
            color = Color(0.25f, 0.5f, 0.75f, 1f),
            isDark = true,
            focusBoost = 0.55f,
            density = 2f,
            focusPos = Offset(10f, 20f),
            lobes = listOf(TopographicLobe(Offset(100f, 200f), 0.01f, 1.2f)),
        )

        assertNotNull(brush)
        assertTrue("uColor" in handle.uniforms)
        assertEquals(1f, handle.uniforms["uIsDark"])
        assertEquals(0.55f, handle.uniforms["uFocusBoost"])
        assertEquals(2f, handle.uniforms["uDensity"])
        assertEquals(listOf(10f, 20f), handle.uniforms["uFocusPos"])
        for (i in 0 until 12) {
            assertTrue("uP$i" in handle.uniforms, "Missing uniform uP$i")
        }
        assertEquals(listOf(100f, 200f, 0.01f, 1.2f), handle.uniforms["uP0"])
        assertEquals(listOf(0f, 0f, 1f, 0f), handle.uniforms["uP1"])
    }
}
