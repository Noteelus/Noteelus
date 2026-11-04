package com.melanoxy.noteelus.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ExpandTraffic
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.ui.icons.noteeiconpack.HardDrive
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ManageSearch
import com.melanoxy.noteelus.ui.icons.noteeiconpack.MinimizeTraffic
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.icons.noteeiconpack.SearchOff
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import kotlin.collections.List as ____KtList

public object NoteeIconPack

private var __NoteeIcon: ____KtList<ImageVector>? = null

public val NoteeIconPack.NoteeIcon: ____KtList<ImageVector>
  get() {
    if (__NoteeIcon != null) {
      return __NoteeIcon!!
    }
    __NoteeIcon= listOf(Search, ManageSearch, X, CaretLeft, ExpandTraffic, CaretRight, FilePlus2,
        HardDrive, SearchOff, MinimizeTraffic)
    return __NoteeIcon!!
  }
