package com.melanoxy.noteelus.ui.components.items.menu

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.platform.InstalledBrowser
import com.melanoxy.noteelus.core.platform.LinkBrowserChoice
import com.melanoxy.noteelus.core.platform.LinkBrowserPreferences
import com.melanoxy.noteelus.core.platform.LinkBrowserScope
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Browser
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.link_browser_inherit
import com.melanoxy.noteelus.core.resources.link_browser_menu
import com.melanoxy.noteelus.core.resources.link_browser_system_default
import com.melanoxy.noteelus.core.resources.link_browser_unavailable
import org.jetbrains.compose.resources.stringResource

// Shared "Link browser" submenu for Spaces, Containers, Folders, and Notes.
// Returns null when no browsers are installed on this device and no override is set.
@Composable
fun linkBrowserSubMenu(
    scope: LinkBrowserScope,
    nodeUuid: String,
    installedBrowsers: List<InstalledBrowser>,
    overrides: Map<String, String>,
    folderUuid: String? = null,
    containerUuid: String? = null,
    spaceUuid: String? = null,
    onSelect: (LinkBrowserChoice) -> Unit,
): NoteeMenuEntry.SubMenu? {
    val currentChoice = LinkBrowserPreferences.choiceFromMap(overrides, scope, nodeUuid)
    val inheritedBrowserId = LinkBrowserPreferences.resolveInheritedFromMap(
        overrides = overrides,
        scope = scope,
        folderUuid = folderUuid,
        containerUuid = containerUuid,
        spaceUuid = spaceUuid,
    )
    if (installedBrowsers.isEmpty() && currentChoice is LinkBrowserChoice.Inherit && inheritedBrowserId == null) {
        return null
    }

    val systemDefaultLabel = stringResource(Res.string.link_browser_system_default)
    val accent = Notee.colors.accent

    fun checkIcon(selected: Boolean) = if (selected) Icons.Filled.Check else null
    fun checkTint(selected: Boolean) = if (selected) accent else null

    val entries = buildList<NoteeMenuEntry> {
        if (scope == LinkBrowserScope.SPACE || inheritedBrowserId == null) {
            val isDefaultSelected = currentChoice is LinkBrowserChoice.Inherit || currentChoice is LinkBrowserChoice.SystemDefault
            add(
                NoteeMenuEntry.Action(
                    label = systemDefaultLabel,
                    icon = checkIcon(isDefaultSelected),
                    iconTint = checkTint(isDefaultSelected),
                    onClick = { onSelect(LinkBrowserChoice.Inherit) },
                )
            )
        } else {
            val inheritedName = installedBrowsers.firstOrNull { it.id == inheritedBrowserId }?.displayName ?: inheritedBrowserId
            val isInheritSelected = currentChoice is LinkBrowserChoice.Inherit
            val isSystemSelected = currentChoice is LinkBrowserChoice.SystemDefault
            add(
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.link_browser_inherit, inheritedName),
                    icon = checkIcon(isInheritSelected),
                    iconTint = checkTint(isInheritSelected),
                    onClick = { onSelect(LinkBrowserChoice.Inherit) },
                )
            )
            add(
                NoteeMenuEntry.Action(
                    label = systemDefaultLabel,
                    icon = checkIcon(isSystemSelected),
                    iconTint = checkTint(isSystemSelected),
                    onClick = { onSelect(LinkBrowserChoice.SystemDefault) },
                )
            )
        }

        val selectedBrowserId = (currentChoice as? LinkBrowserChoice.Browser)?.browserId
        val missingSelectedBrowser = selectedBrowserId != null && installedBrowsers.none { it.id == selectedBrowserId }

        if (installedBrowsers.isNotEmpty() || missingSelectedBrowser) {
            add(NoteeMenuEntry.Divider)
        }

        if (missingSelectedBrowser && selectedBrowserId != null) {
            add(
                NoteeMenuEntry.Action(
                    label = stringResource(Res.string.link_browser_unavailable, selectedBrowserId),
                    icon = Icons.Filled.Check,
                    iconTint = accent,
                    isEnabled = false,
                    onClick = {},
                )
            )
        }

        installedBrowsers.forEach { browser ->
            val selected = selectedBrowserId == browser.id
            add(
                NoteeMenuEntry.Action(
                    label = browser.displayName,
                    icon = checkIcon(selected),
                    iconTint = checkTint(selected),
                    onClick = { onSelect(LinkBrowserChoice.Browser(browser.id)) },
                )
            )
        }
    }

    return NoteeMenuEntry.SubMenu(
        label = stringResource(Res.string.link_browser_menu),
        icon = ActionbarIconPack.Browser,
        entries = entries,
    )
}
