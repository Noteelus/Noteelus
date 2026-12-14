package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.FileDeviceSettings
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import org.jetbrains.skiko.SkiaLayer
import org.jetbrains.skiko.SkikoProperties
import java.awt.Component
import java.awt.Container
import java.awt.Window
import java.io.File
import kotlin.concurrent.Volatile

data class AppliedGraphicsConfig(
    val isWindows: Boolean = false,
    val isBootCamp: Boolean = false,
    val configuredRenderApi: DesktopRenderApiMode = DesktopRenderApiMode.AUTO,
    val configuredVsync: DesktopVsyncMode = DesktopVsyncMode.AUTO,
)

/**
 * Configures Skiko/AWT JVM system properties before any AWT/Swing/Skiko class loads,
 * and bridges user-selected Windows graphics settings + active SkiaLayer diagnostics to UI.
 *
 * IMPORTANT: Never reference `java.awt.*`, `javax.swing.*`, or `org.jetbrains.skiko.*` inside
 * [applyAtStart] so AWT and Skiko static initializers cannot run before properties are written.
 */
object DesktopGraphicsConfig {

    internal const val KEY_RENDER_API = "desktop.graphics.renderApi"
    internal const val KEY_VSYNC = "desktop.graphics.vsync"

    private const val PROP_JAVA2D_D3D = "sun.java2d.d3d"
    private const val PROP_SKIKO_RENDER_API = "skiko.renderApi"
    private const val ENV_SKIKO_RENDER_API = "SKIKO_RENDER_API"
    private const val PROP_SKIKO_VSYNC = "skiko.vsync.enabled"
    private const val PROP_SKIKO_GPU_PRIORITY = "skiko.gpu.priority"
    private const val PROP_SKIKO_CACHE_LIMIT = "skiko.gpu.resourceCacheLimit"

    @Volatile
    private var appliedConfig: AppliedGraphicsConfig = AppliedGraphicsConfig()

    fun applyAtStart() {
        val osName = System.getProperty("os.name").orEmpty()
        val settings = runCatching {
            FileDeviceSettings(File(appDataDirectory(), "database/settings.properties"))
        }.getOrNull()
        applyAtStart(
            osName = osName,
            settings = settings,
            getEnv = System::getenv,
            getProperty = System::getProperty,
            setProperty = System::setProperty,
            detectBootCamp = ::detectWindowsBootCamp,
        )
    }

    internal fun applyAtStart(
        osName: String,
        settings: DeviceSettings?,
        getEnv: (String) -> String? = System::getenv,
        getProperty: (String) -> String? = System::getProperty,
        setProperty: (String, String) -> Unit = { k, v -> System.setProperty(k, v) },
        detectBootCamp: () -> Boolean = ::detectWindowsBootCamp,
    ): AppliedGraphicsConfig {
        val isWindows = osName.lowercase().contains("win")
        val configuredRenderApi = DesktopRenderApiMode.fromWire(settings?.string(KEY_RENDER_API))
        val configuredVsync = DesktopVsyncMode.fromWire(settings?.string(KEY_VSYNC))
        val isBootCamp = if (isWindows) runCatching { detectBootCamp() }.getOrDefault(false) else false

        if (isWindows) {
            if (getProperty(PROP_JAVA2D_D3D).isNullOrBlank()) {
                setProperty(PROP_JAVA2D_D3D, "false")
            }
            if (getProperty(PROP_SKIKO_CACHE_LIMIT).isNullOrBlank()) {
                setProperty(PROP_SKIKO_CACHE_LIMIT, "256m")
            }
        }

        val hasRenderApiOverride = !getEnv(ENV_SKIKO_RENDER_API).isNullOrBlank() ||
            !getProperty(PROP_SKIKO_RENDER_API).isNullOrBlank()
        if (!hasRenderApiOverride) {
            when (configuredRenderApi) {
                DesktopRenderApiMode.DIRECT3D -> if (isWindows) setProperty(PROP_SKIKO_RENDER_API, "DIRECT3D")
                DesktopRenderApiMode.OPENGL -> setProperty(PROP_SKIKO_RENDER_API, "OPENGL")
                DesktopRenderApiMode.SOFTWARE -> setProperty(PROP_SKIKO_RENDER_API, "SOFTWARE_FAST")
                DesktopRenderApiMode.AUTO -> {
                    if (isWindows && isBootCamp && getProperty(PROP_SKIKO_GPU_PRIORITY).isNullOrBlank()) {
                        setProperty(PROP_SKIKO_GPU_PRIORITY, "discrete")
                    }
                }
            }
        }

        val hasVsyncOverride = !getProperty(PROP_SKIKO_VSYNC).isNullOrBlank()
        if (!hasVsyncOverride) {
            when (configuredVsync) {
                DesktopVsyncMode.ON -> setProperty(PROP_SKIKO_VSYNC, "true")
                DesktopVsyncMode.OFF -> setProperty(PROP_SKIKO_VSYNC, "false")
                DesktopVsyncMode.AUTO -> {
                    if (isWindows && isBootCamp) {
                        setProperty(PROP_SKIKO_VSYNC, "false")
                    }
                }
            }
        }

        return AppliedGraphicsConfig(
            isWindows = isWindows,
            isBootCamp = isBootCamp,
            configuredRenderApi = configuredRenderApi,
            configuredVsync = configuredVsync,
        ).also { appliedConfig = it }
    }

