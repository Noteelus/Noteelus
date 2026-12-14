package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopGraphicsConfigTest {

    @AfterTest
    fun tearDown() {
        DesktopGraphicsBridge.detach()
    }

    @Test
    fun windowsStandardDefaultsConfigureJava2dAndCacheWithoutForcingBackendOrVsync() {
        val props = mutableMapOf<String, String>()
        val applied = DesktopGraphicsConfig.applyAtStart(
            osName = "Windows 10",
            settings = InMemoryDeviceSettings(),
            getEnv = { null },
            getProperty = { props[it] },
            setProperty = { k, v -> props[k] = v },
            detectBootCamp = { false },
        )

        assertTrue(applied.isWindows)
        assertFalse(applied.isBootCamp)
        assertEquals(DesktopRenderApiMode.AUTO, applied.configuredRenderApi)
        assertEquals(DesktopVsyncMode.AUTO, applied.configuredVsync)
        assertEquals("false", props["sun.java2d.d3d"])
        assertEquals("256m", props["skiko.gpu.resourceCacheLimit"])
        assertNull(props["skiko.renderApi"])
        assertNull(props["skiko.vsync.enabled"])
        assertNull(props["skiko.gpu.priority"])
    }

    @Test
    fun windowsBootCampDefaultsPreferDiscreteGpuAndDisableVsync() {
        val props = mutableMapOf<String, String>()
        val applied = DesktopGraphicsConfig.applyAtStart(
            osName = "Windows 10",
            settings = InMemoryDeviceSettings(),
            getEnv = { null },
            getProperty = { props[it] },
            setProperty = { k, v -> props[k] = v },
            detectBootCamp = { true },
        )

        assertTrue(applied.isWindows)
        assertTrue(applied.isBootCamp)
        assertEquals("false", props["sun.java2d.d3d"])
        assertEquals("256m", props["skiko.gpu.resourceCacheLimit"])
        assertEquals("discrete", props["skiko.gpu.priority"])
        assertEquals("false", props["skiko.vsync.enabled"])
        assertNull(props["skiko.renderApi"])
    }

    @Test
    fun explicitUserOverridesApplyRenderApiAndVsyncOnWindows() {
        val settings = InMemoryDeviceSettings().apply {
            setString(DesktopGraphicsConfig.KEY_RENDER_API, DesktopRenderApiMode.OPENGL.wireValue)
            setString(DesktopGraphicsConfig.KEY_VSYNC, DesktopVsyncMode.ON.wireValue)
        }
        val props = mutableMapOf<String, String>()
        DesktopGraphicsConfig.applyAtStart(
            osName = "Windows 10",
            settings = settings,
            getEnv = { null },
            getProperty = { props[it] },
            setProperty = { k, v -> props[k] = v },
            detectBootCamp = { true },
        )

        assertEquals("OPENGL", props["skiko.renderApi"])
        assertEquals("true", props["skiko.vsync.enabled"])

        val swSettings = InMemoryDeviceSettings().apply {
            setString(DesktopGraphicsConfig.KEY_RENDER_API, DesktopRenderApiMode.SOFTWARE.wireValue)
            setString(DesktopGraphicsConfig.KEY_VSYNC, DesktopVsyncMode.OFF.wireValue)
        }
        val swProps = mutableMapOf<String, String>()
        DesktopGraphicsConfig.applyAtStart(
            osName = "Windows 10",
            settings = swSettings,
            getEnv = { null },
            getProperty = { swProps[it] },
            setProperty = { k, v -> swProps[k] = v },
            detectBootCamp = { false },
        )

        assertEquals("SOFTWARE_FAST", swProps["skiko.renderApi"])
        assertEquals("false", swProps["skiko.vsync.enabled"])
    }

    @Test
    fun existingEnvOrJvmPropertiesAreNeverClobbered() {
        val settings = InMemoryDeviceSettings().apply {
            setString(DesktopGraphicsConfig.KEY_RENDER_API, DesktopRenderApiMode.OPENGL.wireValue)
            setString(DesktopGraphicsConfig.KEY_VSYNC, DesktopVsyncMode.OFF.wireValue)
        }
        val props = mutableMapOf(
            "sun.java2d.d3d" to "true",
            "skiko.gpu.resourceCacheLimit" to "128m",
            "skiko.vsync.enabled" to "true",
        )
        DesktopGraphicsConfig.applyAtStart(
            osName = "Windows 10",
            settings = settings,
            getEnv = { key -> if (key == "SKIKO_RENDER_API") "DIRECT3D" else null },
            getProperty = { props[it] },
            setProperty = { k, v -> props[k] = v },
            detectBootCamp = { true },
        )

        assertEquals("true", props["sun.java2d.d3d"])
        assertEquals("128m", props["skiko.gpu.resourceCacheLimit"])
        assertEquals("true", props["skiko.vsync.enabled"])
        assertNull(props["skiko.renderApi"])
    }

    @Test
    fun controllerSavesSettingsAndTracksRestartRequiredState() {
        val settings = InMemoryDeviceSettings()
        DesktopGraphicsConfig.applyAtStart(
            osName = "Windows 10",
            settings = settings,
            getEnv = { null },
            getProperty = { null },
            setProperty = { _, _ -> },
            detectBootCamp = { false },
        )
        DesktopGraphicsConfig.attachController(settings)

        val controller = DesktopGraphicsBridge.controller!!
        assertFalse(DesktopGraphicsBridge.stateFlow.value.restartRequired)

        controller.setRenderApiMode(DesktopRenderApiMode.OPENGL)
        assertEquals(DesktopRenderApiMode.OPENGL.wireValue, settings.string(DesktopGraphicsConfig.KEY_RENDER_API))
        assertTrue(DesktopGraphicsBridge.stateFlow.value.restartRequired)

        controller.setRenderApiMode(DesktopRenderApiMode.AUTO)
        assertFalse(DesktopGraphicsBridge.stateFlow.value.restartRequired)

        controller.setVsyncMode(DesktopVsyncMode.OFF)
        assertEquals(DesktopVsyncMode.OFF.wireValue, settings.string(DesktopGraphicsConfig.KEY_VSYNC))
        assertTrue(DesktopGraphicsBridge.stateFlow.value.restartRequired)

        controller.setVsyncMode(DesktopVsyncMode.AUTO)
        assertFalse(DesktopGraphicsBridge.stateFlow.value.restartRequired)
    }

    @Test
    fun extractAdapterNameAndRuntimeSummaryFormatCorrectly() {
        val info = """
            GraphicsApi: DIRECT3D
            OS: windows x64
            Video card: AMD Radeon Pro W5700X
            Total VRAM: 16368 MB
        """.trimIndent()
        assertEquals("AMD Radeon Pro W5700X", DesktopGraphicsConfig.extractAdapterName(info))

        val snap = DesktopGraphicsSnapshot(
            activeRenderApi = "DIRECT3D",
            activeAdapter = "AMD Radeon Pro W5700X",
            activeVsyncEnabled = false,
        )
        assertEquals("DIRECT3D · AMD Radeon Pro W5700X (VSync off)", snap.runtimeSummary())
    }
}
