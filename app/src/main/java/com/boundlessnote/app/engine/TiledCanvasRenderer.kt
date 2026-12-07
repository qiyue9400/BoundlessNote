package com.boundlessnote.app.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.util.LruCache
import com.boundlessnote.app.model.BrushType
import com.boundlessnote.app.model.ConnectorItem
import com.boundlessnote.app.model.ConnectorStyle
import com.boundlessnote.app.model.FrameAnchor
import com.boundlessnote.app.model.GridPattern
import com.boundlessnote.app.model.ImageItem
import com.boundlessnote.app.model.LineStyle
import com.boundlessnote.app.model.NoteDocument
import com.boundlessnote.app.model.NoteMode
import com.boundlessnote.app.model.PaperBackground
import com.boundlessnote.app.model.RulerState
import com.boundlessnote.app.model.StickyNoteItem
import com.boundlessnote.app.model.Stroke
import com.boundlessnote.app.model.TapePattern
import com.boundlessnote.app.model.TapeStroke
import com.boundlessnote.app.model.TextBoxItem
import com.boundlessnote.app.model.WorldRect
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Hardware-accelerated infinite canvas renderer with:
 * - Reusable 512x512 Tile Bitmap Pool (avoids GC churn on fast pan/zoom)
 * - Time-budgeted progressive tile rasterization (max 3 new tiles per frame -> smooth 120Hz)
 * - Committed stroke Path LRU cache (skips ribbon recomputation on tile/zoom redraws)
 * - Stroke-level LOD simplification at low zoom (< 35%)
 * - Layer visibility & opacity ordering, dashed/dotted line styles, study occlusion tapes,
 *   audio-sync stroke replay highlight, virtual ruler/protractor, card resize handles & jump links
 */
