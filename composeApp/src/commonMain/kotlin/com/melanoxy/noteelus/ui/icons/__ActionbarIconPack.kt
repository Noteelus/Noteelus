package com.melanoxy.noteelus.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ArrowBack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Badge
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.ui.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Cut
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Direction
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileArrowRight
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDownload
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileShredder
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileTypeJpg
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Flag
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Flag2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderOpen
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderSearch
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Menu2
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Notes
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Save
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Selector
import com.melanoxy.noteelus.ui.icons.actionbariconpack.SelectorInverted
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Share
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Transfer
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import kotlin.collections.List as ____KtList

public object ActionbarIconPack

private var __Actionbar: ____KtList<ImageVector>? = null

public val ActionbarIconPack.Actionbar: ____KtList<ImageVector>
  get() {
    if (__Actionbar != null) {
      return __Actionbar!!
    }
    __Actionbar= listOf(Transfer, Notes, ClipboardPaste, Dots, FolderPlus, FileDescription,
        ArrowBack, FileTypeJpg, Files, Menu2, Focus2, Selector, FileDownload, Settings, FileTypePdf,
        Flag, Direction, Flag2, FileShredder, Save, FileArrowRight, Badge, Trash, SelectorInverted,
        Pencil, FileSymlink, Share, FolderOpen, Cut, Bookmark, FolderSearch, Folder, BookmarkFilled)
    return __Actionbar!!
  }
