package com.boundlessnote.app.engine

import com.boundlessnote.app.model.GridPattern
import com.boundlessnote.app.model.NoteDocument
import com.boundlessnote.app.model.NoteMode
import com.boundlessnote.app.model.PagePreset
import com.boundlessnote.app.model.Stroke
import com.boundlessnote.app.model.TapeStroke
import com.boundlessnote.app.model.WorldRect
import com.boundlessnote.app.model.newId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure geometry helpers for full-screen multi-page notebooks:
 * - Page world bounds & visible current-page index
 * - Elastic pull-to-add-page progress at the bottom of the last page
 * - Exact full-screen auto-fit viewport calculation
 */
object PagedNotebookPolicy {

    const val PULL_TRIGGER_PX = 145f
    const val PULL_MIN_UPWARD_DRAG_PX = 48f

    fun pagePitchWorld(doc: NoteDocument): Float =
        doc.effectivePageHeight() + TiledCanvasRenderer.PAGED_GAP_WORLD

    fun pageBoundsWorld(doc: NoteDocument, pageIndex: Int): WorldRect {
        val safeIdx = pageIndex.coerceAtLeast(0)
        val pw = doc.effectivePageWidth()
        val ph = doc.effectivePageHeight()
        val topY = safeIdx * pagePitchWorld(doc)
        return WorldRect(0f, topY, pw, topY + ph)
    }

    fun lastPageBottomWorld(doc: NoteDocument): Float {
        val count = max(1, doc.pageCount)
        return (count - 1) * pagePitchWorld(doc) + doc.effectivePageHeight()
    }

    fun pullFooterWorldRect(doc: NoteDocument, pullProgress: Float): WorldRect {
        val pw = doc.effectivePageWidth()
        val topY = lastPageBottomWorld(doc) + 12f
        val extraH = pullProgress.coerceIn(0f, 1.25f) * 26f
        val insetX = pw * 0.16f
        return WorldRect(insetX, topY, pw - insetX, topY + 62f + extraH)
    }

    fun computeVisiblePageIndex(
        doc: NoteDocument,
        viewport: ViewportTransform,
        viewHeight: Int
    ): Int {
        if (doc.mode != NoteMode.PAGED || doc.pageCount <= 1 || viewHeight <= 0) return 0
        val centerWorldY = viewport.screenToWorldY(viewHeight * 0.5f)
        val pitch = max(1f, pagePitchWorld(doc))
        return (centerWorldY / pitch).toInt().coerceIn(0, max(1, doc.pageCount) - 1)
    }

    /**
     * Computes elastic pull-to-add-page progress in [0f, 1.35f], where >= 1.0f commits a new page on release.
     * Requires a genuine vertical upward swipe past the bottom edge of the last page so ordinary pans never misfire.
     */
    fun computePullAddPageProgress(
        viewHeight: Int,
        gestureStartLastBottomScreenY: Float,
        currentLastBottomScreenY: Float,
        cumulativeDx: Float,
        cumulativeDy: Float
    ): Float {
        if (viewHeight <= 0) return 0f
        val upwardDragPx = -cumulativeDy
        if (upwardDragPx < PULL_MIN_UPWARD_DRAG_PX) return 0f
        if (upwardDragPx <= abs(cumulativeDx) * 1.05f) return 0f
        if (currentLastBottomScreenY >= viewHeight - 32f) return 0f

        val thresholdY = min(viewHeight - 64f, gestureStartLastBottomScreenY - PULL_MIN_UPWARD_DRAG_PX)
        val overPullPx = thresholdY - currentLastBottomScreenY
        if (overPullPx <= 0f) return 0f
        return (overPullPx / PULL_TRIGGER_PX).coerceIn(0f, 1.35f)
    }

    /**
     * Calibrates world page dimensions for [PagePreset.FULL_LANDSCAPE] so one page matches the tablet screen 1:1.
     */
    fun calibrateFullScreenPageSize(viewWidth: Int, viewHeight: Int): Pair<Float, Float> {
        if (viewWidth <= 0 || viewHeight <= 0) return 1280f to 800f
        val w = 1280f
        val h = (w * (viewHeight.toFloat() / viewWidth.toFloat())).coerceIn(620f, 2200f)
        return w to h
    }

