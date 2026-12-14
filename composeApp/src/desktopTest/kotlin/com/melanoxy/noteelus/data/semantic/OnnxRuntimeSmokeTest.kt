package com.melanoxy.noteelus.data.semantic

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.test.Test
import kotlin.test.assertEquals

class OnnxRuntimeSmokeTest {

    @Test
    fun ortEnvironmentAndEmptyMultimodalTensorsInitializeOnHostJvm() {
        val env = OrtEnvironment.getEnvironment()
        OnnxTensor.createTensor(env, FloatBuffer.allocate(0), longArrayOf(0L, 512L)).use { emptyFeatures ->
            assertEquals(listOf(0L, 512L), emptyFeatures.info.shape.toList())
        }
        OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(2L, 14L, 1L)), longArrayOf(1L, 3L)).use { ids ->
            assertEquals(listOf(1L, 3L), ids.info.shape.toList())
        }
        OnnxTensor.createTensor(env, arrayOf(booleanArrayOf(true, true, false))).use { boolMask ->
            assertEquals(listOf(1L, 3L), boolMask.info.shape.toList())
        }
    }
}
