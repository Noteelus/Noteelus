package com.melanoxy.noteelus.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ArrowsDiagonal
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ArrowsDiagonalMinimize2
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ManageSearch
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.icons.noteeiconpack.SearchOff
import kotlin.collections.List as ____KtList

public object NoteeIconPack

private var __Notee: ____KtList<ImageVector>? = null

public val NoteeIconPack.Notee: ____KtList<ImageVector>
  get() {
    if (__Notee != null) {
      return __Notee!!
    }
    __Notee= listOf(Search, ManageSearch, CaretLeft, CaretRight, ArrowsDiagonalMinimize2, SearchOff,
        ArrowsDiagonal)
    return __Notee!!
  }
