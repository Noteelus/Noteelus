package com.melanoxy.noteelus.core.notee.whiteboard

import com.melanoxy.noteelus.core.common.randomUUID

enum class BoardAlignOp {
    LEFT,
    CENTER_H,
    RIGHT,
    TOP,
    CENTER_V,
    BOTTOM,
}

enum class BoardDistributeOp {
    HORIZONTAL,
    VERTICAL,
}

enum class BoardZOrderOp {
    BRING_TO_FRONT,
    BRING_FORWARD,
    SEND_BACKWARD,
    SEND_TO_BACK,
}

/**
 * Pure immutable transformations over [WhiteboardDocument].
 */
object WhiteboardOperations {

    fun nextZIndex(doc: WhiteboardDocument): Int =
        (doc.elements.maxOfOrNull { it.zIndex } ?: -1) + 1

    fun addElement(doc: WhiteboardDocument, element: BoardElement): WhiteboardDocument {
        val nextZ = nextZIndex(doc)
        val normalized = withZIndex(element, nextZ)
        return syncFrameContainment(doc.copy(elements = doc.elements + normalized))
    }

    fun updateElement(doc: WhiteboardDocument, updated: BoardElement): WhiteboardDocument {
        val next = doc.elements.map { if (it.id == updated.id) updated else it }
        return syncFrameContainment(doc.copy(elements = next))
    }

    fun deleteElements(doc: WhiteboardDocument, idsToDelete: Set<String>): WhiteboardDocument {
        if (idsToDelete.isEmpty()) return doc
        val unlockedIds = doc.elements
            .filter { it.id in idsToDelete && !it.locked }
            .mapTo(HashSet()) { it.id }
        if (unlockedIds.isEmpty()) return doc

        val byId = doc.elements.associateBy { it.id }
        val remaining = doc.elements.filterNot { it.id in unlockedIds }.map { el ->
            when {
                el is BoardElement.Connector -> {
                    var updated = el
                    if (el.startBinding != null && el.startBinding.elementId in unlockedIds) {
                        val pt = byId[el.startBinding.elementId]?.let { WhiteboardGeometry.resolveBindingPoint(el.startBinding, it) } ?: el.start
                        updated = updated.copy(start = pt, startBinding = null)
                    }
                    if (el.endBinding != null && el.endBinding.elementId in unlockedIds) {
                        val pt = byId[el.endBinding.elementId]?.let { WhiteboardGeometry.resolveBindingPoint(el.endBinding, it) } ?: el.end
                        updated = updated.copy(end = pt, endBinding = null)
                    }
                    updated
                }
                el.frameId in unlockedIds -> withFrameId(el, null)
                else -> el
            }
        }
        return doc.copy(elements = remaining)
    }

    fun expandSelectionWithGroupsAndFrames(
        doc: WhiteboardDocument,
        seedIds: Set<String>,
        includeFrameChildren: Boolean = true,
    ): Set<String> {
        if (seedIds.isEmpty()) return emptySet()
        val result = seedIds.toMutableSet()
        val groupIds = doc.elements.filter { it.id in seedIds }.mapNotNullTo(HashSet()) { it.groupId }
        if (groupIds.isNotEmpty()) {
            doc.elements.forEach { if (it.groupId in groupIds) result += it.id }
        }
        if (includeFrameChildren) {
            val frameIds = doc.elements.filter { it.id in result && it is BoardElement.Frame }.mapTo(HashSet()) { it.id }
            if (frameIds.isNotEmpty()) {
                doc.elements.forEach { if (it.frameId in frameIds) result += it.id }
            }
        }
        return result
    }

    fun moveElements(
        doc: WhiteboardDocument,
        selectedIds: Set<String>,
        dx: Float,
        dy: Float,
        includeFrameChildren: Boolean = true,
    ): WhiteboardDocument {
        if (dx == 0f && dy == 0f) return doc
        val targets = expandSelectionWithGroupsAndFrames(doc, selectedIds, includeFrameChildren)
        val movedIds = doc.elements.filter { it.id in targets && !it.locked }.mapTo(HashSet()) { it.id }
        if (movedIds.isEmpty()) return doc

        val next = doc.elements.map { el ->
            if (el.id in movedIds) {
                translateElement(el, dx, dy)
            } else {
                el
            }
        }
        return syncFrameContainment(doc.copy(elements = next))
    }

