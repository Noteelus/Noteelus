package com.melanoxy.noteelus.data.search.semantic

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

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

    @Test
    fun sessionMemoryOptionsAndColdMediaUnloadWorkCleanlyOnHostJvm() = runBlocking {
        OrtSession.SessionOptions().use { opts ->
            opts.setMemoryPatternOptimization(false)
            opts.setCPUArenaAllocator(false)
            opts.setCPUArenaAllocator(true)
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }

        val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val warmEvents = mutableListOf<Boolean>()
        val engine = OnnxEmbeddingGemmaEngine(
            modelDirProvider = { null },
            visionAllowedProvider = { false },
            audioAllowedProvider = { false },
            scope = engineScope,
            onWarmStateChanged = { warmEvents += it },
        )
        try {
            assertFalse(engine.isWarm)
            engine.unloadVision()
            engine.unloadAudio()
            engine.unloadMediaEncoders()
            engine.unload()
            assertFalse(engine.isWarm)
            assertEquals(listOf(false), warmEvents)
        } finally {
            engine.close()
            engineScope.cancel()
        }
    }
}
