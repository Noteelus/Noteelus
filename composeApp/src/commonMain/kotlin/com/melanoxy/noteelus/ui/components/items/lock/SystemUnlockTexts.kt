package com.melanoxy.noteelus.ui.components.items.lock

import com.melanoxy.noteelus.data.lock.SystemUnlockKind
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.container_system_reason_mac
import noteelus.composeapp.generated.resources.container_system_reason_mac_confirm
import noteelus.composeapp.generated.resources.container_system_reason_other
import noteelus.composeapp.generated.resources.container_system_reason_other_confirm
import noteelus.composeapp.generated.resources.lock_system_name_mac_password
import noteelus.composeapp.generated.resources.lock_system_name_phone
import noteelus.composeapp.generated.resources.lock_system_name_touch_id
import noteelus.composeapp.generated.resources.lock_system_name_windows_hello
import noteelus.composeapp.generated.resources.lock_system_reason_mac
import noteelus.composeapp.generated.resources.lock_system_reason_phone
import noteelus.composeapp.generated.resources.lock_system_reason_windows
import noteelus.composeapp.generated.resources.lock_system_switch_mac_password
import noteelus.composeapp.generated.resources.lock_system_switch_phone
import noteelus.composeapp.generated.resources.lock_system_switch_touch_id
import noteelus.composeapp.generated.resources.lock_system_switch_windows_hello
import noteelus.composeapp.generated.resources.lock_system_use_mac_password
import noteelus.composeapp.generated.resources.lock_system_use_phone
import noteelus.composeapp.generated.resources.lock_system_use_touch_id
import noteelus.composeapp.generated.resources.lock_system_use_windows_hello
import org.jetbrains.compose.resources.StringResource

// The words of each system: the Mac says « Touch ID » only where it has it
internal val SystemUnlockKind.switchLabel: StringResource
    get() = when (this) {
        SystemUnlockKind.TouchId -> Res.string.lock_system_switch_touch_id
        SystemUnlockKind.MacPassword -> Res.string.lock_system_switch_mac_password
        SystemUnlockKind.WindowsHello -> Res.string.lock_system_switch_windows_hello
        SystemUnlockKind.Phone -> Res.string.lock_system_switch_phone
    }

internal val SystemUnlockKind.buttonLabel: StringResource
    get() = when (this) {
        SystemUnlockKind.TouchId -> Res.string.lock_system_use_touch_id
        SystemUnlockKind.MacPassword -> Res.string.lock_system_use_mac_password
        SystemUnlockKind.WindowsHello -> Res.string.lock_system_use_windows_hello
        SystemUnlockKind.Phone -> Res.string.lock_system_use_phone
    }

internal val SystemUnlockKind.methodName: StringResource
    get() = when (this) {
        SystemUnlockKind.TouchId -> Res.string.lock_system_name_touch_id
        SystemUnlockKind.MacPassword -> Res.string.lock_system_name_mac_password
        SystemUnlockKind.WindowsHello -> Res.string.lock_system_name_windows_hello
        SystemUnlockKind.Phone -> Res.string.lock_system_name_phone
    }

// The Mac shows it inside its own sentence (« Noteelus is trying to … »), Windows/Android as the prompt's title
internal val SystemUnlockKind.reason: StringResource
    get() = when (this) {
        SystemUnlockKind.TouchId, SystemUnlockKind.MacPassword -> Res.string.lock_system_reason_mac
        SystemUnlockKind.WindowsHello -> Res.string.lock_system_reason_windows
        SystemUnlockKind.Phone -> Res.string.lock_system_reason_phone
    }

internal fun SystemUnlockKind.containerReason(isConfirm: Boolean): StringResource = when (this) {
    SystemUnlockKind.TouchId, SystemUnlockKind.MacPassword ->
        if (isConfirm) Res.string.container_system_reason_mac_confirm else Res.string.container_system_reason_mac
    SystemUnlockKind.WindowsHello, SystemUnlockKind.Phone ->
        if (isConfirm) Res.string.container_system_reason_other_confirm else Res.string.container_system_reason_other
}
