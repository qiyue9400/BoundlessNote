package com.boundlessnote.app.engine

import com.boundlessnote.app.model.FrameAnchor
import com.boundlessnote.app.model.NoteDocument
import com.boundlessnote.app.model.StickerAsset
import com.boundlessnote.app.model.Stroke
import com.boundlessnote.app.model.StrokePoint
import com.boundlessnote.app.model.WorldRect
import com.boundlessnote.app.model.newId
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class LassoSelection(
    val strokeIds: Set<String> = emptySet(),
    val textBoxIds: Set<String> = emptySet(),
    val stickyNoteIds: Set<String> = emptySet(),
    val imageIds: Set<String> = emptySet(),
    val bounds: WorldRect = WorldRect.EMPTY
) {
    val isEmpty: Boolean
        get() = strokeIds.isEmpty() && textBoxIds.isEmpty() && stickyNoteIds.isEmpty() && imageIds.isEmpty()

    val totalCount: Int
        get() = strokeIds.size + textBoxIds.size + stickyNoteIds.size + imageIds.size
}

object LassoEngine {

    fun isPointInPolygon(px: Float, py: Float, polygon: List<Vec2>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val xi = polygon[i].x
            val yi = polygon[i].y
            val xj = polygon[j].x
            val yj = polygon[j].y
            val intersects = ((yi > py) != (yj > py)) &&
                (px < (xj - xi) * (py - yi) / ((yj - yi).takeIf { it != 0f } ?: 1e-6f) + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    fun selectByPolygon(doc: NoteDocument, polygon: List<Vec2>): LassoSelection {
        if (polygon.size < 3) return LassoSelection()
        var polyBounds = WorldRect.EMPTY
        for (pt in polygon) {
            polyBounds = polyBounds.union(WorldRect(pt.x, pt.y, pt.x, pt.y))
        }

        val strokeIds = LinkedHashSet<String>()
        val textBoxIds = LinkedHashSet<String>()
        val stickyIds = LinkedHashSet<String>()
        val imageIds = LinkedHashSet<String>()
        var selBounds = WorldRect.EMPTY

        for (stroke in doc.strokes) {
            if (!doc.isLayerVisible(stroke.layerId) || doc.isLayerLocked(stroke.layerId)) continue
            if (!stroke.bounds.intersects(polyBounds)) continue
            val hits = stroke.points.count { isPointInPolygon(it.x, it.y, polygon) }
            if (hits > 0 && (hits * 5 >= stroke.points.size * 2 || isPointInPolygon(stroke.bounds.centerX, stroke.bounds.centerY, polygon))) {
                strokeIds.add(stroke.id)
                selBounds = selBounds.union(stroke.bounds)
            }
        }

        for (tb in doc.textBoxes) {
            if (tb.locked || !doc.isLayerVisible(tb.layerId) || doc.isLayerLocked(tb.layerId)) continue
            if (isRectMatchedByPolygon(tb.bounds, polyBounds, polygon)) {
                textBoxIds.add(tb.id)
                selBounds = selBounds.union(tb.bounds)
            }
        }

        for (sn in doc.stickyNotes) {
            if (sn.locked || !doc.isLayerVisible(sn.layerId) || doc.isLayerLocked(sn.layerId)) continue
            if (isRectMatchedByPolygon(sn.bounds, polyBounds, polygon)) {
                stickyIds.add(sn.id)
                selBounds = selBounds.union(sn.bounds)
            }
        }

        for (img in doc.images) {
            if (img.locked || !doc.isLayerVisible(img.layerId) || doc.isLayerLocked(img.layerId)) continue
            if (isRectMatchedByPolygon(img.bounds, polyBounds, polygon)) {
                imageIds.add(img.id)
                selBounds = selBounds.union(img.bounds)
            }
        }

        return LassoSelection(strokeIds, textBoxIds, stickyIds, imageIds, selBounds)
    }

    fun selectByRect(doc: NoteDocument, rawRect: WorldRect): LassoSelection {
        if (rawRect.isEmpty) return LassoSelection()
        val rect = WorldRect(
            minX = min(rawRect.minX, rawRect.maxX),
            minY = min(rawRect.minY, rawRect.maxY),
            maxX = max(rawRect.minX, rawRect.maxX),
            maxY = max(rawRect.minY, rawRect.maxY)
        )
        if (rect.width < 6f && rect.height < 6f) return LassoSelection()

        val strokeIds = LinkedHashSet<String>()
        val textBoxIds = LinkedHashSet<String>()
        val stickyIds = LinkedHashSet<String>()
        val imageIds = LinkedHashSet<String>()
        var selBounds = WorldRect.EMPTY

        for (stroke in doc.strokes) {
            if (!doc.isLayerVisible(stroke.layerId) || doc.isLayerLocked(stroke.layerId)) continue
            if (!stroke.bounds.intersects(rect)) continue
            val hits = stroke.points.count { rect.contains(it.x, it.y) }
            if (hits > 0 && (hits * 5 >= stroke.points.size * 2 || rect.contains(stroke.bounds.centerX, stroke.bounds.centerY))) {
                strokeIds.add(stroke.id)
                selBounds = selBounds.union(stroke.bounds)
            }
        }

        for (tb in doc.textBoxes) {
            if (tb.locked || !doc.isLayerVisible(tb.layerId) || doc.isLayerLocked(tb.layerId)) continue
            if (isRectMatchedByBox(tb.bounds, rect)) {
                textBoxIds.add(tb.id)
                selBounds = selBounds.union(tb.bounds)
            }
        }

        for (sn in doc.stickyNotes) {
            if (sn.locked || !doc.isLayerVisible(sn.layerId) || doc.isLayerLocked(sn.layerId)) continue
            if (isRectMatchedByBox(sn.bounds, rect)) {
                stickyIds.add(sn.id)
                selBounds = selBounds.union(sn.bounds)
            }
        }

        for (img in doc.images) {
            if (img.locked || !doc.isLayerVisible(img.layerId) || doc.isLayerLocked(img.layerId)) continue
            if (isRectMatchedByBox(img.bounds, rect)) {
                imageIds.add(img.id)
                selBounds = selBounds.union(img.bounds)
            }
        }

        return LassoSelection(strokeIds, textBoxIds, stickyIds, imageIds, selBounds)
    }

    /**
     * One-tap select all unlocked visible notes (either within [regionFilter] such as current page, or whole document).
     */
    fun selectAllEditable(doc: NoteDocument, regionFilter: WorldRect? = null): LassoSelection {
        val strokeIds = LinkedHashSet<String>()
        val textBoxIds = LinkedHashSet<String>()
        val stickyIds = LinkedHashSet<String>()
        val imageIds = LinkedHashSet<String>()
        var selBounds = WorldRect.EMPTY

        fun inRegion(bounds: WorldRect): Boolean {
            return regionFilter == null || regionFilter.contains(bounds.centerX, bounds.centerY) || bounds.intersects(regionFilter)
        }

        for (stroke in doc.strokes) {
            if (!doc.isLayerVisible(stroke.layerId) || doc.isLayerLocked(stroke.layerId)) continue
            if (inRegion(stroke.bounds)) {
                strokeIds.add(stroke.id)
                selBounds = selBounds.union(stroke.bounds)
            }
        }
        for (tb in doc.textBoxes) {
            if (tb.locked || !doc.isLayerVisible(tb.layerId) || doc.isLayerLocked(tb.layerId)) continue
            if (inRegion(tb.bounds)) {
                textBoxIds.add(tb.id)
                selBounds = selBounds.union(tb.bounds)
            }
        }
        for (sn in doc.stickyNotes) {
            if (sn.locked || !doc.isLayerVisible(sn.layerId) || doc.isLayerLocked(sn.layerId)) continue
            if (inRegion(sn.bounds)) {
                stickyIds.add(sn.id)
                selBounds = selBounds.union(sn.bounds)
            }
        }
        for (img in doc.images) {
            if (img.locked || !doc.isLayerVisible(img.layerId) || doc.isLayerLocked(img.layerId)) continue
            if (inRegion(img.bounds)) {
                imageIds.add(img.id)
                selBounds = selBounds.union(img.bounds)
            }
        }
        return LassoSelection(strokeIds, textBoxIds, stickyIds, imageIds, selBounds)
    }

    private fun isRectMatchedByPolygon(bounds: WorldRect, polyBounds: WorldRect, polygon: List<Vec2>): Boolean {
        if (!bounds.intersects(polyBounds)) return false
        if (isPointInPolygon(bounds.centerX, bounds.centerY, polygon)) return true
        var cornersInside = 0
        if (isPointInPolygon(bounds.minX, bounds.minY, polygon)) cornersInside++
        if (isPointInPolygon(bounds.maxX, bounds.minY, polygon)) cornersInside++
        if (isPointInPolygon(bounds.minX, bounds.maxY, polygon)) cornersInside++
        if (isPointInPolygon(bounds.maxX, bounds.maxY, polygon)) cornersInside++
        return cornersInside >= 2
    }

    private fun isRectMatchedByBox(bounds: WorldRect, box: WorldRect): Boolean {
        if (!bounds.intersects(box)) return false
        if (box.contains(bounds.centerX, bounds.centerY)) return true
        val interL = max(bounds.minX, box.minX)
        val interT = max(bounds.minY, box.minY)
        val interR = min(bounds.maxX, box.maxX)
        val interB = min(bounds.maxY, box.maxY)
        val interArea = max(0f, interR - interL) * max(0f, interB - interT)
        val itemArea = max(1f, bounds.width * bounds.height)
        return interArea >= itemArea * 0.30f
    }

    fun recomputeBounds(doc: NoteDocument, selection: LassoSelection): LassoSelection {
        var b = WorldRect.EMPTY
        doc.strokes.filter { it.id in selection.strokeIds }.forEach { b = b.union(it.bounds) }
        doc.textBoxes.filter { it.id in selection.textBoxIds }.forEach { b = b.union(it.bounds) }
        doc.stickyNotes.filter { it.id in selection.stickyNoteIds }.forEach { b = b.union(it.bounds) }
        doc.images.filter { it.id in selection.imageIds }.forEach { b = b.union(it.bounds) }
        return selection.copy(bounds = b)
    }

    fun translateSelection(doc: NoteDocument, selection: LassoSelection, dx: Float, dy: Float): NoteDocument {
        if (selection.isEmpty || (dx == 0f && dy == 0f)) return doc
        return doc.copy(
            strokes = doc.strokes.map { s ->
                if (s.id in selection.strokeIds) {
                    val moved = s.points.map { it.copy(x = it.x + dx, y = it.y + dy) }
                    s.copy(points = moved, bounds = Stroke.computeBounds(moved, s.baseWidth * 1.5f))
                } else s
            },
            textBoxes = doc.textBoxes.map { tb ->
                if (tb.id in selection.textBoxIds) tb.copy(x = tb.x + dx, y = tb.y + dy) else tb
            },
            stickyNotes = doc.stickyNotes.map { sn ->
                if (sn.id in selection.stickyNoteIds) sn.copy(x = sn.x + dx, y = sn.y + dy) else sn
            },
            images = doc.images.map { img ->
                if (img.id in selection.imageIds) img.copy(x = img.x + dx, y = img.y + dy) else img
            }
        )
    }

    fun transformSelection(
        doc: NoteDocument,
        selection: LassoSelection,
        scaleFactor: Float,
        angleRad: Float,
        pivotX: Float,
        pivotY: Float
    ): NoteDocument {
        if (selection.isEmpty) return doc
        val cosA = cos(angleRad.toDouble()).toFloat()
        val sinA = sin(angleRad.toDouble()).toFloat()
        val safeScale = scaleFactor.coerceIn(0.2f, 5f)

        fun tx(x: Float, y: Float): Pair<Float, Float> {
            val rx = (x - pivotX) * safeScale
            val ry = (y - pivotY) * safeScale
            return (pivotX + rx * cosA - ry * sinA) to (pivotY + rx * sinA + ry * cosA)
        }

        return doc.copy(
            strokes = doc.strokes.map { s ->
                if (s.id in selection.strokeIds) {
                    val newPts = s.points.map { p ->
                        val (nx, ny) = tx(p.x, p.y)
                        p.copy(x = nx, y = ny)
                    }
                    val newWidth = (s.baseWidth * safeScale).coerceIn(1f, 64f)
                    s.copy(
                        points = newPts,
                        baseWidth = newWidth,
                        bounds = Stroke.computeBounds(newPts, newWidth * 1.5f)
                    )
                } else s
            },
            textBoxes = doc.textBoxes.map { tb ->
                if (tb.id in selection.textBoxIds) {
                    val (ncx, ncy) = tx(tb.bounds.centerX, tb.bounds.centerY)
                    val nw = (tb.width * safeScale).coerceAtLeast(100f)
                    val nh = (tb.height * safeScale).coerceAtLeast(60f)
                    tb.copy(
                        x = ncx - nw * 0.5f,
                        y = ncy - nh * 0.5f,
                        width = nw,
                        height = nh,
                        fontSize = (tb.fontSize * safeScale).coerceIn(10f, 64f)
                    )
                } else tb
            },
            stickyNotes = doc.stickyNotes.map { sn ->
                if (sn.id in selection.stickyNoteIds) {
                    val (ncx, ncy) = tx(sn.bounds.centerX, sn.bounds.centerY)
                    val nw = (sn.width * safeScale).coerceAtLeast(100f)
                    val nh = (sn.height * safeScale).coerceAtLeast(80f)
                    sn.copy(x = ncx - nw * 0.5f, y = ncy - nh * 0.5f, width = nw, height = nh)
                } else sn
            },
            images = doc.images.map { img ->
                if (img.id in selection.imageIds) {
                    val (ncx, ncy) = tx(img.bounds.centerX, img.bounds.centerY)
                    val nw = (img.width * safeScale).coerceAtLeast(48f)
                    val nh = (img.height * safeScale).coerceAtLeast(48f)
                    img.copy(
                        x = ncx - nw * 0.5f,
                        y = ncy - nh * 0.5f,
                        width = nw,
                        height = nh,
                        rotationDeg = (img.rotationDeg + Math.toDegrees(angleRad.toDouble()).toFloat()) % 360f
                    )
                } else img
            }
        )
    }

    fun recolorSelection(doc: NoteDocument, selection: LassoSelection, colorArgb: Int): NoteDocument {
        if (selection.isEmpty) return doc
        return doc.copy(
            strokes = doc.strokes.map { s ->
                if (s.id in selection.strokeIds) s.copy(colorArgb = colorArgb) else s
            },
            textBoxes = doc.textBoxes.map { tb ->
                if (tb.id in selection.textBoxIds) tb.copy(colorArgb = colorArgb) else tb
            }
        )
    }

    fun duplicateSelection(
        doc: NoteDocument,
        selection: LassoSelection,
        offsetX: Float = 36f,
        offsetY: Float = 36f
    ): Pair<NoteDocument, LassoSelection> {
        if (selection.isEmpty) return doc to selection
        val newStrokeIds = LinkedHashSet<String>()
        val newTextIds = LinkedHashSet<String>()
        val newStickyIds = LinkedHashSet<String>()
        val newImageIds = LinkedHashSet<String>()

        val extraStrokes = doc.strokes.filter { it.id in selection.strokeIds }.map { s ->
            val id = newId()
            newStrokeIds.add(id)
            val moved = s.points.map { it.copy(x = it.x + offsetX, y = it.y + offsetY) }
            s.copy(id = id, points = moved, bounds = Stroke.computeBounds(moved, s.baseWidth * 1.5f))
        }
        val extraText = doc.textBoxes.filter { it.id in selection.textBoxIds }.map { tb ->
            val id = newId()
            newTextIds.add(id)
            tb.copy(id = id, x = tb.x + offsetX, y = tb.y + offsetY)
        }
        val extraSticky = doc.stickyNotes.filter { it.id in selection.stickyNoteIds }.map { sn ->
            val id = newId()
            newStickyIds.add(id)
            sn.copy(id = id, x = sn.x + offsetX, y = sn.y + offsetY)
        }
        val extraImages = doc.images.filter { it.id in selection.imageIds }.map { img ->
            val id = newId()
            newImageIds.add(id)
            img.copy(id = id, x = img.x + offsetX, y = img.y + offsetY)
        }

        val updated = doc.copy(
            strokes = doc.strokes + extraStrokes,
            textBoxes = doc.textBoxes + extraText,
            stickyNotes = doc.stickyNotes + extraSticky,
            images = doc.images + extraImages
        )
        val newSel = recomputeBounds(
            updated,
            LassoSelection(newStrokeIds, newTextIds, newStickyIds, newImageIds)
        )
        return updated to newSel
    }

    fun deleteSelection(doc: NoteDocument, selection: LassoSelection): NoteDocument {
        if (selection.isEmpty) return doc
        val removedNodeIds = selection.textBoxIds + selection.stickyNoteIds + selection.imageIds
        return doc.copy(
            strokes = doc.strokes.filterNot { it.id in selection.strokeIds },
            textBoxes = doc.textBoxes.filterNot { it.id in selection.textBoxIds },
            stickyNotes = doc.stickyNotes.filterNot { it.id in selection.stickyNoteIds },
            images = doc.images.filterNot { it.id in selection.imageIds },
            connectors = doc.connectors.filterNot { it.fromNodeId in removedNodeIds || it.toNodeId in removedNodeIds }
        )
    }

    fun packSelectionAsFrame(doc: NoteDocument, selection: LassoSelection, frameName: String): NoteDocument {
        if (selection.isEmpty || selection.bounds.isEmpty) return doc
        val padded = selection.bounds.expanded(36f)
        val frame = FrameAnchor(
            name = frameName.ifBlank { "画板 ${doc.frames.size + 1}" },
            x = padded.minX,
            y = padded.minY,
            width = padded.width.coerceAtLeast(240f),
            height = padded.height.coerceAtLeast(180f),
            order = doc.frames.size
        )
        return doc.copy(frames = doc.frames + frame)
    }

    fun extractSelectionAsSticker(doc: NoteDocument, selection: LassoSelection, name: String): StickerAsset? {
        val selectedStrokes = doc.strokes.filter { it.id in selection.strokeIds }
        if (selectedStrokes.isEmpty()) return null
        var bounds = WorldRect.EMPTY
        selectedStrokes.forEach { bounds = bounds.union(it.bounds) }
        if (bounds.isEmpty) return null

        // Normalize strokes to origin (0, 0)
        val normalized = selectedStrokes.map { s ->
            val shifted = s.points.map { StrokePoint(it.x - bounds.minX, it.y - bounds.minY, it.pressure, it.tilt, it.timestamp) }
            s.copy(id = newId(), points = shifted, bounds = Stroke.computeBounds(shifted, s.baseWidth * 1.5f))
        }
        val normBounds = WorldRect(0f, 0f, bounds.width, bounds.height)
        return StickerAsset(
            name = name.ifBlank { "手绘贴纸" },
            strokes = normalized,
            bounds = normBounds
        )
    }
}
