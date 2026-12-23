package com.melanoxy.noteelus.data.services

import androidx.compose.ui.platform.UriHandler
import com.melanoxy.noteelus.core.common.resolveAppDataDirectory
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.model.spacesTreeOf
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.platform.DesktopBrowserOpener
import com.melanoxy.noteelus.core.platform.InstalledBrowser
import com.melanoxy.noteelus.core.platform.LinkBrowserChoice
import com.melanoxy.noteelus.core.platform.LinkBrowserPreferences
import com.melanoxy.noteelus.core.platform.LinkBrowserScope
import com.melanoxy.noteelus.core.platform.isWebUrl
import com.melanoxy.noteelus.ui.screens.composition.NoteeUriHandler
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LinkBrowserPreferencesTest {

    @Test
    fun inheritanceChainNoteFolderContainerSpaceAndSystemDefaultOverride() {
        val settings = InMemoryDeviceSettings()
        val prefs = LinkBrowserPreferences(settings)

        // Nothing set -> OS default (null)
        assertNull(prefs.resolveEffectiveBrowserId("n1", "f1", "c1", "s1"))

        // Space sets Chrome -> Container, Folder, Note all inherit Chrome
        prefs.setChoice(LinkBrowserScope.SPACE, "s1", LinkBrowserChoice.Browser("com.google.Chrome"))
        assertEquals("com.google.Chrome", prefs.resolveEffectiveBrowserId("n1", "f1", "c1", "s1"))
        assertEquals("com.google.Chrome", prefs.resolveInheritedBrowserId(LinkBrowserScope.CONTAINER, spaceUuid = "s1"))
        assertEquals("com.google.Chrome", prefs.resolveInheritedBrowserId(LinkBrowserScope.NOTE, folderUuid = "f1", containerUuid = "c1", spaceUuid = "s1"))

        // Container overrides with Firefox -> Folder and Note inherit Firefox
        prefs.setChoice(LinkBrowserScope.CONTAINER, "c1", LinkBrowserChoice.Browser("org.mozilla.firefox"))
        assertEquals("org.mozilla.firefox", prefs.resolveEffectiveBrowserId("n1", "f1", "c1", "s1"))
        assertEquals("org.mozilla.firefox", prefs.resolveInheritedBrowserId(LinkBrowserScope.FOLDER, containerUuid = "c1", spaceUuid = "s1"))

        // Folder overrides with Safari -> Note inherits Safari
        prefs.setChoice(LinkBrowserScope.FOLDER, "f1", LinkBrowserChoice.Browser("com.apple.Safari"))
        assertEquals("com.apple.Safari", prefs.resolveEffectiveBrowserId("n1", "f1", "c1", "s1"))

        // Note explicitly overrides back to SystemDefault -> resolves to null despite ancestors
        prefs.setChoice(LinkBrowserScope.NOTE, "n1", LinkBrowserChoice.SystemDefault)
        assertNull(prefs.resolveEffectiveBrowserId("n1", "f1", "c1", "s1"))
        assertEquals(LinkBrowserChoice.SystemDefault, prefs.getChoice(LinkBrowserScope.NOTE, "n1"))

        // Note switches back to Inherit -> inherits Safari from Folder again
        prefs.setChoice(LinkBrowserScope.NOTE, "n1", LinkBrowserChoice.Inherit)
        assertEquals("com.apple.Safari", prefs.resolveEffectiveBrowserId("n1", "f1", "c1", "s1"))

        // Persists across a fresh LinkBrowserPreferences instance reading the same DeviceSettings
        val reloaded = LinkBrowserPreferences(settings)
        assertEquals("com.apple.Safari", reloaded.resolveEffectiveBrowserId("n1", "f1", "c1", "s1"))
        assertEquals("org.mozilla.firefox", reloaded.resolveEffectiveBrowserId(containerUuid = "c1", spaceUuid = "s1"))
        assertEquals("com.google.Chrome", reloaded.resolveEffectiveBrowserId(spaceUuid = "s1"))
    }

    @Test
    fun spacesTreeAncestryResolvesNoteFolderContainerAndSpaceUuids() {
        val space = SpaceEntity(id = 1, name = "Work", uuid = "space-work")
        val container = ContainerEntity(id = 10, name = "Projects", uuid = "container-proj", spaceId = 1)
        val folderInContainer = FolderEntity(id = 20, name = "API", uuid = "folder-api", containerId = 10, spaceId = 1)
        val rootFolder = FolderEntity(id = 21, name = "Inbox", uuid = "folder-inbox", containerId = null, spaceId = 1)
        val noteInFolder = NoteEntity(id = 100, folderId = 20, containerId = null, title = "Spec", content = "", uuid = "note-spec")
        val noteDirectInContainer = NoteEntity(id = 101, folderId = null, containerId = 10, title = "Overview", content = "", uuid = "note-overview")
        val noteInRootFolder = NoteEntity(id = 102, folderId = 21, containerId = null, title = "Todo", content = "", uuid = "note-todo")

        val tree = spacesTreeOf(
            spaces = listOf(space),
            containers = listOf(container),
            folders = listOf(folderInContainer, rootFolder),
            notes = listOf(noteInFolder, noteDirectInContainer, noteInRootFolder),
        )

        val a1 = tree.ancestryForNoteId(100)
        assertEquals("note-spec", a1?.noteUuid)
        assertEquals("folder-api", a1?.folderUuid)
        assertEquals("container-proj", a1?.containerUuid)
        assertEquals("space-work", a1?.spaceUuid)

        val a2 = tree.ancestryForNoteId(101)
        assertEquals("note-overview", a2?.noteUuid)
        assertNull(a2?.folderUuid)
        assertEquals("container-proj", a2?.containerUuid)
        assertEquals("space-work", a2?.spaceUuid)

        val a3 = tree.ancestryForNoteId(102)
        assertEquals("note-todo", a3?.noteUuid)
        assertEquals("folder-inbox", a3?.folderUuid)
        assertNull(a3?.containerUuid)
        assertEquals("space-work", a3?.spaceUuid)
    }

    @Test
    fun isWebUrlFiltersOnlyHttpAndHttps() {
        assertTrue(isWebUrl("https://example.com/path"))
        assertTrue(isWebUrl("HTTP://EXAMPLE.COM"))
        assertFalse(isWebUrl("mailto:test@example.com"))
        assertFalse(isWebUrl("tel:+33123456789"))
        assertFalse(isWebUrl("noteelus://note/123"))
    }

    @Test
    fun noteeUriHandlerPrefersCustomBrowserAndFallsBackToPlatform() {
        val platformOpened = mutableListOf<String>()
        val platformHandler = object : UriHandler {
            override fun openUri(uri: String) {
                platformOpened += uri
            }
        }
        val customOpened = mutableListOf<String>()
        val handler = NoteeUriHandler(platformHandler) { uri ->
            if (uri.contains("custom")) {
                customOpened += uri
                true
            } else {
                false
            }
        }

        handler.openUri("https://custom.example.com")
        handler.openUri("https://default.example.com")

        assertEquals(listOf("https://custom.example.com"), customOpened)
        assertEquals(listOf("https://default.example.com"), platformOpened)
    }

    @Test
    fun desktopParsersExtractBrowsersCleanly() {
        val macOutput = """
            com.apple.Safari	Safari
            org.mozilla.firefox	Firefox
            com.apple.Safari	Safari
            company.thebrowser.Browser	Arc
        """.trimIndent()
        val macBrowsers = DesktopBrowserOpener.parseMacOsJxaOutput(macOutput)
        assertEquals(
            listOf(
                InstalledBrowser("company.thebrowser.Browser", "Arc"),
                InstalledBrowser("org.mozilla.firefox", "Firefox"),
                InstalledBrowser("com.apple.Safari", "Safari"),
            ),
            macBrowsers,
        )

        val winOutput = """
            HKEY_LOCAL_MACHINE\SOFTWARE\Clients\StartMenuInternet\Google Chrome
                (Default)    REG_SZ    Google Chrome

            HKEY_LOCAL_MACHINE\SOFTWARE\Clients\StartMenuInternet\Google Chrome\shell\open\command
                (Default)    REG_SZ    "C:\Program Files\Google\Chrome\Application\chrome.exe"

            HKEY_LOCAL_MACHINE\SOFTWARE\Clients\StartMenuInternet\FIREFOX.EXE
                (Default)    REG_SZ    Mozilla Firefox

            HKEY_LOCAL_MACHINE\SOFTWARE\Clients\StartMenuInternet\FIREFOX.EXE\shell\open\command
                (Default)    REG_SZ    "C:\Program Files\Mozilla Firefox\firefox.exe"
        """.trimIndent()
        val winBrowsers = DesktopBrowserOpener.parseWindowsRegistryOutput(winOutput) { true }
        assertEquals(
            listOf(
                InstalledBrowser("""C:\Program Files\Google\Chrome\Application\chrome.exe""", "Google Chrome"),
                InstalledBrowser("""C:\Program Files\Mozilla Firefox\firefox.exe""", "Mozilla Firefox"),
            ),
            winBrowsers,
        )

        val linuxDesktop = """
            [Desktop Entry]
            Name=Firefox
            Exec=firefox %u
            MimeType=text/html;x-scheme-handler/http;x-scheme-handler/https;
        """.trimIndent()
        assertEquals(
            InstalledBrowser("firefox.desktop", "Firefox"),
            DesktopBrowserOpener.parseLinuxDesktopEntry("firefox.desktop", linuxDesktop),
        )

        val hiddenLinuxDesktop = """
            [Desktop Entry]
            Name=Hidden Browser
            NoDisplay=true
            MimeType=x-scheme-handler/https;
        """.trimIndent()
        assertNull(DesktopBrowserOpener.parseLinuxDesktopEntry("hidden.desktop", hiddenLinuxDesktop))
    }

    @Test
    fun linuxAppDataDirectoryRespectsXdgDataHome() {
        val xdgRoot = kotlin.io.path.createTempDirectory("noteelus-xdg-data").toFile()
        try {
            val resolved = resolveAppDataDirectory(
                osName = "Linux",
                appDataEnv = null,
                userHome = "/home/tester",
                xdgDataHomeEnv = xdgRoot.absolutePath,
            )
            assertEquals(java.io.File(xdgRoot, "Noteelus"), resolved)
            assertTrue(resolved.isDirectory)

            val fallback = resolveAppDataDirectory(
                osName = "Linux",
                appDataEnv = null,
                userHome = xdgRoot.absolutePath,
                xdgDataHomeEnv = "relative/path",
            )
            assertEquals(java.io.File(xdgRoot, ".local/share/Noteelus"), fallback)
        } finally {
            xdgRoot.deleteRecursively()
        }
    }
}
