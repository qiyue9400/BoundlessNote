package com.boundlessnote.app.ui.editor

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.boundlessnote.app.data.BitmapAssetCache
import com.boundlessnote.app.engine.EraserEngine
import com.boundlessnote.app.engine.InputDeviceKind
import com.boundlessnote.app.engine.InputRoutingPolicy
import com.boundlessnote.app.engine.PagedNotebookPolicy
import com.boundlessnote.app.engine.StrokeDecimator
import com.boundlessnote.app.engine.TiledCanvasRenderer
import com.boundlessnote.app.model.EditorTool
import com.boundlessnote.app.model.EraserMode
import com.boundlessnote.app.model.NoteDocument
import com.boundlessnote.app.model.NoteMode
import com.boundlessnote.app.model.PenSlot
import com.boundlessnote.app.model.Stroke
import com.boundlessnote.app.model.StrokePoint
import com.boundlessnote.app.model.WorldRect
import com.boundlessnote.app.model.newId
import com.boundlessnote.app.ui.theme.BoundlessColors
import com.boundlessnote.app.ui.theme.GlassPillSurface
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Flagship Zoom Writing Window (放大书写窗):
 * - Huawei M-Pencil / stylus writes cleanly inside the magnified zone (with resting-palm protection)
 * - Finger touch slides the zoomed writing region directly when in "笔写手滑" mode
 * - Right auto-advance band shifts smoothly to the right when writing approaches the edge
 */
@Composable
fun ZoomWindowOverlay(
    doc: NoteDocument,
    revision: Long,
    bitmapCache: BitmapAssetCache,
    zoomBoxWorld: WorldRect,
    zoomScale: Float,
    autoAdvance: Boolean,
    activeTool: EditorTool,
    activePenSlot: PenSlot,
    eraserMode: EraserMode,
    eraserRadius: Float,
    fingerWriting: Boolean,
    recordingAudioClipId: String?,
    recordingOffsetProvider: (() -> Long)?,
    onCommitStroke: (Stroke) -> Unit,
    onRecordUndoCheckpoint: () -> Unit,
    onReplaceStrokes: (List<Stroke>) -> Unit,
    onPanZoomBoxBy: (Float, Float) -> Unit,
    onShiftLeft: () -> Unit,
    onShiftRight: () -> Unit,
    onCarriageReturn: () -> Unit,
    onCycleZoomScale: () -> Unit,
    onToggleAutoAdvance: () -> Unit,
    onClose: () -> Unit,
    heightDp: Dp = 248.dp,
    modifier: Modifier = Modifier
) {
    val isDark = doc.paperBackground.isDark
    val fg = if (isDark) Color(0xFFF0F2F5) else BoundlessColors.InkPrimary

    GlassPillSurface(
        darkSurface = isDark,
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        shadowElevation = 18.dp,
        tintBoost = 1.1f
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text("放大窗", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = fg)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = BoundlessColors.StarSeaBlue.copy(alpha = 0.14f),
                        modifier = Modifier.clickable(onClick = onCycleZoomScale)
                    ) {
                        Text(
                            text = "${zoomScale}x",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = BoundlessColors.StarSeaBlue,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (autoAdvance) BoundlessColors.Emerald.copy(alpha = 0.16f) else Color(0x14000000),
                        modifier = Modifier.clickable(onClick = onToggleAutoAdvance)
                    ) {
                        Text(
                            text = if (autoAdvance) "自动右移:开" else "自动右移:关",
                            fontSize = 10.5.sp,
                            color = if (autoAdvance) BoundlessColors.Emerald else fg.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onShiftLeft, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "左移窗口", tint = fg, modifier = Modifier.size(17.dp))
                    }
                    IconButton(onClick = onShiftRight, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "右移窗口", tint = fg, modifier = Modifier.size(17.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = BoundlessColors.StarSeaBlue.copy(alpha = 0.14f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .clickable(onClick = onCarriageReturn)
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardReturn, contentDescription = "换行", tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("换行", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.StarSeaBlue)
                        }
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭放大窗", tint = fg, modifier = Modifier.size(17.dp))
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color(doc.paperBackground.colorArgb))
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        ZoomWritingSurfaceView(
                            context = ctx,
                            bitmapCache = bitmapCache,
                            onCommitStroke = onCommitStroke,
                            onRecordUndoCheckpoint = onRecordUndoCheckpoint,
                            onReplaceStrokes = onReplaceStrokes,
                            onPanZoomBoxBy = onPanZoomBoxBy,
                            onTriggerAutoAdvance = onShiftRight
                        )
                    },
                    update = { view ->
                        view.sync(
                            doc = doc,
                            revision = revision,
                            zoomBoxWorld = zoomBoxWorld,
                            autoAdvance = autoAdvance,
                            activeTool = activeTool,
                            activePenSlot = activePenSlot,
                            eraserMode = eraserMode,
                            eraserRadius = eraserRadius,
                            fingerWriting = fingerWriting,
                            recordingAudioClipId = recordingAudioClipId,
                            recordingOffsetProvider = recordingOffsetProvider
                        )
                    }
                )
            }
        }
    }
}

