package com.melanoxy.noteelus.utils

import com.melanoxy.noteelus.PlatformCategory
import com.melanoxy.noteelus.getPlatform

fun platformIsDesktop(): Boolean {
    return getPlatform().platformCategory == PlatformCategory.DESKTOP
}