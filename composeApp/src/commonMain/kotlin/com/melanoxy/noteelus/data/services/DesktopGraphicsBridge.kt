package com.melanoxy.noteelus.data.services

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.concurrent.Volatile

enum class DesktopRenderApiMode(val wireValue: String) {
    AUTO("auto"),
    DIRECT3D("direct3d"),
    OPENGL("opengl"),
    SOFTWARE("software");

    companion object {
        fun fromWire(value: String?): DesktopRenderApiMode =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: AUTO
    }
}

enum class DesktopVsyncMode(val wireValue: String) {
    AUTO("auto"),
    ON("on"),
    OFF("off");

    companion object {
        fun fromWire(value: String?): DesktopVsyncMode =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: AUTO
    }
}

data class DesktopGraphicsSnapshot(
    val isAvailable: Boolean = false,
    val isWindows: Boolean = false,
    val isBootCamp: Boolean = false,
    val configuredRenderApi: DesktopRenderApiMode = DesktopRenderApiMode.AUTO,
    val configuredVsync: DesktopVsyncMode = DesktopVsyncMode.AUTO,
    val activeRenderApi: String? = null,
    val activeAdapter: String? = null,
    val activeVsyncEnabled: Boolean? = null,
    val restartRequired: Boolean = false,
) {
    fun runtimeSummary(): String? {
        val api = activeRenderApi?.takeIf { it.isNotBlank() }
        val adapter = activeAdapter?.takeIf { it.isNotBlank() }
        val base = when {
            api != null && adapter != null -> "$api · $adapter"
            api != null -> api
            adapter != null -> adapter
            else -> return null
        }
        return if (activeVsyncEnabled == false) "$base (VSync off)" else base
    }
}

interface DesktopGraphicsController {
    fun setRenderApiMode(mode: DesktopRenderApiMode)
    fun setVsyncMode(mode: DesktopVsyncMode)
}

object DesktopGraphicsBridge {
    private val _stateFlow = MutableStateFlow(DesktopGraphicsSnapshot())
    val stateFlow: StateFlow<DesktopGraphicsSnapshot> = _stateFlow.asStateFlow()

    @Volatile
    var controller: DesktopGraphicsController? = null
        private set

    fun attach(
        controller: DesktopGraphicsController,
        initialSnapshot: DesktopGraphicsSnapshot,
    ) {
        this.controller = controller
        _stateFlow.value = initialSnapshot
    }

    fun update(transform: (DesktopGraphicsSnapshot) -> DesktopGraphicsSnapshot) {
        _stateFlow.update(transform)
    }

    fun detach(controller: DesktopGraphicsController? = null) {
        if (controller == null || this.controller === controller) {
            this.controller = null
            _stateFlow.value = DesktopGraphicsSnapshot()
        }
    }
}
