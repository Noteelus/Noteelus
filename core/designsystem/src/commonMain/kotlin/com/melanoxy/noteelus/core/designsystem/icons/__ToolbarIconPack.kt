package com.melanoxy.noteelus.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ArrowBack
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ArrowForward
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Blockquote
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Bold
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ChartDots
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Checkbox
import com.melanoxy.noteelus.ui.icons.toolbariconpack.CollapsedSection
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ColorFilter
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ColorSwatch
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Eraser
import com.melanoxy.noteelus.ui.icons.toolbariconpack.InnerShadowBottomLeft
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Italic
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Link
import com.melanoxy.noteelus.ui.icons.toolbariconpack.MathFunction
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ListBullets
import com.melanoxy.noteelus.ui.icons.toolbariconpack.ListNumbers
import com.melanoxy.noteelus.ui.icons.toolbariconpack.NoteLink
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Paperclip
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Polaroid
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Prompt
import com.melanoxy.noteelus.ui.icons.toolbariconpack.SourceCode
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Strikethrough
import com.melanoxy.noteelus.ui.icons.toolbariconpack.TableRow
import com.melanoxy.noteelus.ui.icons.toolbariconpack.TextSize
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Underline
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Variable
import com.melanoxy.noteelus.ui.icons.toolbariconpack.World
import kotlin.collections.List as ____KtList

public object ToolbarIconPack

private var __Toolbar: ____KtList<ImageVector>? = null

public val ToolbarIconPack.Toolbar: ____KtList<ImageVector>
  get() {
    if (__Toolbar != null) {
      return __Toolbar!!
    }
    __Toolbar= listOf(Underline, Eraser, ArrowBack, ChartDots, Prompt, Bold, Blockquote,
        Paperclip, ColorFilter, Checkbox, CollapsedSection, TableRow, Polaroid, SourceCode, Italic,
        ArrowForward, TextSize, InnerShadowBottomLeft, ColorSwatch, Strikethrough, Variable, Link, NoteLink, ListBullets,
        ListNumbers, MathFunction, World)
    return __Toolbar!!
  }
