package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopGraphicsConfigTest {

    @AfterTest
    fun tearDown() {
        AppDiagnostics.reset()
        DesktopGraphicsConfig.resetTelemetryFlagsForTests()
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
        )

        assertTrue(applied.isWindows)
        assertEquals(DesktopRenderApiMode.AUTO, applied.configuredRenderApi)
        assertEquals(DesktopVsyncMode.AUTO, applied.configuredVsync)
        assertEquals("false", props["sun.java2d.d3d"])
        assertEquals("256m", props["skiko.gpu.resourceCacheLimit"])
        assertNull(props["skiko.renderApi"])
        assertNull(props["skiko.vsync.enabled"])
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

    @Test
    fun rendererAnomalyReportsSoftwareFallbackOnceAndCrashSystemSummaryIncludesRenderApi() {
        val events = mutableListOf<DiagnosticEvent>()
        AppDiagnostics.setTelemetrySink { events += it }

        // Explicit SOFTWARE mode must not report a fallback anomaly
        DesktopGraphicsConfig.maybeReportRendererAnomaly("SOFTWARE_FAST", DesktopRenderApiMode.SOFTWARE)
        assertEquals(0, events.size)

        // Hardware backend must not report an anomaly
        DesktopGraphicsConfig.maybeReportRendererAnomaly("DIRECT3D", DesktopRenderApiMode.AUTO)
        assertEquals(0, events.size)

        // Unexpected fallback to SOFTWARE under AUTO reports once
        DesktopGraphicsConfig.maybeReportRendererAnomaly("SOFTWARE_FAST", DesktopRenderApiMode.AUTO)
        DesktopGraphicsConfig.maybeReportRendererAnomaly("SOFTWARE_FAST", DesktopRenderApiMode.AUTO)
        assertEquals(1, events.size)
        assertEquals("graphics", events[0].tag)
        assertEquals("skiko_software_fallback", events[0].event)

        // crashSystemSummary appends active renderApi when present
        DesktopGraphicsBridge.update { it.copy(activeRenderApi = "DIRECT3D") }
        assertTrue(crashSystemSummary().endsWith(" · DIRECT3D"), crashSystemSummary())
    }
}