    fun translateElement(el: BoardElement, dx: Float, dy: Float): BoardElement = when (el) {
        is BoardElement.Shape -> el.copy(x = el.x + dx, y = el.y + dy)
        is BoardElement.TextBlock -> el.copy(x = el.x + dx, y = el.y + dy)
        is BoardElement.StickyNote -> el.copy(x = el.x + dx, y = el.y + dy)
        is BoardElement.Frame -> el.copy(x = el.x + dx, y = el.y + dy)
        is BoardElement.ImageElement -> el.copy(x = el.x + dx, y = el.y + dy)
        is BoardElement.NoteCard -> el.copy(x = el.x + dx, y = el.y + dy)
        is BoardElement.Freehand -> el.copy(points = el.points.map { BoardPoint(it.x + dx, it.y + dy) })
        is BoardElement.Connector -> el.copy(
            start = if (el.startBinding == null) BoardPoint(el.start.x + dx, el.start.y + dy) else el.start,
            end = if (el.endBinding == null) BoardPoint(el.end.x + dx, el.end.y + dy) else el.end,
            waypoints = el.waypoints.map { BoardPoint(it.x + dx, it.y + dy) },
        )
    }

    fun alignElements(doc: WhiteboardDocument, selectedIds: Set<String>, op: BoardAlignOp): WhiteboardDocument {
        val movable = doc.elements.filter { it.id in selectedIds && !it.locked }
        if (movable.size < 2) return doc
        val byId = doc.elements.associateBy { it.id }
        val boxes = movable.associate { it.id to WhiteboardGeometry.boundsOf(it, byId) }
        val union = BoardBounds(
            left = boxes.values.minOf { it.left },
            top = boxes.values.minOf { it.top },
            right = boxes.values.maxOf { it.right },
            bottom = boxes.values.maxOf { it.bottom },
        )
        val updated = doc.elements.map { el ->
            val b = boxes[el.id] ?: return@map el
            val (dx, dy) = when (op) {
                BoardAlignOp.LEFT -> (union.left - b.left) to 0f
                BoardAlignOp.CENTER_H -> (union.centerX - b.centerX) to 0f
                BoardAlignOp.RIGHT -> (union.right - b.right) to 0f
                BoardAlignOp.TOP -> 0f to (union.top - b.top)
                BoardAlignOp.CENTER_V -> 0f to (union.centerY - b.centerY)
                BoardAlignOp.BOTTOM -> 0f to (union.bottom - b.bottom)
            }
            translateElement(el, dx, dy)
        }
        return syncFrameContainment(doc.copy(elements = updated))
    }

    fun distributeElements(doc: WhiteboardDocument, selectedIds: Set<String>, op: BoardDistributeOp): WhiteboardDocument {
        val movable = doc.elements.filter { it.id in selectedIds && !it.locked }
        if (movable.size < 3) return doc
        val byId = doc.elements.associateBy { it.id }
        val boxes = movable.associate { it.id to WhiteboardGeometry.boundsOf(it, byId) }
        val deltas = HashMap<String, Pair<Float, Float>>()

        when (op) {
            BoardDistributeOp.HORIZONTAL -> {
                val sorted = movable.sortedBy { boxes.getValue(it.id).centerX }
                val first = boxes.getValue(sorted.first().id).centerX
                val last = boxes.getValue(sorted.last().id).centerX
                val step = (last - first) / (sorted.size - 1)
                sorted.forEachIndexed { idx, el ->
                    val targetCx = first + idx * step
                    val curCx = boxes.getValue(el.id).centerX
                    deltas[el.id] = (targetCx - curCx) to 0f
                }
            }
            BoardDistributeOp.VERTICAL -> {
                val sorted = movable.sortedBy { boxes.getValue(it.id).centerY }
                val first = boxes.getValue(sorted.first().id).centerY
                val last = boxes.getValue(sorted.last().id).centerY
                val step = (last - first) / (sorted.size - 1)
                sorted.forEachIndexed { idx, el ->
                    val targetCy = first + idx * step
                    val curCy = boxes.getValue(el.id).centerY
                    deltas[el.id] = 0f to (targetCy - curCy)
                }
            }
        }

        val updated = doc.elements.map { el ->
            val (dx, dy) = deltas[el.id] ?: return@map el
            translateElement(el, dx, dy)
        }
        return syncFrameContainment(doc.copy(elements = updated))
    }

