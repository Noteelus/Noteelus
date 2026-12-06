package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.data.repository.userPreferencesRepository.DeviceSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

// Local-only per-device preference for which browser opens web links in a Space, Container, Folder, or Note.
// Stored as a single JSON map inside DeviceSettings (no Room DB migration).
//
// Inheritance order (most specific wins):
//   Note -> Folder -> Container -> Space -> OS Default
//
// Stored value semantics for any node:
//   - absent (null): inherit from parent (or OS default for a Space)
//   - LINK_BROWSER_SYSTEM_DEFAULT ("__system__"): explicitly use OS default, overriding any inherited browser
//   - any other non-blank string: platform-specific browserId from BrowserOpener.installedBrowsers()
const val LINK_BROWSER_SYSTEM_DEFAULT = "__system__"

enum class LinkBrowserScope(val prefix: String) {
    SPACE("space"),
    CONTAINER("container"),
    FOLDER("folder"),
    NOTE("note"),
}

// A node's own stored choice.
sealed interface LinkBrowserChoice {
    data object Inherit : LinkBrowserChoice
    data object SystemDefault : LinkBrowserChoice
    data class Browser(val browserId: String) : LinkBrowserChoice
}

class LinkBrowserPreferences(
    private val settings: DeviceSettings,
) {
    private val _overrides = MutableStateFlow(loadMap())
    val overridesFlow: StateFlow<Map<String, String>> = _overrides.asStateFlow()

    fun getRaw(scope: LinkBrowserScope, uuid: String): String? =
        _overrides.value[keyOf(scope, uuid)]

    fun getChoice(scope: LinkBrowserScope, uuid: String): LinkBrowserChoice =
        rawToChoice(getRaw(scope, uuid))

    // Sets the choice for (scope, uuid). Pass Inherit to remove the override.
    // For Space (top of hierarchy), SystemDefault and Inherit are equivalent, so both clear the override.
    fun setChoice(scope: LinkBrowserScope, uuid: String, choice: LinkBrowserChoice) {
        val key = keyOf(scope, uuid)
        val newValue: String? = when (choice) {
            LinkBrowserChoice.Inherit -> null
            LinkBrowserChoice.SystemDefault -> if (scope == LinkBrowserScope.SPACE) null else LINK_BROWSER_SYSTEM_DEFAULT
            is LinkBrowserChoice.Browser -> choice.browserId.takeIf { it.isNotBlank() }
        }
        val updated = _overrides.updateAndGet { current ->
            if (newValue == null) current - key else current + (key to newValue)
        }
        persistMap(updated)
    }

    // Resolves the effective browserId to use for a note (null means OS default).
    fun resolveEffectiveBrowserId(
        noteUuid: String? = null,
        folderUuid: String? = null,
        containerUuid: String? = null,
        spaceUuid: String? = null,
    ): String? = resolveFromMap(
        overrides = _overrides.value,
        noteUuid = noteUuid,
        folderUuid = folderUuid,
        containerUuid = containerUuid,
        spaceUuid = spaceUuid,
    )

    // Resolves what a node would inherit from its ancestors (ignoring the node's own override).
    // Returns null if ancestors resolve to OS default.
    fun resolveInheritedBrowserId(
        scope: LinkBrowserScope,
        folderUuid: String? = null,
        containerUuid: String? = null,
        spaceUuid: String? = null,
    ): String? = when (scope) {
        LinkBrowserScope.SPACE -> null
        LinkBrowserScope.CONTAINER -> resolveFromMap(_overrides.value, spaceUuid = spaceUuid)
        LinkBrowserScope.FOLDER -> resolveFromMap(_overrides.value, containerUuid = containerUuid, spaceUuid = spaceUuid)
        LinkBrowserScope.NOTE -> resolveFromMap(_overrides.value, folderUuid = folderUuid, containerUuid = containerUuid, spaceUuid = spaceUuid)
    }

    private fun loadMap(): Map<String, String> {
        val raw = settings.string(SETTINGS_KEY)?.takeIf { it.isNotBlank() } ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
    }

    private fun persistMap(map: Map<String, String>) {
        val encoded = if (map.isEmpty()) "" else json.encodeToString(map)
        settings.setString(SETTINGS_KEY, encoded)
    }

    companion object {
        private const val SETTINGS_KEY = "link_browsers_v1"
        private val json = Json { ignoreUnknownKeys = true }

        fun keyOf(scope: LinkBrowserScope, uuid: String): String = "${scope.prefix}:$uuid"

        fun rawToChoice(raw: String?): LinkBrowserChoice = when {
            raw.isNullOrBlank() -> LinkBrowserChoice.Inherit
            raw == LINK_BROWSER_SYSTEM_DEFAULT -> LinkBrowserChoice.SystemDefault
            else -> LinkBrowserChoice.Browser(raw)
        }

        // Pure helper so UI composables can resolve from a collected overrides map without re-reading settings.
        fun resolveFromMap(
            overrides: Map<String, String>,
            noteUuid: String? = null,
            folderUuid: String? = null,
            containerUuid: String? = null,
            spaceUuid: String? = null,
        ): String? {
            val chain = listOfNotNull(
                noteUuid?.let { keyOf(LinkBrowserScope.NOTE, it) },
                folderUuid?.let { keyOf(LinkBrowserScope.FOLDER, it) },
                containerUuid?.let { keyOf(LinkBrowserScope.CONTAINER, it) },
                spaceUuid?.let { keyOf(LinkBrowserScope.SPACE, it) },
            )
            for (key in chain) {
                val value = overrides[key]
                if (!value.isNullOrBlank()) {
                    return if (value == LINK_BROWSER_SYSTEM_DEFAULT) null else value
                }
            }
            return null
        }

        fun resolveInheritedFromMap(
            overrides: Map<String, String>,
            scope: LinkBrowserScope,
            folderUuid: String? = null,
            containerUuid: String? = null,
            spaceUuid: String? = null,
        ): String? = when (scope) {
            LinkBrowserScope.SPACE -> null
            LinkBrowserScope.CONTAINER -> resolveFromMap(overrides, spaceUuid = spaceUuid)
            LinkBrowserScope.FOLDER -> resolveFromMap(overrides, containerUuid = containerUuid, spaceUuid = spaceUuid)
            LinkBrowserScope.NOTE -> resolveFromMap(overrides, folderUuid = folderUuid, containerUuid = containerUuid, spaceUuid = spaceUuid)
        }

        fun choiceFromMap(
            overrides: Map<String, String>,
            scope: LinkBrowserScope,
            uuid: String,
        ): LinkBrowserChoice = rawToChoice(overrides[keyOf(scope, uuid)])
    }
}