private class ZoomWritingSurfaceView(
    context: Context,
    private val bitmapCache: BitmapAssetCache,
    private val onCommitStroke: (Stroke) -> Unit,
    private val onRecordUndoCheckpoint: () -> Unit,
    private val onReplaceStrokes: (List<Stroke>) -> Unit,
    private val onPanZoomBoxBy: (Float, Float) -> Unit,
    private val onTriggerAutoAdvance: () -> Unit
) : View(context) {

    private var doc: NoteDocument = NoteDocument()
    private var zoomRegion: WorldRect = WorldRect(80f, 80f, 520f, 240f)
    private var autoAdvance: Boolean = true
    private var activeTool: EditorTool = EditorTool.PEN
    private var penSlot: PenSlot = PenSlot(0, com.boundlessnote.app.model.BrushType.FOUNTAIN_PEN, 0xFF1F2329.toInt(), 3.6f)
    private var eraserMode: EraserMode = EraserMode.STROKE
    private var eraserRadius: Float = 22f
    private var fingerWriting: Boolean = false
    private var recordingAudioClipId: String? = null
    private var recordingOffsetProvider: (() -> Long)? = null

    private val renderer = TiledCanvasRenderer { path -> bitmapCache.getBitmap(doc.id, path) }
    private val activePoints = ArrayList<StrokePoint>(64)
    private var activeStroke: Stroke? = null
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var activePointerIsStylus = false
    private var isFingerPanning = false
    private var lastPanSx = 0f
    private var lastPanSy = 0f
    private var lastStylusHoverMs = 0L
    private var lastStylusUpMs = 0L

    private var erasing = false
    private var eraseUndoDone = false
    private var lastEraseX = 0f
    private var lastEraseY = 0f

    private val handler = Handler(Looper.getMainLooper())
    private val advanceRunnable = Runnable { onTriggerAutoAdvance() }

    private val advanceZoneFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x162563EB
        style = Paint.Style.FILL
    }
    private val advanceZoneLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x882563EB.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2f
        pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
    }

    fun sync(
        doc: NoteDocument,
        revision: Long,
        zoomBoxWorld: WorldRect,
        autoAdvance: Boolean,
        activeTool: EditorTool,
        activePenSlot: PenSlot,
        eraserMode: EraserMode,
        eraserRadius: Float,
        fingerWriting: Boolean,
        recordingAudioClipId: String?,
        recordingOffsetProvider: (() -> Long)?
    ) {
        this.doc = doc
        this.zoomRegion = zoomBoxWorld
        this.autoAdvance = autoAdvance
        this.activeTool = activeTool
        this.penSlot = activePenSlot
        this.eraserMode = eraserMode
        this.eraserRadius = eraserRadius
        this.fingerWriting = fingerWriting
        this.recordingAudioClipId = recordingAudioClipId
        this.recordingOffsetProvider = recordingOffsetProvider
        invalidate()
    }

    private fun computeMapping(): Triple<Float, Float, Float> {
        val sx = width / max(1f, zoomRegion.width)
        val sy = height / max(1f, zoomRegion.height)
        val scale = min(sx, sy)
        val tx = (width - zoomRegion.width * scale) * 0.5f - zoomRegion.minX * scale
        val ty = (height - zoomRegion.height * scale) * 0.5f - zoomRegion.minY * scale
        return Triple(scale, tx, ty)
    }

    private fun screenToWorld(sx: Float, sy: Float): Pair<Float, Float> {
        val (scale, tx, ty) = computeMapping()
        return ((sx - tx) / max(1e-4f, scale)) to ((sy - ty) / max(1e-4f, scale))
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        val tt = event.getToolType(0)
        if (tt == MotionEvent.TOOL_TYPE_STYLUS || tt == MotionEvent.TOOL_TYPE_ERASER) {
            lastStylusHoverMs = SystemClock.uptimeMillis()
            return true
        }
        return super.onHoverEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val nowMs = SystemClock.uptimeMillis()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                handler.removeCallbacks(advanceRunnable)
                val tt = event.getToolType(0)
                val isStylus = tt == MotionEvent.TOOL_TYPE_STYLUS
                val isStylusEraser = tt == MotionEvent.TOOL_TYPE_ERASER
                activePointerId = event.getPointerId(0)
                activePointerIsStylus = isStylus || isStylusEraser

                if (!activePointerIsStylus && !fingerWriting) {
                    val suppress = InputRoutingPolicy.shouldSuppressFingerForStylusProximity(
                        InputDeviceKind.FINGER, nowMs, lastStylusHoverMs, lastStylusUpMs
                    )
                    if (suppress) {
                        isFingerPanning = false
                        return true
                    }
                    // Finger slides the magnified zoom region smoothly!
                    parent?.requestDisallowInterceptTouchEvent(true)
                    isFingerPanning = true
                    lastPanSx = event.x
                    lastPanSy = event.y
                    return true
                }

                isFingerPanning = false
                beginStylusOrFingerWrite(event, 0, isStylusEraser)
                invalidate()
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (activePointerIsStylus) return true
                val newIdx = event.actionIndex
                val tt = event.getToolType(newIdx)
                if (tt == MotionEvent.TOOL_TYPE_STYLUS || tt == MotionEvent.TOOL_TYPE_ERASER) {
                    isFingerPanning = false
                    activePointerId = event.getPointerId(newIdx)
                    activePointerIsStylus = true
                    beginStylusOrFingerWrite(event, newIdx, tt == MotionEvent.TOOL_TYPE_ERASER)
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(activePointerId)
                if (idx < 0) return true

                if (isFingerPanning) {
                    val sx = event.getX(idx)
                    val sy = event.getY(idx)
                    val (scale, _, _) = computeMapping()
                    val dwx = -(sx - lastPanSx) / max(0.2f, scale)
                    val dwy = -(sy - lastPanSy) / max(0.2f, scale)
                    lastPanSx = sx
                    lastPanSy = sy
                    onPanZoomBoxBy(dwx, dwy)
                    return true
                }

                val (wx, wy) = screenToWorld(event.getX(idx), event.getY(idx))
                if (erasing) {
                    performErase(wx, wy)
                } else if (activeStroke != null) {
                    for (h in 0 until event.historySize) {
                        val (hwx, hwy) = screenToWorld(event.getHistoricalX(idx, h), event.getHistoricalY(idx, h))
                        addPoint(
                            StrokePoint(
                                hwx,
                                hwy,
                                if (penSlot.pressureEnabled) event.getHistoricalPressure(idx, h).coerceIn(0.05f, 1f) else 0.55f,
                                event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, idx, h),
                                event.getHistoricalEventTime(h)
                            )
                        )
                    }
                    addPoint(
                        StrokePoint(
                            wx,
                            wy,
                            if (penSlot.pressureEnabled) event.getPressure(idx).coerceIn(0.05f, 1f) else 0.55f,
                            event.getAxisValue(MotionEvent.AXIS_TILT, idx),
                            event.eventTime
                        )
                    )
                    updateActivePreview()
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val liftedId = event.getPointerId(event.actionIndex)
                if (activePointerIsStylus && liftedId == activePointerId) {
                    commitActiveZoomStroke(event.getX(event.actionIndex))
                    lastStylusUpMs = nowMs
                    activePointerIsStylus = false
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!isFingerPanning && event.actionMasked == MotionEvent.ACTION_UP) {
                    val idx = event.findPointerIndex(activePointerId).takeIf { it >= 0 } ?: 0
                    commitActiveZoomStroke(event.getX(idx))
                }
                if (activePointerIsStylus) lastStylusUpMs = nowMs
                isFingerPanning = false
                erasing = false
                activePoints.clear()
                activeStroke = null
                activePointerId = MotionEvent.INVALID_POINTER_ID
                activePointerIsStylus = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun beginStylusOrFingerWrite(event: MotionEvent, idx: Int, isStylusEraser: Boolean) {
        val (wx, wy) = screenToWorld(event.getX(idx), event.getY(idx))
        if (isStylusEraser || activeTool == EditorTool.ERASER) {
            erasing = true
            eraseUndoDone = false
            lastEraseX = wx
            lastEraseY = wy
            performErase(wx, wy)
        } else if (!doc.isLayerLocked(doc.activeLayerId)) {
            erasing = false
            activePoints.clear()
            activePoints.add(
                StrokePoint(
                    x = wx,
                    y = wy,
                    pressure = if (penSlot.pressureEnabled) event.getPressure(idx).coerceIn(0.05f, 1f) else 0.55f,
                    tilt = event.getAxisValue(MotionEvent.AXIS_TILT, idx),
                    timestamp = event.eventTime
                )
            )
            updateActivePreview()
        }
    }

    private fun commitActiveZoomStroke(lastScreenX: Float) {
        if (!erasing) {
            val finished = activeStroke
            if (finished != null && finished.points.isNotEmpty()) {
                onCommitStroke(StrokeDecimator.simplifyStroke(finished, 0.5f))
                if (autoAdvance && lastScreenX >= width * 0.78f) {
                    handler.postDelayed(advanceRunnable, 360L)
                }
            }
        }
        erasing = false
        activePoints.clear()
        activeStroke = null
    }

    private fun addPoint(pt: StrokePoint) {
        val last = activePoints.lastOrNull()
        if (last == null || hypot((pt.x - last.x).toDouble(), (pt.y - last.y).toDouble()) >= 0.45) {
            activePoints.add(pt)
        }
    }

    private fun updateActivePreview() {
        val pts = activePoints.toList()
        val recId = recordingAudioClipId
        activeStroke = Stroke(
            id = newId(),
            brushType = penSlot.brushType,
            colorArgb = penSlot.colorArgb,
            baseWidth = penSlot.baseWidth,
            points = pts,
            bounds = Stroke.computeBounds(pts, penSlot.baseWidth * 1.5f),
            lineStyle = penSlot.lineStyle,
            layerId = doc.activeLayerId,
            audioClipId = recId,
            audioOffsetMs = if (recId != null) recordingOffsetProvider?.invoke() else null
        )
    }

    private fun performErase(wx: Float, wy: Float) {
        val (scale, _, _) = computeMapping()
        val radiusWorld = (eraserRadius / max(0.3f, scale)).coerceIn(3f, 80f)
        val res = EraserEngine.eraseAt(
            strokes = doc.strokes,
            x = wx,
            y = wy,
            prevX = lastEraseX,
            prevY = lastEraseY,
            eraserRadiusWorld = radiusWorld,
            mode = eraserMode,
            isLayerEditable = { lid -> doc.isLayerVisible(lid) && !doc.isLayerLocked(lid) }
        )
        if (res.changed) {
            if (!eraseUndoDone) {
                onRecordUndoCheckpoint()
                eraseUndoDone = true
            }
            doc = doc.copy(strokes = res.strokes)
            onReplaceStrokes(res.strokes)
        }
        lastEraseX = wx
        lastEraseY = wy
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val pageTemplate = if (doc.mode == NoteMode.PAGED) {
            doc.templateForPage(PagedNotebookPolicy.pageIndexForWorldY(doc, zoomRegion.centerY))
        } else null
        renderer.renderDirectRegion(
            canvas = canvas,
            doc = doc,
            worldRegion = zoomRegion,
            targetWidthPx = width,
            targetHeightPx = height,
            forceLightExport = false,
            activeStrokeOverlay = activeStroke,
            pageTemplateOverride = pageTemplate
        )

        if (autoAdvance) {
            val zoneX = width * 0.78f
            canvas.drawRect(zoneX, 0f, width.toFloat(), height.toFloat(), advanceZoneFill)
            canvas.drawLine(zoneX, 0f, zoneX, height.toFloat(), advanceZoneLine)
        }

        if (erasing) {
            val (scale, tx, ty) = computeMapping()
            val sx = lastEraseX * scale + tx
            val sy = lastEraseY * scale + ty
            val rPx = eraserRadius.coerceIn(8f, 64f)
            canvas.drawCircle(sx, sy, rPx, advanceZoneFill)
            canvas.drawCircle(sx, sy, rPx, advanceZoneLine)
        }
    }
}
