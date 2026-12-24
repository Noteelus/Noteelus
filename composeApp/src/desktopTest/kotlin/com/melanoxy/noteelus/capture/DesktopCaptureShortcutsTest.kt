package com.melanoxy.noteelus.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.feature.capture.data.CaptureAudioSource
import com.melanoxy.noteelus.feature.capture.data.CaptureDestinationKind
import com.melanoxy.noteelus.core.platform.CaptureShortcutAction
import com.melanoxy.noteelus.feature.capture.data.CaptureVideoFormat
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureBridge
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureController
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureSettings
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureSettingsSnapshot
import com.melanoxy.noteelus.feature.capture.data.DesktopGlobalHotkeyRegistry
import com.melanoxy.noteelus.feature.capture.data.SingleKeyHotkeyStack
import com.melanoxy.noteelus.feature.capture.data.mapShortcutCharToJvm
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.ui.screens.settings.CaptureSettingsSection
import com.melanoxy.noteelus.ui.screens.settings.mapComposeKeyToJvm
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.capture_settings_audio_both
import com.melanoxy.noteelus.core.resources.capture_settings_audio_mic
import com.melanoxy.noteelus.core.resources.capture_settings_audio_system
import com.melanoxy.noteelus.core.resources.capture_settings_shortcut_recording
import com.melanoxy.noteelus.core.resources.capture_settings_shortcuts_title
import com.melanoxy.noteelus.core.resources.capture_settings_silent_save
import com.melanoxy.noteelus.core.resources.capture_settings_video_audio
import com.melanoxy.noteelus.core.resources.capture_shortcut_ocr
import org.jetbrains.compose.resources.getString
import java.awt.Component
import java.awt.event.KeyEvent
import java.io.File
import java.util.Locale
import javax.swing.JPanel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopCaptureShortcutsTest {

    @Test
    fun formatShortcutLabelUsesMacControlOrderAndWindowsAltOrder() {
        assertEquals(
            "⌃⇧4",
            DesktopGlobalHotkeyRegistry.formatShortcutLabel(
                KeyEvent.VK_4,
                CaptureShortcutAction.MOD_CTRL or CaptureShortcutAction.MOD_SHIFT,
                isMac = true,
            ),
        )
        assertEquals(
            "⌃⌥⇧⌘K",
            DesktopGlobalHotkeyRegistry.formatShortcutLabel(
                KeyEvent.VK_K,
                CaptureShortcutAction.MOD_CTRL or
                    CaptureShortcutAction.MOD_ALT or
                    CaptureShortcutAction.MOD_SHIFT or
                    CaptureShortcutAction.MOD_PRIMARY,
                isMac = true,
            ),
        )
        assertEquals(
            "Ctrl+Alt+Shift+4",
            DesktopGlobalHotkeyRegistry.formatShortcutLabel(
                KeyEvent.VK_4,
                CaptureShortcutAction.MOD_PRIMARY or
                    CaptureShortcutAction.MOD_ALT or
                    CaptureShortcutAction.MOD_SHIFT,
                isMac = false,
            ),
        )
    }

    @Test
    fun defaultCaptureShortcutsAvoidMacNativeAndBrowserConflicts() {
        val macSettings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = true)
        val macSnap = macSettings.toSnapshot(0, emptyList())
        val byActionMac = macSnap.shortcuts.associate { it.action to it.displayLabel }
        assertEquals("⌃⇧2", byActionMac[CaptureShortcutAction.SCREENSHOT_AREA])
        assertEquals("⌃⇧3", byActionMac[CaptureShortcutAction.SCROLL_SCREENSHOT])
        assertEquals("⌃⇧4", byActionMac[CaptureShortcutAction.VIDEO_CAPTURE])
        assertEquals("⌃⇧O", byActionMac[CaptureShortcutAction.OCR_CAPTURE])
        assertEquals("⌃⇧N", byActionMac[CaptureShortcutAction.TEXT_CAPTURE])
        assertEquals("⌃⇧W", byActionMac[CaptureShortcutAction.WEBCLIP])
        assertEquals("⌃⇧V", byActionMac[CaptureShortcutAction.CLIPBOARD_HISTORY])
        assertFalse(byActionMac.values.any { it.contains("⌘") })

        val winSettings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = false)
        val winSnap = winSettings.toSnapshot(0, emptyList())
        val byActionWin = winSnap.shortcuts.associate { it.action to it.displayLabel }
        assertEquals("Ctrl+Alt+Shift+2", byActionWin[CaptureShortcutAction.SCREENSHOT_AREA])
        assertEquals("Ctrl+Alt+Shift+4", byActionWin[CaptureShortcutAction.VIDEO_CAPTURE])
        assertEquals("Ctrl+Alt+Shift+O", byActionWin[CaptureShortcutAction.OCR_CAPTURE])
        assertEquals("Ctrl+Alt+Shift+V", byActionWin[CaptureShortcutAction.CLIPBOARD_HISTORY])
    }

    @Test
    fun migratesV1DefaultBindingsWhilePreservingCustomUserShortcuts() {
        val raw = InMemoryDeviceSettings()
        // Simulate legacy v1 persistence: VIDEO_CAPTURE kept default Cmd+Shift+4, WEBCLIP customized to Cmd+Opt+K
        raw.setInt("capture.shortcut.video_capture.keyCode", KeyEvent.VK_4)
        raw.setInt("capture.shortcut.video_capture.mods", CaptureShortcutAction.LEGACY_V1_DEFAULT_MODS)
        raw.setInt("capture.shortcut.webclip.keyCode", KeyEvent.VK_K)
        raw.setInt(
            "capture.shortcut.webclip.mods",
            CaptureShortcutAction.MOD_PRIMARY or CaptureShortcutAction.MOD_ALT,
        )

        val migrated = DesktopCaptureSettings(raw, isMacOs = true)
        val snap = migrated.toSnapshot(0, emptyList()).shortcuts.associateBy { it.action }

        assertEquals("⌃⇧4", snap[CaptureShortcutAction.VIDEO_CAPTURE]?.displayLabel)
        assertEquals("⌥⌘K", snap[CaptureShortcutAction.WEBCLIP]?.displayLabel)
    }

    @Test
    fun mapsAzertyNumpadAndFunctionKeysForRecordingAndMacHotkeys() {
        assertEquals(KeyEvent.VK_A, mapComposeKeyToJvm(Key.A))
        assertEquals(KeyEvent.VK_Z, mapComposeKeyToJvm(Key.Z))
        assertEquals(KeyEvent.VK_0, mapComposeKeyToJvm(Key.Zero))
        assertEquals(KeyEvent.VK_9, mapComposeKeyToJvm(Key.Nine))
        assertEquals(KeyEvent.VK_4, mapComposeKeyToJvm(Key.NumPad4))
        assertEquals(KeyEvent.VK_F1, mapComposeKeyToJvm(Key.F1))
        assertEquals(KeyEvent.VK_F8, mapComposeKeyToJvm(Key.F8))
        assertEquals(KeyEvent.VK_F12, mapComposeKeyToJvm(Key.F12))
        assertEquals(KeyEvent.VK_SPACE, mapComposeKeyToJvm(Key.Spacebar))

        // French AZERTY top-row unshifted characters
        val azertyExpected = listOf(
            '&' to KeyEvent.VK_1,
            'é' to KeyEvent.VK_2,
            '"' to KeyEvent.VK_3,
            '\'' to KeyEvent.VK_4,
            '(' to KeyEvent.VK_5,
            '§' to KeyEvent.VK_6,
            'è' to KeyEvent.VK_7,
            '!' to KeyEvent.VK_8,
            'ç' to KeyEvent.VK_9,
            'à' to KeyEvent.VK_0,
        )
        azertyExpected.forEach { (ch, expectedVk) ->
            assertEquals(expectedVk, mapShortcutCharToJvm(ch))
            assertEquals(expectedVk, mapComposeKeyToJvm(Key.Unknown, ch.code))
        }

        // AWT fallback resolution including VK_UNDEFINED + extendedKeyCode
        val dummy: Component = JPanel()
        listOf('é' to KeyEvent.VK_2, 'è' to KeyEvent.VK_7, 'ç' to KeyEvent.VK_9, 'à' to KeyEvent.VK_0).forEach { (ch, expectedVk) ->
            val ext = 0x01000000 or ch.code
            val awtEv = KeyEvent(
                dummy,
                KeyEvent.KEY_PRESSED,
                0L,
                KeyEvent.CTRL_DOWN_MASK,
                KeyEvent.VK_UNDEFINED,
                KeyEvent.CHAR_UNDEFINED,
                KeyEvent.KEY_LOCATION_STANDARD,
            )
            // Reflectively set extendedKeyCode if needed via subclass or test via keyChar fallback too
            assertEquals(expectedVk, mapShortcutCharToJvm((ext and 0x00FFFFFF).toChar()))
            assertEquals(KeyEvent.VK_F8, DesktopGlobalHotkeyRegistry.resolveAwtShortcutKeyCode(
                KeyEvent(dummy, KeyEvent.KEY_PRESSED, 0L, 0, KeyEvent.VK_F8, KeyEvent.CHAR_UNDEFINED)
            ))
            assertEquals(KeyEvent.VK_4, DesktopGlobalHotkeyRegistry.resolveAwtShortcutKeyCode(
                KeyEvent(dummy, KeyEvent.KEY_PRESSED, 0L, 0, KeyEvent.VK_NUMPAD4, '4')
            ))
            assertEquals(expectedVk, DesktopGlobalHotkeyRegistry.resolveAwtShortcutKeyCode(
                object : KeyEvent(dummy, KEY_PRESSED, 0L, CTRL_DOWN_MASK, VK_UNDEFINED, CHAR_UNDEFINED) {
                    override fun getExtendedKeyCode(): Int = ext
                }
            ))
            assertNull(awtEv.keyChar.takeIf { it != KeyEvent.CHAR_UNDEFINED }?.let(::mapShortcutCharToJvm))
        }

        // Mac virtual key codes for function keys & Space
        assertEquals(0x31, DesktopGlobalHotkeyRegistry.jvmKeyCodeToMacVk(KeyEvent.VK_SPACE))
        listOf(
            KeyEvent.VK_F1 to 0x7A,
            KeyEvent.VK_F2 to 0x78,
            KeyEvent.VK_F3 to 0x63,
            KeyEvent.VK_F4 to 0x76,
            KeyEvent.VK_F5 to 0x60,
            KeyEvent.VK_F6 to 0x61,
            KeyEvent.VK_F7 to 0x62,
            KeyEvent.VK_F8 to 0x64,
            KeyEvent.VK_F9 to 0x65,
            KeyEvent.VK_F10 to 0x6D,
            KeyEvent.VK_F11 to 0x67,
            KeyEvent.VK_F12 to 0x6F,
        ).forEach { (jvmCode, macVk) ->
            assertEquals(macVk, DesktopGlobalHotkeyRegistry.jvmKeyCodeToMacVk(jvmCode))
        }
    }

    @Test
    fun savingDuplicateShortcutDisablesConflictingAction() {
        val settings = DesktopCaptureSettings(InMemoryDeviceSettings(), isMacOs = true)
        val ocrMods = CaptureShortcutAction.OCR_CAPTURE.defaultModifiersMask(isMacOs = true)
        val ocrKey = CaptureShortcutAction.OCR_CAPTURE.defaultKeyCode
        assertTrue(settings.isShortcutEnabled(CaptureShortcutAction.OCR_CAPTURE))

        // Assign Screenshot Area to the exact same key+modifiers as OCR Capture
        settings.setShortcut(CaptureShortcutAction.SCREENSHOT_AREA, enabled = true, keyCode = ocrKey, modifiersMask = ocrMods)

        assertTrue(settings.isShortcutEnabled(CaptureShortcutAction.SCREENSHOT_AREA))
        assertEquals(ocrKey, settings.shortcutKeyCode(CaptureShortcutAction.SCREENSHOT_AREA))
        assertEquals(ocrMods, settings.shortcutModifiers(CaptureShortcutAction.SCREENSHOT_AREA))
        assertFalse(settings.isShortcutEnabled(CaptureShortcutAction.OCR_CAPTURE))
    }

    @Test
    fun captureSettingsUiRecordsScreenshotAndOcrShortcutsAndCancelsOnEscape() = runBlocking {
        val realLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        val isMac = System.getProperty("os.name").contains("Mac")
        val raw = InMemoryDeviceSettings()
        val settings = DesktopCaptureSettings(raw, isMacOs = isMac)
        val recordingTransitions = mutableListOf<Boolean>()
        val savedCalls = mutableListOf<Triple<CaptureShortcutAction, Int, Int>>()
        val silentSaveCalls = mutableListOf<Boolean>()

        val controller = object : DesktopCaptureController {
            override fun setTrayEnabled(enabled: Boolean) = Unit
            override fun setCloseToTray(enabled: Boolean) = Unit
            override fun setDefaultDestination(kind: CaptureDestinationKind, noteId: Long?) = Unit
            override fun setDirectSilentSave(enabled: Boolean) {
                silentSaveCalls += enabled
                settings.directSilentSave = enabled
                DesktopCaptureBridge.update(settings.toSnapshot(0, emptyList()))
            }
            override fun setVideoFormat(format: CaptureVideoFormat) = Unit
            override fun setVideoFps(fps: Int) = Unit
            override fun setVideoAudioSource(source: CaptureAudioSource) = Unit
            override fun setClipboardEnabled(enabled: Boolean) = Unit
            override fun setClipboardPaused(paused: Boolean) = Unit
            override fun setClipboardMaxItems(maxItems: Int) = Unit
            override fun setClipboardHideWhenLocked(hide: Boolean) = Unit
            override fun setClipboardExcludedApps(appsCsv: String) = Unit
            override fun clearClipboardHistory() = Unit
            override fun setLinkedNoteEnabled(enabled: Boolean) = Unit
            override fun setLinkedNoteId(noteId: Long?) = Unit
            override fun setLinkedNoteNewestFirst(newestFirst: Boolean) = Unit
            override fun setLinkedNoteIncludeSourceApp(include: Boolean) = Unit
            override fun setLinkedNoteIncludeImages(include: Boolean) = Unit
            override fun setShortcut(action: CaptureShortcutAction, enabled: Boolean, keyCode: Int, modifiersMask: Int) {
                savedCalls += Triple(action, keyCode, modifiersMask)
                settings.setShortcut(action, enabled, keyCode, modifiersMask)
                DesktopCaptureBridge.setShortcutRecording(false)
                DesktopCaptureBridge.update(settings.toSnapshot(0, emptyList()))
            }
            override fun resetShortcutsToDefaults() {
                settings.resetShortcuts()
                DesktopCaptureBridge.update(settings.toSnapshot(0, emptyList()))
            }
            override fun setShortcutRecording(active: Boolean) {
                recordingTransitions += active
                DesktopCaptureBridge.setShortcutRecording(active)
            }
            override fun openClipboardPalette() = Unit
            override fun openCapturePopover() = Unit
            override fun triggerCapture(action: CaptureShortcutAction) = Unit
        }

        EditorTestApp().use { app ->
            try {
                DesktopCaptureBridge.attach(controller, settings.toSnapshot(0, emptyList()))
                TestScene(width = 800, height = 1800) {
                    NoteeTheme {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            CaptureSettingsSection()
                        }
                    }
                }.use { scene ->
                    app.settle()
                    val title = getString(Res.string.capture_settings_shortcuts_title)
                    val ocrLabel = getString(Res.string.capture_shortcut_ocr)
                    val recordingLabel = getString(Res.string.capture_settings_shortcut_recording)

                    // Expand Global shortcuts
                    scene.clickOn { node ->
                        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == title } == true
                    }
                    app.settle()
                    scene.clockMillis += 1_000
                    app.settle()

                    assertTrue(scene.texts.any { it.first == ocrLabel }, "OCR shortcut row should be visible")

                    // 1. Record Screenshot Area shortcut (Ctrl+Shift+5)
                    val shotLabel = settings.toSnapshot(0, emptyList())
                        .shortcuts.first { it.action == CaptureShortcutAction.SCREENSHOT_AREA }.displayLabel
                    scene.clickOn { node ->
                        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == shotLabel } == true
                    }
                    app.settle()
                    assertTrue(scene.texts.any { it.first == recordingLabel }, "Badge should enter recording state")
                    assertTrue(recordingTransitions.lastOrNull() == true)
                    assertTrue(DesktopCaptureBridge.isRecordingShortcut)

                    scene.pressKey(Key.Five, withControlKey = true, withShift = true)
                    app.settle()

                    val expectedCtrlMask = if (isMac) {
                        CaptureShortcutAction.MOD_CTRL or CaptureShortcutAction.MOD_SHIFT
                    } else {
                        CaptureShortcutAction.MOD_PRIMARY or CaptureShortcutAction.MOD_SHIFT
                    }
                    assertEquals(
                        Triple(CaptureShortcutAction.SCREENSHOT_AREA, KeyEvent.VK_5, expectedCtrlMask),
                        savedCalls.lastOrNull(),
                    )
                    assertFalse(DesktopCaptureBridge.isRecordingShortcut)

                    // 2. Record OCR shortcut using F8 (no modifier required for function keys)
                    val ocrBadge = settings.toSnapshot(0, emptyList())
                        .shortcuts.first { it.action == CaptureShortcutAction.OCR_CAPTURE }.displayLabel
                    scene.clickOn { node ->
                        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == ocrBadge } == true
                    }
                    app.settle()
                    assertTrue(DesktopCaptureBridge.isRecordingShortcut)

                    scene.pressKey(Key.F8)
                    app.settle()

                    assertEquals(
                        Triple(CaptureShortcutAction.OCR_CAPTURE, KeyEvent.VK_F8, 0),
                        savedCalls.lastOrNull(),
                    )
                    assertFalse(DesktopCaptureBridge.isRecordingShortcut)

                    // 3. Cancel recording cleanly on Escape without modifying shortcuts
                    val countBeforeEsc = savedCalls.size
                    val updatedOcrBadge = settings.toSnapshot(0, emptyList())
                        .shortcuts.first { it.action == CaptureShortcutAction.OCR_CAPTURE }.displayLabel
                    scene.clickOn { node ->
                        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == updatedOcrBadge } == true
                    }
                    app.settle()
                    assertTrue(DesktopCaptureBridge.isRecordingShortcut)

                    scene.pressKey(Key.Escape)
                    app.settle()

                    assertEquals(countBeforeEsc, savedCalls.size)
                    assertFalse(DesktopCaptureBridge.isRecordingShortcut)

                    // 4. Toggle "Show preview after capture" switch (maps to !directSilentSave)
                    val previewLabel = getString(Res.string.capture_settings_silent_save)
                    scene.clickOn { node ->
                        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == previewLabel } == true
                    }
                    app.settle()
                    assertEquals(listOf(true), silentSaveCalls)

                    scene.clickOn { node ->
                        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == previewLabel } == true
                    }
                    app.settle()
                    assertEquals(listOf(true, false), silentSaveCalls)
                }
            } finally {
                DesktopCaptureBridge.detach()
                Locale.setDefault(realLocale)
            }
        }
    }

    @Test
    fun videoAudioSourceUsesDropdownAndPersistsSelection(): Unit = runBlocking {
        val realLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        val deviceSettings = InMemoryDeviceSettings()
        val settings = DesktopCaptureSettings(deviceSettings, isMacOs = true).apply {
            videoAudioSource = CaptureAudioSource.MICROPHONE
        }
        val controller = object : DesktopCaptureController {
            override fun setTrayEnabled(enabled: Boolean) = Unit
            override fun setCloseToTray(enabled: Boolean) = Unit
            override fun setDefaultDestination(kind: CaptureDestinationKind, noteId: Long?) = Unit
            override fun setDirectSilentSave(enabled: Boolean) = Unit
            override fun setVideoFormat(format: CaptureVideoFormat) = Unit
            override fun setVideoFps(fps: Int) = Unit
            override fun setVideoAudioSource(source: CaptureAudioSource) {
                settings.videoAudioSource = source
                DesktopCaptureBridge.update(settings.toSnapshot(0, emptyList()))
            }
            override fun setClipboardEnabled(enabled: Boolean) = Unit
            override fun setClipboardPaused(paused: Boolean) = Unit
            override fun setClipboardMaxItems(maxItems: Int) = Unit
            override fun setClipboardHideWhenLocked(hide: Boolean) = Unit
            override fun setClipboardExcludedApps(appsCsv: String) = Unit
            override fun clearClipboardHistory() = Unit
            override fun setLinkedNoteEnabled(enabled: Boolean) = Unit
            override fun setLinkedNoteId(noteId: Long?) = Unit
            override fun setLinkedNoteNewestFirst(newestFirst: Boolean) = Unit
            override fun setLinkedNoteIncludeSourceApp(include: Boolean) = Unit
            override fun setLinkedNoteIncludeImages(include: Boolean) = Unit
            override fun setShortcut(action: CaptureShortcutAction, enabled: Boolean, keyCode: Int, modifiersMask: Int) = Unit
            override fun resetShortcutsToDefaults() = Unit
            override fun setShortcutRecording(active: Boolean) = Unit
            override fun openClipboardPalette() = Unit
            override fun openCapturePopover() = Unit
            override fun triggerCapture(action: CaptureShortcutAction) = Unit
        }
        val hasText: (String) -> (SemanticsNode) -> Boolean = { target ->
            { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == target } == true }
        }

        EditorTestApp().use { app ->
            try {
                DesktopCaptureBridge.attach(controller, settings.toSnapshot(0, emptyList()))
                TestScene(width = 300, height = 900, density = 1f) {
                    NoteeTheme {
                        Box(
                            modifier = Modifier
                                .width(300.dp)
                                .background(Notee.colors.windowBg)
                                .padding(8.dp),
                        ) {
                            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                CaptureSettingsSection()
                            }
                        }
                    }
                }.use { scene ->
                    scene.renderFrame()
                    val audioLabel = getString(Res.string.capture_settings_video_audio)
                    val micLabel = getString(Res.string.capture_settings_audio_mic)
                    val systemLabel = getString(Res.string.capture_settings_audio_system)
                    val bothLabel = getString(Res.string.capture_settings_audio_both)

                    val labelBounds = scene.allBoundsOf(hasText(audioLabel)).firstOrNull()
                    val triggerBounds = scene.allBoundsOf(hasText(micLabel)).firstOrNull()
                    assertTrue(labelBounds != null, "Expected video audio label on frame 1")
                    assertTrue(triggerBounds != null, "Expected selected Microphone trigger on frame 1")
                    assertTrue(
                        triggerBounds.top >= labelBounds.bottom,
                        "Expected dropdown trigger (${triggerBounds.top}) stacked below label (${labelBounds.bottom}) in 300dp panel",
                    )
                    assertTrue(
                        scene.allBoundsOf(hasText(systemLabel)).isEmpty(),
                        "Expected non-selected audio options to remain hidden inside the dropdown until opened",
                    )

                    if (System.getenv("NOTEELUS_CAPTURE_AUDIO_SETTINGS_PREVIEW") == "1") {
                        val outDir = File("/Users/maguillaud/.gemini/antigravity/brain/8454f3a0-5558-4afa-acac-aef6ed31700a/scratch").apply { mkdirs() }
                        File(outDir, "capture-audio-dropdown.png").writeBytes(scene.png())
                    }

                    scene.clickOn(hasText(audioLabel))
                    scene.renderFrame()
                    app.waitUntil("audio dropdown opens") { scene.boundsOf(hasText(bothLabel)) != null }
                    scene.clickOn(hasText(bothLabel))
                    app.waitUntil("video audio source updates to BOTH") {
                        settings.videoAudioSource == CaptureAudioSource.BOTH
                    }
                }
            } finally {
                DesktopCaptureBridge.detach()
                Locale.setDefault(realLocale)
            }
        }
    }

    @Test
    fun singleKeyHotkeyStackSupportsLifoDispatchMiddleUnregisterAndTokenSuspension() {
        var osRegisterCount = 0
        var osUnregisterCount = 0
        var osActive = false
        var osTrigger: (() -> Unit)? = null

        val stack = SingleKeyHotkeyStack { onTrigger ->
            osRegisterCount++
            osActive = true
            osTrigger = onTrigger
            return@SingleKeyHotkeyStack {
                osUnregisterCount++
                osActive = false
                osTrigger = null
            }
        }

        val hits = mutableListOf<String>()
        val unregA = stack.register { hits += "A" }
        assertTrue(osActive)
        assertEquals(1, osRegisterCount)
        assertEquals(1, stack.activeListenerCount())

        val unregB = stack.register { hits += "B" }
        val unregC = stack.register { hits += "C" }
        // Adding stacked listeners reuses the single OS hotkey registration
        assertEquals(1, osRegisterCount)
        assertEquals(3, stack.activeListenerCount())

        osTrigger!!.invoke()
        assertEquals(listOf("C"), hits)

        // Removing the middle listener leaves top C and bottom A intact
        unregB()
        unregB() // idempotent double unregister
        assertTrue(osActive)
        assertEquals(2, stack.activeListenerCount())
        osTrigger!!.invoke()
        assertEquals(listOf("C", "C"), hits)

        // Removing top C falls back to A
        unregC()
        assertTrue(osActive)
        osTrigger!!.invoke()
        assertEquals(listOf("C", "C", "A"), hits)

        // Token-based suspension tears down OS registration until all overlapping tokens release
        val token1 = stack.acquireSuspensionToken()
        assertTrue(stack.isSuspended())
        assertFalse(osActive)
        assertEquals(1, osUnregisterCount)
        stack.dispatchTop()
        assertEquals(listOf("C", "C", "A"), hits)

        val token2 = stack.acquireSuspensionToken()
        stack.releaseSuspensionToken(token1)
        stack.releaseSuspensionToken(token1) // idempotent release
        stack.releaseSuspensionToken(999_999L) // unknown token ignored
        assertTrue(stack.isSuspended())
        assertFalse(osActive)

        stack.releaseSuspensionToken(token2)
        assertFalse(stack.isSuspended())
        assertTrue(osActive)
        assertEquals(2, osRegisterCount)

        osTrigger!!.invoke()
        assertEquals(listOf("C", "C", "A", "A"), hits)

        unregA()
        assertFalse(osActive)
        assertEquals(0, stack.activeListenerCount())
        assertEquals(2, osUnregisterCount)

        // Public companion Escape/Space stack APIs remain idempotent
        val unregEsc = DesktopGlobalHotkeyRegistry.registerEscapeKeyListener {}
        val unregSpace = DesktopGlobalHotkeyRegistry.registerSpaceKeyListener {}
        val escTok = DesktopGlobalHotkeyRegistry.acquireEscapeSuspensionToken()
        DesktopGlobalHotkeyRegistry.releaseEscapeSuspensionToken(escTok)
        DesktopGlobalHotkeyRegistry.releaseEscapeSuspensionToken(escTok)
        unregSpace()
        unregEsc()
        unregEsc()
    }

    @Test
    fun singleKeyHotkeyStackRetriesOsRegistrationAfterEarlierNullFailure() {
        var shouldFailOs = true
        var osAttempts = 0
        var osActive = false
        var osTrigger: (() -> Unit)? = null

        val stack = SingleKeyHotkeyStack { onTrigger ->
            osAttempts++
            if (shouldFailOs) {
                osActive = false
                osTrigger = null
                return@SingleKeyHotkeyStack null
            }
            osActive = true
            osTrigger = onTrigger
            return@SingleKeyHotkeyStack {
                osActive = false
                osTrigger = null
            }
        }

        val hits = mutableListOf<String>()

        // Initial register fails to bind OS hotkey -> stopOs stays null
        val unregA = stack.register { hits += "A" }
        assertEquals(1, osAttempts)
        assertFalse(osActive)
        assertEquals(1, stack.activeListenerCount())

        // Subsequent register when OS registration recovers retries and binds OS hotkey
        shouldFailOs = false
        val unregB = stack.register { hits += "B" }
        assertEquals(2, osAttempts)
        assertTrue(osActive)
        osTrigger!!.invoke()
        assertEquals(listOf("B"), hits)

        // Failed retry on releaseSuspensionToken still recovers on a subsequent token release
        val tok1 = stack.acquireSuspensionToken()
        assertFalse(osActive)
        shouldFailOs = true
        stack.releaseSuspensionToken(tok1)
        assertEquals(3, osAttempts)
        assertFalse(osActive)

        val tok2 = stack.acquireSuspensionToken()
        shouldFailOs = false
        stack.releaseSuspensionToken(tok2)
        assertEquals(4, osAttempts)
        assertTrue(osActive)
        osTrigger!!.invoke()
        assertEquals(listOf("B", "B"), hits)

        unregB()
        unregA()
        assertFalse(osActive)
    }
}
