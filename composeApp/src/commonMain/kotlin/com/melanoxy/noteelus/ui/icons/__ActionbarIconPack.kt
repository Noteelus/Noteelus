package com.melanoxy.noteelus.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Menu2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Transfer
import kotlin.collections.List as ____KtList

public object ActionbarIconPack

private var __ActionbarIconPack: ____KtList<ImageVector>? = null

public val ActionbarIconPack.ActionbarIconPack: ____KtList<ImageVector>
  get() {
    if (__ActionbarIconPack != null) {
      return __ActionbarIconPack!!
    }
    __ActionbarIconPack= listOf(Transfer, Menu2)
    return __ActionbarIconPack!!
  }
