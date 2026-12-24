package com.melanoxy.noteelus.feature.capture

import com.melanoxy.noteelus.core.common.appDataDirectoryOverride
import com.melanoxy.noteelus.core.platform.DesktopMediaEditorEngine
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.platform.NoteeManagerImpl
import com.melanoxy.noteelus.feature.capture.data.AutoStartCommandResult
import com.melanoxy.noteelus.feature.capture.data.CaptureNoteWriter
import com.melanoxy.noteelus.feature.capture.data.DesktopAutoStart
import com.melanoxy.noteelus.feature.capture.data.DesktopAutoStartOs
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureBridge
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureCoordinator
import com.melanoxy.noteelus.feature.capture.data.DesktopCapturePlatform
import com.melanoxy.noteelus.feature.capture.data.DesktopWebClipService
import com.melanoxy.noteelus.feature.capture.data.MacLoginItemBridge
import com.melanoxy.noteelus.feature.capture.data.NoOpDesktopCapturePlatform
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.feature.capture.data.WindowsAutoStartRegistryBridge
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopAutoStartTest {

    private lateinit var tempDir: File

    @BeforeTest
    fun setUp() {
        tempDir = Files.createTempDirectory("noteelus-autostart-test-").toFile()
    }

    @AfterTest
    fun tearDown() {
        stopKoin()
        appDataDirectoryOverride = null
        tempDir.deleteRecursively()
    }

    private class FakeMacLoginItemBridge(
        private val available: Boolean,
        var enabled: Boolean = false,
        var failEnable: Boolean = false,
    ) : MacLoginItemBridge {
        var registerCalls = 0
        var unregisterCalls = 0
        override fun isAvailable(): Boolean = available
        override fun isEnabled(): Boolean = enabled
        override fun setEnabled(enabled: Boolean): Boolean {
            if (enabled) {
                registerCalls++
                if (failEnable) return false
                this.enabled = true
            } else {
                unregisterCalls++
                this.enabled = false
            }
            return true
        }
    }

    @Test
    fun macOsLegacyLaunchAgentCreatesEscapedPlistWithAssociatedBundleAndRemovesOnDisable() {
        var exePath = "/Applications/Note & <App>/Contents/MacOS/Noteelus"
        val commands = mutableListOf<List<String>>()
        val autoStart = DesktopAutoStart(
            os = DesktopAutoStartOs.MAC,
            userHome = tempDir,
            executablePathProvider = { exePath },
            environmentEnabled = { true },
            commandRunner = { cmd ->
                commands += cmd
                AutoStartCommandResult(0, "")
            },
            macLoginItemBridge = FakeMacLoginItemBridge(available = false),
        )

        assertTrue(autoStart.isSupported())
        assertFalse(autoStart.isEnabled())

        assertTrue(autoStart.setEnabled(true))
        assertTrue(autoStart.isEnabled())
        assertTrue(autoStart.macLaunchAgentFile.isFile)

        val plist = autoStart.macLaunchAgentFile.readText(Charsets.UTF_8)
        assertTrue(plist.contains("<string>${DesktopAutoStart.MAC_AGENT_LABEL}</string>"))
        assertTrue(plist.contains("<key>AssociatedBundleIdentifiers</key>"))
        assertTrue(plist.contains("<string>${DesktopAutoStart.MAC_BUNDLE_ID}</string>"))
        assertTrue(plist.contains("<string>/Applications/Note &amp; &lt;App&gt;/Contents/MacOS/Noteelus</string>"))
        assertTrue(plist.contains("<string>--background</string>"))
        assertTrue(plist.contains("<key>RunAtLoad</key>\n    <true/>"))
        assertTrue(plist.contains("<key>KeepAlive</key>\n    <false/>"))

        exePath = "/Applications/Noteelus.app/Contents/MacOS/Noteelus"
        autoStart.syncExecutablePathIfEnabled()
        val updatedPlist = autoStart.macLaunchAgentFile.readText(Charsets.UTF_8)
        assertTrue(updatedPlist.contains("<string>/Applications/Noteelus.app/Contents/MacOS/Noteelus</string>"))

        assertTrue(autoStart.setEnabled(false))
        assertFalse(autoStart.isEnabled())
        assertFalse(autoStart.macLaunchAgentFile.exists())
        assertEquals(listOf(listOf("launchctl", "remove", DesktopAutoStart.MAC_AGENT_LABEL)), commands)
    }

    @Test
    fun macOsSmAppServiceMigratesAndRemovesLegacyPlistWithoutRecreatingIt() {
        val commands = mutableListOf<List<String>>()
        val bridge = FakeMacLoginItemBridge(available = true, enabled = false)
        val autoStart = DesktopAutoStart(
            os = DesktopAutoStartOs.MAC,
            userHome = tempDir,
            executablePathProvider = { "/Applications/Noteelus.app/Contents/MacOS/Noteelus" },
            environmentEnabled = { true },
            commandRunner = { cmd ->
                commands += cmd
                AutoStartCommandResult(0, "")
            },
            macLoginItemBridge = bridge,
        )

        // Simulate a legacy plist left behind by an earlier version of Noteelus
        autoStart.macLaunchAgentFile.parentFile.mkdirs()
        autoStart.macLaunchAgentFile.writeText("<plist/>", Charsets.UTF_8)

        assertTrue(autoStart.isEnabled())
        autoStart.syncExecutablePathIfEnabled()

        assertTrue(bridge.enabled)
        assertEquals(1, bridge.registerCalls)
        assertFalse(autoStart.macLaunchAgentFile.exists())
        assertEquals(listOf(listOf("launchctl", "remove", DesktopAutoStart.MAC_AGENT_LABEL)), commands)
        assertTrue(autoStart.isEnabled())

        assertTrue(autoStart.setEnabled(false))
        assertFalse(bridge.enabled)
        assertFalse(autoStart.isEnabled())
        assertFalse(autoStart.macLaunchAgentFile.exists())

        assertTrue(autoStart.setEnabled(true))
        assertTrue(bridge.enabled)
        assertFalse(autoStart.macLaunchAgentFile.exists())
    }

    @Test
    fun windowsRegistryCommandsAddQueryAndDeleteWithBackgroundArg() {
        val commands = mutableListOf<List<String>>()
        var regPresent = false
        val autoStart = DesktopAutoStart(
            os = DesktopAutoStartOs.WINDOWS,
            userHome = tempDir,
            executablePathProvider = { """C:\Program Files\Noteelus\Noteelus.exe""" },
            environmentEnabled = { true },
            commandRunner = { cmd ->
                commands += cmd
                when (cmd.getOrNull(1)) {
                    "add" -> {
                        regPresent = true
                        AutoStartCommandResult(0, "The operation completed successfully.")
                    }
                    "query" -> if (regPresent) {
                        AutoStartCommandResult(0, "    Noteelus    REG_SZ    \"C:\\Program Files\\Noteelus\\Noteelus.exe\" --background")
                    } else {
                        AutoStartCommandResult(1, "ERROR: The system was unable to find the specified registry key or value.")
                    }
                    "delete" -> {
                        regPresent = false
                        AutoStartCommandResult(0, "The operation completed successfully.")
                    }
                    else -> AutoStartCommandResult(1, "")
                }
            },
        )

        assertTrue(autoStart.isSupported())
        assertFalse(autoStart.isEnabled())

        assertTrue(autoStart.setEnabled(true))
        assertTrue(autoStart.isEnabled())
        assertEquals(
            listOf(
                "reg.exe",
                "add",
                DesktopAutoStart.WIN_RUN_KEY,
                "/v",
                DesktopAutoStart.WIN_VALUE_NAME,
                "/t",
                "REG_SZ",
                "/d",
                "\"C:\\Program Files\\Noteelus\\Noteelus.exe\" --background",
                "/f",
            ),
            commands[1],
        )

        assertTrue(autoStart.setEnabled(false))
        assertFalse(autoStart.isEnabled())
        assertEquals(
            listOf("reg.exe", "delete", DesktopAutoStart.WIN_RUN_KEY, "/v", DesktopAutoStart.WIN_VALUE_NAME, "/f"),
            commands[3],
        )
    }

    @Test
    fun linuxXdgDesktopFileCreatesAndDeletes() {
        val autoStart = DesktopAutoStart(
            os = DesktopAutoStartOs.LINUX,
            userHome = tempDir,
            executablePathProvider = { "/opt/noteelus/bin/Noteelus" },
            environmentEnabled = { true },
        )

        assertTrue(autoStart.isSupported())
        assertFalse(autoStart.isEnabled())

        assertTrue(autoStart.setEnabled(true))
        assertTrue(autoStart.isEnabled())
        val content = autoStart.linuxDesktopFile.readText(Charsets.UTF_8)
        assertTrue(content.contains("Exec=\"/opt/noteelus/bin/Noteelus\" --background"))
        assertTrue(content.contains("X-GNOME-Autostart-enabled=true"))

        assertTrue(autoStart.setEnabled(false))
        assertFalse(autoStart.isEnabled())
        assertFalse(autoStart.linuxDesktopFile.exists())
    }

    @Test
    fun disabledEnvironmentDoesNothingAndReturnsFalse() {
        val autoStart = DesktopAutoStart(
            os = DesktopAutoStartOs.MAC,
            userHome = tempDir,
            executablePathProvider = { "/Applications/Noteelus.app/Contents/MacOS/Noteelus" },
            environmentEnabled = { false },
        )

        assertFalse(autoStart.isSupported())
        assertFalse(autoStart.isEnabled())
        assertFalse(autoStart.setEnabled(true))
        assertFalse(autoStart.macLaunchAgentFile.exists())
    }

    @Test
    fun enablingLaunchAtStartupAlsoEnablesTrayAndPersistsSnapshot() {
        appDataDirectoryOverride = tempDir
        val database = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val storage = object : FileStorageManager {
            override fun getStoragePath(): String = tempDir.absolutePath
            override suspend fun saveFile(fileName: String, data: ByteArray): String = File(tempDir, fileName).absolutePath
            override suspend fun saveFileNamed(fileName: String, data: ByteArray): String = File(tempDir, fileName).absolutePath
            override suspend fun readFile(filePath: String): ByteArray? = null
            override suspend fun deleteFile(filePath: String): Boolean = false
            override suspend fun fileExists(filePath: String): Boolean = false
            override fun appendToCrashLog(entry: String) = Unit
        }
        val repository = NoteRepositoryImp(
            database.folderDao(),
            database.noteDao(),
            database.explorerOrderDao(),
            database.trashDao(),
            database.containerDao(),
            scope,
            fileStorageManager = storage,
        )
        val noteFiles = NoteFiles(storage, database)
        val noteWriter = CaptureNoteWriter(repository, noteFiles, vault = null, appLock = null)
        val deviceSettings = InMemoryDeviceSettings()
        val platform = NoOpDesktopCapturePlatform
        val webClipService = DesktopWebClipService(platform, noteWriter)
        val noteeManager: NoteeManager = NoteeManagerImpl()
        val mediaEditorEngine: MediaEditorEngine = DesktopMediaEditorEngine()

        stopKoin()
        val koinApp = startKoin {
            modules(
                module {
                    single<DesktopCapturePlatform> { platform }
                    single<DeviceSettings> { deviceSettings }
                    single<NoteRepository> { repository }
                    single { noteWriter }
                    single { webClipService }
                    single<NoteeManager> { noteeManager }
                    single<FileStorageManager> { storage }
                    single<MediaEditorEngine> { mediaEditorEngine }
                },
            )
        }

        val autoStart = DesktopAutoStart(
            os = DesktopAutoStartOs.MAC,
            userHome = tempDir,
            executablePathProvider = { "/Applications/Noteelus.app/Contents/MacOS/Noteelus" },
            environmentEnabled = { true },
            commandRunner = { AutoStartCommandResult(0, "") },
            macLoginItemBridge = FakeMacLoginItemBridge(available = true),
        )
        val coordinator = DesktopCaptureCoordinator(
            koin = koinApp.koin,
            scope = scope,
            onOpenMainWindow = {},
            onOpenSettings = {},
            onQuitApp = {},
            autoStart = autoStart,
        )
        try {
            coordinator.setTrayEnabled(false)
            assertFalse(coordinator.settings.trayEnabled)

            coordinator.setLaunchAtStartup(true)

            assertTrue(autoStart.isEnabled())
            assertTrue(coordinator.settings.launchAtStartup)
            assertTrue(coordinator.settings.trayEnabled)
            assertTrue(deviceSettings.boolean("desktop.autostart.enabled") == true)
            assertTrue(DesktopCaptureBridge.settingsFlow.value.launchAtStartup)
            assertTrue(DesktopCaptureBridge.settingsFlow.value.trayEnabled)

            coordinator.setLaunchAtStartup(false)

            assertFalse(autoStart.isEnabled())
            assertFalse(coordinator.settings.launchAtStartup)
            assertFalse(DesktopCaptureBridge.settingsFlow.value.launchAtStartup)
        } finally {
            coordinator.stop()
            scope.cancel()
            database.close()
        }
    }

    @Test
    fun windowsRegistryBridgeTogglesAutostartWithoutSpawningRegExe() {
        val commands = mutableListOf<List<String>>()
        var storedCommand: String? = null
        val registryBridge = object : WindowsAutoStartRegistryBridge {
            override fun isAvailable(): Boolean = true
            override fun isEnabled(): Boolean = storedCommand != null
            override fun setEnabled(commandLine: String): Boolean {
                storedCommand = commandLine
                return true
            }
            override fun clear(): Boolean {
                storedCommand = null
                return true
            }
        }
        val autoStart = DesktopAutoStart(
            os = DesktopAutoStartOs.WINDOWS,
            userHome = tempDir,
            executablePathProvider = { "C:\\Program Files\\Noteelus\\Noteelus.exe" },
            environmentEnabled = { true },
            commandRunner = { cmd ->
                commands += cmd
                AutoStartCommandResult(0, "")
            },
            windowsRegistryBridge = registryBridge,
        )

        assertFalse(autoStart.isEnabled())
        assertTrue(autoStart.setEnabled(true))
        assertTrue(autoStart.isEnabled())
        assertEquals("\"C:\\Program Files\\Noteelus\\Noteelus.exe\" --background", storedCommand)

        assertTrue(autoStart.setEnabled(false))
        assertFalse(autoStart.isEnabled())
        assertEquals(emptyList(), commands)
    }

    @Test
    fun linuxAutostartRespectsXdgConfigHomeAndEscapesPath() {
        val xdgConfig = File(tempDir, "custom-config")
        val autoStart = DesktopAutoStart(
            os = DesktopAutoStartOs.LINUX,
            userHome = tempDir,
            xdgConfigHomeEnv = xdgConfig.absolutePath,
            executablePathProvider = { "/home/user/Apps/Noteelus \"v1\".AppImage" },
            environmentEnabled = { true },
        )

        assertEquals(File(xdgConfig, "autostart/noteelus.desktop"), autoStart.linuxDesktopFile)
        assertTrue(autoStart.setEnabled(true))
        assertTrue(autoStart.isEnabled())
        val content = autoStart.linuxDesktopFile.readText(Charsets.UTF_8)
        assertTrue("""Exec="/home/user/Apps/Noteelus \"v1\".AppImage" --background""" in content)
        assertTrue("Icon=noteelus" in content)
        assertTrue(autoStart.setEnabled(false))
        assertFalse(autoStart.isEnabled())
    }

    @Test
    fun shouldCloseToTrayIsFalseWhenTrayIsNotInstalled() {
        appDataDirectoryOverride = tempDir
        val database = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val storage = object : FileStorageManager {
            override fun getStoragePath(): String = tempDir.absolutePath
            override suspend fun saveFile(fileName: String, data: ByteArray): String = File(tempDir, fileName).absolutePath
            override suspend fun saveFileNamed(fileName: String, data: ByteArray): String = File(tempDir, fileName).absolutePath
            override suspend fun readFile(filePath: String): ByteArray? = null
            override suspend fun deleteFile(filePath: String): Boolean = false
            override suspend fun fileExists(filePath: String): Boolean = false
            override fun appendToCrashLog(entry: String) = Unit
        }
        val repository = NoteRepositoryImp(
            database.folderDao(),
            database.noteDao(),
            database.explorerOrderDao(),
            database.trashDao(),
            database.containerDao(),
            scope,
            fileStorageManager = storage,
        )
        val noteFiles = NoteFiles(storage, database)
        val noteWriter = CaptureNoteWriter(repository, noteFiles, vault = null, appLock = null)
        val deviceSettings = InMemoryDeviceSettings()
        val platform = NoOpDesktopCapturePlatform
        val webClipService = DesktopWebClipService(platform, noteWriter)
        val noteeManager: NoteeManager = NoteeManagerImpl()
        val mediaEditorEngine: MediaEditorEngine = DesktopMediaEditorEngine()

        stopKoin()
        val koinApp = startKoin {
            modules(
                module {
                    single<DesktopCapturePlatform> { platform }
                    single<DeviceSettings> { deviceSettings }
                    single<NoteRepository> { repository }
                    single { noteWriter }
                    single { webClipService }
                    single<NoteeManager> { noteeManager }
                    single<FileStorageManager> { storage }
                    single<MediaEditorEngine> { mediaEditorEngine }
                },
            )
        }
        val coordinator = DesktopCaptureCoordinator(
            koin = koinApp.koin,
            scope = scope,
            onOpenMainWindow = {},
            onOpenSettings = {},
            onQuitApp = {},
            autoStart = DesktopAutoStart(os = DesktopAutoStartOs.LINUX, userHome = tempDir, environmentEnabled = { false }),
        )
        try {
            coordinator.settings.trayEnabled = true
            coordinator.settings.closeToTray = true
            assertFalse(coordinator.shouldCloseToTray())
        } finally {
            coordinator.stop()
            scope.cancel()
            database.close()
        }
    }
}
