package com.melanoxy.noteelus.ui.components.items.lock

import com.melanoxy.noteelus.data.lock.SystemUnlockKind
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.lock_system_reason_mac
import noteelus.composeapp.generated.resources.lock_system_reason_phone
import noteelus.composeapp.generated.resources.lock_system_switch_mac_password
import noteelus.composeapp.generated.resources.lock_system_switch_phone
import noteelus.composeapp.generated.resources.lock_system_switch_touch_id
import noteelus.composeapp.generated.resources.lock_system_use_mac_password
import noteelus.composeapp.generated.resources.lock_system_use_phone
import noteelus.composeapp.generated.resources.lock_system_use_touch_id
import org.jetbrains.compose.resources.StringResource

// The words of each system: the Mac says « Touch ID » only where it has it
internal val SystemUnlockKind.switchLabel: StringResource
    get() = when (this) {
        SystemUnlockKind.TouchId -> Res.string.lock_system_switch_touch_id
        SystemUnlockKind.MacPassword -> Res.string.lock_system_switch_mac_password
        SystemUnlockKind.Phone -> Res.string.lock_system_switch_phone
    }

internal val SystemUnlockKind.buttonLabel: StringResource
    get() = when (this) {
        SystemUnlockKind.TouchId -> Res.string.lock_system_use_touch_id
        SystemUnlockKind.MacPassword -> Res.string.lock_system_use_mac_password
        SystemUnlockKind.Phone -> Res.string.lock_system_use_phone
    }

// The Mac shows it inside its own sentence (« Noteelus is trying to … »), a phone as the prompt's title
internal val SystemUnlockKind.reason: StringResource
    get() = if (this == SystemUnlockKind.Phone) Res.string.lock_system_reason_phone else Res.string.lock_system_reason_mac