class TiledCanvasRenderer(
    private val bitmapLoader: (assetPath: String) -> Bitmap?
) {
    companion object {
        private const val TILE_PX = 512
        private const val MAX_CACHE_TILES = 36
        private const val MAX_POOL_BITMAPS = 16
        private const val MAX_TILES_PER_FRAME = 3
        private const val MAX_PATH_CACHE = 2400
        const val PAGED_GAP_WORLD = 10f

        /**
         * Geometry-sensitive cache key so translating, scaling, or rotating a stroke
         * immediately invalidates cached Paths instead of drawing stale coordinates.
         */
        fun computeStrokeGeometryKey(stroke: Stroke): String {
            val first = stroke.points.firstOrNull()
            val last = stroke.points.lastOrNull()
            val fx = first?.x?.toRawBits() ?: 0
            val fy = first?.y?.toRawBits() ?: 0
            val lx = last?.x?.toRawBits() ?: 0
            val ly = last?.y?.toRawBits() ?: 0
            return "${stroke.id}_${stroke.points.size}_${stroke.baseWidth.toRawBits()}_" +
                "${stroke.bounds.minX.toRawBits()}_${stroke.bounds.minY.toRawBits()}_" +
                "${stroke.bounds.maxX.toRawBits()}_${stroke.bounds.maxY.toRawBits()}_" +
                "${fx}_${fy}_${lx}_${ly}"
        }
    }

    private data class TileKey(
        val bucketExp: Int,
        val tileX: Int,
        val tileY: Int,
        val styleHash: Int
    )

    private val bitmapPool = ArrayDeque<Bitmap>(MAX_POOL_BITMAPS)

    private val tileCache = object : LruCache<TileKey, Bitmap>(MAX_CACHE_TILES) {
        override fun sizeOf(key: TileKey, value: Bitmap): Int = 1
        override fun entryRemoved(evicted: Boolean, key: TileKey, oldValue: Bitmap, newValue: Bitmap?) {
            if (newValue == null && !oldValue.isRecycled && bitmapPool.size < MAX_POOL_BITMAPS) {
                bitmapPool.addLast(oldValue)
            }
        }
    }

    // Cached Paths for committed strokes so ribbon polygons are computed only once per stroke
    private val ribbonPathCache = LruCache<String, Path>(MAX_PATH_CACHE)
    private val polylinePathCache = LruCache<String, Path>(MAX_PATH_CACHE)

    // Pre-allocated Paints & geometry containers (zero allocation during onDraw!)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rulerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scratchPath = Path()
    private val scratchRectF = RectF()
    private val scratchRectF2 = RectF()
    private val scratchSrcRect = Rect()
    private val dashCache = HashMap<Long, DashPathEffect>()

    private fun acquireTileBitmap(): Bitmap {
        while (bitmapPool.isNotEmpty()) {
            val recycled = bitmapPool.removeLast()
            if (!recycled.isRecycled && recycled.width == TILE_PX && recycled.height == TILE_PX) {
                recycled.eraseColor(Color.TRANSPARENT)
                return recycled
            }
        }
        return Bitmap.createBitmap(TILE_PX, TILE_PX, Bitmap.Config.ARGB_8888)
    }

    fun clearTileCache() {
        tileCache.evictAll()
    }

    fun clearAllCaches() {
        tileCache.evictAll()
        ribbonPathCache.evictAll()
        polylinePathCache.evictAll()
    }

    fun invalidateWorldRect(rect: WorldRect) {
        if (rect.isEmpty) return
        if (!rect.minX.isFinite() || !rect.maxX.isFinite()) {
            clearTileCache()
            return
        }
        val snapshot = tileCache.snapshot()
        for (key in snapshot.keys) {
            val scale = 2.0.pow(key.bucketExp.toDouble()).toFloat()
            val worldTileSize = TILE_PX / scale
            val tileRect = WorldRect(
                key.tileX * worldTileSize,
                key.tileY * worldTileSize,
                (key.tileX + 1) * worldTileSize,
                (key.tileY + 1) * worldTileSize
            )
            if (tileRect.intersects(rect)) {
                tileCache.remove(key)
            }
        }
    }

    fun computeLayerStyleHash(doc: NoteDocument, smartDarkInversion: Boolean, playingAudioId: String?): Int {
        var h = (if (doc.paperBackground.isDark) 31 else 1) + (if (smartDarkInversion) 7 else 0)
        for (layer in doc.effectiveLayers()) {
            h = h * 31 + layer.id.hashCode()
            h = h * 31 + (if (layer.visible) 1 else 0)
            h = h * 31 + (layer.opacity * 100f).toInt()
            h = h * 31 + layer.order
        }
        if (playingAudioId != null) h = h * 31 + playingAudioId.hashCode()
        return h
    }

    /**
     * Renders the full infinite canvas viewport.
     * Returns true if progressive tile budgeting deferred extra tiles and wants another animation frame.
     */
    fun renderViewport(
        canvas: Canvas,
        viewWidth: Int,
        viewHeight: Int,
        doc: NoteDocument,
        viewport: ViewportTransform,
        strokeIndex: InfiniteSpatialIndex<Stroke>,
        smartDarkInversion: Boolean,
        activeStroke: Stroke?,
        activeTape: TapeStroke?,
        laserTrails: List<Pair<Stroke, Float>>,
        selection: LassoSelection,
        lassoPolygon: List<Vec2>,
        selectedNodeId: String?,
        pendingConnectorFromId: String?,
        ruler: RulerState,
        zoomBoxWorld: WorldRect?,
        playingAudioClipId: String?,
        playingAudioPosMs: Long,
        hoverWorldPos: Vec2?,
        hoverRadiusWorld: Float,
        showHoverCursor: Boolean,
        pullAddPageProgress: Float = 0f,
        croppingImageId: String? = null,
        cropWorldRect: WorldRect? = null,
        lassoPreviewRect: WorldRect? = null,
        lassoDragDx: Float = 0f,
        lassoDragDy: Float = 0f,
        lassoScaleFactor: Float = 1f,
        lassoScalePivotX: Float = 0f,
        lassoScalePivotY: Float = 0f,
        activeEraseWorldPos: Vec2? = null,
        activeEraserRadiusWorld: Float = 0f
    ): Boolean {
        val visibleWorld = viewport.visibleWorldRect(viewWidth, viewHeight, marginPx = 64f)
        val isTransformingLasso = !selection.isEmpty &&
            (lassoDragDx != 0f || lassoDragDy != 0f || abs(lassoScaleFactor - 1f) > 0.001f)

        // 1. Background & Paper
        drawBackgroundAndPaper(canvas, viewWidth, viewHeight, doc, viewport, visibleWorld, pullAddPageProgress)

        // 2. Frames + Structural Cards + Images + Connectors (respecting layer visibility & opacity)
        canvas.save()
        canvas.translate(viewport.tx.toFloat(), viewport.ty.toFloat())
        canvas.scale(viewport.scale.toFloat(), viewport.scale.toFloat())

        if (doc.mode == NoteMode.INFINITE) {
            for (frame in doc.frames) {
                if (frame.bounds.intersects(visibleWorld)) {
                    drawFrameAnchor(canvas, frame, doc.paperBackground.isDark, viewport.scale.toFloat())
                }
            }
        }

        val orderedLayers = doc.effectiveLayers()
        val layerOrderMap = HashMap<String, Int>(orderedLayers.size)
        orderedLayers.forEachIndexed { idx, l -> layerOrderMap[l.id] = idx }

        // Render images sorted by layer order (skip selected images while actively transforming lasso; drawn in overlay)
        val visibleImages = doc.images.filter {
            doc.isLayerVisible(it.layerId) &&
                it.bounds.intersects(visibleWorld) &&
                !(isTransformingLasso && it.id in selection.imageIds)
        }.sortedBy { layerOrderMap[it.layerId] ?: 0 }

        for (img in visibleImages) {
            val layerAlpha = doc.layerOpacity(img.layerId)
            drawImageItem(
                canvas = canvas,
                img = img,
                layerOpacity = layerAlpha,
                isSelected = (img.id == selectedNodeId || img.id in selection.imageIds) && img.id != croppingImageId,
                scale = viewport.scale.toFloat()
            )
        }

        // Smart Connectors
        for (conn in doc.connectors) {
            drawConnector(canvas, doc, conn, doc.paperBackground.isDark, smartDarkInversion)
        }

        // Sticky Notes & Markdown TextBoxes (skip selected while actively transforming lasso)
        for (sticky in doc.stickyNotes) {
            if (doc.isLayerVisible(sticky.layerId) &&
                sticky.bounds.intersects(visibleWorld) &&
                !(isTransformingLasso && sticky.id in selection.stickyNoteIds)
            ) {
                drawStickyNote(
                    canvas = canvas,
                    doc = doc,
                    sticky = sticky,
                    layerOpacity = doc.layerOpacity(sticky.layerId),
                    isSelected = sticky.id == selectedNodeId || sticky.id in selection.stickyNoteIds,
                    isConnectorSource = sticky.id == pendingConnectorFromId,
                    scale = viewport.scale.toFloat()
                )
            }
        }
        for (tb in doc.textBoxes) {
            if (doc.isLayerVisible(tb.layerId) &&
                tb.bounds.intersects(visibleWorld) &&
                !(isTransformingLasso && tb.id in selection.textBoxIds)
            ) {
                drawTextBox(
                    canvas = canvas,
                    doc = doc,
                    tb = tb,
                    isDarkPaper = doc.paperBackground.isDark,
                    smartDarkInversion = smartDarkInversion,
                    layerOpacity = doc.layerOpacity(tb.layerId),
                    isSelected = tb.id == selectedNodeId || tb.id in selection.textBoxIds,
                    isConnectorSource = tb.id == pendingConnectorFromId,
                    scale = viewport.scale.toFloat()
                )
            }
        }

        canvas.restore()

        // 3. Committed Strokes:
        // - During live lasso drag/scale: draw unselected visible strokes directly (no ghost at old spot), then draw transformed selection smoothly on top!
        // - During audio playback sync: direct animated draw
        // - Otherwise: time-budgeted offscreen LRU Tile Cache!
        val needsMoreFrames = when {
            isTransformingLasso -> {
                canvas.save()
                canvas.translate(viewport.tx.toFloat(), viewport.ty.toFloat())
                canvas.scale(viewport.scale.toFloat(), viewport.scale.toFloat())
                val staticStrokes = strokeIndex.query(visibleWorld).filter {
                    doc.isLayerVisible(it.layerId) && it.id !in selection.strokeIds
                }
                drawLayeredStrokeList(canvas, doc, staticStrokes, doc.paperBackground.isDark, smartDarkInversion, viewport.scale.toFloat())
                canvas.restore()
                false
            }
            playingAudioClipId != null -> {
                drawAudioSyncedStrokes(canvas, doc, viewport, strokeIndex, visibleWorld, smartDarkInversion, playingAudioClipId, playingAudioPosMs)
                false
            }
            else -> {
                drawTiledStrokes(canvas, viewWidth, viewHeight, doc, viewport, strokeIndex, smartDarkInversion)
            }
        }

        // 4. Foreground overlays in world space: tapes, active strokes, live transformed lasso group, laser trails, lasso, ruler, zoom box, hover, active eraser
        canvas.save()
        canvas.translate(viewport.tx.toFloat(), viewport.ty.toFloat())
        canvas.scale(viewport.scale.toFloat(), viewport.scale.toFloat())

        if (isTransformingLasso) {
            canvas.save()
            if (lassoDragDx != 0f || lassoDragDy != 0f) {
                canvas.translate(lassoDragDx, lassoDragDy)
            }
            if (abs(lassoScaleFactor - 1f) > 0.001f) {
                canvas.scale(lassoScaleFactor, lassoScaleFactor, lassoScalePivotX, lassoScalePivotY)
            }
            val draggedImages = doc.images.filter { it.id in selection.imageIds && doc.isLayerVisible(it.layerId) }
                .sortedBy { layerOrderMap[it.layerId] ?: 0 }
            for (img in draggedImages) {
                drawImageItem(canvas, img, doc.layerOpacity(img.layerId), isSelected = false, scale = viewport.scale.toFloat())
            }
            for (sticky in doc.stickyNotes) {
                if (sticky.id in selection.stickyNoteIds && doc.isLayerVisible(sticky.layerId)) {
                    drawStickyNote(canvas, doc, sticky, doc.layerOpacity(sticky.layerId), isSelected = false, isConnectorSource = false, scale = viewport.scale.toFloat())
                }
            }
            for (tb in doc.textBoxes) {
                if (tb.id in selection.textBoxIds && doc.isLayerVisible(tb.layerId)) {
                    drawTextBox(canvas, doc, tb, doc.paperBackground.isDark, smartDarkInversion, doc.layerOpacity(tb.layerId), isSelected = false, isConnectorSource = false, scale = viewport.scale.toFloat())
                }
            }
            val draggedStrokes = doc.strokes.filter { it.id in selection.strokeIds && doc.isLayerVisible(it.layerId) }
            drawLayeredStrokeList(canvas, doc, draggedStrokes, doc.paperBackground.isDark, smartDarkInversion, viewport.scale.toFloat())
            canvas.restore()
        }

        // Study Occlusion Tapes (drawn above strokes & cards to cover answers/formulas!)
        for (tape in doc.tapes) {
            if (doc.isLayerVisible(tape.layerId) && tape.bounds.intersects(visibleWorld)) {
                drawTapeStroke(canvas, tape, doc.layerOpacity(tape.layerId), viewport.scale.toFloat())
            }
        }
        activeTape?.let {
            drawTapeStroke(canvas, it, 1f, viewport.scale.toFloat())
        }

        activeStroke?.let {
            drawStroke(canvas, it, doc.paperBackground.isDark, smartDarkInversion, alphaMultiplier = 1f, scaleHint = viewport.scale.toFloat(), useCache = false)
        }

        for ((trail, alpha) in laserTrails) {
            drawStroke(canvas, trail, doc.paperBackground.isDark, smartDarkInversion, alphaMultiplier = alpha, scaleHint = viewport.scale.toFloat(), useCache = false)
        }

        if (lassoPreviewRect != null && !lassoPreviewRect.isEmpty) {
            drawLassoRect(canvas, lassoPreviewRect, viewport.scale.toFloat())
        } else if (lassoPolygon.size >= 2) {
            drawLassoPolygon(canvas, lassoPolygon, viewport.scale.toFloat())
        }

        if (!selection.isEmpty && !selection.bounds.isEmpty) {
            val drawBounds = if (isTransformingLasso) {
                val b = selection.bounds
                val x1 = lassoScalePivotX + (b.minX - lassoScalePivotX) * lassoScaleFactor + lassoDragDx
                val y1 = lassoScalePivotY + (b.minY - lassoScalePivotY) * lassoScaleFactor + lassoDragDy
                val x2 = lassoScalePivotX + (b.maxX - lassoScalePivotX) * lassoScaleFactor + lassoDragDx
                val y2 = lassoScalePivotY + (b.maxY - lassoScalePivotY) * lassoScaleFactor + lassoDragDy
                WorldRect(min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2))
            } else selection.bounds
            drawSelectionBounds(canvas, drawBounds, viewport.scale.toFloat())
        }

        // Interactive On-Canvas Rectangular Image Crop Overlay (dimmed outside + 3x3 grid + 8 handles)
        if (croppingImageId != null && cropWorldRect != null && !cropWorldRect.isEmpty) {
            doc.images.firstOrNull { it.id == croppingImageId }?.let { cropImg ->
                drawImageCropOverlay(canvas, cropImg.bounds, cropWorldRect, viewport.scale.toFloat())
            }
        }

        // Zoom Window target frame indicator on main canvas
        if (zoomBoxWorld != null && !zoomBoxWorld.isEmpty) {
            drawZoomBoxIndicator(canvas, zoomBoxWorld, viewport.scale.toFloat())
        }

        // Virtual Ruler & Protractor
        if (ruler.visible) {
            drawVirtualRuler(canvas, ruler, doc.paperBackground.isDark, viewport.scale.toFloat())
        }

        if (activeEraseWorldPos != null && activeEraserRadiusWorld > 0f) {
            drawActiveEraserCursor(canvas, activeEraseWorldPos, activeEraserRadiusWorld, viewport.scale.toFloat(), doc.paperBackground.isDark)
        } else if (showHoverCursor && hoverWorldPos != null) {
            drawHoverCursor(canvas, hoverWorldPos, hoverRadiusWorld, viewport.scale.toFloat(), doc.paperBackground.isDark)
        }

        canvas.restore()
        return needsMoreFrames
    }

    /**
     * Direct vector rendering (bypassing tile cache) for PDF export, high-DPI PNG, Zoom Window, and thumbnails.
     */
    fun renderDirectRegion(
        canvas: Canvas,
        doc: NoteDocument,
        worldRegion: WorldRect,
        targetWidthPx: Int,
        targetHeightPx: Int,
        forceLightExport: Boolean = false,
        activeStrokeOverlay: Stroke? = null,
        activeTapeOverlay: TapeStroke? = null,
        pageTemplateOverride: GridPattern? = null
    ) {
        val bgPaper = if (forceLightExport && doc.paperBackground.isDark) PaperBackground.WARM_PAPER else doc.paperBackground
        canvas.drawColor(bgPaper.colorArgb)

        val sx = targetWidthPx / max(1f, worldRegion.width)
        val sy = targetHeightPx / max(1f, worldRegion.height)
        val scale = min(sx, sy)
        val tx = (targetWidthPx - worldRegion.width * scale) * 0.5f - worldRegion.minX * scale
        val ty = (targetHeightPx - worldRegion.height * scale) * 0.5f - worldRegion.minY * scale

        val exportViewport = ViewportTransform(tx.toDouble(), ty.toDouble(), scale.toDouble())
        drawGridPattern(
            canvas = canvas,
            pattern = pageTemplateOverride ?: doc.gridPattern,
            baseSpacing = doc.gridSpacing,
            paper = bgPaper,
            viewport = exportViewport,
            worldClip = worldRegion,
            alignToClipOrigin = doc.mode == NoteMode.PAGED,
            gridOpacity = doc.gridOpacity
        )

        canvas.save()
        canvas.translate(tx, ty)
        canvas.scale(scale, scale)

        val isDark = bgPaper.isDark && !forceLightExport
        val useSmartInvert = !forceLightExport

        if (doc.mode == NoteMode.INFINITE) {
            for (frame in doc.frames) {
                if (frame.bounds.intersects(worldRegion)) {
                    drawFrameAnchor(canvas, frame, isDark, scale)
                }
            }
        }
        for (img in doc.images) {
            if (doc.isLayerVisible(img.layerId) && img.bounds.intersects(worldRegion)) {
                drawImageItem(canvas, img, doc.layerOpacity(img.layerId), isSelected = false, scale = scale)
            }
        }
        for (conn in doc.connectors) {
            drawConnector(canvas, doc, conn, isDark, useSmartInvert)
        }
        for (sticky in doc.stickyNotes) {
            if (doc.isLayerVisible(sticky.layerId) && sticky.bounds.intersects(worldRegion)) {
                drawStickyNote(canvas, doc, sticky, doc.layerOpacity(sticky.layerId), isSelected = false, isConnectorSource = false, scale = scale)
            }
        }
        for (tb in doc.textBoxes) {
            if (doc.isLayerVisible(tb.layerId) && tb.bounds.intersects(worldRegion)) {
                drawTextBox(canvas, doc, tb, isDark, useSmartInvert, doc.layerOpacity(tb.layerId), isSelected = false, isConnectorSource = false, scale = scale)
            }
        }

        val visibleStrokes = doc.strokes.filter {
            doc.isLayerVisible(it.layerId) && it.bounds.intersects(worldRegion)
        }
        drawLayeredStrokeList(canvas, doc, visibleStrokes, isDark, useSmartInvert, scale)

        for (tape in doc.tapes) {
            if (doc.isLayerVisible(tape.layerId) && tape.bounds.intersects(worldRegion)) {
                drawTapeStroke(canvas, tape, doc.layerOpacity(tape.layerId), scale)
            }
        }
        activeStrokeOverlay?.let {
            drawStroke(canvas, it, isDark, useSmartInvert, 1f, scale, useCache = false)
        }
        activeTapeOverlay?.let {
            drawTapeStroke(canvas, it, 1f, scale)
        }

        canvas.restore()
    }

    private fun drawAudioSyncedStrokes(
        canvas: Canvas,
        doc: NoteDocument,
        viewport: ViewportTransform,
        strokeIndex: InfiniteSpatialIndex<Stroke>,
        visibleWorld: WorldRect,
        smartDarkInversion: Boolean,
        playingAudioClipId: String,
        playingPosMs: Long
    ) {
        canvas.save()
        canvas.translate(viewport.tx.toFloat(), viewport.ty.toFloat())
        canvas.scale(viewport.scale.toFloat(), viewport.scale.toFloat())

        val visibleStrokes = strokeIndex.query(visibleWorld).filter { doc.isLayerVisible(it.layerId) }
        val scale = viewport.scale.toFloat()

        for (s in visibleStrokes) {
            val baseAlpha = doc.layerOpacity(s.layerId)
            val syncAlpha: Float
            var highlightHalo = false

            if (s.audioClipId == playingAudioClipId && s.audioOffsetMs != null) {
                val delta = playingPosMs - s.audioOffsetMs
                when {
                    delta < 0L -> syncAlpha = baseAlpha * 0.26f // Not spoken yet
                    delta in 0L..1800L -> {
                        syncAlpha = baseAlpha
                        highlightHalo = true
                    }
                    else -> syncAlpha = baseAlpha
                }
            } else {
                syncAlpha = baseAlpha
            }

            if (highlightHalo && s.points.size >= 2) {
                haloPaint.color = 0x552563EB
                haloPaint.strokeWidth = s.baseWidth + 8f / max(0.35f, scale)
                val p = getOrBuildPolylinePath(s, useCache = true)
                canvas.drawPath(p, haloPaint)
            }

            drawStroke(canvas, s, doc.paperBackground.isDark, smartDarkInversion, syncAlpha, scale, useCache = true)
        }

        canvas.restore()
    }

    private fun drawTiledStrokes(
        canvas: Canvas,
        viewWidth: Int,
        viewHeight: Int,
        doc: NoteDocument,
        viewport: ViewportTransform,
        strokeIndex: InfiniteSpatialIndex<Stroke>,
        smartDarkInversion: Boolean
    ): Boolean {
        if (strokeIndex.size == 0) return false

        val bucketExp = floor(ln(viewport.scale) / ln(2.0) + 0.5).toInt().coerceIn(-3, 3)
        val bucketScale = 2.0.pow(bucketExp.toDouble()).toFloat()
        val worldTileSize = TILE_PX / bucketScale

        val visibleWorld = viewport.visibleWorldRect(viewWidth, viewHeight)
        val minTx = floor((visibleWorld.minX / worldTileSize).toDouble()).toInt()
        val maxTx = floor((visibleWorld.maxX / worldTileSize).toDouble()).toInt()
        val minTy = floor((visibleWorld.minY / worldTileSize).toDouble()).toInt()
        val maxTy = floor((visibleWorld.maxY / worldTileSize).toDouble()).toInt()

        val tileCount = (maxTx - minTx + 1L) * (maxTy - minTy + 1L)
        if (tileCount > 24) {
            // Ultra zoomed-out overview: direct LOD-simplified draw
            canvas.save()
            canvas.translate(viewport.tx.toFloat(), viewport.ty.toFloat())
            canvas.scale(viewport.scale.toFloat(), viewport.scale.toFloat())
            val visibleStrokes = strokeIndex.query(visibleWorld).filter { doc.isLayerVisible(it.layerId) }
            drawLayeredStrokeList(canvas, doc, visibleStrokes, doc.paperBackground.isDark, smartDarkInversion, viewport.scale.toFloat())
            canvas.restore()
            return false
        }

        val styleHash = computeLayerStyleHash(doc, smartDarkInversion, null)
        var builtThisFrame = 0
        var deferredAny = false

        for (tx in minTx..maxTx) {
            for (ty in minTy..maxTy) {
                val tileWorld = WorldRect(
                    tx * worldTileSize,
                    ty * worldTileSize,
                    (tx + 1) * worldTileSize,
                    (ty + 1) * worldTileSize
                )
                val key = TileKey(bucketExp, tx, ty, styleHash)
                var bmp = tileCache.get(key)

                if (bmp == null) {
                    val strokesInTile = strokeIndex.query(tileWorld.expanded(16f)).filter { doc.isLayerVisible(it.layerId) }
                    if (strokesInTile.isEmpty()) continue

                    if (builtThisFrame < MAX_TILES_PER_FRAME) {
                        bmp = acquireTileBitmap()
                        val tc = Canvas(bmp)
                        tc.scale(bucketScale, bucketScale)
                        tc.translate(-tileWorld.minX, -tileWorld.minY)
                        drawLayeredStrokeList(tc, doc, strokesInTile, doc.paperBackground.isDark, smartDarkInversion, bucketScale)
                        tileCache.put(key, bmp)
                        builtThisFrame++
                    } else {
                        // Budget exceeded this frame: fast direct fallback for this tile and schedule next frame
                        deferredAny = true
                        canvas.save()
                        scratchRectF.set(
                            viewport.worldToScreenX(tileWorld.minX),
                            viewport.worldToScreenY(tileWorld.minY),
                            viewport.worldToScreenX(tileWorld.maxX),
                            viewport.worldToScreenY(tileWorld.maxY)
                        )
                        canvas.clipRect(scratchRectF)
                        canvas.translate(viewport.tx.toFloat(), viewport.ty.toFloat())
                        canvas.scale(viewport.scale.toFloat(), viewport.scale.toFloat())
                        drawLayeredStrokeList(canvas, doc, strokesInTile, doc.paperBackground.isDark, smartDarkInversion, viewport.scale.toFloat() * 0.4f)
                        canvas.restore()
                        continue
                    }
                }

                scratchRectF.set(
                    viewport.worldToScreenX(tileWorld.minX),
                    viewport.worldToScreenY(tileWorld.minY),
                    viewport.worldToScreenX(tileWorld.maxX),
                    viewport.worldToScreenY(tileWorld.maxY)
                )
                canvas.drawBitmap(bmp, null, scratchRectF, bitmapPaint)
            }
        }
        return deferredAny
    }

    private fun drawLayeredStrokeList(
        canvas: Canvas,
        doc: NoteDocument,
        strokes: List<Stroke>,
        isDarkPaper: Boolean,
        smartDarkInversion: Boolean,
        scaleHint: Float
    ) {
        val layers = doc.effectiveLayers()
        if (layers.size <= 1) {
            for (s in strokes) {
                if (s.brushType == BrushType.HIGHLIGHTER) {
                    drawStroke(canvas, s, isDarkPaper, smartDarkInversion, doc.layerOpacity(s.layerId), scaleHint, useCache = true)
                }
            }
            for (s in strokes) {
                if (s.brushType != BrushType.HIGHLIGHTER) {
                    drawStroke(canvas, s, isDarkPaper, smartDarkInversion, doc.layerOpacity(s.layerId), scaleHint, useCache = true)
                }
            }
            return
        }

        // Draw strictly layer by layer (highlighters underneath opaque ink within each layer)
        for (layer in layers) {
            if (!layer.visible) continue
            val alpha = layer.opacity
            for (s in strokes) {
                if (s.layerId == layer.id && s.brushType == BrushType.HIGHLIGHTER) {
                    drawStroke(canvas, s, isDarkPaper, smartDarkInversion, alpha, scaleHint, useCache = true)
                }
            }
            for (s in strokes) {
                if (s.layerId == layer.id && s.brushType != BrushType.HIGHLIGHTER) {
                    drawStroke(canvas, s, isDarkPaper, smartDarkInversion, alpha, scaleHint, useCache = true)
                }
            }
        }
    }

    private fun drawBackgroundAndPaper(
        canvas: Canvas,
        viewWidth: Int,
        viewHeight: Int,
        doc: NoteDocument,
        viewport: ViewportTransform,
        visibleWorld: WorldRect,
        pullAddPageProgress: Float = 0f
    ) {
        if (doc.mode == NoteMode.INFINITE) {
            canvas.drawColor(doc.paperBackground.colorArgb)
            drawGridPattern(
                canvas = canvas,
                pattern = doc.gridPattern,
                baseSpacing = doc.gridSpacing,
                paper = doc.paperBackground,
                viewport = viewport,
                worldClip = visibleWorld,
                alignToClipOrigin = false,
                gridOpacity = doc.gridOpacity
            )
        } else {
            val deskColor = if (doc.paperBackground.isDark) 0xFF0E1015.toInt() else 0xFFDDE3EC.toInt()
            canvas.drawColor(deskColor)

            val pw = doc.effectivePageWidth()
            val ph = doc.effectivePageHeight()
            val pageCount = max(1, doc.pageCount)
            val scaleF = viewport.scale.toFloat()
            val isFullScreenPreset = doc.pagePreset == com.boundlessnote.app.model.PagePreset.FULL_LANDSCAPE
            shadowPaint.color = if (doc.paperBackground.isDark) 0x44000000 else 0x160F172A
            paperPaint.color = doc.paperBackground.colorArgb
            borderPaint.color = if (doc.paperBackground.isDark) 0x2AFFFFFF else 0x1A0F172A
            borderPaint.strokeWidth = 1f
            borderPaint.pathEffect = null

            badgePaint.color = if (doc.paperBackground.isDark) 0x88CBD5E1.toInt() else 0x8864748B.toInt()
            badgePaint.textSize = (11.5f * scaleF.coerceIn(0.75f, 1.25f))
            badgePaint.textAlign = Paint.Align.LEFT

            for (pageIdx in 0 until pageCount) {
                val topY = pageIdx * (ph + PAGED_GAP_WORLD)
                val pageWorld = WorldRect(0f, topY, pw, topY + ph)
                if (!pageWorld.intersects(visibleWorld)) continue

                val left = viewport.worldToScreenX(pageWorld.minX)
                val top = viewport.worldToScreenY(pageWorld.minY)
                val right = viewport.worldToScreenX(pageWorld.maxX)
                val bottom = viewport.worldToScreenY(pageWorld.maxY)
                val radius = if (isFullScreenPreset) (2f * scaleF).coerceIn(0f, 4f) else (8f * scaleF).coerceIn(2f, 12f)

                if (!isFullScreenPreset) {
                    scratchRectF2.set(left + 1.5f, top + 3f, right + 1.5f, bottom + 4f)
                    canvas.drawRoundRect(scratchRectF2, radius, radius, shadowPaint)
                }

                scratchRectF.set(left, top, right, bottom)
                canvas.drawRoundRect(scratchRectF, radius, radius, paperPaint)

                val pageTemplate = doc.templateForPage(pageIdx)
                canvas.save()
                if (radius > 0.5f) {
                    scratchPath.reset()
                    scratchPath.addRoundRect(scratchRectF, radius, radius, Path.Direction.CW)
                    canvas.clipPath(scratchPath)
                } else {
                    canvas.clipRect(scratchRectF)
                }
                drawGridPattern(
                    canvas = canvas,
                    pattern = pageTemplate,
                    baseSpacing = doc.gridSpacing,
                    paper = doc.paperBackground,
                    viewport = viewport,
                    worldClip = pageWorld,
                    alignToClipOrigin = true,
                    gridOpacity = doc.gridOpacity
                )
                canvas.restore()

                canvas.drawRoundRect(scratchRectF, radius, radius, borderPaint)

                if (doc.showPageFooter && scaleF >= 0.35f) {
                    val label = "${pageIdx + 1} / $pageCount · ${pageTemplate.displayName}"
                    canvas.drawText(label, left + 16f, bottom - 12f, badgePaint)
                }
            }

            // Huawei-Notes-style elastic "pull bottom to add new page" card below the last page
            val footerWorld = PagedNotebookPolicy.pullFooterWorldRect(doc, pullAddPageProgress)
            if (footerWorld.intersects(visibleWorld) || pullAddPageProgress > 0.02f) {
                val fLeft = viewport.worldToScreenX(footerWorld.minX)
                val fTop = viewport.worldToScreenY(footerWorld.minY)
                val fRight = viewport.worldToScreenX(footerWorld.maxX)
                val fBottom = viewport.worldToScreenY(footerWorld.maxY)
                val ready = pullAddPageProgress >= 1.0f
                val active = pullAddPageProgress > 0.04f
                val fRadius = (14f * scaleF).coerceIn(8f, 22f)

                scratchRectF.set(fLeft, fTop, fRight, fBottom)
                cardPaint.style = Paint.Style.FILL
                cardPaint.color = when {
                    ready -> 0x262563EB
                    active -> 0x142563EB
                    doc.paperBackground.isDark -> 0x14FFFFFF
                    else -> 0x0F0F172A
                }
                canvas.drawRoundRect(scratchRectF, fRadius, fRadius, cardPaint)

                borderPaint.color = when {
                    ready -> 0xFF2563EB.toInt()
                    active -> 0xAA2563EB.toInt()
                    doc.paperBackground.isDark -> 0x449CA3AF
                    else -> 0x5564748B
                }
                borderPaint.strokeWidth = if (ready) 2.6f else 1.6f
                borderPaint.pathEffect = if (ready) null else lineStyleEffect(LineStyle.DASHED, 2.2f)
                canvas.drawRoundRect(scratchRectF, fRadius, fRadius, borderPaint)
                borderPaint.pathEffect = null

                val clampedProgress = pullAddPageProgress.coerceIn(0f, 1f)
                if (active && fRight - fLeft > 40f) {
                    val barW = (fRight - fLeft) * 0.36f
                    val barCx = (fLeft + fRight) * 0.5f
                    val barY = fBottom - 16f
                    cardPaint.color = if (doc.paperBackground.isDark) 0x33FFFFFF else 0x222563EB
                    scratchRectF2.set(barCx - barW * 0.5f, barY - 3f, barCx + barW * 0.5f, barY + 3f)
                    canvas.drawRoundRect(scratchRectF2, 3f, 3f, cardPaint)

                    cardPaint.color = 0xFF2563EB.toInt()
                    scratchRectF2.set(barCx - barW * 0.5f, barY - 3f, barCx - barW * 0.5f + barW * clampedProgress, barY + 3f)
                    canvas.drawRoundRect(scratchRectF2, 3f, 3f, cardPaint)
                }

                badgePaint.textAlign = Paint.Align.CENTER
                badgePaint.textSize = (14.5f * scaleF.coerceIn(0.85f, 1.3f))
                badgePaint.color = when {
                    ready -> 0xFF2563EB.toInt()
                    active -> if (doc.paperBackground.isDark) 0xFF93C5FD.toInt() else 0xFF1D4ED8.toInt()
                    doc.paperBackground.isDark -> 0xFF9CA3AF.toInt()
                    else -> 0xFF64748B.toInt()
                }
                val prompt = when {
                    ready -> "松手立即新增第 ${pageCount + 1} 页  +"
                    active -> "继续上拉新增第 ${pageCount + 1} 页  ↑"
                    else -> "继续上拉或点击此处新增第 ${pageCount + 1} 页  +"
                }
                val textY = (fTop + fBottom) * 0.5f + badgePaint.textSize * 0.32f - if (active) 5f else 0f
                canvas.drawText(prompt, (fLeft + fRight) * 0.5f, textY, badgePaint)
                badgePaint.textAlign = Paint.Align.LEFT
            } else {
                badgePaint.textAlign = Paint.Align.LEFT
            }
        }
    }

    private fun drawGridPattern(
        canvas: Canvas,
        pattern: GridPattern,
        baseSpacing: Float,
        paper: PaperBackground,
        viewport: ViewportTransform,
        worldClip: WorldRect,
        alignToClipOrigin: Boolean = false,
        gridOpacity: Float = 1.0f
    ) {
        if (pattern == GridPattern.NONE) return
        val scale = viewport.scale.toFloat()
        val op = gridOpacity.coerceIn(0.25f, 1.5f)
        fun sa(base: Int): Int = (base * op).toInt().coerceIn(8, 255)

        var spacing = max(12f, baseSpacing)
        if (!alignToClipOrigin) {
            while (spacing * scale < 18f) spacing *= 2f
            while (spacing * scale > 120f) spacing *= 0.5f
        } else {
            while (spacing * scale < 12f) spacing *= 2f
        }

        val originX = if (alignToClipOrigin) worldClip.minX else 0f
        val originY = if (alignToClipOrigin) worldClip.minY else 0f

        bgPaint.color = paper.gridColorArgb
        bgPaint.pathEffect = null
        bgPaint.alpha = sa(210)

        val left = viewport.worldToScreenX(worldClip.minX)
        val right = viewport.worldToScreenX(worldClip.maxX)
        val top = viewport.worldToScreenY(worldClip.minY)
        val bottom = viewport.worldToScreenY(worldClip.maxY)

        when (pattern) {
            GridPattern.DOTS -> {
                val startX = originX + floor(((worldClip.minX - originX) / spacing).toDouble()).toInt() * spacing
                val startY = originY + floor(((worldClip.minY - originY) / spacing).toDouble()).toInt() * spacing
                val dotRadius = (1.65f * sqrt(scale.coerceIn(0.4f, 2.5f))).coerceIn(1.1f, 3.0f)
                bgPaint.style = Paint.Style.FILL
                bgPaint.alpha = sa(215)
                var x = if (alignToClipOrigin) startX + spacing else startX
                val maxXLimit = if (alignToClipOrigin) worldClip.maxX - spacing * 0.4f else worldClip.maxX
                val maxYLimit = if (alignToClipOrigin) worldClip.maxY - spacing * 0.4f else worldClip.maxY
                while (x <= maxXLimit) {
                    val sx = viewport.worldToScreenX(x)
                    var y = if (alignToClipOrigin) startY + spacing else startY
                    while (y <= maxYLimit) {
                        val sy = viewport.worldToScreenY(y)
                        canvas.drawCircle(sx, sy, dotRadius, bgPaint)
                        y += spacing
                    }
                    x += spacing
                }
            }

            GridPattern.GRID -> {
                bgPaint.style = Paint.Style.STROKE
                bgPaint.strokeWidth = 1f
                val startX = originX + floor(((worldClip.minX - originX) / spacing).toDouble()).toInt() * spacing
                val startY = originY + floor(((worldClip.minY - originY) / spacing).toDouble()).toInt() * spacing

                var x = startX
                while (x <= worldClip.maxX) {
                    val sx = viewport.worldToScreenX(x)
                    val idx = (x - originX) / (spacing * 5f)
                    val isMajor = abs(idx - kotlin.math.round(idx)) < 0.01f
                    bgPaint.alpha = sa(if (isMajor) 185 else 95)
                    canvas.drawLine(sx, top, sx, bottom, bgPaint)
                    x += spacing
                }
                var y = startY
                while (y <= worldClip.maxY) {
                    val sy = viewport.worldToScreenY(y)
                    val idx = (y - originY) / (spacing * 5f)
                    val isMajor = abs(idx - kotlin.math.round(idx)) < 0.01f
                    bgPaint.alpha = sa(if (isMajor) 185 else 95)
                    canvas.drawLine(left, sy, right, sy, bgPaint)
                    y += spacing
                }
                bgPaint.alpha = 255
            }

            GridPattern.LINED -> {
                bgPaint.style = Paint.Style.STROKE
                bgPaint.strokeWidth = 1.15f
                bgPaint.alpha = sa(155)
                val step = spacing * 1.1f
                val startY = if (alignToClipOrigin) {
                    originY + step * 1.5f
                } else {
                    originY + floor(((worldClip.minY - originY) / step).toDouble()).toInt() * step
                }
                val endY = if (alignToClipOrigin) worldClip.maxY - step * 0.6f else worldClip.maxY
                var y = startY
                while (y <= endY) {
                    val sy = viewport.worldToScreenY(y)
                    canvas.drawLine(left, sy, right, sy, bgPaint)
                    y += step
                }
                bgPaint.alpha = 255
            }

            GridPattern.NARROW_LINED -> {
                bgPaint.style = Paint.Style.STROKE
                bgPaint.strokeWidth = 1.0f
                bgPaint.alpha = sa(148)
                val step = max(14f, spacing * 0.68f)
                val startY = if (alignToClipOrigin) {
                    originY + step * 1.8f
                } else {
                    originY + floor(((worldClip.minY - originY) / step).toDouble()).toInt() * step
                }
                val endY = if (alignToClipOrigin) worldClip.maxY - step * 0.7f else worldClip.maxY
                var y = startY
                while (y <= endY) {
                    val sy = viewport.worldToScreenY(y)
                    canvas.drawLine(left, sy, right, sy, bgPaint)
                    y += step
                }
                if (alignToClipOrigin) {
                    bgPaint.color = if (paper.isDark) 0xFF4B7BEC.toInt() else 0xFFE11D48.toInt()
                    bgPaint.alpha = sa(85)
                    bgPaint.strokeWidth = 1.4f
                    val marginX = viewport.worldToScreenX(worldClip.minX + 74f)
                    canvas.drawLine(marginX, top, marginX, bottom, bgPaint)
                }
                bgPaint.alpha = 255
            }

            GridPattern.SMALL_WAVE -> {
                bgPaint.style = Paint.Style.STROKE
                bgPaint.strokeWidth = 1.15f
                bgPaint.alpha = sa(138)
                val rowStep = max(18f, spacing * 0.88f)
                val halfWaveW = max(12f, spacing * 0.42f)
                val ampPx = (rowStep * 0.078f * scale).coerceIn(1.3f, 3.6f)
                val startY = if (alignToClipOrigin) {
                    originY + rowStep * 1.4f
                } else {
                    originY + floor(((worldClip.minY - originY) / rowStep).toDouble()).toInt() * rowStep
                }
                val endY = if (alignToClipOrigin) worldClip.maxY - rowStep * 0.6f else worldClip.maxY
                val startWaveX = originX + floor(((worldClip.minX - originX) / (halfWaveW * 2f)).toDouble()).toInt() * (halfWaveW * 2f)

                var y = startY
                while (y <= endY) {
                    val sy = viewport.worldToScreenY(y)
                    scratchPath.reset()
                    var x = startWaveX
                    var up = true
                    scratchPath.moveTo(viewport.worldToScreenX(x), sy)
                    while (x <= worldClip.maxX + halfWaveW) {
                        val ctrlX = viewport.worldToScreenX(x + halfWaveW * 0.5f)
                        val endX = viewport.worldToScreenX(x + halfWaveW)
                        val ctrlY = if (up) sy - ampPx else sy + ampPx
                        scratchPath.quadTo(ctrlX, ctrlY, endX, sy)
                        x += halfWaveW
                        up = !up
                    }
                    canvas.drawPath(scratchPath, bgPaint)
                    y += rowStep
                }
                bgPaint.alpha = 255
            }

            GridPattern.MEDIUM_PLAID -> {
                val cell = max(24f, spacing * 1.25f)
                val bandW = cell * 0.46f
                val startX = originX + floor(((worldClip.minX - originX) / (cell * 2f)).toDouble()).toInt() * (cell * 2f)
                val startY = originY + floor(((worldClip.minY - originY) / (cell * 2f)).toDouble()).toInt() * (cell * 2f)

                bgPaint.style = Paint.Style.FILL
                bgPaint.alpha = sa(if (paper.isDark) 34 else 28)
                var yBand = startY
                while (yBand <= worldClip.maxY) {
                    val bTop = viewport.worldToScreenY(yBand)
                    val bBot = viewport.worldToScreenY(yBand + bandW)
                    canvas.drawRect(left, bTop, right, bBot, bgPaint)
                    yBand += cell * 2f
                }
                bgPaint.alpha = sa(if (paper.isDark) 30 else 24)
                var xBand = startX
                while (xBand <= worldClip.maxX) {
                    val bLeft = viewport.worldToScreenX(xBand)
                    val bRight = viewport.worldToScreenX(xBand + bandW)
                    canvas.drawRect(bLeft, top, bRight, bottom, bgPaint)
                    xBand += cell * 2f
                }

                bgPaint.style = Paint.Style.STROKE
                bgPaint.strokeWidth = 0.95f
                bgPaint.alpha = sa(98)
                var xLine = originX + floor(((worldClip.minX - originX) / cell).toDouble()).toInt() * cell
                while (xLine <= worldClip.maxX) {
                    val sx = viewport.worldToScreenX(xLine)
                    canvas.drawLine(sx, top, sx, bottom, bgPaint)
                    xLine += cell
                }
                var yLine = originY + floor(((worldClip.minY - originY) / cell).toDouble()).toInt() * cell
                while (yLine <= worldClip.maxY) {
                    val sy = viewport.worldToScreenY(yLine)
                    canvas.drawLine(left, sy, right, sy, bgPaint)
                    yLine += cell
                }
                bgPaint.alpha = 255
            }

            GridPattern.CORNELL -> {
                bgPaint.style = Paint.Style.STROKE
                bgPaint.strokeWidth = 1.1f
                bgPaint.alpha = sa(125)
                val headerYWorld = worldClip.minY + 96f
                val summaryYWorld = worldClip.maxY - 122f
                val cueXWorld = worldClip.minX + max(180f, worldClip.width * 0.25f)

                var y = headerYWorld + spacing
                while (y < summaryYWorld) {
                    val sy = viewport.worldToScreenY(y)
                    canvas.drawLine(left, sy, right, sy, bgPaint)
                    y += spacing
                }
                bgPaint.color = if (paper.isDark) 0xFF4B7BEC.toInt() else 0xFFEF4444.toInt()
                bgPaint.alpha = sa(120)
                bgPaint.strokeWidth = 2f
                val cueX = viewport.worldToScreenX(cueXWorld)
                val headerY = viewport.worldToScreenY(headerYWorld)
                val summaryY = viewport.worldToScreenY(summaryYWorld)
                canvas.drawLine(left, headerY, right, headerY, bgPaint)
                canvas.drawLine(left, summaryY, right, summaryY, bgPaint)
                canvas.drawLine(cueX, headerY, cueX, summaryY, bgPaint)
                bgPaint.alpha = 255
            }

            GridPattern.TODO_LIST -> {
                bgPaint.style = Paint.Style.STROKE
                bgPaint.strokeWidth = 1.1f
                val rowStep = max(24f, spacing * 1.05f)
                val startY = if (alignToClipOrigin) {
                    originY + rowStep * 1.6f
                } else {
                    originY + floor(((worldClip.minY - originY) / rowStep).toDouble()).toInt() * rowStep
                }
                val endY = if (alignToClipOrigin) worldClip.maxY - rowStep * 0.6f else worldClip.maxY
                val boxSize = rowStep * 0.42f
                val boxXWorld = worldClip.minX + 46f
                val dividerX = viewport.worldToScreenX(worldClip.minX + 88f)

                bgPaint.alpha = sa(115)
                canvas.drawLine(dividerX, top, dividerX, bottom, bgPaint)

                var y = startY
                while (y <= endY) {
                    val sy = viewport.worldToScreenY(y)
                    bgPaint.alpha = sa(135)
                    canvas.drawLine(left, sy, right, sy, bgPaint)

                    val bxL = viewport.worldToScreenX(boxXWorld)
                    val bxR = viewport.worldToScreenX(boxXWorld + boxSize)
                    val byB = viewport.worldToScreenY(y - rowStep * 0.22f)
                    val byT = viewport.worldToScreenY(y - rowStep * 0.22f - boxSize)
                    scratchRectF.set(bxL, byT, bxR, byB)
                    bgPaint.alpha = sa(185)
                    canvas.drawRoundRect(scratchRectF, 3f * scale.coerceIn(0.6f, 1.5f), 3f * scale.coerceIn(0.6f, 1.5f), bgPaint)
                    y += rowStep
                }
                bgPaint.alpha = 255
            }

            GridPattern.ENGLISH_FOUR_LINE -> {
                bgPaint.style = Paint.Style.STROKE
                val subGap = max(8f, spacing * 0.34f)
                val groupGap = max(18f, spacing * 0.78f)
                val pitch = subGap * 3f + groupGap
                val startY = if (alignToClipOrigin) {
                    originY + groupGap * 1.1f
                } else {
                    originY + floor(((worldClip.minY - originY) / pitch).toDouble()).toInt() * pitch
                }
                val endY = if (alignToClipOrigin) worldClip.maxY - subGap * 3.5f else worldClip.maxY
                val padLeft = if (alignToClipOrigin) viewport.worldToScreenX(worldClip.minX + 42f) else left
                val padRight = if (alignToClipOrigin) viewport.worldToScreenX(worldClip.maxX - 42f) else right

                var y = startY
                while (y <= endY) {
                    bgPaint.color = paper.gridColorArgb
                    bgPaint.strokeWidth = 1.0f
                    bgPaint.alpha = sa(120)
                    canvas.drawLine(padLeft, viewport.worldToScreenY(y), padRight, viewport.worldToScreenY(y), bgPaint)

                    bgPaint.alpha = sa(155)
                    canvas.drawLine(padLeft, viewport.worldToScreenY(y + subGap), padRight, viewport.worldToScreenY(y + subGap), bgPaint)

                    bgPaint.color = if (paper.isDark) 0xFF60A5FA.toInt() else 0xFFE11D48.toInt()
                    bgPaint.alpha = sa(136)
                    bgPaint.strokeWidth = 1.35f
                    canvas.drawLine(padLeft, viewport.worldToScreenY(y + subGap * 2f), padRight, viewport.worldToScreenY(y + subGap * 2f), bgPaint)

                    bgPaint.color = paper.gridColorArgb
                    bgPaint.strokeWidth = 1.0f
                    bgPaint.alpha = sa(120)
                    canvas.drawLine(padLeft, viewport.worldToScreenY(y + subGap * 3f), padRight, viewport.worldToScreenY(y + subGap * 3f), bgPaint)

                    y += pitch
                }
                bgPaint.alpha = 255
            }

            GridPattern.ISOMETRIC -> {
                bgPaint.style = Paint.Style.STROKE
                bgPaint.strokeWidth = 1f
                bgPaint.alpha = sa(110)
                val step = spacing * 1.4f
                val dx = step
                val dy = step * 0.57735f

                val minC = floor(((worldClip.minY - worldClip.maxX * 0.57735f) / (2 * dy)).toDouble()).toInt() - 1
                val maxC = floor(((worldClip.maxY - worldClip.minX * 0.57735f) / (2 * dy)).toDouble()).toInt() + 1
                for (c in minC..maxC) {
                    val y0 = c * 2 * dy + worldClip.minX * 0.57735f
                    val y1 = c * 2 * dy + worldClip.maxX * 0.57735f
                    canvas.drawLine(left, viewport.worldToScreenY(y0), right, viewport.worldToScreenY(y1), bgPaint)
                }
                val minD = floor(((worldClip.minY + worldClip.minX * 0.57735f) / (2 * dy)).toDouble()).toInt() - 1
                val maxD = floor(((worldClip.maxY + worldClip.maxX * 0.57735f) / (2 * dy)).toDouble()).toInt() + 1
                for (d in minD..maxD) {
                    val y0 = d * 2 * dy - worldClip.minX * 0.57735f
                    val y1 = d * 2 * dy - worldClip.maxX * 0.57735f
                    canvas.drawLine(left, viewport.worldToScreenY(y0), right, viewport.worldToScreenY(y1), bgPaint)
                }
                val startX = originX + floor(((worldClip.minX - originX) / dx).toDouble()).toInt() * dx
                var x = startX
                while (x <= worldClip.maxX) {
                    val sx = viewport.worldToScreenX(x)
                    canvas.drawLine(sx, top, sx, bottom, bgPaint)
                    x += dx
                }
                bgPaint.alpha = 255
            }

            GridPattern.MUSIC_STAFF -> {
                bgPaint.style = Paint.Style.STROKE
                bgPaint.strokeWidth = 1.1f
                bgPaint.alpha = sa(170)
                val lineGap = max(7f, spacing * 0.28f)
                val staffGap = max(30f, spacing * 1.15f)
                val pitch = lineGap * 4f + staffGap
                val startY = if (alignToClipOrigin) {
                    originY + staffGap * 1.15f
                } else {
                    originY + floor(((worldClip.minY - originY) / pitch).toDouble()).toInt() * pitch
                }
                val endY = if (alignToClipOrigin) worldClip.maxY - lineGap * 4.5f else worldClip.maxY
                val barLeft = if (alignToClipOrigin) viewport.worldToScreenX(worldClip.minX + 52f) else left
                val barRight = if (alignToClipOrigin) viewport.worldToScreenX(worldClip.maxX - 52f) else right

                var y = startY
                while (y <= endY) {
                    for (line in 0..4) {
                        val sy = viewport.worldToScreenY(y + line * lineGap)
                        canvas.drawLine(barLeft, sy, barRight, sy, bgPaint)
                    }
                    if (alignToClipOrigin) {
                        val syTop = viewport.worldToScreenY(y)
                        val syBot = viewport.worldToScreenY(y + 4 * lineGap)
                        bgPaint.strokeWidth = 1.6f
                        canvas.drawLine(barLeft, syTop, barLeft, syBot, bgPaint)
                        canvas.drawLine(barRight, syTop, barRight, syBot, bgPaint)
                        bgPaint.strokeWidth = 1.1f
                    }
                    y += pitch
                }
                bgPaint.alpha = 255
            }

            GridPattern.NONE -> Unit
        }
    }

    fun drawStroke(
        canvas: Canvas,
        stroke: Stroke,
        isDarkPaper: Boolean,
        smartDarkInversion: Boolean,
        alphaMultiplier: Float,
        scaleHint: Float = 1f,
        useCache: Boolean = true
    ) {
        val pts = stroke.points
        if (pts.isEmpty()) return

        // Stroke LOD culling when zoomed far out
        val screenW = stroke.bounds.width * scaleHint
        val screenH = stroke.bounds.height * scaleHint
        if (scaleHint < 0.35f && screenW < 1.2f && screenH < 1.2f) return

        val mappedColor = SmartColorMapper.mapStrokeColorForDisplay(
            argb = stroke.colorArgb,
            isDarkPaper = isDarkPaper,
            enabled = smartDarkInversion,
            brushType = stroke.brushType
        )

        strokePaint.xfermode = null
        strokePaint.pathEffect = lineStyleEffect(stroke.lineStyle, stroke.baseWidth)

        // Dashed/dotted or zoomed-out LOD falls back to fast stroked polyline
        val forcePolyline = stroke.lineStyle != LineStyle.SOLID || (scaleHint < 0.35f && max(screenW, screenH) < 28f)

        when (stroke.brushType) {
            BrushType.HIGHLIGHTER -> {
                strokePaint.style = Paint.Style.STROKE
                strokePaint.strokeCap = Paint.Cap.SQUARE
                strokePaint.strokeJoin = Paint.Join.ROUND
                strokePaint.strokeWidth = stroke.baseWidth
                strokePaint.color = mappedColor
                strokePaint.alpha = ((if (isDarkPaper) 96 else 92) * alphaMultiplier).toInt().coerceIn(0, 255)
                canvas.drawPath(getOrBuildPolylinePath(stroke, useCache), strokePaint)
            }
            BrushType.LASER -> {
                strokePaint.pathEffect = null
                strokePaint.style = Paint.Style.STROKE
                strokePaint.strokeCap = Paint.Cap.ROUND
                strokePaint.strokeJoin = Paint.Join.ROUND
                strokePaint.color = 0xFFEF4444.toInt()
                strokePaint.alpha = (115 * alphaMultiplier).toInt().coerceIn(0, 255)
                strokePaint.strokeWidth = stroke.baseWidth * 2.8f
                val path = getOrBuildPolylinePath(stroke, false)
                canvas.drawPath(path, strokePaint)

                strokePaint.color = 0xFFFFF5F5.toInt()
                strokePaint.alpha = (245 * alphaMultiplier).toInt().coerceIn(0, 255)
                strokePaint.strokeWidth = stroke.baseWidth * 0.9f
                canvas.drawPath(path, strokePaint)
            }
            BrushType.PENCIL -> {
                if (pts.size == 1) {
                    strokePaint.style = Paint.Style.FILL
                    strokePaint.color = mappedColor
                    strokePaint.alpha = (185 * alphaMultiplier).toInt().coerceIn(0, 255)
                    canvas.drawCircle(pts[0].x, pts[0].y, stroke.baseWidth * 0.5f, strokePaint)
                } else if (forcePolyline) {
                    strokePaint.style = Paint.Style.STROKE
                    strokePaint.strokeCap = Paint.Cap.ROUND
                    strokePaint.strokeWidth = stroke.baseWidth
                    strokePaint.color = mappedColor
                    strokePaint.alpha = (185 * alphaMultiplier).toInt().coerceIn(0, 255)
                    canvas.drawPath(getOrBuildPolylinePath(stroke, useCache), strokePaint)
                } else {
                    strokePaint.pathEffect = null
                    strokePaint.style = Paint.Style.FILL
                    strokePaint.color = mappedColor
                    strokePaint.alpha = (185 * alphaMultiplier).toInt().coerceIn(0, 255)
                    canvas.drawPath(getOrBuildRibbonPath(stroke, useCache), strokePaint)
                }
            }
            BrushType.FOUNTAIN_PEN -> {
                if (pts.size == 1) {
                    strokePaint.style = Paint.Style.FILL
                    strokePaint.color = mappedColor
                    strokePaint.alpha = (255 * alphaMultiplier).toInt().coerceIn(0, 255)
                    canvas.drawCircle(pts[0].x, pts[0].y, stroke.baseWidth * 0.52f, strokePaint)
                } else if (forcePolyline) {
                    strokePaint.style = Paint.Style.STROKE
                    strokePaint.strokeCap = Paint.Cap.ROUND
                    strokePaint.strokeJoin = Paint.Join.ROUND
                    strokePaint.strokeWidth = stroke.baseWidth
                    strokePaint.color = mappedColor
                    strokePaint.alpha = (255 * alphaMultiplier).toInt().coerceIn(0, 255)
                    canvas.drawPath(getOrBuildPolylinePath(stroke, useCache), strokePaint)
                } else {
                    strokePaint.pathEffect = null
                    strokePaint.style = Paint.Style.FILL
                    strokePaint.color = mappedColor
                    strokePaint.alpha = (255 * alphaMultiplier).toInt().coerceIn(0, 255)
                    canvas.drawPath(getOrBuildRibbonPath(stroke, useCache), strokePaint)
                    val startR = StrokeSmoother.computeRadius(stroke.brushType, stroke.baseWidth, pts.first().pressure, pts.first().tilt, 0f, 0f, true)
                    val endR = StrokeSmoother.computeRadius(stroke.brushType, stroke.baseWidth, pts.last().pressure, pts.last().tilt, 0f, 1f, true)
                    canvas.drawCircle(pts.first().x, pts.first().y, startR, strokePaint)
                    canvas.drawCircle(pts.last().x, pts.last().y, endR, strokePaint)
                }
            }
            BrushType.BALLPOINT -> {
                strokePaint.style = Paint.Style.STROKE
                strokePaint.strokeCap = Paint.Cap.ROUND
                strokePaint.strokeJoin = Paint.Join.ROUND
                strokePaint.color = mappedColor
                strokePaint.alpha = (255 * alphaMultiplier).toInt().coerceIn(0, 255)
                strokePaint.strokeWidth = stroke.baseWidth
                if (pts.size == 1) {
                    strokePaint.style = Paint.Style.FILL
                    canvas.drawCircle(pts[0].x, pts[0].y, stroke.baseWidth * 0.5f, strokePaint)
                } else {
                    canvas.drawPath(getOrBuildPolylinePath(stroke, useCache), strokePaint)
                }
            }
        }
        strokePaint.pathEffect = null
    }

    private fun lineStyleEffect(style: LineStyle, baseWidth: Float): DashPathEffect? {
        if (style == LineStyle.SOLID) return null
        val wKey = (baseWidth * 10f).toInt().coerceAtLeast(10)
        val key = (style.ordinal.toLong() shl 32) or wKey.toLong()
        return dashCache.getOrPut(key) {
            val w = max(2f, baseWidth)
            when (style) {
                LineStyle.DASHED -> DashPathEffect(floatArrayOf(w * 4.2f, w * 2.8f), 0f)
                LineStyle.DOTTED -> DashPathEffect(floatArrayOf(w * 0.25f, w * 2.4f), 0f)
                LineStyle.SOLID -> DashPathEffect(floatArrayOf(1f, 0f), 0f)
            }
        }
    }

    private fun getOrBuildPolylinePath(stroke: Stroke, useCache: Boolean): Path {
        val key = computeStrokeGeometryKey(stroke)
        if (useCache) {
            polylinePathCache.get(key)?.let { return it }
        }
        val path = if (useCache) Path() else scratchPath.also { it.reset() }
        val pts = stroke.points
        if (pts.size >= 2) {
            path.moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size - 1) {
                val midX = (pts[i].x + pts[i + 1].x) * 0.5f
                val midY = (pts[i].y + pts[i + 1].y) * 0.5f
                path.quadTo(pts[i].x, pts[i].y, midX, midY)
            }
            path.lineTo(pts.last().x, pts.last().y)
        }
        if (useCache) {
            polylinePathCache.put(key, path)
        }
        return path
    }

    private fun getOrBuildRibbonPath(stroke: Stroke, useCache: Boolean): Path {
        val key = computeStrokeGeometryKey(stroke)
        if (useCache) {
            ribbonPathCache.get(key)?.let { return it }
        }
        val path = if (useCache) Path() else scratchPath.also { it.reset() }
        val ribbon = StrokeSmoother.buildRibbonPolygon(stroke.points, stroke.brushType, stroke.baseWidth, true)
        if (ribbon.size >= 3) {
            path.moveTo(ribbon[0].x, ribbon[0].y)
            for (i in 1 until ribbon.size) {
                path.lineTo(ribbon[i].x, ribbon[i].y)
            }
            path.close()
        }
        if (useCache) {
            ribbonPathCache.put(key, path)
        }
        return path
    }

    private fun drawTapeStroke(canvas: Canvas, tape: TapeStroke, layerOpacity: Float, scale: Float) {
        val pts = tape.points
        if (pts.isEmpty()) return

        scratchPath.reset()
        scratchPath.moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) {
            scratchPath.lineTo(pts[i].x, pts[i].y)
        }

        if (tape.revealed) {
            // Revealed state: delicate dashed translucent ghost outline so user remembers where to tap to hide again
            strokePaint.style = Paint.Style.STROKE
            strokePaint.strokeCap = Paint.Cap.ROUND
            strokePaint.strokeJoin = Paint.Join.ROUND
            strokePaint.color = tape.colorArgb
            strokePaint.alpha = (46 * layerOpacity).toInt().coerceIn(10, 255)
            strokePaint.strokeWidth = tape.width
            strokePaint.pathEffect = null
            canvas.drawPath(scratchPath, strokePaint)

            borderPaint.color = tape.colorArgb
            borderPaint.alpha = (150 * layerOpacity).toInt().coerceIn(20, 255)
            borderPaint.strokeWidth = (1.6f / max(0.3f, scale)).coerceIn(1.2f, 3.5f)
            borderPaint.pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
            canvas.drawPath(scratchPath, borderPaint)
            borderPaint.pathEffect = null
        } else {
            // Covered opaque study tape with optional decorative stripes/dots
            strokePaint.style = Paint.Style.STROKE
            strokePaint.strokeCap = Paint.Cap.ROUND
            strokePaint.strokeJoin = Paint.Join.ROUND
            strokePaint.color = tape.colorArgb
            strokePaint.alpha = (242 * layerOpacity).toInt().coerceIn(40, 255)
            strokePaint.strokeWidth = tape.width
            strokePaint.pathEffect = null
            canvas.drawPath(scratchPath, strokePaint)

            when (tape.pattern) {
                TapePattern.STRIPES -> {
                    strokePaint.color = Color.WHITE
                    strokePaint.alpha = (85 * layerOpacity).toInt()
                    strokePaint.strokeWidth = tape.width * 0.42f
                    strokePaint.pathEffect = DashPathEffect(floatArrayOf(10f, 14f), 0f)
                    canvas.drawPath(scratchPath, strokePaint)
                }
                TapePattern.DOT_GRID -> {
                    strokePaint.color = Color.WHITE
                    strokePaint.alpha = (115 * layerOpacity).toInt()
                    strokePaint.strokeWidth = tape.width * 0.24f
                    strokePaint.pathEffect = DashPathEffect(floatArrayOf(2f, 12f), 0f)
                    canvas.drawPath(scratchPath, strokePaint)
                }
                TapePattern.SOLID_MASK -> Unit
            }
            strokePaint.pathEffect = null
        }
    }

    private fun drawVirtualRuler(canvas: Canvas, ruler: RulerState, isDark: Boolean, scale: Float) {
        val halfLen = ruler.lengthWorld * 0.5f
        val halfThick = RulerEngine.RULER_HALF_THICKNESS_WORLD

        canvas.save()
        canvas.translate(ruler.centerX, ruler.centerY)
        canvas.rotate(ruler.angleDeg)

        scratchRectF.set(-halfLen, -halfThick, halfLen, halfThick)

        // Frosted semi-transparent ruler body
        rulerPaint.style = Paint.Style.FILL
        rulerPaint.color = if (isDark) 0xD42A303C.toInt() else 0xDCFFFFFF.toInt()
        canvas.drawRoundRect(scratchRectF, 10f, 10f, rulerPaint)

        // Magnetic edge highlight border
        borderPaint.color = 0xFF2563EB.toInt()
        borderPaint.alpha = 185
        borderPaint.strokeWidth = (2.0f / max(0.3f, scale)).coerceIn(1.2f, 3.2f)
        borderPaint.pathEffect = null
        canvas.drawRoundRect(scratchRectF, 10f, 10f, borderPaint)

        // Ruler ticks along top & bottom edges (every 10px minor, every 50px major)
        rulerPaint.style = Paint.Style.STROKE
        rulerPaint.color = if (isDark) 0xBBCBD5E1.toInt() else 0xBB334155.toInt()
        rulerPaint.strokeWidth = 1.2f
        var x = -halfLen + 20f
        var stepIdx = 0
        while (x <= halfLen - 20f) {
            val isMajor = stepIdx % 5 == 0
            val tickLen = if (isMajor) 14f else 7f
            canvas.drawLine(x, -halfThick, x, -halfThick + tickLen, rulerPaint)
            canvas.drawLine(x, halfThick, x, halfThick - tickLen, rulerPaint)
            x += 12f
            stepIdx++
        }

        // Center angle protractor pill
        val angleText = "${kotlin.math.round(ruler.angleDeg * 10f) / 10f}°"
        textPaint.textSize = 15f
        textPaint.typeface = Typeface.DEFAULT_BOLD
        val tw = textPaint.measureText(angleText)
        scratchRectF2.set(-tw * 0.5f - 14f, -13f, tw * 0.5f + 14f, 13f)
        cardPaint.style = Paint.Style.FILL
        cardPaint.color = 0xFF2563EB.toInt()
        cardPaint.alpha = 230
        canvas.drawRoundRect(scratchRectF2, 13f, 13f, cardPaint)
        textPaint.color = Color.WHITE
        canvas.drawText(angleText, -tw * 0.5f, 5.5f, textPaint)
        textPaint.typeface = Typeface.DEFAULT

        canvas.restore()
    }

    private fun drawZoomBoxIndicator(canvas: Canvas, zoomRect: WorldRect, scale: Float) {
        val inv = 1f / max(0.25f, scale)
        scratchRectF.set(zoomRect.minX, zoomRect.minY, zoomRect.maxX, zoomRect.maxY)
        cardPaint.style = Paint.Style.FILL
        cardPaint.color = 0x182563EB
        canvas.drawRoundRect(scratchRectF, 8f * inv, 8f * inv, cardPaint)

        borderPaint.color = 0xFF2563EB.toInt()
        borderPaint.alpha = 230
        borderPaint.strokeWidth = 2.4f * inv
        borderPaint.pathEffect = DashPathEffect(floatArrayOf(10f * inv, 6f * inv), 0f)
        canvas.drawRoundRect(scratchRectF, 8f * inv, 8f * inv, borderPaint)
        borderPaint.pathEffect = null
    }

    private fun drawFrameAnchor(canvas: Canvas, frame: FrameAnchor, isDark: Boolean, scale: Float) {
        scratchRectF.set(frame.x, frame.y, frame.x + frame.width, frame.y + frame.height)
        val invScale = (1f / max(0.15f, scale))

        cardPaint.style = Paint.Style.FILL
        cardPaint.color = frame.accentColorArgb
        cardPaint.alpha = if (isDark) 18 else 12
        canvas.drawRoundRect(scratchRectF, 18f, 18f, cardPaint)

        borderPaint.color = frame.accentColorArgb
        borderPaint.alpha = if (isDark) 170 else 140
        borderPaint.strokeWidth = (1.8f * invScale).coerceIn(1.2f, 4f)
        borderPaint.pathEffect = DashPathEffect(floatArrayOf(10f * invScale, 6f * invScale), 0f)
        canvas.drawRoundRect(scratchRectF, 18f, 18f, borderPaint)
        borderPaint.pathEffect = null

        textPaint.textSize = (13.5f * invScale).coerceIn(12f, 34f)
        textPaint.typeface = Typeface.DEFAULT_BOLD
        val titleW = textPaint.measureText(frame.name)
        val padH = 10f * invScale
        val pillH = 26f * invScale
        scratchRectF2.set(
            frame.x,
            frame.y - pillH - 6f * invScale,
            frame.x + titleW + padH * 2,
            frame.y - 6f * invScale
        )
        cardPaint.color = frame.accentColorArgb
        cardPaint.alpha = 225
        canvas.drawRoundRect(scratchRectF2, pillH * 0.5f, pillH * 0.5f, cardPaint)

        textPaint.color = Color.WHITE
        canvas.drawText(frame.name, scratchRectF2.left + padH, scratchRectF2.bottom - pillH * 0.28f, textPaint)
        textPaint.typeface = Typeface.DEFAULT
    }

    private fun drawStickyNote(
        canvas: Canvas,
        doc: NoteDocument,
        sticky: StickyNoteItem,
        layerOpacity: Float,
        isSelected: Boolean,
        isConnectorSource: Boolean,
        scale: Float
    ) {
        scratchRectF.set(sticky.x, sticky.y, sticky.x + sticky.width, sticky.y + sticky.height)
        cardPaint.style = Paint.Style.FILL
        cardPaint.color = 0x1A000000
        cardPaint.alpha = (26 * layerOpacity).toInt()
        scratchRectF2.set(scratchRectF.left + 3f, scratchRectF.top + 6f, scratchRectF.right + 3f, scratchRectF.bottom + 6f)
        canvas.drawRoundRect(scratchRectF2, 16f, 16f, cardPaint)

        cardPaint.color = sticky.bgColorArgb
        cardPaint.alpha = (255 * layerOpacity).toInt()
        canvas.drawRoundRect(scratchRectF, 16f, 16f, cardPaint)

        borderPaint.color = when {
            isConnectorSource -> 0xFF059669.toInt()
            isSelected -> 0xFF2563EB.toInt()
            else -> 0x22000000
        }
        borderPaint.strokeWidth = if (isSelected || isConnectorSource) 2.8f else 1f
        canvas.drawRoundRect(scratchRectF, 16f, 16f, borderPaint)

        val linkReserve = if (sticky.linkedFrameId != null) 34f else 12f
        textPaint.color = sticky.textColorArgb
        textPaint.alpha = (255 * layerOpacity).toInt()
        textPaint.textSize = 16.5f
        textPaint.typeface = Typeface.DEFAULT
        drawWrappedText(
            canvas = canvas,
            text = sticky.text.ifBlank { "双击编辑便利贴" },
            x = scratchRectF.left + 16f,
            y = scratchRectF.top + 28f,
            maxWidth = sticky.width - 32f,
            maxBottom = scratchRectF.bottom - linkReserve,
            basePaint = textPaint,
            renderMarkdown = false
        )

        sticky.linkedFrameId?.let { targetId ->
            val targetName = doc.frames.firstOrNull { it.id == targetId }?.name
            if (targetName != null) {
                drawCardJumpChip(canvas, scratchRectF, "↗ $targetName")
            }
        }

        if (isSelected && !sticky.locked) {
            drawNodeResizeHandles(canvas, scratchRectF, scale)
        }
    }

    private fun drawTextBox(
        canvas: Canvas,
        doc: NoteDocument,
        tb: TextBoxItem,
        isDarkPaper: Boolean,
        smartDarkInversion: Boolean,
        layerOpacity: Float,
        isSelected: Boolean,
        isConnectorSource: Boolean,
        scale: Float
    ) {
        scratchRectF.set(tb.x, tb.y, tb.x + tb.width, tb.y + tb.height)

        cardPaint.style = Paint.Style.FILL
        cardPaint.color = if (isDarkPaper) 0x332A2E37 else 0xAAFFFFFF.toInt()
        cardPaint.alpha = ((if (isDarkPaper) 72 else 180) * layerOpacity).toInt()
        canvas.drawRoundRect(scratchRectF, 12f, 12f, cardPaint)

        borderPaint.color = when {
            isConnectorSource -> 0xFF059669.toInt()
            isSelected -> 0xFF2563EB.toInt()
            isDarkPaper -> 0x44FFFFFF
            else -> 0x26000000
        }
        borderPaint.strokeWidth = if (isSelected || isConnectorSource) 2.5f else 1f
        canvas.drawRoundRect(scratchRectF, 12f, 12f, borderPaint)

        val linkReserve = if (tb.linkedFrameId != null) 34f else 10f
        textPaint.color = SmartColorMapper.mapTextColorForDisplay(tb.colorArgb, isDarkPaper, smartDarkInversion)
        textPaint.alpha = (255 * layerOpacity).toInt()
        textPaint.textSize = tb.fontSize
        drawWrappedText(
            canvas = canvas,
            text = tb.text.ifBlank { "点击编辑文本 (支持 Markdown)" },
            x = scratchRectF.left + 14f,
            y = scratchRectF.top + tb.fontSize + 10f,
            maxWidth = tb.width - 28f,
            maxBottom = scratchRectF.bottom - linkReserve,
            basePaint = textPaint,
            renderMarkdown = true
        )

        tb.linkedFrameId?.let { targetId ->
            val targetName = doc.frames.firstOrNull { it.id == targetId }?.name
            if (targetName != null) {
                drawCardJumpChip(canvas, scratchRectF, "↗ $targetName")
            }
        }

        if (isSelected && !tb.locked) {
            drawNodeResizeHandles(canvas, scratchRectF, scale)
        }
    }

    private fun drawCardJumpChip(canvas: Canvas, cardRect: RectF, label: String) {
        badgePaint.textSize = 12.5f
        badgePaint.typeface = Typeface.DEFAULT_BOLD
        val tw = badgePaint.measureText(label)
        val chipW = min(cardRect.width() - 24f, tw + 18f)
        scratchRectF2.set(
            cardRect.left + 12f,
            cardRect.bottom - 30f,
            cardRect.left + 12f + chipW,
            cardRect.bottom - 8f
        )
        cardPaint.style = Paint.Style.FILL
        cardPaint.color = 0x222563EB
        canvas.drawRoundRect(scratchRectF2, 11f, 11f, cardPaint)
        badgePaint.color = 0xFF2563EB.toInt()
        canvas.drawText(label, scratchRectF2.left + 9f, scratchRectF2.bottom - 6.5f, badgePaint)
        badgePaint.typeface = Typeface.DEFAULT
    }

    private fun drawNodeResizeHandles(canvas: Canvas, rect: RectF, scale: Float) {
        val inv = 1f / max(0.35f, scale)
        val r = (7.2f * inv).coerceIn(4.8f, 15f)
        val pillLong = r * 1.45f
        val pillShort = r * 0.65f
        val cx = rect.centerX()
        val cy = rect.centerY()

        cardPaint.style = Paint.Style.FILL
        cardPaint.color = Color.WHITE
        borderPaint.color = 0xFF007AFF.toInt()
        borderPaint.strokeWidth = (2.1f * inv).coerceIn(1.5f, 4.2f)
        borderPaint.pathEffect = null

        // 4 corner circular handles (proportional scale for images)
        canvas.drawCircle(rect.left, rect.top, r, cardPaint)
        canvas.drawCircle(rect.left, rect.top, r, borderPaint)
        canvas.drawCircle(rect.right, rect.top, r, cardPaint)
        canvas.drawCircle(rect.right, rect.top, r, borderPaint)
        canvas.drawCircle(rect.left, rect.bottom, r, cardPaint)
        canvas.drawCircle(rect.left, rect.bottom, r, borderPaint)
        canvas.drawCircle(rect.right, rect.bottom, r, cardPaint)
        canvas.drawCircle(rect.right, rect.bottom, r, borderPaint)

        // 4 edge midpoint capsule handles (independent width/height resize)
        scratchRectF2.set(cx - pillLong, rect.top - pillShort, cx + pillLong, rect.top + pillShort)
        canvas.drawRoundRect(scratchRectF2, pillShort, pillShort, cardPaint)
        canvas.drawRoundRect(scratchRectF2, pillShort, pillShort, borderPaint)

        scratchRectF2.set(cx - pillLong, rect.bottom - pillShort, cx + pillLong, rect.bottom + pillShort)
        canvas.drawRoundRect(scratchRectF2, pillShort, pillShort, cardPaint)
        canvas.drawRoundRect(scratchRectF2, pillShort, pillShort, borderPaint)

        scratchRectF2.set(rect.left - pillShort, cy - pillLong, rect.left + pillShort, cy + pillLong)
        canvas.drawRoundRect(scratchRectF2, pillShort, pillShort, cardPaint)
        canvas.drawRoundRect(scratchRectF2, pillShort, pillShort, borderPaint)

        scratchRectF2.set(rect.right - pillShort, cy - pillLong, rect.right + pillShort, cy + pillLong)
        canvas.drawRoundRect(scratchRectF2, pillShort, pillShort, cardPaint)
        canvas.drawRoundRect(scratchRectF2, pillShort, pillShort, borderPaint)
    }

    private fun drawImageCropOverlay(
        canvas: Canvas,
        imageBounds: WorldRect,
        crop: WorldRect,
        scale: Float
    ) {
        val inv = 1f / max(0.35f, scale)

        // Dim area outside the crop rectangle within imageBounds (4 bands)
        cardPaint.style = Paint.Style.FILL
        cardPaint.color = 0x92000000.toInt()
        if (crop.minY > imageBounds.minY) {
            canvas.drawRect(imageBounds.minX, imageBounds.minY, imageBounds.maxX, crop.minY, cardPaint)
        }
        if (crop.maxY < imageBounds.maxY) {
            canvas.drawRect(imageBounds.minX, crop.maxY, imageBounds.maxX, imageBounds.maxY, cardPaint)
        }
        if (crop.minX > imageBounds.minX) {
            canvas.drawRect(imageBounds.minX, crop.minY, crop.minX, crop.maxY, cardPaint)
        }
        if (crop.maxX < imageBounds.maxX) {
            canvas.drawRect(crop.maxX, crop.minY, imageBounds.maxX, crop.maxY, cardPaint)
        }

        // Rule-of-thirds subtle white grid inside crop rect
        borderPaint.pathEffect = null
        borderPaint.color = 0x88FFFFFF.toInt()
        borderPaint.strokeWidth = (1.1f * inv).coerceIn(0.8f, 2.5f)
        val wThird = crop.width / 3f
        val hThird = crop.height / 3f
        canvas.drawLine(crop.minX + wThird, crop.minY, crop.minX + wThird, crop.maxY, borderPaint)
        canvas.drawLine(crop.minX + wThird * 2f, crop.minY, crop.minX + wThird * 2f, crop.maxY, borderPaint)
        canvas.drawLine(crop.minX, crop.minY + hThird, crop.maxX, crop.minY + hThird, borderPaint)
        canvas.drawLine(crop.minX, crop.minY + hThird * 2f, crop.maxX, crop.minY + hThird * 2f, borderPaint)

        // High-contrast crisp crop frame border
        borderPaint.color = Color.WHITE
        borderPaint.strokeWidth = (2.6f * inv).coerceIn(1.8f, 5f)
        canvas.drawRect(crop.minX, crop.minY, crop.maxX, crop.maxY, borderPaint)

        borderPaint.color = 0xFF007AFF.toInt()
        borderPaint.strokeWidth = (1.4f * inv).coerceIn(1f, 3f)
        canvas.drawRect(crop.minX, crop.minY, crop.maxX, crop.maxY, borderPaint)

        // Draw 8 tactile handles on the crop rectangle
        scratchRectF.set(crop.minX, crop.minY, crop.maxX, crop.maxY)
        drawNodeResizeHandles(canvas, scratchRectF, scale)
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxWidth: Float,
        maxBottom: Float,
        basePaint: Paint,
        renderMarkdown: Boolean
    ) {
        var curY = y
        val baseSize = basePaint.textSize
        val lines = text.split("\n")

        for (rawLine in lines) {
            if (curY > maxBottom) break
            var displayLine = rawLine
            var lineSize = baseSize
            var isBold = false
            var isCode = false

            if (renderMarkdown) {
                when {
                    rawLine.startsWith("### ") -> {
                        displayLine = rawLine.removePrefix("### ")
                        lineSize = baseSize * 1.12f
                        isBold = true
                    }
                    rawLine.startsWith("## ") -> {
                        displayLine = rawLine.removePrefix("## ")
                        lineSize = baseSize * 1.24f
                        isBold = true
                    }
                    rawLine.startsWith("# ") -> {
                        displayLine = rawLine.removePrefix("# ")
                        lineSize = baseSize * 1.38f
                        isBold = true
                    }
                    rawLine.startsWith("- [x] ") || rawLine.startsWith("- [X] ") -> {
                        displayLine = "☑ " + rawLine.substring(6)
                    }
                    rawLine.startsWith("- [ ] ") -> {
                        displayLine = "☐ " + rawLine.substring(6)
                    }
                    rawLine.startsWith("- ") -> {
                        displayLine = "• " + rawLine.substring(2)
                    }
                    rawLine.startsWith("`") && rawLine.endsWith("`") && rawLine.length > 2 -> {
                        displayLine = rawLine.trim('`')
                        isCode = true
                    }
                }
            }

            basePaint.textSize = lineSize
            basePaint.typeface = when {
                isCode -> Typeface.MONOSPACE
                isBold -> Typeface.DEFAULT_BOLD
                else -> Typeface.DEFAULT
            }

            val lineHeight = lineSize * 1.42f
            if (displayLine.isEmpty()) {
                curY += lineHeight * 0.65f
                continue
            }

            var start = 0
            while (start < displayLine.length && curY <= maxBottom) {
                val count = basePaint.breakText(displayLine, start, displayLine.length, true, max(40f, maxWidth), null)
                val take = max(1, count)
                canvas.drawText(displayLine, start, start + take, x, curY, basePaint)
                start += take
                curY += lineHeight
            }
        }
        basePaint.textSize = baseSize
        basePaint.typeface = Typeface.DEFAULT
    }

    private fun drawImageItem(
        canvas: Canvas,
        img: ImageItem,
        layerOpacity: Float,
        isSelected: Boolean,
        scale: Float
    ) {
        val bmp = bitmapLoader(img.assetPath)
        val cx = img.x + img.width * 0.5f
        val cy = img.y + img.height * 0.5f
        val mod90 = ((img.rotationDeg % 90f) + 90f) % 90f
        val isOrthogonalQuarter = mod90 < 1f || mod90 > 89f
        val quad = (((kotlin.math.round(img.rotationDeg / 90f).toInt()) % 4) + 4) % 4
        val swapAxes = isOrthogonalQuarter && (quad == 1 || quad == 3)
        val drawW = if (swapAxes) img.height else img.width
        val drawH = if (swapAxes) img.width else img.height
        scratchRectF.set(cx - drawW * 0.5f, cy - drawH * 0.5f, cx + drawW * 0.5f, cy + drawH * 0.5f)

        canvas.save()
        if (img.rotationDeg != 0f) {
            canvas.rotate(img.rotationDeg, cx, cy)
        }

        if (bmp != null) {
            scratchSrcRect.set(
                (bmp.width * img.cropLeft).toInt().coerceIn(0, bmp.width),
                (bmp.height * img.cropTop).toInt().coerceIn(0, bmp.height),
                (bmp.width * img.cropRight).toInt().coerceIn(1, bmp.width),
                (bmp.height * img.cropBottom).toInt().coerceIn(1, bmp.height)
            )
            bitmapPaint.alpha = (img.alpha * layerOpacity * 255f).toInt().coerceIn(25, 255)
            canvas.drawBitmap(bmp, scratchSrcRect, scratchRectF, bitmapPaint)
            bitmapPaint.alpha = 255
        } else {
            cardPaint.style = Paint.Style.FILL
            cardPaint.color = 0xFFE5E7EB.toInt()
            canvas.drawRoundRect(scratchRectF, 10f, 10f, cardPaint)
            textPaint.color = 0xFF6B7280.toInt()
            textPaint.textSize = 16f
            canvas.drawText("图片资源加载中", scratchRectF.left + 16f, scratchRectF.centerY(), textPaint)
        }
        canvas.restore()

        scratchRectF.set(img.x, img.y, img.x + img.width, img.y + img.height)

        if (img.isPdfPage && img.pdfPageLabel.isNotBlank()) {
            scratchRectF2.set(scratchRectF.left + 8f, scratchRectF.top + 8f, scratchRectF.left + 104f, scratchRectF.top + 32f)
            cardPaint.color = 0xCC1F2329.toInt()
            canvas.drawRoundRect(scratchRectF2, 8f, 8f, cardPaint)
            textPaint.color = Color.WHITE
            textPaint.textSize = 12f
            val label = if (img.locked) "${img.pdfPageLabel} 🔒" else img.pdfPageLabel
            canvas.drawText(label, scratchRectF2.left + 8f, scratchRectF2.bottom - 7f, textPaint)
        } else if (img.locked) {
            scratchRectF2.set(scratchRectF.right - 64f, scratchRectF.top + 8f, scratchRectF.right - 8f, scratchRectF.top + 30f)
            cardPaint.color = 0xBB1F2329.toInt()
            canvas.drawRoundRect(scratchRectF2, 8f, 8f, cardPaint)
            textPaint.color = Color.WHITE
            textPaint.textSize = 11.5f
            canvas.drawText("已锁定", scratchRectF2.left + 10f, scratchRectF2.bottom - 6f, textPaint)
        }

        if (isSelected) {
            borderPaint.color = if (img.locked) 0xFF94A3B8.toInt() else 0xFF007AFF.toInt()
            borderPaint.strokeWidth = (2.4f / max(0.35f, scale)).coerceIn(1.6f, 4.5f)
            borderPaint.pathEffect = null
            canvas.drawRect(scratchRectF, borderPaint)
            if (!img.locked) {
                drawNodeResizeHandles(canvas, scratchRectF, scale)
            }
        }
    }

    private fun drawConnector(
        canvas: Canvas,
        doc: NoteDocument,
        conn: ConnectorItem,
        isDarkPaper: Boolean,
        smartDarkInversion: Boolean
    ) {
        val fromRect = doc.findNodeBounds(conn.fromNodeId) ?: return
        val toRect = doc.findNodeBounds(conn.toNodeId) ?: return

        val (start, end) = computeAnchorPoints(fromRect, toRect)
        val color = SmartColorMapper.mapStrokeColorForDisplay(conn.colorArgb, isDarkPaper, smartDarkInversion, BrushType.BALLPOINT)

        strokePaint.style = Paint.Style.STROKE
        strokePaint.color = color
        strokePaint.alpha = 235
        strokePaint.strokeWidth = conn.strokeWidth
        strokePaint.strokeCap = Paint.Cap.ROUND
        strokePaint.strokeJoin = Paint.Join.ROUND
        strokePaint.pathEffect = null

        scratchPath.reset()
        scratchPath.moveTo(start.x, start.y)

        val endTangentAngle: Double
        when (conn.style) {
            ConnectorStyle.STRAIGHT -> {
                scratchPath.lineTo(end.x, end.y)
                endTangentAngle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
            }
            ConnectorStyle.ORTHOGONAL -> {
                val midX = (start.x + end.x) * 0.5f
                scratchPath.lineTo(midX, start.y)
                scratchPath.lineTo(midX, end.y)
                scratchPath.lineTo(end.x, end.y)
                endTangentAngle = atan2(0.0, (end.x - midX).toDouble())
            }
            ConnectorStyle.CURVED -> {
                val dx = end.x - start.x
                val dy = end.y - start.y
                val c1x: Float
                val c1y: Float
                val c2x: Float
                val c2y: Float
                if (abs(dx) >= abs(dy)) {
                    val pull = max(48f, abs(dx) * 0.45f) * if (dx >= 0f) 1f else -1f
                    c1x = start.x + pull
                    c1y = start.y
                    c2x = end.x - pull
                    c2y = end.y
                } else {
                    val pull = max(48f, abs(dy) * 0.45f) * if (dy >= 0f) 1f else -1f
                    c1x = start.x
                    c1y = start.y + pull
                    c2x = end.x
                    c2y = end.y - pull
                }
                scratchPath.cubicTo(c1x, c1y, c2x, c2y, end.x, end.y)
                endTangentAngle = atan2((end.y - c2y).toDouble(), (end.x - c2x).toDouble())
            }
        }
        canvas.drawPath(scratchPath, strokePaint)

        strokePaint.style = Paint.Style.FILL
        canvas.drawCircle(start.x, start.y, conn.strokeWidth * 1.4f, strokePaint)

        if (conn.arrowEnd) {
            val headLen = max(12f, conn.strokeWidth * 4.2f)
            val spread = Math.toRadians(27.0)
            val ax1 = (end.x - headLen * cos(endTangentAngle - spread)).toFloat()
            val ay1 = (end.y - headLen * sin(endTangentAngle - spread)).toFloat()
            val ax2 = (end.x - headLen * cos(endTangentAngle + spread)).toFloat()
            val ay2 = (end.y - headLen * sin(endTangentAngle + spread)).toFloat()
            scratchPath.reset()
            scratchPath.moveTo(end.x, end.y)
            scratchPath.lineTo(ax1, ay1)
            scratchPath.lineTo(ax2, ay2)
            scratchPath.close()
            canvas.drawPath(scratchPath, strokePaint)
        }
    }

    private fun computeAnchorPoints(from: WorldRect, to: WorldRect): Pair<Vec2, Vec2> {
        val dx = to.centerX - from.centerX
        val dy = to.centerY - from.centerY
        return if (abs(dx) >= abs(dy)) {
            if (dx >= 0f) Vec2(from.maxX, from.centerY) to Vec2(to.minX, to.centerY)
            else Vec2(from.minX, from.centerY) to Vec2(to.maxX, to.centerY)
        } else {
            if (dy >= 0f) Vec2(from.centerX, from.maxY) to Vec2(to.centerX, to.minY)
            else Vec2(from.centerX, from.minY) to Vec2(to.centerX, to.maxY)
        }
    }

    private fun drawLassoRect(canvas: Canvas, rect: WorldRect, scale: Float) {
        val inv = 1f / max(0.2f, scale)
        val l = min(rect.minX, rect.maxX)
        val t = min(rect.minY, rect.maxY)
        val r = max(rect.minX, rect.maxX)
        val b = max(rect.minY, rect.maxY)
        scratchRectF.set(l, t, r, b)
        cardPaint.style = Paint.Style.FILL
        cardPaint.color = 0x1F007AFF
        canvas.drawRoundRect(scratchRectF, 8f * inv, 8f * inv, cardPaint)

        borderPaint.color = 0xFF007AFF.toInt()
        borderPaint.strokeWidth = 2.2f * inv
        borderPaint.pathEffect = DashPathEffect(floatArrayOf(9f * inv, 6f * inv), 0f)
        canvas.drawRoundRect(scratchRectF, 8f * inv, 8f * inv, borderPaint)
        borderPaint.pathEffect = null
    }

    private fun drawLassoPolygon(canvas: Canvas, polygon: List<Vec2>, scale: Float) {
        val inv = 1f / max(0.2f, scale)
        scratchPath.reset()
        scratchPath.moveTo(polygon[0].x, polygon[0].y)
        for (i in 1 until polygon.size) {
            scratchPath.lineTo(polygon[i].x, polygon[i].y)
        }
        scratchPath.close()
        cardPaint.style = Paint.Style.FILL
        cardPaint.color = 0x1D007AFF
        canvas.drawPath(scratchPath, cardPaint)

        borderPaint.color = 0xFF007AFF.toInt()
        borderPaint.strokeWidth = 2.2f * inv
        borderPaint.pathEffect = DashPathEffect(floatArrayOf(8f * inv, 6f * inv), 0f)
        canvas.drawPath(scratchPath, borderPaint)
        borderPaint.pathEffect = null
    }

    private fun drawSelectionBounds(canvas: Canvas, bounds: WorldRect, scale: Float) {
        val inv = 1f / max(0.2f, scale)
        scratchRectF.set(bounds.minX - 10f * inv, bounds.minY - 10f * inv, bounds.maxX + 10f * inv, bounds.maxY + 10f * inv)
        cardPaint.style = Paint.Style.FILL
        cardPaint.color = 0x16007AFF
        canvas.drawRoundRect(scratchRectF, 12f * inv, 12f * inv, cardPaint)

        borderPaint.color = 0xFF007AFF.toInt()
        borderPaint.strokeWidth = 2.2f * inv
        borderPaint.pathEffect = DashPathEffect(floatArrayOf(9f * inv, 5f * inv), 0f)
        canvas.drawRoundRect(scratchRectF, 12f * inv, 12f * inv, borderPaint)
        borderPaint.pathEffect = null

        val r = (6.4f * inv).coerceIn(4.4f, 13f)
        cardPaint.style = Paint.Style.FILL
        cardPaint.color = Color.WHITE
        borderPaint.strokeWidth = (2.0f * inv).coerceIn(1.4f, 3.8f)
        canvas.drawCircle(scratchRectF.left, scratchRectF.top, r, cardPaint)
        canvas.drawCircle(scratchRectF.left, scratchRectF.top, r, borderPaint)
        canvas.drawCircle(scratchRectF.right, scratchRectF.top, r, cardPaint)
        canvas.drawCircle(scratchRectF.right, scratchRectF.top, r, borderPaint)
        canvas.drawCircle(scratchRectF.left, scratchRectF.bottom, r, cardPaint)
        canvas.drawCircle(scratchRectF.left, scratchRectF.bottom, r, borderPaint)
        canvas.drawCircle(scratchRectF.right, scratchRectF.bottom, r, cardPaint)
        canvas.drawCircle(scratchRectF.right, scratchRectF.bottom, r, borderPaint)
    }

    private fun drawActiveEraserCursor(canvas: Canvas, pos: Vec2, radiusWorld: Float, scale: Float, isDark: Boolean) {
        val inv = 1f / max(0.2f, scale)
        val drawR = max(radiusWorld, 6f * inv)
        cardPaint.style = Paint.Style.FILL
        cardPaint.color = if (isDark) 0x24FFFFFF else 0x162563EB
        canvas.drawCircle(pos.x, pos.y, drawR, cardPaint)

        borderPaint.color = if (isDark) 0xE6F8FAFC.toInt() else 0xCC2563EB.toInt()
        borderPaint.strokeWidth = (1.8f * inv).coerceIn(1.2f, 4f)
        borderPaint.pathEffect = DashPathEffect(floatArrayOf(6f * inv, 4f * inv), 0f)
        canvas.drawCircle(pos.x, pos.y, drawR, borderPaint)
        borderPaint.pathEffect = null

        cardPaint.color = if (isDark) 0xCCFFFFFF.toInt() else 0xAA2563EB.toInt()
        canvas.drawCircle(pos.x, pos.y, (2.2f * inv).coerceIn(1.5f, 4f), cardPaint)
    }

    private fun drawHoverCursor(canvas: Canvas, pos: Vec2, radiusWorld: Float, scale: Float, isDark: Boolean) {
        val inv = 1f / max(0.2f, scale)
        borderPaint.color = if (isDark) 0xCCFFFFFF.toInt() else 0xCC2563EB.toInt()
        borderPaint.strokeWidth = 1.6f * inv
        borderPaint.pathEffect = null
        canvas.drawCircle(pos.x, pos.y, max(radiusWorld, 4f * inv), borderPaint)
    }
}