    fun attachController(settings: DeviceSettings) {
        val initial = appliedConfig
        val controller = object : DesktopGraphicsController {
            override fun setRenderApiMode(mode: DesktopRenderApiMode) {
                settings.setString(KEY_RENDER_API, mode.wireValue)
                DesktopGraphicsBridge.update { cur ->
                    val restart = mode != initial.configuredRenderApi || cur.configuredVsync != initial.configuredVsync
                    cur.copy(configuredRenderApi = mode, restartRequired = restart)
                }
            }

            override fun setVsyncMode(mode: DesktopVsyncMode) {
                settings.setString(KEY_VSYNC, mode.wireValue)
                DesktopGraphicsBridge.update { cur ->
                    val restart = cur.configuredRenderApi != initial.configuredRenderApi || mode != initial.configuredVsync
                    cur.copy(configuredVsync = mode, restartRequired = restart)
                }
            }
        }
        DesktopGraphicsBridge.attach(
            controller = controller,
            initialSnapshot = DesktopGraphicsSnapshot(
                isAvailable = true,
                isWindows = initial.isWindows,
                isBootCamp = initial.isBootCamp,
                configuredRenderApi = initial.configuredRenderApi,
                configuredVsync = initial.configuredVsync,
                restartRequired = false,
            ),
        )
    }

    fun publishWindowRenderer(window: Window) {
        val layer = findSkiaLayer(window) ?: return
        val apiName = runCatching { layer.renderApi.name }.getOrNull()
        val adapter = runCatching { extractAdapterName(layer.renderInfo) }.getOrNull()
        val vsyncEnabled = runCatching { SkikoProperties.vsyncEnabled }.getOrNull()
        DesktopGraphicsBridge.update { cur ->
            cur.copy(
                activeRenderApi = apiName ?: cur.activeRenderApi,
                activeAdapter = adapter ?: cur.activeAdapter,
                activeVsyncEnabled = vsyncEnabled ?: cur.activeVsyncEnabled,
            )
        }
    }

    internal fun extractAdapterName(renderInfo: String?): String? {
        val lines = renderInfo
            ?.lineSequence()
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toList()
            .orEmpty()
        if (lines.isEmpty()) return null
        val labeled = lines.firstOrNull { line ->
            line.startsWith("Video card:", ignoreCase = true) ||
                line.startsWith("Adapter:", ignoreCase = true)
        }
        if (labeled != null) {
            return labeled.substringAfter(':').trim().takeIf { it.isNotEmpty() }
        }
        return lines.firstOrNull { line ->
            !line.startsWith("GraphicsApi:", ignoreCase = true) &&
                !line.startsWith("OS:", ignoreCase = true) &&
                !line.startsWith("Total VRAM:", ignoreCase = true)
        }
    }

    private fun findSkiaLayer(component: Component): SkiaLayer? = when (component) {
        is SkiaLayer -> component
        is Container -> component.components.firstNotNullOfOrNull(::findSkiaLayer)
        else -> null
    }

    private fun detectWindowsBootCamp(): Boolean = runCatching {
        val manufacturer = Advapi32Util.registryGetStringValue(
            WinReg.HKEY_LOCAL_MACHINE,
            "HARDWARE\\DESCRIPTION\\System\\BIOS",
            "SystemManufacturer",
        )
        manufacturer.lowercase().contains("apple")
    }.getOrDefault(false)
}