    /**
     * Computes an edge-to-edge full-screen viewport showing [pageIndex].
     * For [PagePreset.FULL_LANDSCAPE], the page fills 100% of the screen width & height seamlessly.
     */
    fun computeFitPageViewport(
        doc: NoteDocument,
        pageIndex: Int,
        viewWidth: Int,
        viewHeight: Int,
        density: Float
    ): ViewportTransform {
        if (viewWidth <= 0 || viewHeight <= 0) return ViewportTransform(0.0, 0.0, 1.0)
        val pw = doc.effectivePageWidth()
        val ph = doc.effectivePageHeight()
        val pageTopWorld = pageIndex.coerceIn(0, max(1, doc.pageCount) - 1) * pagePitchWorld(doc)

        if (doc.pagePreset == PagePreset.FULL_LANDSCAPE) {
            val scale = (viewWidth.toDouble() / pw.toDouble()).coerceIn(0.35, 3.8)
            val renderedH = ph * scale
            val tx = (viewWidth - pw * scale) * 0.5
            val ty = if (renderedH < viewHeight) {
                (viewHeight - renderedH) * 0.5 - pageTopWorld * scale
            } else {
                -pageTopWorld * scale
            }
            return ViewportTransform(tx, ty, scale)
        }

        val padPx = 6f * density
        val usableW = max(120f, viewWidth - padPx * 2f)
        val usableH = max(120f, viewHeight - padPx * 2f)

        val scale = if (pw >= ph) {
            min(usableW / pw, usableH / ph).toDouble().coerceIn(0.35, 3.2)
        } else {
            ((usableW * 0.96f) / pw).toDouble().coerceIn(0.35, 2.6)
        }

        val tx = (viewWidth - pw * scale) * 0.5
        val ty = if (pw >= ph) {
            padPx + (usableH - ph * scale) * 0.5 - pageTopWorld * scale
        } else {
            padPx - pageTopWorld * scale
        }
        return ViewportTransform(tx, ty, scale)
    }

    /**
     * Smoothly refits a paged document's width when entering or resizing Huawei split-screen / phone orientation,
     * keeping the user's current vertical writing anchor intact so notes never jump or get clipped off-screen.
     */
    fun computeSplitScreenRefitViewport(
        doc: NoteDocument,
        currentViewport: ViewportTransform,
        oldWidth: Int,
        oldHeight: Int,
        newWidth: Int,
        newHeight: Int
    ): ViewportTransform {
        if (newWidth <= 0 || newHeight <= 0) return currentViewport
        val pw = doc.effectivePageWidth().coerceAtLeast(1f)
        val totalBottomWorld = lastPageBottomWorld(doc)
        val anchorScreenY = if (oldHeight > 0) oldHeight * 0.25f else newHeight * 0.25f
        val anchorWorldY = currentViewport.screenToWorldY(anchorScreenY).coerceIn(0f, totalBottomWorld)

        val newScale = (newWidth.toDouble() / pw.toDouble()).coerceIn(0.32, 3.8)
        val newTx = (newWidth - pw * newScale) * 0.5
        val rawTy = newHeight * 0.25 - anchorWorldY * newScale
        val renderedTotalH = totalBottomWorld * newScale
        val newTy = if (renderedTotalH <= newHeight) {
            (newHeight - renderedTotalH) * 0.5
        } else {
            rawTy.coerceIn(newHeight - renderedTotalH - 24.0, 12.0)
        }
        return ViewportTransform(newTx, newTy, newScale)
    }

    fun pageIndexForWorldY(doc: NoteDocument, worldY: Float): Int {
        val count = max(1, doc.pageCount)
        val pitch = max(1f, pagePitchWorld(doc))
        return (worldY / pitch).toInt().coerceIn(0, count - 1)
    }

