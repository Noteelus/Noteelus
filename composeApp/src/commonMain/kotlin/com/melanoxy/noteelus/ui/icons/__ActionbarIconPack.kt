package com.melanoxy.noteelus.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowBarLeft
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowBarRight
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Menu2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Transfer
import kotlin.collections.List as ____KtList

public object ActionbarIconPack

private var __Actionbar: ____KtList<ImageVector>? = null

public val ActionbarIconPack.Actionbar: ____KtList<ImageVector>
  get() {
    if (__Actionbar != null) {
      return __Actionbar!!
    }
    __Actionbar= listOf(Transfer, Menu2, ArrowBarLeft, ArrowBarRight)
    return __Actionbar!!
  }
