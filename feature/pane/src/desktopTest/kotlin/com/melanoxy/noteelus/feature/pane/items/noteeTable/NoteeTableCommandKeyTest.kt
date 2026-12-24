@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.feature.pane.items.noteeTable

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import com.melanoxy.noteelus.core.common.PlatformOs
import kotlin.test.Test
import kotlin.test.assertEquals

// The command key of a table's selection
class NoteeTableCommandKeyTest {

    private fun pressed(os: PlatformOs, cmd: Boolean = false, ctrl: Boolean = false) =
        KeyEvent(Key.C, KeyEventType.KeyDown, isMetaPressed = cmd, isCtrlPressed = ctrl).isCommandKey(Key.C, os)

    @Test
    fun cmdAloneOnAMacAndAnIpadCtrlOrCmdElsewhere() {
        PlatformOs.entries.forEach { os ->
            val isApple = os == PlatformOs.MAC || os == PlatformOs.IOS
            assertEquals(true, pressed(os, cmd = true), "Cmd on $os")
            assertEquals(!isApple, pressed(os, ctrl = true), "Ctrl on $os")
        }
    }
}