    fun reorderElements(doc: WhiteboardDocument, selectedIds: Set<String>, op: BoardZOrderOp): WhiteboardDocument {
        if (selectedIds.isEmpty() || doc.elements.size <= 1) return doc
        val sorted = doc.elements.sortedBy { it.zIndex }.toMutableList()
        val reordered = when (op) {
            BoardZOrderOp.BRING_TO_FRONT -> {
                val rest = sorted.filterNot { it.id in selectedIds }
                val picked = sorted.filter { it.id in selectedIds }
                rest + picked
            }
            BoardZOrderOp.SEND_TO_BACK -> {
                val picked = sorted.filter { it.id in selectedIds }
                val rest = sorted.filterNot { it.id in selectedIds }
                picked + rest
            }
            BoardZOrderOp.BRING_FORWARD -> {
                for (i in sorted.lastIndex - 1 downTo 0) {
                    if (sorted[i].id in selectedIds && sorted[i + 1].id !in selectedIds) {
                        val tmp = sorted[i]
                        sorted[i] = sorted[i + 1]
                        sorted[i + 1] = tmp
                    }
                }
                sorted
            }
            BoardZOrderOp.SEND_BACKWARD -> {
                for (i in 1..sorted.lastIndex) {
                    if (sorted[i].id in selectedIds && sorted[i - 1].id !in selectedIds) {
                        val tmp = sorted[i]
                        sorted[i] = sorted[i - 1]
                        sorted[i - 1] = tmp
                    }
                }
                sorted
            }
        }
        val normalized = reordered.mapIndexed { idx, el -> withZIndex(el, idx) }
        return doc.copy(elements = normalized)
    }

    fun groupElements(doc: WhiteboardDocument, selectedIds: Set<String>): WhiteboardDocument {
        if (selectedIds.size < 2) return doc
        val gid = "grp_${randomUUID.take(8)}"
        return doc.copy(elements = doc.elements.map { if (it.id in selectedIds) withGroupId(it, gid) else it })
    }

    fun ungroupElements(doc: WhiteboardDocument, selectedIds: Set<String>): WhiteboardDocument {
        val groupIds = doc.elements.filter { it.id in selectedIds }.mapNotNullTo(HashSet()) { it.groupId }
        if (groupIds.isEmpty()) return doc
        return doc.copy(elements = doc.elements.map { if (it.groupId in groupIds) withGroupId(it, null) else it })
    }

    fun setLocked(doc: WhiteboardDocument, selectedIds: Set<String>, locked: Boolean): WhiteboardDocument {
        if (selectedIds.isEmpty()) return doc
        return doc.copy(elements = doc.elements.map { if (it.id in selectedIds) withLocked(it, locked) else it })
    }

    fun duplicateElements(
        doc: WhiteboardDocument,
        elementsToClone: List<BoardElement>,
        dx: Float = 24f,
        dy: Float = 24f,
    ): Pair<WhiteboardDocument, Set<String>> {
        if (elementsToClone.isEmpty()) return doc to emptySet()
        val idMap = elementsToClone.associate { it.id to "el_${randomUUID.take(8)}" }
        val groupMap = elementsToClone.mapNotNull { it.groupId }.distinct().associateWith { "grp_${randomUUID.take(8)}" }
        var nextZ = nextZIndex(doc)
        val clones = elementsToClone.sortedBy { it.zIndex }.map { src ->
            val newId = idMap.getValue(src.id)
            val newGroup = src.groupId?.let { groupMap[it] }
            val translated = translateElement(src, dx, dy)
            val rebound = if (translated is BoardElement.Connector) {
                translated.copy(
                    startBinding = translated.startBinding?.let { b ->
                        val mapped = idMap[b.elementId]
                        if (mapped != null) b.copy(elementId = mapped) else null
                    },
                    endBinding = translated.endBinding?.let { b ->
                        val mapped = idMap[b.elementId]
                        if (mapped != null) b.copy(elementId = mapped) else null
                    },
                )
            } else translated
            val finalized = withIdentityAndZ(rebound, newId, nextZ++, newGroup, locked = false)
            finalized
        }
        val nextDoc = syncFrameContainment(doc.copy(elements = doc.elements + clones))
        return nextDoc to idMap.values.toSet()
    }

    fun syncFrameContainment(doc: WhiteboardDocument): WhiteboardDocument {
        val frames = doc.elements.filterIsInstance<BoardElement.Frame>().sortedByDescending { it.zIndex }
        if (frames.isEmpty()) {
            return if (doc.elements.any { it.frameId != null }) {
                doc.copy(elements = doc.elements.map { if (it.frameId != null) withFrameId(it, null) else it })
            } else doc
        }
        val byId = doc.elements.associateBy { it.id }
        val frameBoxes = frames.associate { it.id to BoardBounds(it.x, it.y, it.x + it.width, it.y + it.height) }
        val updated = doc.elements.map { el ->
            if (el is BoardElement.Frame) return@map el
            val elBounds = WhiteboardGeometry.boundsOf(el, byId)
            val center = elBounds.center
            val enclosing = frames.firstOrNull { frame ->
                val fb = frameBoxes.getValue(frame.id)
                fb.contains(center) && (fb.containsAll(elBounds) || (elBounds.width < fb.width && elBounds.height < fb.height))
            }
            val nextFrameId = enclosing?.id
            if (el.frameId == nextFrameId) el else withFrameId(el, nextFrameId)
        }
        return doc.copy(elements = updated)
    }