    fun countItemsPerPage(doc: NoteDocument): IntArray {
        val count = max(1, doc.pageCount)
        val counts = IntArray(count)
        for (s in doc.strokes) counts[pageIndexForWorldY(doc, s.bounds.centerY)]++
        for (t in doc.tapes) counts[pageIndexForWorldY(doc, t.bounds.centerY)]++
        for (tb in doc.textBoxes) counts[pageIndexForWorldY(doc, tb.bounds.centerY)]++
        for (sn in doc.stickyNotes) counts[pageIndexForWorldY(doc, sn.bounds.centerY)]++
        for (img in doc.images) counts[pageIndexForWorldY(doc, img.bounds.centerY)]++
        return counts
    }

    fun appendPage(doc: NoteDocument): NoteDocument {
        val count = max(1, doc.pageCount)
        val lastIdx = count - 1
        val inherited = doc.templateForPage(lastIdx)
        val nextTemplates = doc.pageTemplates.toMutableMap()
        if (inherited != doc.gridPattern) {
            nextTemplates[count] = inherited
        }
        return doc.copy(pageCount = count + 1, pageTemplates = nextTemplates)
    }

    fun insertPageAfter(doc: NoteDocument, afterIndex: Int): NoteDocument {
        val count = max(1, doc.pageCount)
        val safeAfter = afterIndex.coerceIn(0, count - 1)
        val insertAt = safeAfter + 1
        val pitch = pagePitchWorld(doc)
        val splitY = insertAt * pitch

        val shiftedTemplates = HashMap<Int, GridPattern>()
        for ((k, v) in doc.pageTemplates) {
            shiftedTemplates[if (k >= insertAt) k + 1 else k] = v
        }
        val inherited = doc.templateForPage(safeAfter)
        if (inherited != doc.gridPattern) {
            shiftedTemplates[insertAt] = inherited
        }

        return doc.copy(
            pageCount = count + 1,
            pageTemplates = shiftedTemplates,
            strokes = doc.strokes.map { s -> if (s.bounds.centerY >= splitY) shiftStrokeY(s, pitch) else s },
            tapes = doc.tapes.map { t -> if (t.bounds.centerY >= splitY) shiftTapeY(t, pitch) else t },
            textBoxes = doc.textBoxes.map { tb -> if (tb.bounds.centerY >= splitY) tb.copy(y = tb.y + pitch) else tb },
            stickyNotes = doc.stickyNotes.map { sn -> if (sn.bounds.centerY >= splitY) sn.copy(y = sn.y + pitch) else sn },
            images = doc.images.map { img -> if (img.bounds.centerY >= splitY) img.copy(y = img.y + pitch) else img }
        )
    }

    fun duplicatePage(doc: NoteDocument, pageIndex: Int): NoteDocument {
        val count = max(1, doc.pageCount)
        val safeIdx = pageIndex.coerceIn(0, count - 1)
        val pitch = pagePitchWorld(doc)
        val inserted = insertPageAfter(doc, safeIdx)

        val clonedStrokes = doc.strokes.filter { pageIndexForWorldY(doc, it.bounds.centerY) == safeIdx }
            .map { shiftStrokeY(it, pitch, newStrokeId = newId()) }
        val clonedTapes = doc.tapes.filter { pageIndexForWorldY(doc, it.bounds.centerY) == safeIdx }
            .map { shiftTapeY(it, pitch, newTapeId = newId()) }
        val clonedTextBoxes = doc.textBoxes.filter { pageIndexForWorldY(doc, it.bounds.centerY) == safeIdx }
            .map { it.copy(id = newId(), y = it.y + pitch) }
        val clonedStickies = doc.stickyNotes.filter { pageIndexForWorldY(doc, it.bounds.centerY) == safeIdx }
            .map { it.copy(id = newId(), y = it.y + pitch) }
        val clonedImages = doc.images.filter { pageIndexForWorldY(doc, it.bounds.centerY) == safeIdx }
            .map { it.copy(id = newId(), y = it.y + pitch) }

        return inserted.copy(
            strokes = inserted.strokes + clonedStrokes,
            tapes = inserted.tapes + clonedTapes,
            textBoxes = inserted.textBoxes + clonedTextBoxes,
            stickyNotes = inserted.stickyNotes + clonedStickies,
            images = inserted.images + clonedImages
        )
    }

