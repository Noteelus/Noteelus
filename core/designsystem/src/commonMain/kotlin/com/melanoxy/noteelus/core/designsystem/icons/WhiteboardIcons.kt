package com.melanoxy.noteelus.core.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Dedicated Tabler-outline icons for Noteelus Whiteboard ("Tableau blanc") tools,
 * precision aids, and Explorer note type.
 */
object WhiteboardIcons {

    private fun outline(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            paths.forEach { path ->
                addPath(
                    pathData = addPathNodes(path),
                    fill = SolidColor(Color.Transparent),
                    stroke = SolidColor(Color(0xFF000000)),
                    strokeLineWidth = 1.85f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                    strokeLineMiter = 4f,
                )
            }
        }.build()

    // Dedicated Whiteboard easel/canvas icon for Explorer, Toolbar, Insert menu & NoteIcon
    val Whiteboard: ImageVector by lazy {
        outline(
            "WhiteboardCanvas",
            "M4 4h16a1 1 0 0 1 1 1v10a1 1 0 0 1 -1 1h-16a1 1 0 0 1 -1 -1v-10a1 1 0 0 1 1 -1",
            "M12 16v4",
            "M9 20l3 -4l3 4",
            "M7.5 11.5c1.5 -2.5 3.5 -3 4.5 -1c1 2 3 1.5 4.5 -1.5",
        )
    }

    val SelectCursor: ImageVector by lazy {
        outline(
            "WhiteboardSelectCursor",
            "M7 4l11.5 7.5l-5.2 1.8l-2.6 5.2l-3.7 -14.5z",
        )
    }

    val HandPan: ImageVector by lazy {
        outline(
            "WhiteboardHandPan",
            "M8 13v-7.5a1.5 1.5 0 0 1 3 0v6.5",
            "M11 5.5v-2a1.5 1.5 0 1 1 3 0v8.5",
            "M14 5.5a1.5 1.5 0 0 1 3 0v6.5",
            "M17 7.5a1.5 1.5 0 0 1 3 0v8.5a6 6 0 0 1 -6 6h-2h.208a6 6 0 0 1 -5.012 -2.7l-.196 -.3c-.312 -.479 -1.407 -2.388 -3.286 -5.728a1.5 1.5 0 0 1 .536 -2.022a1.867 1.867 0 0 1 2.28 .28l1.47 1.47",
        )
    }

    val ShapeRect: ImageVector by lazy {
        outline(
            "WhiteboardShapeRect",
            "M4 5h16v14h-16z",
        )
    }

    val ShapeRoundedRect: ImageVector by lazy {
        outline(
            "WhiteboardShapeRoundedRect",
            "M4 8a3 3 0 0 1 3 -3h10a3 3 0 0 1 3 3v8a3 3 0 0 1 -3 3h-10a3 3 0 0 1 -3 -3z",
        )
    }

    val ShapeDiamond: ImageVector by lazy {
        outline(
            "WhiteboardShapeDiamond",
            "M12 3l9 9l-9 9l-9 -9z",
        )
    }

    val ShapeEllipse: ImageVector by lazy {
        outline(
            "WhiteboardShapeEllipse",
            "M12 12m-8 0a8 8 0 1 0 16 0a8 8 0 1 0 -16 0",
        )
    }

    val ShapePill: ImageVector by lazy {
        outline(
            "WhiteboardShapePill",
            "M3 12a5 5 0 0 1 5 -5h8a5 5 0 0 1 0 10h-8a5 5 0 0 1 -5 -5z",
        )
    }

    val ConnectorArrow: ImageVector by lazy {
        outline(
            "WhiteboardConnectorArrow",
            "M5 19l14 -14",
            "M13 5h6v6",
        )
    }

    val ConnectorLine: ImageVector by lazy {
        outline(
            "WhiteboardConnectorLine",
            "M5 19l14 -14",
        )
    }

    val Pen: ImageVector by lazy {
        outline(
            "WhiteboardPen",
            "M4 20h4l10.5 -10.5a2.828 2.828 0 1 0 -4 -4l-10.5 10.5v4",
            "M13.5 6.5l4 4",
        )
    }

