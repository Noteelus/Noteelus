package com.melanoxy.noteelus.core.designsystem.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveUp
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cut
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileDownload
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileTypeJpg
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Files
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FilesPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderOpen
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderSearch
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Menu2
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Selector
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.SelectorInverted
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Share
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Transfer
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.VideoFrame
import kotlin.collections.List as ____KtList

public object ActionbarIconPack

private var __Actionbar: ____KtList<ImageVector>? = null

public val ActionbarIconPack.Actionbar: ____KtList<ImageVector>
  get() {
    if (__Actionbar != null) {
      return __Actionbar!!
    }
    __Actionbar= listOf(Transfer, ClipboardPaste, Dots, ArrowMoveDown, FolderPlus,
        FileDescription, FileTypeJpg, Files, FilesPlus, Menu2, Focus2, ArrowMoveUp, Selector,
        FileDownload, FolderDown, Settings, FileTypePdf, Trash,
        SelectorInverted, Pencil, FileSymlink, Share, FolderOpen, Cut, Bookmark, FolderSearch,
        Folder, VideoFrame)
    return __Actionbar!!
  }
