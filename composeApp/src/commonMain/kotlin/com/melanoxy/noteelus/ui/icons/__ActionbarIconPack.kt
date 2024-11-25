package com.melanoxy.noteelus.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Menu2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Search
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Transfer
import kotlin.collections.List as ____KtList

public object ActionbarIconPack

private var __Actionbar: ____KtList<ImageVector>? = null

public val ActionbarIconPack.Actionbar: ____KtList<ImageVector>
  get() {
    if (__Actionbar != null) {
      return __Actionbar!!
    }
    __Actionbar= listOf(Transfer, Search, Menu2, Settings)
    return __Actionbar!!
  }
