package com.melanoxy.noteelus.data.drive

internal val DriveFile.kind: String? get() = appProperties[DRIVE_KIND]
internal val DriveFile.itemUuid: String? get() = appProperties[DRIVE_UUID]
