@file:OptIn(InternalComposeUiApi::class)

package com.melanoxy.noteelus.feature.shell.explorer

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import com.melanoxy.noteelus.core.common.PlatformOs
import kotlin.test.Test
import kotlin.test.assertEquals

// The command key of the explorer's selection
class ExplorerCommandKeyTest {

    private fun pressed(os: PlatformOs, cmd: Boolean = false, ctrl: Boolean = false) =
        KeyEvent(Key.C, KeyEventType.KeyDown, isMetaPressed = cmd, isCtrlPressed = ctrl).isCommandPressed(os)

    @Test
    fun cmdAloneOnAMacAndAnIpadCtrlOrCmdElsewhere() {
        PlatformOs.entries.forEach { os ->
            val isApple = os == PlatformOs.MAC || os == PlatformOs.IOS
            assertEquals(true, pressed(os, cmd = true), "Cmd on $os")
            assertEquals(!isApple, pressed(os, ctrl = true), "Ctrl on $os")
        }
    }
}