    fun clearPage(doc: NoteDocument, pageIndex: Int): NoteDocument {
        val count = max(1, doc.pageCount)
        val safeIdx = pageIndex.coerceIn(0, count - 1)
        val keptText = doc.textBoxes.filterNot { pageIndexForWorldY(doc, it.bounds.centerY) == safeIdx }
        val keptStickies = doc.stickyNotes.filterNot { pageIndexForWorldY(doc, it.bounds.centerY) == safeIdx }
        val keptImages = doc.images.filterNot { pageIndexForWorldY(doc, it.bounds.centerY) == safeIdx }
        val validNodeIds = (keptText.map { it.id } + keptStickies.map { it.id } + keptImages.map { it.id } + doc.frames.map { it.id }).toSet()

        return doc.copy(
            strokes = doc.strokes.filterNot { pageIndexForWorldY(doc, it.bounds.centerY) == safeIdx },
            tapes = doc.tapes.filterNot { pageIndexForWorldY(doc, it.bounds.centerY) == safeIdx },
            textBoxes = keptText,
            stickyNotes = keptStickies,
            images = keptImages,
            connectors = doc.connectors.filter { it.fromNodeId in validNodeIds && it.toNodeId in validNodeIds }
        )
    }

    fun deletePage(doc: NoteDocument, pageIndex: Int): NoteDocument {
        val count = max(1, doc.pageCount)
        val safeIdx = pageIndex.coerceIn(0, count - 1)
        if (count <= 1) return clearPage(doc, 0)

        val pitch = pagePitchWorld(doc)
        val cleared = clearPage(doc, safeIdx)
        val afterY = (safeIdx + 1) * pitch

        val nextTemplates = HashMap<Int, GridPattern>()
        for ((k, v) in cleared.pageTemplates) {
            when {
                k < safeIdx -> nextTemplates[k] = v
                k > safeIdx -> nextTemplates[k - 1] = v
            }
        }

        return cleared.copy(
            pageCount = count - 1,
            pageTemplates = nextTemplates,
            strokes = cleared.strokes.map { s -> if (s.bounds.centerY >= afterY) shiftStrokeY(s, -pitch) else s },
            tapes = cleared.tapes.map { t -> if (t.bounds.centerY >= afterY) shiftTapeY(t, -pitch) else t },
            textBoxes = cleared.textBoxes.map { tb -> if (tb.bounds.centerY >= afterY) tb.copy(y = tb.y - pitch) else tb },
            stickyNotes = cleared.stickyNotes.map { sn -> if (sn.bounds.centerY >= afterY) sn.copy(y = sn.y - pitch) else sn },
            images = cleared.images.map { img -> if (img.bounds.centerY >= afterY) img.copy(y = img.y - pitch) else img }
        )
    }

    fun setTemplate(
        doc: NoteDocument,
        pageIndex: Int,
        pattern: GridPattern,
        applyToAll: Boolean
    ): NoteDocument {
        return if (applyToAll || doc.mode != NoteMode.PAGED) {
            doc.copy(gridPattern = pattern, pageTemplates = emptyMap())
        } else {
            val safeIdx = pageIndex.coerceIn(0, max(1, doc.pageCount) - 1)
            val next = doc.pageTemplates.toMutableMap()
            if (pattern == doc.gridPattern) {
                next.remove(safeIdx)
            } else {
                next[safeIdx] = pattern
            }
            doc.copy(pageTemplates = next)
        }
    }

    private fun shiftStrokeY(stroke: Stroke, dy: Float, newStrokeId: String? = null): Stroke {
        val shiftedPts = stroke.points.map { it.copy(y = it.y + dy) }
        val b = stroke.bounds
        return stroke.copy(
            id = newStrokeId ?: stroke.id,
            points = shiftedPts,
            bounds = WorldRect(b.minX, b.minY + dy, b.maxX, b.maxY + dy)
        )
    }

    private fun shiftTapeY(tape: TapeStroke, dy: Float, newTapeId: String? = null): TapeStroke {
        val shiftedPts = tape.points.map { it.copy(y = it.y + dy) }
        val b = tape.bounds
        return tape.copy(
            id = newTapeId ?: tape.id,
            points = shiftedPts,
            bounds = WorldRect(b.minX, b.minY + dy, b.maxX, b.maxY + dy)
        )
    }
}
