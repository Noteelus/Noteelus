package com.melanoxy.noteelus.core.drive

val DriveFile.kind: String? get() = appProperties[DRIVE_KIND]
val DriveFile.itemUuid: String? get() = appProperties[DRIVE_UUID]