    fun withZIndex(el: BoardElement, z: Int): BoardElement = when (el) {
        is BoardElement.Shape -> el.copy(zIndex = z)
        is BoardElement.Connector -> el.copy(zIndex = z)
        is BoardElement.Freehand -> el.copy(zIndex = z)
        is BoardElement.TextBlock -> el.copy(zIndex = z)
        is BoardElement.StickyNote -> el.copy(zIndex = z)
        is BoardElement.Frame -> el.copy(zIndex = z)
        is BoardElement.ImageElement -> el.copy(zIndex = z)
        is BoardElement.NoteCard -> el.copy(zIndex = z)
    }

    fun withGroupId(el: BoardElement, groupId: String?): BoardElement = when (el) {
        is BoardElement.Shape -> el.copy(groupId = groupId)
        is BoardElement.Connector -> el.copy(groupId = groupId)
        is BoardElement.Freehand -> el.copy(groupId = groupId)
        is BoardElement.TextBlock -> el.copy(groupId = groupId)
        is BoardElement.StickyNote -> el.copy(groupId = groupId)
        is BoardElement.Frame -> el.copy(groupId = groupId)
        is BoardElement.ImageElement -> el.copy(groupId = groupId)
        is BoardElement.NoteCard -> el.copy(groupId = groupId)
    }

    fun withFrameId(el: BoardElement, frameId: String?): BoardElement = when (el) {
        is BoardElement.Shape -> el.copy(frameId = frameId)
        is BoardElement.Connector -> el.copy(frameId = frameId)
        is BoardElement.Freehand -> el.copy(frameId = frameId)
        is BoardElement.TextBlock -> el.copy(frameId = frameId)
        is BoardElement.StickyNote -> el.copy(frameId = frameId)
        is BoardElement.Frame -> el.copy(frameId = frameId)
        is BoardElement.ImageElement -> el.copy(frameId = frameId)
        is BoardElement.NoteCard -> el.copy(frameId = frameId)
    }

    fun withLocked(el: BoardElement, locked: Boolean): BoardElement = when (el) {
        is BoardElement.Shape -> el.copy(locked = locked)
        is BoardElement.Connector -> el.copy(locked = locked)
        is BoardElement.Freehand -> el.copy(locked = locked)
        is BoardElement.TextBlock -> el.copy(locked = locked)
        is BoardElement.StickyNote -> el.copy(locked = locked)
        is BoardElement.Frame -> el.copy(locked = locked)
        is BoardElement.ImageElement -> el.copy(locked = locked)
        is BoardElement.NoteCard -> el.copy(locked = locked)
    }

    private fun withIdentityAndZ(
        el: BoardElement,
        id: String,
        zIndex: Int,
        groupId: String?,
        locked: Boolean,
    ): BoardElement = when (el) {
        is BoardElement.Shape -> el.copy(id = id, zIndex = zIndex, groupId = groupId, locked = locked)
        is BoardElement.Connector -> el.copy(id = id, zIndex = zIndex, groupId = groupId, locked = locked)
        is BoardElement.Freehand -> el.copy(id = id, zIndex = zIndex, groupId = groupId, locked = locked)
        is BoardElement.TextBlock -> el.copy(id = id, zIndex = zIndex, groupId = groupId, locked = locked)
        is BoardElement.StickyNote -> el.copy(id = id, zIndex = zIndex, groupId = groupId, locked = locked)
        is BoardElement.Frame -> el.copy(id = id, zIndex = zIndex, groupId = groupId, locked = locked)
        is BoardElement.ImageElement -> el.copy(id = id, zIndex = zIndex, groupId = groupId, locked = locked)
        is BoardElement.NoteCard -> el.copy(id = id, zIndex = zIndex, groupId = groupId, locked = locked)
    }
}

/**
 * 100-step undo/redo history for in-canvas edits.
 */
class WhiteboardHistory(private val maxSteps: Int = 100) {
    private val undoStack = ArrayDeque<WhiteboardDocument>()
    private val redoStack = ArrayDeque<WhiteboardDocument>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun pushUndo(previous: WhiteboardDocument) {
        if (undoStack.lastOrNull() == previous) return
        if (undoStack.size >= maxSteps) undoStack.removeFirst()
        undoStack.addLast(previous)
        redoStack.clear()
    }

    fun undo(current: WhiteboardDocument): WhiteboardDocument? {
        val prev = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(current)
        return prev
    }

    fun redo(current: WhiteboardDocument): WhiteboardDocument? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(current)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
