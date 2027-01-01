package com.melanoxy.noteelus.feature.shell.lock

import com.melanoxy.noteelus.data.notes.lock.SystemUnlockKind
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.container_system_reason_mac
import com.melanoxy.noteelus.core.resources.container_system_reason_mac_confirm
import com.melanoxy.noteelus.core.resources.container_system_reason_other
import com.melanoxy.noteelus.core.resources.container_system_reason_other_confirm
import com.melanoxy.noteelus.core.resources.lock_system_name_face_id
import com.melanoxy.noteelus.core.resources.lock_system_name_mac_password
import com.melanoxy.noteelus.core.resources.lock_system_name_phone
import com.melanoxy.noteelus.core.resources.lock_system_name_touch_id
import com.melanoxy.noteelus.core.resources.lock_system_name_windows_hello
import com.melanoxy.noteelus.core.resources.lock_system_reason_mac
import com.melanoxy.noteelus.core.resources.lock_system_reason_phone
import com.melanoxy.noteelus.core.resources.lock_system_reason_windows
import com.melanoxy.noteelus.core.resources.lock_system_switch_face_id
import com.melanoxy.noteelus.core.resources.lock_system_switch_mac_password
import com.melanoxy.noteelus.core.resources.lock_system_switch_phone
import com.melanoxy.noteelus.core.resources.lock_system_switch_touch_id
import com.melanoxy.noteelus.core.resources.lock_system_switch_windows_hello
import com.melanoxy.noteelus.core.resources.lock_system_use_face_id
import com.melanoxy.noteelus.core.resources.lock_system_use_mac_password
import com.melanoxy.noteelus.core.resources.lock_system_use_phone
import com.melanoxy.noteelus.core.resources.lock_system_use_touch_id
import com.melanoxy.noteelus.core.resources.lock_system_use_windows_hello
import org.jetbrains.compose.resources.StringResource

// The words of each system: the Mac says « Touch ID » only where it has it
val SystemUnlockKind.switchLabel: StringResource
    get() = when (this) {
        SystemUnlockKind.TouchId, SystemUnlockKind.IosTouchId -> Res.string.lock_system_switch_touch_id
        SystemUnlockKind.FaceId -> Res.string.lock_system_switch_face_id
        SystemUnlockKind.MacPassword -> Res.string.lock_system_switch_mac_password
        SystemUnlockKind.WindowsHello -> Res.string.lock_system_switch_windows_hello
        SystemUnlockKind.Phone -> Res.string.lock_system_switch_phone
    }

internal val SystemUnlockKind.buttonLabel: StringResource
    get() = when (this) {
        SystemUnlockKind.TouchId, SystemUnlockKind.IosTouchId -> Res.string.lock_system_use_touch_id
        SystemUnlockKind.FaceId -> Res.string.lock_system_use_face_id
        SystemUnlockKind.MacPassword -> Res.string.lock_system_use_mac_password
        SystemUnlockKind.WindowsHello -> Res.string.lock_system_use_windows_hello
        SystemUnlockKind.Phone -> Res.string.lock_system_use_phone
    }

val SystemUnlockKind.methodName: StringResource
    get() = when (this) {
        SystemUnlockKind.TouchId, SystemUnlockKind.IosTouchId -> Res.string.lock_system_name_touch_id
        SystemUnlockKind.FaceId -> Res.string.lock_system_name_face_id
        SystemUnlockKind.MacPassword -> Res.string.lock_system_name_mac_password
        SystemUnlockKind.WindowsHello -> Res.string.lock_system_name_windows_hello
        SystemUnlockKind.Phone -> Res.string.lock_system_name_phone
    }

// The Mac shows it inside its own sentence (« Noteelus is trying to … »), Windows/Android/iOS as the prompt's text
val SystemUnlockKind.reason: StringResource
    get() = when (this) {
        SystemUnlockKind.TouchId, SystemUnlockKind.MacPassword -> Res.string.lock_system_reason_mac
        SystemUnlockKind.WindowsHello -> Res.string.lock_system_reason_windows
        SystemUnlockKind.FaceId, SystemUnlockKind.IosTouchId, SystemUnlockKind.Phone -> Res.string.lock_system_reason_phone
    }

internal fun SystemUnlockKind.containerReason(isConfirm: Boolean): StringResource = when (this) {
    SystemUnlockKind.TouchId, SystemUnlockKind.MacPassword ->
        if (isConfirm) Res.string.container_system_reason_mac_confirm else Res.string.container_system_reason_mac
    SystemUnlockKind.WindowsHello, SystemUnlockKind.FaceId, SystemUnlockKind.IosTouchId, SystemUnlockKind.Phone ->
        if (isConfirm) Res.string.container_system_reason_other_confirm else Res.string.container_system_reason_other
}
