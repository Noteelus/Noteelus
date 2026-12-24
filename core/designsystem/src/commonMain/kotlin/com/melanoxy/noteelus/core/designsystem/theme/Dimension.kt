package com.melanoxy.noteelus.core.designsystem.theme

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.common.PlatformCategory
import com.melanoxy.noteelus.core.common.getPlatform

// ---- PADDING ----
val DefaultPadding = 4.dp
val SmallPadding = (2.dp.value * if(getPlatform().platformCategory == PlatformCategory.MOBILE) 1f else 0.5f).dp
val MediumPadding = 8.dp
val BigPadding = 16.dp
val MaxPadding = 24.dp

// ---- BAND ----
// The band at the top of a pane on a tablet: the note's title and dots, the editor's tabs and buttons
val TouchBandHeight = 44.dp

// ---- TEXT ----
val MediumTextSize = 16.sp
val DefaultTextSize = 14.sp
val SmallTextSize = 12.sp
val BigTextSize = 24.sp
    // ---- NOTEE COMPOSITION TEXT SIZE ----
val BigTitleTextSize = 40.sp
val MediumTitleTextSize = 28.sp
val DefaultTitleTextSize = 20.sp


// ---- SIZE ----
val BigIconSize = 52.dp
val IconSize = (28.dp.value * if(getPlatform().platformCategory == PlatformCategory.MOBILE) 1.2f else 1f).dp
val SmallIconSize = (22.dp.value * if(getPlatform().platformCategory == PlatformCategory.MOBILE) 1.3f else 1f).dp
val ActionBarSize = 50.dp
val DefaultBarSize = (22.dp.value * if(getPlatform().platformCategory == PlatformCategory.MOBILE) 1.7f else 1f).dp
// Below this item width, a field name and its input no longer fit side by side and long titles wrap past two lines
val CompactPaneWidth = 360.dp

// ---- ELEVATION ----
val DefaultElevation = 2.dp
val BigElevation = 6.dp

// ---- CORNER RADIUS ----
val DefaultBorderSize = 2.dp
val CornerShapeMinSize = 4.dp
val CornerShapeInSize = 8.dp
val CornerShapeOutSize = CornerShapeInSize + DefaultBorderSize/2
val CornerShapeMaxSize = 16.dp