    val Highlighter: ImageVector by lazy {
        outline(
            "WhiteboardHighlighter",
            "M3 19h4l10.5 -10.5a2.828 2.828 0 1 0 -4 -4l-10.5 10.5v4",
            "M12.5 5.5l4 4",
            "M4.5 13.5l4 4",
            "M21 15v4h-8l4 -4z",
        )
    }

    val Eraser: ImageVector by lazy {
        outline(
            "WhiteboardEraser",
            "M19 20h-10.5l-4.21 -4.3a1 1 0 0 1 0 -1.41l10 -10a1 1 0 0 1 1.41 0l5 5a1 1 0 0 1 0 1.41l-9.2 9.3",
            "M18 13.3l-6.3 -6.3",
        )
    }

    val TextTool: ImageVector by lazy {
        outline(
            "WhiteboardTextTool",
            "M4 6v-1a1 1 0 0 1 1 -1h14a1 1 0 0 1 1 1v1",
            "M12 4v16",
            "M9 20h6",
        )
    }

    val StickyNote: ImageVector by lazy {
        outline(
            "WhiteboardStickyNote",
            "M13 20l7 -7",
            "M13 20v-6a1 1 0 0 1 1 -1h6v-7a2 2 0 0 0 -2 -2h-12a2 2 0 0 0 -2 2v12a2 2 0 0 0 2 2h7",
        )
    }

    val FrameZone: ImageVector by lazy {
        outline(
            "WhiteboardFrameZone",
            "M4 7h16",
            "M4 17h16",
            "M7 4v16",
            "M17 4v16",
        )
    }

    val ImagePlace: ImageVector by lazy {
        outline(
            "WhiteboardImagePlace",
            "M15 8h.01",
            "M3 6a3 3 0 0 1 3 -3h12a3 3 0 0 1 3 3v12a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3v-12z",
            "M3 16l5 -5c.928 -.893 2.072 -.893 3 0l5 5",
            "M14 14l1 -1c.928 -.893 2.072 -.893 3 0l3 3",
        )
    }

    val NoteCard: ImageVector by lazy {
        outline(
            "WhiteboardNoteCard",
            "M3 6a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2z",
            "M7 9h10",
            "M7 13h6",
            "M7 16h4",
        )
    }

    val LaserPointer: ImageVector by lazy {
        outline(
            "WhiteboardLaserPointer",
            "M12 12m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M12 3v3",
            "M12 18v3",
            "M3 12h3",
            "M18 12h3",
            "M5.6 5.6l2.2 2.2",
            "M16.2 16.2l2.2 2.2",
            "M18.4 5.6l-2.2 2.2",
            "M7.8 16.2l-2.2 2.2",
        )
    }

    val BackdropDots: ImageVector by lazy {
        outline(
            "WhiteboardBackdropDots",
            "M6 6h.01",
            "M12 6h.01",
            "M18 6h.01",
            "M6 12h.01",
            "M12 12h.01",
            "M18 12h.01",
            "M6 18h.01",
            "M12 18h.01",
            "M18 18h.01",
        )
    }

    val BackdropGrid: ImageVector by lazy {
        outline(
            "WhiteboardBackdropGrid",
            "M4 4h16v16h-16z",
            "M4 9.5h16",
            "M4 14.5h16",
            "M9.5 4v16",
            "M14.5 4v16",
        )
    }

    val BackdropBlank: ImageVector by lazy {
        outline(
            "WhiteboardBackdropBlank",
            "M4 6a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2z",
        )
    }

    val SnapGrid: ImageVector by lazy {
        outline(
            "WhiteboardSnapGrid",
            "M5 4h3v7a4 4 0 0 0 8 0v-7h3v7a7 7 0 0 1 -14 0z",
            "M5 8h3",
            "M16 8h3",
        )
    }

    val Minimap: ImageVector by lazy {
        outline(
            "WhiteboardMinimap",
            "M3 6l6 -2l6 2l6 -2v13l-6 2l-6 -2l-6 2v-13",
            "M9 4v13",
            "M15 6v13",
        )
    }

    val FitView: ImageVector by lazy {
        outline(
            "WhiteboardFitView",
            "M4 8v-2a2 2 0 0 1 2 -2h2",
            "M4 16v2a2 2 0 0 0 2 2h2",
            "M16 4h2a2 2 0 0 1 2 2v2",
            "M16 20h2a2 2 0 0 0 2 -2v-2",
            "M9 9h6v6h-6z",
        )
    }

