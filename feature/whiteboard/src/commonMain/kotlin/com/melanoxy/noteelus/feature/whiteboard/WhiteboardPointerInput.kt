package com.melanoxy.noteelus.feature.whiteboard

import androidx.compose.ui.input.pointer.PointerType

// What a pointer coming down on the board does, and until when. Pure decisions: the loops that
// read the events are in WhiteboardEditorCanvas.kt

enum class BoardPointerAct { TOOL, ERASE, PAN }

// The stylus, by its tip or by its eraser end
val PointerType.isPen: Boolean get() = this == PointerType.Stylus || this == PointerType.Eraser

// Once a stylus was seen, the stylus holds the tool and a finger only moves the board.
// [isPanAsked]: Space held or the middle button, which come before any tool
fun boardPointerActOf(
    type: PointerType,
    tool: WhiteboardTool,
    isStylusSeen: Boolean,
    isReadOnly: Boolean,
    isPanAsked: Boolean,
): BoardPointerAct = when {
    isPanAsked -> BoardPointerAct.PAN
    type == PointerType.Eraser -> if (isReadOnly) BoardPointerAct.PAN else BoardPointerAct.ERASE
    tool == WhiteboardTool.HAND -> BoardPointerAct.PAN
    type == PointerType.Touch && isStylusSeen -> BoardPointerAct.PAN
    else -> BoardPointerAct.TOOL
}

enum class LeaderStep { FOLLOW, LIFTED, CANCELLED }

// The pointer that began a gesture leads it. A second finger, or the stylus, takes the board from
// a finger; nothing takes it from the stylus (the palm resting beside it is a touch) or the mouse
fun leaderStepOf(leaderType: PointerType, isLeaderDown: Boolean, othersDown: List<PointerType>): LeaderStep = when {
    !isLeaderDown -> LeaderStep.LIFTED
    leaderType == PointerType.Touch && othersDown.any { it == PointerType.Touch || it.isPen } -> LeaderStep.CANCELLED
    else -> LeaderStep.FOLLOW
}

// Whether these moving fingers only move the board, so that nothing under them is hovered
fun isBoardMovedByTouch(type: PointerType, pointersDown: Int, isStylusSeen: Boolean): Boolean =
    type == PointerType.Touch && (pointersDown >= 2 || isStylusSeen)
