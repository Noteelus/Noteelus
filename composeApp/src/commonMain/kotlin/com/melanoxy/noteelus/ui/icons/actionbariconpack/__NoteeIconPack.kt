package com.melanoxy.noteelus.ui.icons.actionbariconpack

import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.ui.icons.actionbariconpack.noteeiconpack.CaretDown
import com.melanoxy.noteelus.ui.icons.actionbariconpack.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.ui.icons.actionbariconpack.noteeiconpack.CaretRight
import com.melanoxy.noteelus.ui.icons.actionbariconpack.noteeiconpack.CaretUp
import com.melanoxy.noteelus.ui.icons.actionbariconpack.noteeiconpack.ExpandTraffic
import com.melanoxy.noteelus.ui.icons.actionbariconpack.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.noteeiconpack.LayoutSidebarRightExpand
import com.melanoxy.noteelus.ui.icons.actionbariconpack.noteeiconpack.ManageSearch
import com.melanoxy.noteelus.ui.icons.actionbariconpack.noteeiconpack.MinimizeTraffic
import com.melanoxy.noteelus.ui.icons.actionbariconpack.noteeiconpack.Search
import com.melanoxy.noteelus.ui.icons.actionbariconpack.noteeiconpack.SearchOff
import com.melanoxy.noteelus.ui.icons.actionbariconpack.noteeiconpack.X
import kotlin.collections.List as ____KtList

public object NoteeIconPack

private var __NoteeIcon: ____KtList<ImageVector>? = null

public val NoteeIconPack.NoteeIcon: ____KtList<ImageVector>
  get() {
    if (__NoteeIcon != null) {
      return __NoteeIcon!!
    }
    __NoteeIcon= listOf(Search, ManageSearch, X, LayoutSidebarRightExpand, CaretLeft, ExpandTraffic,
        CaretRight, FilePlus2, SearchOff, CaretDown, MinimizeTraffic, CaretUp)
    return __NoteeIcon!!
  }