    val Group: ImageVector by lazy {
        outline(
            "WhiteboardGroup",
            "M4 4h6v6h-6z",
            "M14 14h6v6h-6z",
            "M10 7h7v7",
            "M7 10v7h7",
        )
    }

    val Ungroup: ImageVector by lazy {
        outline(
            "WhiteboardUngroup",
            "M4 4h6v6h-6z",
            "M14 14h6v6h-6z",
            "M14 7h3v3",
            "M7 14v3h3",
        )
    }

    val BringFront: ImageVector by lazy {
        outline(
            "WhiteboardBringFront",
            "M8 4h10a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2",
            "M4 8v10a2 2 0 0 0 2 2h10",
        )
    }

    val SendBack: ImageVector by lazy {
        outline(
            "WhiteboardSendBack",
            "M4 6a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2z",
            "M16 8h2a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2v-2",
        )
    }

    val AlignElementsLeft: ImageVector by lazy {
        outline(
            "WhiteboardAlignLeft",
            "M4 4v16",
            "M8 7h10v3h-10z",
            "M8 14h6v3h-6z",
        )
    }

    val AlignElementsCenterH: ImageVector by lazy {
        outline(
            "WhiteboardAlignCenterH",
            "M12 4v3",
            "M12 10v4",
            "M12 17v3",
            "M6 7h12v3h-12z",
            "M8 14h8v3h-8z",
        )
    }

    val AlignElementsRight: ImageVector by lazy {
        outline(
            "WhiteboardAlignRight",
            "M20 4v16",
            "M6 7h10v3h-10z",
            "M10 14h6v3h-6z",
        )
    }

    val AlignElementsTop: ImageVector by lazy {
        outline(
            "WhiteboardAlignTop",
            "M4 4h16",
            "M7 8v10h3v-10z",
            "M14 8v6h3v-6z",
        )
    }

    val AlignElementsCenterV: ImageVector by lazy {
        outline(
            "WhiteboardAlignCenterV",
            "M4 12h3",
            "M10 12h4",
            "M17 12h3",
            "M7 6v12h3v-12z",
            "M14 8v8h3v-8z",
        )
    }

    val AlignElementsBottom: ImageVector by lazy {
        outline(
            "WhiteboardAlignBottom",
            "M4 20h16",
            "M7 6v10h3v-10z",
            "M14 10v6h3v-6z",
        )
    }

    val DistributeH: ImageVector by lazy {
        outline(
            "WhiteboardDistributeH",
            "M4 4v16",
            "M20 4v16",
            "M9 7h6v10h-6z",
        )
    }

    val DistributeV: ImageVector by lazy {
        outline(
            "WhiteboardDistributeV",
            "M4 4h16",
            "M4 20h16",
            "M7 9h10v6h-10z",
        )
    }

    val SidePeek: ImageVector by lazy {
        outline(
            "WhiteboardSidePeek",
            "M4 4m0 2a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2z",
            "M14 4v16",
        )
    }

    val LockElement: ImageVector by lazy {
        outline(
            "WhiteboardLockElement",
            "M5 13a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6z",
            "M11 16a1 1 0 1 0 2 0a1 1 0 0 0 -2 0",
            "M8 11v-4a4 4 0 1 1 8 0v4",
        )
    }

    val UnlockElement: ImageVector by lazy {
        outline(
            "WhiteboardUnlockElement",
            "M5 13a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6z",
            "M11 16a1 1 0 1 0 2 0a1 1 0 0 0 -2 0",
            "M8 11v-5a4 4 0 0 1 7.25 -2.35",
        )
    }

    val Duplicate: ImageVector by lazy {
        outline(
            "WhiteboardDuplicate",
            "M8 8m0 2a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2z",
            "M16 8v-2a2 2 0 0 0 -2 -2h-8a2 2 0 0 0 -2 2v8a2 2 0 0 0 2 2h2",
        )
    }

    val CornerRadius: ImageVector by lazy {
        outline(
            "WhiteboardCornerRadius",
            "M4 19v-7a8 8 0 0 1 8 -8h7",
        )
    }

    val Opacity: ImageVector by lazy {
        outline(
            "WhiteboardOpacity",
            "M12 3l6.5 6.5a9.192 9.192 0 1 1 -13 0z",
        )
    }
}
