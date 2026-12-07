package com.boundlessnote.app.ui.canvas

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.boundlessnote.app.data.BitmapAssetCache
import com.boundlessnote.app.engine.EraserEngine
import com.boundlessnote.app.engine.Handle8
import com.boundlessnote.app.engine.ImageTransformEngine
import com.boundlessnote.app.engine.InfiniteSpatialIndex
import com.boundlessnote.app.engine.InputDeviceKind
import com.boundlessnote.app.engine.InputRoutingPolicy
import com.boundlessnote.app.engine.LassoEngine
import com.boundlessnote.app.engine.LassoSelection
import com.boundlessnote.app.engine.PagedNotebookPolicy
import com.boundlessnote.app.engine.RulerEngine
import com.boundlessnote.app.engine.ShapeRecognizer
import com.boundlessnote.app.engine.StrokeDecimator
import com.boundlessnote.app.engine.TapeEngine
import com.boundlessnote.app.engine.TiledCanvasRenderer
import com.boundlessnote.app.engine.TouchIntent
import com.boundlessnote.app.engine.Vec2
import com.boundlessnote.app.engine.ViewportTransform
import com.boundlessnote.app.model.BrushType
import com.boundlessnote.app.model.EditorTool
import com.boundlessnote.app.model.EraserMode
import com.boundlessnote.app.model.LassoMode
import com.boundlessnote.app.model.NoteDocument
import com.boundlessnote.app.model.NoteMode
import com.boundlessnote.app.model.PagePreset
import com.boundlessnote.app.model.PenSlot
import com.boundlessnote.app.model.RecognizedShapeType
import com.boundlessnote.app.model.RulerState
import com.boundlessnote.app.model.Stroke
import com.boundlessnote.app.model.StrokePoint
import com.boundlessnote.app.model.TapePattern
import com.boundlessnote.app.model.TapeStroke
import com.boundlessnote.app.model.ViewportState
import com.boundlessnote.app.model.WorldRect
import com.boundlessnote.app.model.newId
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

interface CanvasCallbacks {
    fun onCommitStroke(stroke: Stroke)
    fun onCommitTape(tape: TapeStroke)
    fun onToggleTapeReveal(tapeId: String)
    fun onReplaceTapes(tapes: List<TapeStroke>)
    fun onRecordUndoCheckpoint()
    fun onReplaceStrokes(newStrokes: List<Stroke>)
    fun onViewportChanged(viewport: ViewportState)
    fun onRulerChanged(ruler: RulerState)
    fun onZoomBoxMoved(newOriginX: Float, newOriginY: Float)
    fun onTwoFingerUndo()
    fun onThreeFingerRedo()
    fun onStylusBarrelToggle()
    fun onLassoSelected(selection: LassoSelection)
    fun onLassoTranslateLive(dx: Float, dy: Float)
    fun onLassoScaleAtPivot(scaleFactor: Float, pivotX: Float, pivotY: Float)
    fun onNodeSelected(nodeId: String?)
    fun onNodeMoveLive(nodeId: String, dx: Float, dy: Float)
    fun onNodeResizeLive(nodeId: String, x: Float, y: Float, width: Float, height: Float)
    fun onCropRectChanged(rect: WorldRect)
    fun onJumpToLinkedFrame(frameId: String)
    fun onTextBoxDoubleTap(id: String)
    fun onStickyDoubleTap(id: String)
    fun onImageDoubleTap(id: String)
    fun onCreateTextBoxAt(wx: Float, wy: Float)
    fun onCreateStickyAt(wx: Float, wy: Float)
    fun onCreateFrameRect(x: Float, y: Float, w: Float, h: Float)
    fun onConnectorNodeTap(nodeId: String)
    fun onLongPressBlank(wx: Float, wy: Float)
    fun onColorPicked(argb: Int)
    fun onAudioStrokeSeek(audioClipId: String, offsetMs: Long)
    fun onLayerLockedWarning()
    fun onKeyboardShortcut(keyCode: Int, isCtrl: Boolean, isShift: Boolean)
    fun onPullToAddPage()
    fun onCurrentPageChanged(pageIndex: Int)
    fun onCalibrateFullScreenPageSize(widthWorld: Float, heightWorld: Float)
}

/**
 * Hardware-accelerated infinite canvas View tuned for Huawei Android tablets + M-Pencil:
 * - True stylus-write + finger-scroll separation (finger pans/zooms; M-Pencil always writes immediately)
 * - Hover-aware & contact-size palm rejection + palm-first mid-gesture stylus takeover with pan rollback
 * - Commits stylus strokes immediately on ACTION_POINTER_UP even while the palm stays resting on screen
 * - Supports Huawei M-Pencil side double-tap / barrel button / HID stylus keycodes
 */
class InfiniteCanvasView(
    context: Context,
    private val bitmapCache: BitmapAssetCache,
    private val callbacks: CanvasCallbacks
) : View(context) {

    val viewport = ViewportTransform()

    private var document: NoteDocument = NoteDocument()
    private var lastSyncedNoteId: String = ""
    private var lastSyncedRevision: Long = -1L
    private var lastSyncedStyleHash: Int = -1

    private var activeTool: EditorTool = EditorTool.PEN
    private var activePenSlot: PenSlot = PenSlot(0, BrushType.FOUNTAIN_PEN, 0xFF1F2329.toInt(), 3.6f)
    private var eraserMode: EraserMode = EraserMode.STROKE
    private var eraserRadiusScreen: Float = 22f
    private var lassoMode: LassoMode = LassoMode.FREEFORM
    private var tapeColorArgb: Int = 0xFF2563EB.toInt()
    private var tapePattern: TapePattern = TapePattern.STRIPES
    private var tapeWidth: Float = 28f
    private var fingerWritingEnabled: Boolean = false
    private var zoomLocked: Boolean = false
    private var autoStraightenHighlighter: Boolean = true
    private var smartDarkInversion: Boolean = true
    private var pendingInitialPagedFit: Boolean = false
    private var lastReportedPageIndex: Int = -1
    private var pullAddPageProgress: Float = 0f
    private var pullStartLastBottomY: Float = 0f
    private var pullHapticTriggered: Boolean = false
    private var selection: LassoSelection = LassoSelection()
    private var selectedNodeId: String? = null
    private var croppingImageId: String? = null
    private var cropWorldRect: WorldRect? = null
    private var pendingConnectorFromId: String? = null
    private var rulerState: RulerState = RulerState()
    private var zoomBoxWorld: WorldRect? = null

    // Audio sync state
    private var recordingAudioClipId: String? = null
    private var recordingOffsetProvider: (() -> Long)? = null
    private var playingAudioClipId: String? = null
    private var playingAudioPosMs: Long = 0L

    private val strokeIndex = InfiniteSpatialIndex<Stroke>(
        idSelector = { it.id },
        boundsSelector = { it.bounds }
    )

    private val renderer = TiledCanvasRenderer { assetPath ->
        bitmapCache.getBitmap(document.id, assetPath)
    }

    private val framePreviewFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x222563EB
        style = Paint.Style.FILL
    }
    private val framePreviewStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2563EB.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    private enum class GestureMode {
        IDLE,
        IGNORED_PALM,
        DRAWING,
        TAPE_DRAW,
        ERASING,
        LASSO_DRAW,
        LASSO_DRAG,
        LASSO_SCALE,
        NODE_DRAG,
        NODE_RESIZE,
        CROP_HANDLE_DRAG,
        CROP_RECT_DRAG,
        RULER_DRAG,
        RULER_ROTATE,
        ZOOM_BOX_DRAG,
        FRAME_DRAW,
        PAN_SINGLE,
        PINCH_PAN
    }

    private var gestureMode = GestureMode.IDLE
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var activePointerIsStylus = false
    private var spaceBarHeld = false

    // Stylus proximity & palm-takeover rollback tracking
    private var lastStylusHoverMs = 0L
    private var lastStylusUpMs = 0L
    private var lastViewportNotifyMs = 0L
    private var fingerPanDownMs = 0L
    private var panCumulativeDx = 0f
    private var panCumulativeDy = 0f
    private var panDownScreenX = 0f
    private var panDownScreenY = 0f
    private var panMaxDistPx = 0f

    // Active stroke / tape / ruler-snap state
    private val activePoints = ArrayList<StrokePoint>(128)
    private var activeStrokePreview: Stroke? = null
    private var activeTapePreview: TapeStroke? = null
    private var activeRulerEdgeSide: Float? = null
    private var shapeSnapped = false
    private var holdAnchorX = 0f
    private var holdAnchorY = 0f
    private val uiHandler = Handler(Looper.getMainLooper())
    private val holdShapeRunnable = Runnable { trySnapHoldShape() }

    // Frame drag preview
    private var frameStartWorld: Vec2? = null
    private var frameCurrentWorld: Vec2? = null

    // Eraser state
    private var lastEraseWorldX = 0f
    private var lastEraseWorldY = 0f
    private var activeEraseWorldPos: Vec2? = null
    private var eraseUndoRecorded = false

    // Lasso / Node drag / Resize / Ruler / ZoomBox state
    private val lassoPolygon = ArrayList<Vec2>()
    private var lassoRectStart: Vec2? = null
    private var lassoPreviewRect: WorldRect? = null
    private var lassoDragOriginWorldX = 0f
    private var lassoDragOriginWorldY = 0f
    private var lassoDragOffsetX = 0f
    private var lassoDragOffsetY = 0f
    private var lassoScaleFactor = 1f
    private var lassoScalePivotX = 0f
    private var lassoScalePivotY = 0f
    private var lassoScaleStartDist = 1f
    private var lastDragWorldX = 0f
    private var lastDragWorldY = 0f
    private var dragNodeId: String? = null
    private var dragUndoRecorded = false
    private var resizeHandle: Handle8? = null
    private var resizePreserveAspect = false
    private var resizeOrigRect: WorldRect? = null
    private var rulerLastAngleRad = 0.0
    private var rulerStartAngleDeg = 0f
    private var rulerLastMidWx = 0f
    private var rulerLastMidWy = 0f
    private var lastSnappedRulerAngle = Float.NaN
    private var zoomBoxDragOffsetX = 0f
    private var zoomBoxDragOffsetY = 0f

    // Multi-touch pan / pinch / tap undo-redo
    private var maxPointersInGesture = 0
    private var gestureDownTime = 0L
    private var multiDownX = 0f
    private var multiDownY = 0f
    private var multiDownDist = 0f
    private var multiMaxMove = 0f
    private var pinchMaxSpanDelta = 0f
    private var lastPinchDist = 0f
    private var lastPinchMidX = 0f
    private var lastPinchMidY = 0f
    private var lastPanX = 0f
    private var lastPanY = 0f

    // Double-tap zoom & node double-tap detection
    private var lastTapTime = 0L
    private var lastTapWorldX = 0f
    private var lastTapWorldY = 0f
    private var lastCanvasTapTime = 0L
    private var lastCanvasTapScreenX = 0f
    private var lastCanvasTapScreenY = 0f

    // Inertia fling & smooth camera animator
    private var velocityTracker: VelocityTracker? = null
    private var flingVx = 0f
    private var flingVy = 0f
    private var lastFlingFrameMs = 0L
    private var isFlinging = false
    private var cameraAnimator: ValueAnimator? = null

    // Laser pointer fading trails
    private data class LaserTrail(val stroke: Stroke, val createdAtMs: Long)
    private val laserTrails = ArrayList<LaserTrail>()

    // Hover stylus cursor
    private var hoverWorldPos: Vec2? = null
    private var isHovering = false

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        uiHandler.removeCallbacks(holdShapeRunnable)
        stopFling()
        cameraAnimator?.cancel()
    }

    fun syncState(
        doc: NoteDocument,
        revision: Long,
        tool: EditorTool,
        penSlot: PenSlot,
        eraserMode: EraserMode,
        eraserRadius: Float,
        lassoMode: LassoMode,
        tapeColorArgb: Int,
        tapePattern: TapePattern,
        tapeWidth: Float,
        fingerWriting: Boolean,
        zoomLocked: Boolean,
        autoStraightenHighlighter: Boolean,
        smartDarkInversion: Boolean,
        selection: LassoSelection,
        selectedNodeId: String?,
        croppingImageId: String?,
        cropWorldRect: WorldRect?,
        pendingConnectorFromId: String?,
        rulerState: RulerState,
        zoomBoxWorld: WorldRect?,
        recordingAudioClipId: String?,
        recordingOffsetProvider: (() -> Long)?,
        playingAudioClipId: String?,
        playingAudioPosMs: Long
    ) {
        val noteChanged = doc.id != lastSyncedNoteId
        val revChanged = revision != lastSyncedRevision
        val styleHash = renderer.computeLayerStyleHash(doc, smartDarkInversion, playingAudioClipId)
        val styleChanged = styleHash != lastSyncedStyleHash

        this.document = doc
        this.activeTool = tool
        this.activePenSlot = penSlot
        this.eraserMode = eraserMode
        this.eraserRadiusScreen = eraserRadius
        this.lassoMode = lassoMode
        this.tapeColorArgb = tapeColorArgb
        this.tapePattern = tapePattern
        this.tapeWidth = tapeWidth
        this.fingerWritingEnabled = fingerWriting
        this.zoomLocked = zoomLocked
        if (zoomLocked) stopFling()
        this.autoStraightenHighlighter = autoStraightenHighlighter
        this.smartDarkInversion = smartDarkInversion
        this.selection = selection
        this.selectedNodeId = selectedNodeId
        this.croppingImageId = croppingImageId
        this.cropWorldRect = cropWorldRect
        this.pendingConnectorFromId = pendingConnectorFromId
        this.rulerState = rulerState
        this.zoomBoxWorld = zoomBoxWorld
        this.recordingAudioClipId = recordingAudioClipId
        this.recordingOffsetProvider = recordingOffsetProvider
        this.playingAudioClipId = playingAudioClipId
        this.playingAudioPosMs = playingAudioPosMs

        if (noteChanged) {
            viewport.fromState(doc.viewport)
            lastSyncedNoteId = doc.id
            lastReportedPageIndex = -1
            pullAddPageProgress = 0f
            pullHapticTriggered = false
            renderer.clearAllCaches()
            strokeIndex.rebuild(doc.strokes)
            lastSyncedRevision = revision
            lastSyncedStyleHash = styleHash

            // Auto-fit full-screen page on initial open of a note
            val needsCalibration = doc.mode == NoteMode.PAGED &&
                doc.pagePreset == PagePreset.FULL_LANDSCAPE &&
                doc.customPageHeight <= 0f &&
                doc.strokes.isEmpty()
            if (doc.mode == NoteMode.PAGED && (isDefaultViewport(doc.viewport) || needsCalibration)) {
                if (width > 0 && height > 0) {
                    calibrateAndFitFullScreenIfNeeded()
                    pendingInitialPagedFit = false
                } else {
                    pendingInitialPagedFit = true
                }
            } else {
                pendingInitialPagedFit = false
                updateVisiblePageIndex()
            }
            invalidate()
            return
        }

        if (styleChanged) {
            renderer.clearTileCache()
            lastSyncedStyleHash = styleHash
        }

        if (revChanged) {
            val dirtyBounds = strokeIndex.syncIncremental(doc.strokes)
            if (!dirtyBounds.isEmpty) {
                renderer.invalidateWorldRect(dirtyBounds.expanded(24f))
            }
            lastSyncedRevision = revision
            updateVisiblePageIndex()
        }

        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        if (pendingInitialPagedFit && document.mode == NoteMode.PAGED) {
            pendingInitialPagedFit = false
            calibrateAndFitFullScreenIfNeeded()
            invalidate()
        } else if (oldw > 0 && kotlin.math.abs(w - oldw) >= 48 && document.mode == NoteMode.PAGED) {
            // Entering/adjusting split-screen (e.g. half Fenbi + half BoundlessNote) or rotating phone:
            // automatically refit page width while preserving current vertical writing position!
            val refit = PagedNotebookPolicy.computeSplitScreenRefitViewport(
                doc = document,
                currentViewport = viewport,
                oldWidth = oldw,
                oldHeight = oldh,
                newWidth = w,
                newHeight = h
            )
            viewport.tx = refit.tx
            viewport.ty = refit.ty
            viewport.scale = refit.scale
            callbacks.onViewportChanged(viewport.toState())
            updateVisiblePageIndex()
            invalidate()
        }
    }

    private fun calibrateAndFitFullScreenIfNeeded() {
        if (width > 0 && height > 0 &&
            document.mode == NoteMode.PAGED &&
            document.pagePreset == PagePreset.FULL_LANDSCAPE &&
            document.customPageHeight <= 0f &&
            document.strokes.isEmpty()
        ) {
            val (cw, ch) = PagedNotebookPolicy.calibrateFullScreenPageSize(width, height)
            document = document.copy(customPageWidth = cw, customPageHeight = ch)
            callbacks.onCalibrateFullScreenPageSize(cw, ch)
        }
        applyPagedFitImmediate(0)
    }

    private fun isDefaultViewport(vp: ViewportState): Boolean {
        return kotlin.math.abs(vp.scale - 1.0) < 0.01 &&
            kotlin.math.abs(vp.tx - 80.0) < 2.0 &&
            kotlin.math.abs(vp.ty - 136.0) < 2.0
    }

    private fun applyPagedFitImmediate(pageIndex: Int) {
        val target = PagedNotebookPolicy.computeFitPageViewport(
            doc = document,
            pageIndex = pageIndex,
            viewWidth = width,
            viewHeight = height,
            density = resources.displayMetrics.density
        )
        viewport.tx = target.tx
        viewport.ty = target.ty
        viewport.scale = target.scale
        callbacks.onViewportChanged(viewport.toState())
        updateVisiblePageIndex()
    }

    fun animateToPage(pageIndex: Int) {
        if (document.mode != NoteMode.PAGED || width <= 0 || height <= 0) return
        val target = PagedNotebookPolicy.computeFitPageViewport(
            doc = document,
            pageIndex = pageIndex,
            viewWidth = width,
            viewHeight = height,
            density = resources.displayMetrics.density
        )
        animateViewportTo(target.tx, target.ty, target.scale)
    }

    fun animateFitPageWidth(pageIndex: Int = lastReportedPageIndex.coerceAtLeast(0)) {
        animateToPage(pageIndex)
    }

    private fun updateVisiblePageIndex() {
        if (document.mode != NoteMode.PAGED) return
        val idx = PagedNotebookPolicy.computeVisiblePageIndex(document, viewport, height)
        if (idx != lastReportedPageIndex) {
            lastReportedPageIndex = idx
            callbacks.onCurrentPageChanged(idx)
        }
    }

    fun animateToBounds(bounds: WorldRect) {
        if (width <= 0 || height <= 0 || bounds.isEmpty) return
        val target = ViewportTransform(viewport.tx, viewport.ty, viewport.scale)
        target.fitBounds(bounds, width, height, paddingPx = 80f)
        animateViewportTo(target.tx, target.ty, target.scale)
    }

    fun animateFitAllContent() {
        if (document.mode == NoteMode.PAGED) {
            animateToPage(lastReportedPageIndex.coerceAtLeast(0))
            return
        }
        val content = document.computeContentBounds()
        if (content.isEmpty) {
            animateViewportTo(80.0, 136.0, 1.0)
        } else {
            animateToBounds(content.expanded(48f))
        }
    }

    fun animateResetZoom100() {
        if (width <= 0 || height <= 0) return
        val target = ViewportTransform(viewport.tx, viewport.ty, viewport.scale)
        target.setZoomCentered(1.0, width, height)
        animateViewportTo(target.tx, target.ty, target.scale)
    }

    /**
     * One-tap reset back to 100% full width/height and centered position:
     * - Note (PAGED) mode: smoothly fits the current page edge-to-edge & dead-center.
     * - Infinite mode: resets zoom to exact 100% (1.0x) and centers on content center (or canvas center).
     */
    fun animateResetToCenter100(pageIndex: Int = lastReportedPageIndex.coerceAtLeast(0)) {
        if (width <= 0 || height <= 0) return
        if (document.mode == NoteMode.PAGED) {
            animateToPage(pageIndex)
            return
        }
        val content = document.computeContentBounds()
        if (content.isEmpty) {
            animateViewportTo(width * 0.5, height * 0.5, 1.0)
        } else {
            val targetTx = width * 0.5 - content.centerX.toDouble()
            val targetTy = height * 0.5 - content.centerY.toDouble()
            animateViewportTo(targetTx, targetTy, 1.0)
        }
    }

    fun animateGoOrigin() {
        animateViewportTo(80.0, 136.0, 1.0)
    }

    fun animateCenterOnWorld(wx: Float, wy: Float) {
        if (width <= 0 || height <= 0) return
        val targetTx = width * 0.5 - wx.toDouble() * viewport.scale
        val targetTy = height * 0.5 - wy.toDouble() * viewport.scale
        animateViewportTo(targetTx, targetTy, viewport.scale)
    }

    fun getCurrentCenterWorld(): Vec2 {
        val cx = if (width > 0) width * 0.5f else 480f
        val cy = if (height > 0) height * 0.5f else 320f
        return Vec2(viewport.screenToWorldX(cx), viewport.screenToWorldY(cy))
    }

    private fun animateViewportTo(targetTx: Double, targetTy: Double, targetScale: Double) {
        stopFling()
        cameraAnimator?.cancel()
        val startTx = viewport.tx
        val startTy = viewport.ty
        val startScale = viewport.scale

        cameraAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260L
            interpolator = DecelerateInterpolator(2.2f)
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                viewport.tx = startTx + (targetTx - startTx) * f
                viewport.ty = startTy + (targetTy - startTy) * f
                viewport.scale = startScale + (targetScale - startScale) * f
                invalidate()
                if (f >= 1f) {
                    callbacks.onViewportChanged(viewport.toState())
                    updateVisiblePageIndex()
                }
            }
            start()
        }
    }

    private fun classifyDevice(event: MotionEvent, pointerIndex: Int): InputDeviceKind {
        return when (event.getToolType(pointerIndex)) {
            MotionEvent.TOOL_TYPE_STYLUS -> InputDeviceKind.STYLUS
            MotionEvent.TOOL_TYPE_ERASER -> InputDeviceKind.STYLUS_ERASER
            MotionEvent.TOOL_TYPE_MOUSE -> InputDeviceKind.MOUSE
            else -> InputDeviceKind.FINGER
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        // Huawei M-Pencil & Android 14+ HID stylus button events (308=PRIMARY, 309=SECONDARY, 311=TAIL)
        if (keyCode == 308 || keyCode == 309 || keyCode == 311) {
            callbacks.onStylusBarrelToggle()
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_SPACE) {
            spaceBarHeld = true
            return true
        }
        val isCtrl = event.isCtrlPressed || event.isMetaPressed
        val isShift = event.isShiftPressed
        if (isCtrl || keyCode in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_5 ||
            keyCode == KeyEvent.KEYCODE_E || keyCode == KeyEvent.KEYCODE_L ||
            keyCode == KeyEvent.KEYCODE_T || keyCode == KeyEvent.KEYCODE_R ||
            keyCode == KeyEvent.KEYCODE_Z || keyCode == KeyEvent.KEYCODE_H
        ) {
            callbacks.onKeyboardShortcut(keyCode, isCtrl, isShift)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_SPACE) {
            spaceBarHeld = false
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        val toolType = event.getToolType(0)
        if (toolType != MotionEvent.TOOL_TYPE_STYLUS && toolType != MotionEvent.TOOL_TYPE_ERASER) {
            return super.onHoverEvent(event)
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> {
                isHovering = true
                lastStylusHoverMs = SystemClock.uptimeMillis()
                hoverWorldPos = Vec2(viewport.screenToWorldX(event.x), viewport.screenToWorldY(event.y))
                invalidate()
                return true
            }
            MotionEvent.ACTION_HOVER_EXIT -> {
                isHovering = false
                lastStylusHoverMs = SystemClock.uptimeMillis()
                hoverWorldPos = null
                invalidate()
                return true
            }
        }
        return super.onHoverEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_BUTTON_PRESS) {
            val btn = event.actionButton
            if (btn == MotionEvent.BUTTON_STYLUS_PRIMARY ||
                btn == MotionEvent.BUTTON_STYLUS_SECONDARY ||
                btn == MotionEvent.BUTTON_SECONDARY
            ) {
                callbacks.onStylusBarrelToggle()
                return true
            }
        }
        if (event.actionMasked == MotionEvent.ACTION_SCROLL && !zoomLocked) {
            val vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
            if (vScroll != 0f) {
                val factor = if (vScroll > 0f) 1.12 else 0.89
                viewport.zoomAt(factor, event.x, event.y)
                callbacks.onViewportChanged(viewport.toState())
                invalidate()
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val pointerCount = event.pointerCount
        val nowMs = SystemClock.uptimeMillis()

        if (action == MotionEvent.ACTION_DOWN) {
            parent?.requestDisallowInterceptTouchEvent(true)
            requestFocus()
            if ((event.buttonState and (MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_STYLUS_SECONDARY)) != 0) {
                callbacks.onStylusBarrelToggle()
                return true
            }
        }

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                stopFling()
                cameraAnimator?.cancel()
                uiHandler.removeCallbacks(holdShapeRunnable)

                maxPointersInGesture = 1
                gestureDownTime = nowMs
                multiMaxMove = 0f
                panCumulativeDx = 0f
                panCumulativeDy = 0f
                panMaxDistPx = 0f

                val device = classifyDevice(event, 0)
                activePointerId = event.getPointerId(0)
                activePointerIsStylus = (device == InputDeviceKind.STYLUS || device == InputDeviceKind.STYLUS_ERASER)
                if (activePointerIsStylus) {
                    isHovering = false
                }

                val suppressFinger = InputRoutingPolicy.shouldSuppressFingerForStylusProximity(
                    device = device,
                    nowMs = nowMs,
                    lastStylusHoverMs = lastStylusHoverMs,
                    lastStylusUpMs = lastStylusUpMs
                )

                val intent = InputRoutingPolicy.resolvePrimaryIntent(
                    device = device,
                    activeTool = activeTool,
                    fingerWritingEnabled = fingerWritingEnabled,
                    spaceBarHeld = spaceBarHeld,
                    suppressFingerNearStylus = suppressFinger
                )

                dispatchPointerDownIntent(event, pointerIndex = 0, device = device, intent = intent, nowMs = nowMs)
                invalidate()
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                maxPointersInGesture = max(maxPointersInGesture, pointerCount)
                uiHandler.removeCallbacks(holdShapeRunnable)

                // If a Huawei stylus is ALREADY actively writing/erasing/lassoing, completely ignore resting palm/finger touches!
                if (activePointerIsStylus) {
                    return true
                }

                // Check if the newly landed pointer is a Huawei Stylus taking over after a palm-first landing!
                val newIdx = event.actionIndex
                val newDevice = classifyDevice(event, newIdx)
                if (newDevice == InputDeviceKind.STYLUS || newDevice == InputDeviceKind.STYLUS_ERASER) {
                    // Roll back accidental slight pan caused by wrist landing 20-200ms before pen tip
                    if (gestureMode == GestureMode.PAN_SINGLE || gestureMode == GestureMode.PINCH_PAN) {
                        val movedPx = hypot(panCumulativeDx.toDouble(), panCumulativeDy.toDouble()).toFloat()
                        if (InputRoutingPolicy.shouldRollbackPalmPanOnStylusTakeover(fingerPanDownMs, nowMs, movedPx)) {
                            viewport.panBy(-panCumulativeDx, -panCumulativeDy)
                            callbacks.onViewportChanged(viewport.toState())
                        }
                    }
                    velocityTracker?.recycle()
                    velocityTracker = null
                    stopFling()
                    pullAddPageProgress = 0f
                    pullHapticTriggered = false
                    activePoints.clear()
                    activeStrokePreview = null
                    activeTapePreview = null
                    lassoPolygon.clear()
                    lassoRectStart = null
                    lassoPreviewRect = null
                    lassoDragOffsetX = 0f
                    lassoDragOffsetY = 0f
                    lassoScaleFactor = 1f
                    activeEraseWorldPos = null

                    activePointerId = event.getPointerId(newIdx)
                    activePointerIsStylus = true
                    isHovering = false
                    val intent = InputRoutingPolicy.resolvePrimaryIntent(
                        device = newDevice,
                        activeTool = activeTool,
                        fingerWritingEnabled = fingerWritingEnabled,
                        spaceBarHeld = false,
                        suppressFingerNearStylus = false
                    )
                    dispatchPointerDownIntent(event, pointerIndex = newIdx, device = newDevice, intent = intent, nowMs = nowMs)
                    invalidate()
                    return true
                }

                // Two fingers on ruler -> 2-finger ruler rotation + drag
                if (gestureMode == GestureMode.RULER_DRAG && pointerCount == 2) {
                    gestureMode = GestureMode.RULER_ROTATE
                    rulerLastAngleRad = atan2(
                        (event.getY(1) - event.getY(0)).toDouble(),
                        (event.getX(1) - event.getX(0)).toDouble()
                    )
                    rulerStartAngleDeg = rulerState.angleDeg
                    rulerLastMidWx = viewport.screenToWorldX(midX(event))
                    rulerLastMidWy = viewport.screenToWorldY(midY(event))
                    lastSnappedRulerAngle = Float.NaN
                    return true
                }

                // Cancel accidental single-finger stroke if second finger lands quickly (2-finger zoom/undo)
                if ((gestureMode == GestureMode.DRAWING || gestureMode == GestureMode.ERASING || gestureMode == GestureMode.TAPE_DRAW) &&
                    nowMs - gestureDownTime < 140L
                ) {
                    activePoints.clear()
                    activeStrokePreview = null
                    activeTapePreview = null
                    activeEraseWorldPos = null
                }

                // Always allow intentional 2-finger pinch/zoom/pan (even if 1st touch was suppressed near stylus)
                if (pointerCount >= 2) {
                    activeEraseWorldPos = null
                    gestureMode = GestureMode.PINCH_PAN
                    lastPinchDist = spacing(event)
                    multiDownDist = lastPinchDist
                    pinchMaxSpanDelta = 0f
                    lastPinchMidX = midX(event)
                    lastPinchMidY = midY(event)
                    multiDownX = lastPinchMidX
                    multiDownY = lastPinchMidY
                    pullStartLastBottomY = viewport.worldToScreenY(PagedNotebookPolicy.lastPageBottomWorld(document))
                    pullAddPageProgress = 0f
                    pullHapticTriggered = false
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                when (gestureMode) {
                    GestureMode.IGNORED_PALM, GestureMode.IDLE -> Unit

                    GestureMode.RULER_DRAG -> {
                        val idx = event.findPointerIndex(activePointerId)
                        if (idx >= 0) {
                            val wx = viewport.screenToWorldX(event.getX(idx))
                            val wy = viewport.screenToWorldY(event.getY(idx))
                            rulerState = rulerState.copy(
                                centerX = rulerState.centerX + (wx - lastDragWorldX),
                                centerY = rulerState.centerY + (wy - lastDragWorldY)
                            )
                            callbacks.onRulerChanged(rulerState)
                            lastDragWorldX = wx
                            lastDragWorldY = wy
                            invalidate()
                        }
                    }

                    GestureMode.RULER_ROTATE -> {
                        if (pointerCount >= 2) {
                            val newAngleRad = atan2(
                                (event.getY(1) - event.getY(0)).toDouble(),
                                (event.getX(1) - event.getX(0)).toDouble()
                            )
                            val deltaDeg = Math.toDegrees(newAngleRad - rulerLastAngleRad).toFloat()
                            val snapped = RulerEngine.snapAngleDeg(rulerStartAngleDeg + deltaDeg)
                            if (snapped % 15f == 0f && snapped != lastSnappedRulerAngle) {
                                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                lastSnappedRulerAngle = snapped
                            }
                            val curMidWx = viewport.screenToWorldX(midX(event))
                            val curMidWy = viewport.screenToWorldY(midY(event))
                            rulerState = rulerState.copy(
                                centerX = rulerState.centerX + (curMidWx - rulerLastMidWx),
                                centerY = rulerState.centerY + (curMidWy - rulerLastMidWy),
                                angleDeg = snapped
                            )
                            rulerLastMidWx = curMidWx
                            rulerLastMidWy = curMidWy
                            callbacks.onRulerChanged(rulerState)
                            invalidate()
                        }
                    }

                    GestureMode.ZOOM_BOX_DRAG -> {
                        val idx = event.findPointerIndex(activePointerId)
                        if (idx >= 0) {
                            val wx = viewport.screenToWorldX(event.getX(idx))
                            val wy = viewport.screenToWorldY(event.getY(idx))
                            callbacks.onZoomBoxMoved(wx - zoomBoxDragOffsetX, wy - zoomBoxDragOffsetY)
                            invalidate()
                        }
                    }

                    GestureMode.PINCH_PAN -> {
                        if (pointerCount >= 2) {
                            val newMidX = midX(event)
                            val newMidY = midY(event)
                            val newDist = spacing(event)
                            val moveFromDown = hypot((newMidX - multiDownX).toDouble(), (newMidY - multiDownY).toDouble()).toFloat()
                            multiMaxMove = max(multiMaxMove, moveFromDown)
                            pinchMaxSpanDelta = max(pinchMaxSpanDelta, kotlin.math.abs(newDist - multiDownDist))

                            // When canvas viewport lock is enabled, block BOTH pinch-zoom AND pan!
                            if (!zoomLocked) {
                                val dx = newMidX - lastPinchMidX
                                val dy = newMidY - lastPinchMidY
                                viewport.panBy(dx, dy)
                                panCumulativeDx += dx
                                panCumulativeDy += dy

                                if (lastPinchDist > 12f && newDist > 12f) {
                                    val factor = (newDist / lastPinchDist).toDouble()
                                    if (factor in 0.5..2.0) {
                                        viewport.zoomAt(factor, newMidX, newMidY)
                                    }
                                }
                                updatePullAddPageProgress()
                                notifyViewportThrottled(nowMs)
                                invalidate()
                            }
                            lastPinchDist = newDist
                            lastPinchMidX = newMidX
                            lastPinchMidY = newMidY
                        }
                    }

                    GestureMode.PAN_SINGLE -> {
                        if (!zoomLocked) {
                            velocityTracker?.addMovement(event)
                        }
                        val idx = event.findPointerIndex(activePointerId)
                        if (idx >= 0) {
                            val sx = event.getX(idx)
                            val sy = event.getY(idx)
                            val distFromDown = hypot((sx - panDownScreenX).toDouble(), (sy - panDownScreenY).toDouble()).toFloat()
                            panMaxDistPx = max(panMaxDistPx, distFromDown)
                            if (!zoomLocked) {
                                val dx = sx - lastPanX
                                val dy = sy - lastPanY
                                viewport.panBy(dx, dy)
                                panCumulativeDx += dx
                                panCumulativeDy += dy
                                updatePullAddPageProgress()
                                notifyViewportThrottled(nowMs)
                                invalidate()
                            }
                            lastPanX = sx
                            lastPanY = sy
                        }
                    }

                    GestureMode.DRAWING -> {
                        val idx = event.findPointerIndex(activePointerId)
                        if (idx >= 0) {
                            appendDrawingSamples(event, idx)
                            invalidate()
                        }
                    }

                    GestureMode.TAPE_DRAW -> {
                        val idx = event.findPointerIndex(activePointerId)
                        if (idx >= 0) {
                            val wx = viewport.screenToWorldX(event.getX(idx))
                            val wy = viewport.screenToWorldY(event.getY(idx))
                            appendTapePoint(wx, wy)
                            invalidate()
                        }
                    }

                    GestureMode.ERASING -> {
                        val idx = event.findPointerIndex(activePointerId)
                        if (idx >= 0) {
                            val wx = viewport.screenToWorldX(event.getX(idx))
                            val wy = viewport.screenToWorldY(event.getY(idx))
                            activeEraseWorldPos = Vec2(wx, wy)
                            performEraseStep(wx, wy)
                            invalidate()
                        }
                    }

                    GestureMode.LASSO_DRAW -> {
                        val idx = event.findPointerIndex(activePointerId)
                        if (idx >= 0) {
                            val wx = viewport.screenToWorldX(event.getX(idx))
                            val wy = viewport.screenToWorldY(event.getY(idx))
                            val rectOrigin = lassoRectStart
                            if (rectOrigin != null) {
                                lassoPreviewRect = WorldRect(
                                    minX = min(rectOrigin.x, wx),
                                    minY = min(rectOrigin.y, wy),
                                    maxX = max(rectOrigin.x, wx),
                                    maxY = max(rectOrigin.y, wy)
                                )
                                invalidate()
                            } else {
                                val last = lassoPolygon.lastOrNull()
                                if (last == null || hypot((wx - last.x).toDouble(), (wy - last.y).toDouble()) > 6.0 / viewport.scale) {
                                    lassoPolygon.add(Vec2(wx, wy))
                                    invalidate()
                                }
                            }
                        }
                    }

                    GestureMode.LASSO_DRAG -> {
                        val idx = event.findPointerIndex(activePointerId)
                        if (idx >= 0) {
                            val wx = viewport.screenToWorldX(event.getX(idx))
                            val wy = viewport.screenToWorldY(event.getY(idx))
                            lassoDragOffsetX = wx - lassoDragOriginWorldX
                            lassoDragOffsetY = wy - lassoDragOriginWorldY
                            invalidate()
                        }
                    }

                    GestureMode.LASSO_SCALE -> {
                        val idx = event.findPointerIndex(activePointerId)
                        if (idx >= 0) {
                            val wx = viewport.screenToWorldX(event.getX(idx))
                            val wy = viewport.screenToWorldY(event.getY(idx))
                            val curDist = hypot((wx - lassoScalePivotX).toDouble(), (wy - lassoScalePivotY).toDouble()).toFloat()
                            lassoScaleFactor = (curDist / max(12f, lassoScaleStartDist)).coerceIn(0.25f, 4.0f)
                            invalidate()
                        }
                    }

                    GestureMode.NODE_DRAG -> {
                        val idx = event.findPointerIndex(activePointerId)
                        val nodeId = dragNodeId
                        if (idx >= 0 && nodeId != null && !isNodeLocked(nodeId)) {
                            val wx = viewport.screenToWorldX(event.getX(idx))
                            val wy = viewport.screenToWorldY(event.getY(idx))
                            val dx = wx - lastDragWorldX
                            val dy = wy - lastDragWorldY
                            if (hypot(dx.toDouble(), dy.toDouble()) > 1.5) {
                                if (!dragUndoRecorded) {
                                    callbacks.onRecordUndoCheckpoint()
                                    dragUndoRecorded = true
                                }
                                callbacks.onNodeMoveLive(nodeId, dx, dy)
                                lastDragWorldX = wx
                                lastDragWorldY = wy
                                invalidate()
                            }
                        }
                    }

                    GestureMode.NODE_RESIZE -> {
                        val idx = event.findPointerIndex(activePointerId)
                        val nodeId = dragNodeId
                        val handle = resizeHandle
                        val orig = resizeOrigRect
                        if (idx >= 0 && nodeId != null && handle != null && orig != null) {
                            val wx = viewport.screenToWorldX(event.getX(idx))
                            val wy = viewport.screenToWorldY(event.getY(idx))
                            val isImg = resizePreserveAspect
                            val resized = ImageTransformEngine.resizeRectByHandle8(
                                orig = orig,
                                handle = handle,
                                wx = wx,
                                wy = wy,
                                preserveAspectOnCorners = isImg,
                                minW = if (isImg) 56f else 100f,
                                minH = if (isImg) 44f else 56f
                            )
                            if (!dragUndoRecorded) {
                                callbacks.onRecordUndoCheckpoint()
                                dragUndoRecorded = true
                            }
                            callbacks.onNodeResizeLive(nodeId, resized.minX, resized.minY, resized.width, resized.height)
                            invalidate()
                        }
                    }

                    GestureMode.CROP_HANDLE_DRAG -> {
                        val idx = event.findPointerIndex(activePointerId)
                        val imgId = dragNodeId
                        val handle = resizeHandle
                        val origCrop = resizeOrigRect
                        val img = imgId?.let { id -> document.images.firstOrNull { it.id == id } }
                        if (idx >= 0 && img != null && handle != null && origCrop != null) {
                            val wx = viewport.screenToWorldX(event.getX(idx))
                            val wy = viewport.screenToWorldY(event.getY(idx))
                            val nextCrop = ImageTransformEngine.adjustCropRectByHandle8(
                                imageBounds = img.bounds,
                                origCrop = origCrop,
                                handle = handle,
                                wx = wx,
                                wy = wy,
                                minSize = 40f
                            )
                            cropWorldRect = nextCrop
                            callbacks.onCropRectChanged(nextCrop)
                            invalidate()
                        }
                    }

                    GestureMode.CROP_RECT_DRAG -> {
                        val idx = event.findPointerIndex(activePointerId)
                        val imgId = dragNodeId
                        val curCrop = cropWorldRect
                        val img = imgId?.let { id -> document.images.firstOrNull { it.id == id } }
                        if (idx >= 0 && img != null && curCrop != null) {
                            val wx = viewport.screenToWorldX(event.getX(idx))
                            val wy = viewport.screenToWorldY(event.getY(idx))
                            val nextCrop = ImageTransformEngine.translateCropRectWithinBounds(
                                imageBounds = img.bounds,
                                origCrop = curCrop,
                                dx = wx - lastDragWorldX,
                                dy = wy - lastDragWorldY
                            )
                            lastDragWorldX = wx
                            lastDragWorldY = wy
                            cropWorldRect = nextCrop
                            callbacks.onCropRectChanged(nextCrop)
                            invalidate()
                        }
                    }

                    GestureMode.FRAME_DRAW -> {
                        val idx = event.findPointerIndex(activePointerId)
                        if (idx >= 0) {
                            frameCurrentWorld = Vec2(
                                viewport.screenToWorldX(event.getX(idx)),
                                viewport.screenToWorldY(event.getY(idx))
                            )
                            invalidate()
                        }
                    }
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val liftedId = event.getPointerId(event.actionIndex)

                // CRITICAL for resting-palm writing on Huawei MatePad:
                // When the stylus lifts while the palm is still touching the screen, commit immediately!
                if (activePointerIsStylus) {
                    if (liftedId == activePointerId) {
                        uiHandler.removeCallbacks(holdShapeRunnable)
                        finishGesture(cancelled = false, event = event, pointerIndex = event.actionIndex)
                        lastStylusUpMs = nowMs
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                        activePointerIsStylus = false
                        activeRulerEdgeSide = null
                        // Keep ignoring any palm finger still sitting on screen until all fingers lift
                        gestureMode = GestureMode.IGNORED_PALM
                        invalidate()
                    }
                    return true
                }

                if (gestureMode == GestureMode.RULER_ROTATE && pointerCount - 1 == 1) {
                    val remainingIdx = if (event.actionIndex == 0) 1 else 0
                    activePointerId = event.getPointerId(remainingIdx)
                    lastDragWorldX = viewport.screenToWorldX(event.getX(remainingIdx))
                    lastDragWorldY = viewport.screenToWorldY(event.getY(remainingIdx))
                    gestureMode = GestureMode.RULER_DRAG
                } else if (gestureMode == GestureMode.PINCH_PAN && pointerCount - 1 == 1) {
                    val remainingIdx = if (event.actionIndex == 0) 1 else 0
                    activePointerId = event.getPointerId(remainingIdx)
                    lastPanX = event.getX(remainingIdx)
                    lastPanY = event.getY(remainingIdx)
                    // If user already moved/zoomed, seamlessly continue as 1-finger pan without freezing!
                    if (multiMaxMove >= 20f || pinchMaxSpanDelta >= 16f) {
                        gestureMode = GestureMode.PAN_SINGLE
                        panDownScreenX = lastPanX
                        panDownScreenY = lastPanY
                        panMaxDistPx = 100f
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                uiHandler.removeCallbacks(holdShapeRunnable)

                val idx = event.findPointerIndex(activePointerId).takeIf { it >= 0 } ?: 0
                finishGesture(cancelled = action == MotionEvent.ACTION_CANCEL, event = event, pointerIndex = idx)
                if (activePointerIsStylus) {
                    lastStylusUpMs = nowMs
                }

                gestureMode = GestureMode.IDLE
                activePointerId = MotionEvent.INVALID_POINTER_ID
                activePointerIsStylus = false
                activeRulerEdgeSide = null
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun dispatchPointerDownIntent(
        event: MotionEvent,
        pointerIndex: Int,
        device: InputDeviceKind,
        intent: TouchIntent,
        nowMs: Long
    ) {
        val sx = event.getX(pointerIndex)
        val sy = event.getY(pointerIndex)
        val wx = viewport.screenToWorldX(sx)
        val wy = viewport.screenToWorldY(sy)
        val isStylus = (device == InputDeviceKind.STYLUS || device == InputDeviceKind.STYLUS_ERASER)

        if (intent == TouchIntent.IGNORE_PALM) {
            gestureMode = GestureMode.IGNORED_PALM
            return
        }

        // Virtual Ruler interior drag (applies to finger and non-edge touches)
        if (rulerState.visible && RulerEngine.hitTestRulerBody(wx, wy, rulerState, halfThickness = RulerEngine.RULER_HALF_THICKNESS_WORLD * 0.82f)) {
            gestureMode = GestureMode.RULER_DRAG
            lastDragWorldX = wx
            lastDragWorldY = wy
            return
        }

        // Zoom Window box drag with finger
        val zb = zoomBoxWorld
        if (zb != null && !isStylus && intent == TouchIntent.FINGER_NAVIGATE_OR_INTERACT && zb.contains(wx, wy)) {
            gestureMode = GestureMode.ZOOM_BOX_DRAG
            zoomBoxDragOffsetX = wx - zb.minX
            zoomBoxDragOffsetY = wy - zb.minY
            return
        }

        val density = resources.displayMetrics.density
        val handleHitRadius = (22f * density / viewport.scale.toFloat()).coerceIn(18f, 68f)
        val lassoHitPad = (26f * density / viewport.scale.toFloat()).coerceIn(22f, 96f)

        // Priority 1: Active Interactive Rectangular Image Crop Mode (BOTH Stylus & Finger drag the 8 crop handles!)
        val activeCropId = croppingImageId
        val activeCropRect = cropWorldRect
        if (activeCropId != null && activeCropRect != null && !activeCropRect.isEmpty) {
            val cropImg = document.images.firstOrNull { it.id == activeCropId }
            if (cropImg != null) {
                val cropHandle = ImageTransformEngine.hitTestHandle8(wx, wy, activeCropRect, handleHitRadius)
                if (cropHandle != null) {
                    gestureMode = GestureMode.CROP_HANDLE_DRAG
                    dragNodeId = cropImg.id
                    resizeHandle = cropHandle
                    resizeOrigRect = activeCropRect
                    return
                }
                if (activeCropRect.contains(wx, wy)) {
                    gestureMode = GestureMode.CROP_RECT_DRAG
                    dragNodeId = cropImg.id
                    lastDragWorldX = wx
                    lastDragWorldY = wy
                    resizeOrigRect = activeCropRect
                    return
                }
                if (isStylus) {
                    // Don't accidentally scribble ink outside while in crop mode
                    gestureMode = GestureMode.IDLE
                    return
                }
            }
        }

        // Priority 1.5: Active Lasso Selection 4-Corner Proportional Scale & Interior Drag (BOTH Stylus & Finger!)
        if (!selection.isEmpty && intent != TouchIntent.EYEDROPPER) {
            val scalePivot = hitTestLassoCorner(wx, wy, selection.bounds, handleHitRadius)
            if (scalePivot != null) {
                val startDist = hypot((wx - scalePivot.first).toDouble(), (wy - scalePivot.second).toDouble()).toFloat()
                if (startDist >= 12f) {
                    gestureMode = GestureMode.LASSO_SCALE
                    lassoScalePivotX = scalePivot.first
                    lassoScalePivotY = scalePivot.second
                    lassoScaleStartDist = startDist
                    lassoScaleFactor = 1f
                    return
                }
            }
            if (selection.bounds.expanded(lassoHitPad).contains(wx, wy)) {
                gestureMode = GestureMode.LASSO_DRAG
                lassoDragOriginWorldX = wx
                lassoDragOriginWorldY = wy
                lassoDragOffsetX = 0f
                lassoDragOffsetY = 0f
                dragUndoRecorded = false
                return
            }
            if (activeTool != EditorTool.LASSO && isStylus) {
                // Stylus tapped outside selection while not on Lasso tool -> clear selection so pen writes seamlessly
                callbacks.onLassoSelected(LassoSelection())
                selection = LassoSelection()
            }
        }

        // Priority 2: Selected Node Direct Control for ALL 3 Types (Image, TextBox, StickyNote)
        // BOTH Stylus & Finger immediately control all 8 resize handles & drag to move, even while in TEXT/STICKY/PEN tool!
        val currentSelId = selectedNodeId
        if (currentSelId != null && intent != TouchIntent.EYEDROPPER) {
            val selBounds = document.findNodeBounds(currentSelId)
            if (selBounds != null) {
                val selIsImage = document.images.any { it.id == currentSelId }
                val nodeVisible = when {
                    selIsImage -> document.images.firstOrNull { it.id == currentSelId }?.let { document.isLayerVisible(it.layerId) } == true
                    else -> {
                        val tb = document.textBoxes.firstOrNull { it.id == currentSelId }
                        val sn = document.stickyNotes.firstOrNull { it.id == currentSelId }
                        when {
                            tb != null -> document.isLayerVisible(tb.layerId)
                            sn != null -> document.isLayerVisible(sn.layerId)
                            else -> false
                        }
                    }
                }
                if (nodeVisible) {
                    val editable = !isNodeLocked(currentSelId)
                    if (editable) {
                        val hitHandle = ImageTransformEngine.hitTestHandle8(wx, wy, selBounds, handleHitRadius)
                        if (hitHandle != null) {
                            gestureMode = GestureMode.NODE_RESIZE
                            dragNodeId = currentSelId
                            resizeHandle = hitHandle
                            resizePreserveAspect = selIsImage
                            resizeOrigRect = selBounds
                            dragUndoRecorded = false
                            return
                        }
                        if (selBounds.contains(wx, wy)) {
                            gestureMode = GestureMode.NODE_DRAG
                            dragNodeId = currentSelId
                            lastDragWorldX = wx
                            lastDragWorldY = wy
                            dragUndoRecorded = false
                            return
                        }
                    }
                    // Stylus tapped outside the selected node -> smoothly deselect so stylus can resume normal writing!
                    if (isStylus && activeTool != EditorTool.TEXT && activeTool != EditorTool.STICKY &&
                        !selBounds.expanded(handleHitRadius).contains(wx, wy)
                    ) {
                        callbacks.onNodeSelected(null)
                        selectedNodeId = null
                    }
                }
            }
        }

        when (intent) {
            TouchIntent.EYEDROPPER -> {
                sampleCanvasColorAt(wx, wy)
            }
            TouchIntent.DRAW_PEN -> {
                if (document.isLayerLocked(document.activeLayerId)) {
                    callbacks.onLayerLockedWarning()
                    return
                }
                beginDrawing(event, pointerIndex)
            }
            TouchIntent.ERASE -> {
                beginErasing(wx, wy)
            }
            TouchIntent.DRAW_TAPE -> {
                val hitTape = TapeEngine.hitTestTape(document.tapes.filter { document.isLayerVisible(it.layerId) }, wx, wy)
                if (hitTape != null && !isStylus) {
                    callbacks.onToggleTapeReveal(hitTape.id)
                    return
                }
                if (document.isLayerLocked(document.activeLayerId)) {
                    callbacks.onLayerLockedWarning()
                    return
                }
                beginTapeDrawing(wx, wy)
            }
            TouchIntent.LASSO -> {
                if (!selection.isEmpty && selection.bounds.expanded(lassoHitPad).contains(wx, wy)) {
                    gestureMode = GestureMode.LASSO_DRAG
                    lassoDragOriginWorldX = wx
                    lassoDragOriginWorldY = wy
                    lassoDragOffsetX = 0f
                    lassoDragOffsetY = 0f
                    dragUndoRecorded = false
                } else {
                    gestureMode = GestureMode.LASSO_DRAW
                    lassoPolygon.clear()
                    if (lassoMode == LassoMode.RECTANGLE) {
                        lassoRectStart = Vec2(wx, wy)
                        lassoPreviewRect = WorldRect(wx, wy, wx, wy)
                    } else {
                        lassoRectStart = null
                        lassoPreviewRect = null
                        lassoPolygon.add(Vec2(wx, wy))
                    }
                    selection = LassoSelection()
                    callbacks.onLassoSelected(LassoSelection())
                }
            }
            TouchIntent.DRAW_FRAME -> {
                gestureMode = GestureMode.FRAME_DRAW
                frameStartWorld = Vec2(wx, wy)
                frameCurrentWorld = Vec2(wx, wy)
            }
            TouchIntent.CONNECTOR -> {
                val hitId = hitTestNodeId(wx, wy, includeLocked = true)
                if (hitId != null) {
                    callbacks.onConnectorNodeTap(hitId)
                } else {
                    beginSinglePan(event, pointerIndex, nowMs)
                }
            }
            TouchIntent.TEXT_TOOL -> {
                val hitId = hitTestNodeId(wx, wy, includeLocked = true)
                if (hitId != null) {
                    handleNodeTapOrDragStart(hitId, wx, wy)
                } else {
                    callbacks.onCreateTextBoxAt(wx, wy)
                }
            }
            TouchIntent.STICKY_TOOL -> {
                val hitId = hitTestNodeId(wx, wy, includeLocked = true)
                if (hitId != null) {
                    handleNodeTapOrDragStart(hitId, wx, wy)
                } else {
                    callbacks.onCreateStickyAt(wx, wy)
                }
            }
            TouchIntent.FINGER_NAVIGATE_OR_INTERACT -> {
                // 1. Selected card 8-handle resize (images already handled above; this covers TextBox & StickyNote)
                val selId = selectedNodeId
                if (selId != null && !isNodeLocked(selId)) {
                    val bounds = document.findNodeBounds(selId)
                    val handle = bounds?.let { ImageTransformEngine.hitTestHandle8(wx, wy, it, handleHitRadius) }
                    if (handle != null) {
                        gestureMode = GestureMode.NODE_RESIZE
                        dragNodeId = selId
                        resizeHandle = handle
                        resizePreserveAspect = document.images.any { it.id == selId }
                        resizeOrigRect = bounds
                        dragUndoRecorded = false
                        return
                    }
                }

                // 2. In HAND mode, dragging/double-tapping a card selects or moves it
                if (activeTool == EditorTool.HAND) {
                    val hitId = hitTestNodeId(wx, wy, includeLocked = true)
                    if (hitId != null) {
                        handleNodeTapOrDragStart(hitId, wx, wy)
                        return
                    }
                    callbacks.onNodeSelected(null)
                }

                // 3. ALWAYS allow smooth single-finger scroll/pan anywhere on canvas;
                // clean short taps (< 14px drag) on tapes / images / jump chips trigger on ACTION_UP!
                // Note: intentionally no blank-canvas long-press popup to avoid palm-rest false insert dialogs.
                beginSinglePan(event, pointerIndex, nowMs)
            }
            TouchIntent.IGNORE_PALM -> Unit
        }
    }

    private fun finishGesture(cancelled: Boolean, event: MotionEvent, pointerIndex: Int) {
        val elapsed = SystemClock.uptimeMillis() - gestureDownTime
        when (gestureMode) {
            GestureMode.PINCH_PAN -> {
                val triggeredAdd = !cancelled && document.mode == NoteMode.PAGED && pullAddPageProgress >= 1.0f
                pullAddPageProgress = 0f
                pullHapticTriggered = false
                callbacks.onViewportChanged(viewport.toState())
                updateVisiblePageIndex()
                if (triggeredAdd) {
                    callbacks.onPullToAddPage()
                } else if (!cancelled && elapsed < 280L && multiMaxMove < 24f && pinchMaxSpanDelta < 24f) {
                    when (maxPointersInGesture) {
                        2 -> callbacks.onTwoFingerUndo()
                        3 -> callbacks.onThreeFingerRedo()
                    }
                }
            }

            GestureMode.PAN_SINGLE -> {
                val triggeredAdd = !cancelled && document.mode == NoteMode.PAGED && pullAddPageProgress >= 1.0f
                pullAddPageProgress = 0f
                pullHapticTriggered = false
                callbacks.onViewportChanged(viewport.toState())
                updateVisiblePageIndex()
                if (triggeredAdd) {
                    velocityTracker?.recycle()
                    velocityTracker = null
                    stopFling()
                    callbacks.onPullToAddPage()
                    return
                }
                val isCleanTap = !cancelled && panMaxDistPx < 14f && elapsed < 320L
                if (isCleanTap) {
                    val sx = event.getX(pointerIndex)
                    val sy = event.getY(pointerIndex)
                    val wx = viewport.screenToWorldX(sx)
                    val wy = viewport.screenToWorldY(sy)
                    val hitAddPageFooter = document.mode == NoteMode.PAGED &&
                        PagedNotebookPolicy.pullFooterWorldRect(document, 0f).contains(wx, wy)
                    val hitTape = TapeEngine.hitTestTape(document.tapes.filter { document.isLayerVisible(it.layerId) }, wx, wy)
                    val hitNodeId = hitTestNodeId(wx, wy, includeLocked = true)
                    val lassoPad = (26f * resources.displayMetrics.density / viewport.scale.toFloat()).coerceIn(22f, 96f)
                    if (!selection.isEmpty && !selection.bounds.expanded(lassoPad).contains(wx, wy)) {
                        callbacks.onLassoSelected(LassoSelection())
                        selection = LassoSelection()
                    } else if (hitAddPageFooter) {
                        callbacks.onPullToAddPage()
                    } else if (hitTape != null) {
                        callbacks.onToggleTapeReveal(hitTape.id)
                    } else if (hitNodeId != null) {
                        // Directly select ANY tapped TextBox, StickyNote, or Image without needing to switch tools!
                        val linkedFrameId = hitTestCardJumpChip(wx, wy)
                        if (linkedFrameId != null) {
                            callbacks.onJumpToLinkedFrame(linkedFrameId)
                        } else {
                            selectedNodeId = hitNodeId
                            callbacks.onNodeSelected(hitNodeId)
                        }
                    } else if (selectedNodeId != null) {
                        // Cleanly deselect active image/card when tapping outside so stylus can immediately write
                        selectedNodeId = null
                        callbacks.onNodeSelected(null)
                    } else {
                        val linkedFrameId = hitTestCardJumpChip(wx, wy)
                        if (linkedFrameId != null) {
                            callbacks.onJumpToLinkedFrame(linkedFrameId)
                        } else if (activeTool == EditorTool.HAND && document.audioClips.isNotEmpty()) {
                            val audioStroke = hitTestAudioStroke(wx, wy)
                            if (audioStroke != null && audioStroke.audioClipId != null && audioStroke.audioOffsetMs != null) {
                                callbacks.onAudioStrokeSeek(audioStroke.audioClipId, audioStroke.audioOffsetMs)
                            }
                        } else if (!zoomLocked) {
                            // Double-tap blank canvas quick zoom (100% <-> 180% centered on tapped spot)
                            val now = SystemClock.uptimeMillis()
                            val isDoubleTap = (now - lastCanvasTapTime < 320L) &&
                                hypot((sx - lastCanvasTapScreenX).toDouble(), (sy - lastCanvasTapScreenY).toDouble()) < 64.0
                            if (isDoubleTap) {
                                val targetScale = if (viewport.scale < 1.35) 1.85 else 1.0
                                val target = ViewportTransform(viewport.tx, viewport.ty, viewport.scale)
                                target.zoomAt(targetScale / viewport.scale, sx, sy)
                                animateViewportTo(target.tx, target.ty, target.scale)
                                lastCanvasTapTime = 0L
                            } else {
                                lastCanvasTapTime = now
                                lastCanvasTapScreenX = sx
                                lastCanvasTapScreenY = sy
                            }
                        }
                    }
                }
                velocityTracker?.let { vt ->
                    if (!zoomLocked) {
                        vt.computeCurrentVelocity(1000, 6000f)
                        val vx = vt.xVelocity
                        val vy = vt.yVelocity
                        if (!cancelled && !isCleanTap && hypot(vx.toDouble(), vy.toDouble()) > 260.0) {
                            startFling(vx, vy)
                        }
                    }
                    vt.recycle()
                }
                velocityTracker = null
            }

            GestureMode.DRAWING -> finishDrawing(cancelled)
            GestureMode.TAPE_DRAW -> finishTapeDrawing(cancelled)
            GestureMode.ERASING -> {
                activeEraseWorldPos = null
            }

            GestureMode.LASSO_DRAW -> {
                val previewRect = lassoPreviewRect
                if (!cancelled) {
                    val sel = when {
                        lassoRectStart != null && previewRect != null -> LassoEngine.selectByRect(document, previewRect)
                        lassoPolygon.size >= 3 -> LassoEngine.selectByPolygon(document, lassoPolygon)
                        else -> LassoSelection()
                    }
                    selection = sel
                    if (!sel.isEmpty) {
                        selectedNodeId = null
                    }
                    callbacks.onLassoSelected(sel)
                }
                lassoPolygon.clear()
                lassoRectStart = null
                lassoPreviewRect = null
            }

            GestureMode.LASSO_DRAG -> {
                val dx = lassoDragOffsetX
                val dy = lassoDragOffsetY
                lassoDragOffsetX = 0f
                lassoDragOffsetY = 0f
                if (!cancelled && !selection.isEmpty && hypot(dx.toDouble(), dy.toDouble()) > 0.5) {
                    val oldBounds = selection.bounds
                    callbacks.onRecordUndoCheckpoint()
                    callbacks.onLassoTranslateLive(dx, dy)
                    // Synchronously update local snapshot & spatial/tile cache for 0-flicker landing
                    val movedDoc = LassoEngine.translateSelection(document, selection, dx, dy)
                    val movedSel = LassoEngine.recomputeBounds(movedDoc, selection)
                    document = movedDoc
                    selection = movedSel
                    val dirty = strokeIndex.syncIncremental(movedDoc.strokes)
                    renderer.invalidateWorldRect(oldBounds.union(movedSel.bounds).union(dirty).expanded(32f))
                }
            }

            GestureMode.LASSO_SCALE -> {
                val sf = lassoScaleFactor
                val px = lassoScalePivotX
                val py = lassoScalePivotY
                lassoScaleFactor = 1f
                if (!cancelled && !selection.isEmpty && kotlin.math.abs(sf - 1f) > 0.01f) {
                    val oldBounds = selection.bounds
                    callbacks.onLassoScaleAtPivot(sf, px, py)
                    // Synchronously update local snapshot & spatial/tile cache for 0-flicker landing
                    val scaledDoc = LassoEngine.transformSelection(document, selection, sf, 0f, px, py)
                    val scaledSel = LassoEngine.recomputeBounds(scaledDoc, selection)
                    document = scaledDoc
                    selection = scaledSel
                    val dirty = strokeIndex.syncIncremental(scaledDoc.strokes)
                    renderer.invalidateWorldRect(oldBounds.union(scaledSel.bounds).union(dirty).expanded(40f))
                }
            }

            GestureMode.FRAME_DRAW -> {
                val s = frameStartWorld
                val e = frameCurrentWorld
                if (!cancelled && s != null && e != null) {
                    val minX = min(s.x, e.x)
                    val minY = min(s.y, e.y)
                    val w = max(s.x, e.x) - minX
                    val h = max(s.y, e.y) - minY
                    if (w > 80f && h > 60f) {
                        callbacks.onCreateFrameRect(minX, minY, w, h)
                    }
                }
                frameStartWorld = null
                frameCurrentWorld = null
            }

            GestureMode.NODE_DRAG -> {
                val nodeId = dragNodeId
                if (!cancelled && !dragUndoRecorded && nodeId != null) {
                    val now = SystemClock.uptimeMillis()
                    val wx = viewport.screenToWorldX(event.getX(pointerIndex))
                    val wy = viewport.screenToWorldY(event.getY(pointerIndex))
                    val isDoubleTap = (now - lastTapTime < 340L) &&
                        hypot((wx - lastTapWorldX).toDouble(), (wy - lastTapWorldY).toDouble()) < 48.0 / viewport.scale
                    if (isDoubleTap) {
                        triggerNodeEdit(nodeId)
                        lastTapTime = 0L
                    } else {
                        lastTapTime = now
                        lastTapWorldX = wx
                        lastTapWorldY = wy
                    }
                }
                dragNodeId = null
            }

            GestureMode.NODE_RESIZE,
            GestureMode.CROP_HANDLE_DRAG,
            GestureMode.CROP_RECT_DRAG -> {
                dragNodeId = null
                resizeHandle = null
                resizeOrigRect = null
            }

            else -> Unit
        }
    }

    private fun sampleCanvasColorAt(wx: Float, wy: Float) {
        val sampleBmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val c = Canvas(sampleBmp)
        val patch = WorldRect(wx - 8f, wy - 8f, wx + 8f, wy + 8f)
        renderer.renderDirectRegion(c, document, patch, 16, 16, forceLightExport = false)
        val picked = sampleBmp.getPixel(8, 8)
        sampleBmp.recycle()
        callbacks.onColorPicked(picked)
    }

    private fun updatePullAddPageProgress() {
        if (document.mode != NoteMode.PAGED) {
            pullAddPageProgress = 0f
            return
        }
        val currentLastBottom = viewport.worldToScreenY(PagedNotebookPolicy.lastPageBottomWorld(document))
        val progress = PagedNotebookPolicy.computePullAddPageProgress(
            viewHeight = height,
            gestureStartLastBottomScreenY = pullStartLastBottomY,
            currentLastBottomScreenY = currentLastBottom,
            cumulativeDx = panCumulativeDx,
            cumulativeDy = panCumulativeDy
        )
        if (progress >= 1.0f && !pullHapticTriggered) {
            pullHapticTriggered = true
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        } else if (progress < 0.85f) {
            pullHapticTriggered = false
        }
        pullAddPageProgress = progress
    }

    private fun notifyViewportThrottled(nowMs: Long) {
        if (nowMs - lastViewportNotifyMs >= 80L) {
            lastViewportNotifyMs = nowMs
            callbacks.onViewportChanged(viewport.toState())
            updateVisiblePageIndex()
        }
    }

    private fun beginSinglePan(event: MotionEvent, pointerIndex: Int, nowMs: Long) {
        gestureMode = GestureMode.PAN_SINGLE
        fingerPanDownMs = nowMs
        panCumulativeDx = 0f
        panCumulativeDy = 0f
        panMaxDistPx = 0f
        pullStartLastBottomY = viewport.worldToScreenY(PagedNotebookPolicy.lastPageBottomWorld(document))
        pullAddPageProgress = 0f
        pullHapticTriggered = false
        lastPanX = event.getX(pointerIndex)
        lastPanY = event.getY(pointerIndex)
        panDownScreenX = lastPanX
        panDownScreenY = lastPanY
        velocityTracker?.recycle()
        velocityTracker = VelocityTracker.obtain().also { it.addMovement(event) }
    }

    private fun beginDrawing(event: MotionEvent, pointerIndex: Int) {
        gestureMode = GestureMode.DRAWING
        activePoints.clear()
        shapeSnapped = false
        val sx = event.getX(pointerIndex)
        val sy = event.getY(pointerIndex)
        holdAnchorX = sx
        holdAnchorY = sy

        val rawWx = viewport.screenToWorldX(sx)
        val rawWy = viewport.screenToWorldY(sy)
        activeRulerEdgeSide = if (rulerState.visible) {
            RulerEngine.detectRulerEdgeSide(rawWx, rawWy, rulerState, snapMargin = (28f / viewport.scale.toFloat()).coerceIn(18f, 48f))
        } else null

        val pt = makeStrokePoint(
            sx = sx,
            sy = sy,
            pressure = event.getPressure(pointerIndex),
            tilt = event.getAxisValue(MotionEvent.AXIS_TILT, pointerIndex),
            time = event.eventTime
        )
        activePoints.add(pt)
        rebuildActiveStrokePreview(RecognizedShapeType.NONE)
    }

    private fun beginTapeDrawing(wx: Float, wy: Float) {
        gestureMode = GestureMode.TAPE_DRAW
        activePoints.clear()
        activePoints.add(StrokePoint(wx, wy, 0.5f, 0f, SystemClock.uptimeMillis()))
        rebuildActiveTapePreview()
    }

    private fun appendTapePoint(wx: Float, wy: Float) {
        val last = activePoints.lastOrNull()
        if (last == null || hypot((wx - last.x).toDouble(), (wy - last.y).toDouble()) >= 4.0) {
            activePoints.add(StrokePoint(wx, wy, 0.5f, 0f, SystemClock.uptimeMillis()))
            rebuildActiveTapePreview()
        }
    }

    private fun rebuildActiveTapePreview() {
        val pts = activePoints.toList()
        activeTapePreview = TapeStroke(
            id = newId(),
            points = pts,
            width = tapeWidth,
            colorArgb = tapeColorArgb,
            pattern = tapePattern,
            revealed = false,
            layerId = document.activeLayerId,
            bounds = Stroke.computeBounds(pts, tapeWidth * 0.85f)
        )
    }

    private fun finishTapeDrawing(cancelled: Boolean) {
        if (!cancelled) {
            val preview = activeTapePreview
            if (preview != null && preview.points.size >= 2) {
                val first = preview.points.first()
                val last = preview.points.last()
                val chord = hypot((last.x - first.x).toDouble(), (last.y - first.y).toDouble()).toFloat()
                val finalPts = if (chord > 24f && ShapeRecognizer.recognize(preview.points)?.shapeType == RecognizedShapeType.LINE) {
                    listOf(first, last)
                } else {
                    StrokeDecimator.decimate(preview.points, 1.5f)
                }
                callbacks.onCommitTape(
                    preview.copy(
                        points = finalPts,
                        bounds = Stroke.computeBounds(finalPts, preview.width * 0.85f)
                    )
                )
            }
        }
        activePoints.clear()
        activeTapePreview = null
    }

    private fun appendDrawingSamples(event: MotionEvent, pointerIndex: Int) {
        val histCount = event.historySize
        for (h in 0 until histCount) {
            val pt = makeStrokePoint(
                sx = event.getHistoricalX(pointerIndex, h),
                sy = event.getHistoricalY(pointerIndex, h),
                pressure = event.getHistoricalPressure(pointerIndex, h),
                tilt = event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, pointerIndex, h),
                time = event.getHistoricalEventTime(h)
            )
            addPointIfMoved(pt)
        }

        val sx = event.getX(pointerIndex)
        val sy = event.getY(pointerIndex)
        val cur = makeStrokePoint(
            sx = sx,
            sy = sy,
            pressure = event.getPressure(pointerIndex),
            tilt = event.getAxisValue(MotionEvent.AXIS_TILT, pointerIndex),
            time = event.eventTime
        )
        addPointIfMoved(cur)

        if (activeRulerEdgeSide == null) {
            val movedFromAnchor = hypot((sx - holdAnchorX).toDouble(), (sy - holdAnchorY).toDouble()).toFloat()
            if (movedFromAnchor > 14f) {
                holdAnchorX = sx
                holdAnchorY = sy
                shapeSnapped = false
                uiHandler.removeCallbacks(holdShapeRunnable)
                if ((activePenSlot.holdToShape || activeTool == EditorTool.SHAPE) &&
                    activePenSlot.brushType != BrushType.LASER
                ) {
                    uiHandler.postDelayed(holdShapeRunnable, 300L)
                }
            }
        }

        if (!shapeSnapped) {
            rebuildActiveStrokePreview(RecognizedShapeType.NONE)
        }
    }

    private fun addPointIfMoved(pt: StrokePoint) {
        val last = activePoints.lastOrNull()
        val minStep = (1.2f / viewport.scale.toFloat()).coerceIn(0.35f, 4f)
        if (last == null || hypot((pt.x - last.x).toDouble(), (pt.y - last.y).toDouble()) >= minStep) {
            activePoints.add(pt)
        }
    }

    private fun trySnapHoldShape() {
        if (gestureMode != GestureMode.DRAWING || activePoints.size < 6) return
        val recognized = ShapeRecognizer.recognize(activePoints) ?: return
        shapeSnapped = true
        activePoints.clear()
        activePoints.addAll(recognized.points)
        rebuildActiveStrokePreview(recognized.shapeType)
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        invalidate()
    }

    private fun rebuildActiveStrokePreview(shapeType: RecognizedShapeType) {
        val pts = activePoints.toList()
        val recAudioId = recordingAudioClipId
        val recOffset = if (recAudioId != null) recordingOffsetProvider?.invoke() else null
        activeStrokePreview = Stroke(
            id = newId(),
            brushType = activePenSlot.brushType,
            colorArgb = activePenSlot.colorArgb,
            baseWidth = activePenSlot.baseWidth,
            points = pts,
            bounds = Stroke.computeBounds(pts, activePenSlot.baseWidth * 1.6f),
            shapeType = shapeType,
            lineStyle = activePenSlot.lineStyle,
            layerId = document.activeLayerId,
            audioClipId = recAudioId,
            audioOffsetMs = recOffset
        )
    }

    private fun finishDrawing(cancelled: Boolean) {
        if (!cancelled) {
            if (activeTool == EditorTool.SHAPE && !shapeSnapped && activeRulerEdgeSide == null && activePoints.size >= 6) {
                ShapeRecognizer.recognize(activePoints)?.let { rec ->
                    activePoints.clear()
                    activePoints.addAll(rec.points)
                    rebuildActiveStrokePreview(rec.shapeType)
                }
            }
            val finished = activeStrokePreview
            if (finished != null && finished.points.isNotEmpty()) {
                // Direct tap-to-select unlocked image even while on Pen tool (both M-Pencil & finger-writing mode):
                // a stationary quick tap (<= 8px screen travel, < 220ms) selects the image instead of leaving a stray dot.
                val tapElapsed = SystemClock.uptimeMillis() - gestureDownTime
                if (selectedNodeId == null && activeTool == EditorTool.PEN && tapElapsed < 220L && finished.points.size <= 6) {
                    val firstPt = finished.points.first()
                    var maxWorldDist = 0f
                    for (pt in finished.points) {
                        val d = hypot((pt.x - firstPt.x).toDouble(), (pt.y - firstPt.y).toDouble()).toFloat()
                        if (d > maxWorldDist) maxWorldDist = d
                    }
                    if (maxWorldDist * viewport.scale.toFloat() <= 8f) {
                        val hitUnlockedNodeId = hitTestNodeId(firstPt.x, firstPt.y, includeLocked = false)
                        if (hitUnlockedNodeId != null) {
                            selectedNodeId = hitUnlockedNodeId
                            callbacks.onNodeSelected(hitUnlockedNodeId)
                            activePoints.clear()
                            activeStrokePreview = null
                            shapeSnapped = false
                            invalidate()
                            return
                        }
                    }
                }
                if (finished.brushType == BrushType.LASER) {
                    laserTrails.add(LaserTrail(finished, SystemClock.uptimeMillis()))
                    postInvalidateOnAnimation()
                } else {
                    val processed = if (
                        finished.brushType == BrushType.HIGHLIGHTER &&
                        autoStraightenHighlighter &&
                        finished.shapeType == RecognizedShapeType.NONE &&
                        activeRulerEdgeSide == null
                    ) {
                        val straight = ShapeRecognizer.tryStraightenHighlighter(finished.points)
                        if (straight != null) {
                            finished.copy(
                                points = straight,
                                bounds = Stroke.computeBounds(straight, finished.baseWidth * 1.6f),
                                shapeType = RecognizedShapeType.LINE
                            )
                        } else {
                            finished
                        }
                    } else {
                        finished
                    }
                    val optimized = if (processed.shapeType == RecognizedShapeType.NONE) {
                        StrokeDecimator.simplifyStroke(processed, epsilonWorld = 0.65f)
                    } else {
                        processed
                    }
                    callbacks.onCommitStroke(optimized)
                }
            }
        }
        activePoints.clear()
        activeStrokePreview = null
        shapeSnapped = false
    }

    private fun beginErasing(wx: Float, wy: Float) {
        gestureMode = GestureMode.ERASING
        lastEraseWorldX = wx
        lastEraseWorldY = wy
        activeEraseWorldPos = Vec2(wx, wy)
        eraseUndoRecorded = false
        performEraseStep(wx, wy)
    }

    /**
     * Hit-tests the 4 corner scale dots of the drawn Lasso blue selection box.
     * Returns the opposite anchor corner (pivotX, pivotY) of [bounds] when hit.
     */
    private fun hitTestLassoCorner(wx: Float, wy: Float, bounds: WorldRect, hitRadius: Float): Pair<Float, Float>? {
        if (bounds.isEmpty) return null
        val inv = 1f / max(0.2f, viewport.scale.toFloat())
        val pad = 10f * inv
        val l = bounds.minX - pad
        val t = bounds.minY - pad
        val r = bounds.maxX + pad
        val b = bounds.maxY + pad
        val corners = listOf(
            Triple(l, t, bounds.maxX to bounds.maxY), // Top-Left -> anchor Bottom-Right
            Triple(r, t, bounds.minX to bounds.maxY), // Top-Right -> anchor Bottom-Left
            Triple(l, b, bounds.maxX to bounds.minY), // Bottom-Left -> anchor Top-Right
            Triple(r, b, bounds.minX to bounds.minY)  // Bottom-Right -> anchor Top-Left
        )
        var bestDist = hitRadius
        var bestPivot: Pair<Float, Float>? = null
        for ((cx, cy, pivot) in corners) {
            val d = hypot((wx - cx).toDouble(), (wy - cy).toDouble()).toFloat()
            if (d <= bestDist) {
                bestDist = d
                bestPivot = pivot
            }
        }
        return bestPivot
    }

    private fun performEraseStep(wx: Float, wy: Float) {
        val radiusWorld = (eraserRadiusScreen / viewport.scale.toFloat()).coerceIn(4f, 240f)
        val res = EraserEngine.eraseAt(
            strokes = document.strokes,
            x = wx,
            y = wy,
            prevX = lastEraseWorldX,
            prevY = lastEraseWorldY,
            eraserRadiusWorld = radiusWorld,
            mode = eraserMode,
            isLayerEditable = { layerId -> document.isLayerVisible(layerId) && !document.isLayerLocked(layerId) }
        )
        if (res.changed) {
            if (!eraseUndoRecorded) {
                callbacks.onRecordUndoCheckpoint()
                eraseUndoRecorded = true
            }
            document = document.copy(strokes = res.strokes)
            val dirty = strokeIndex.syncIncremental(res.strokes)
            renderer.invalidateWorldRect(dirty.union(res.dirtyBounds).expanded(16f))
            callbacks.onReplaceStrokes(res.strokes)
        }

        if (eraserMode != EraserMode.HIGHLIGHTER_ONLY && document.tapes.isNotEmpty()) {
            val (tapeChanged, remainingTapes, _) = TapeEngine.eraseTapesAt(
                tapes = document.tapes,
                x = wx,
                y = wy,
                prevX = lastEraseWorldX,
                prevY = lastEraseWorldY,
                eraserRadiusWorld = radiusWorld,
                isLayerLocked = { layerId -> !document.isLayerVisible(layerId) || document.isLayerLocked(layerId) }
            )
            if (tapeChanged) {
                if (!eraseUndoRecorded) {
                    callbacks.onRecordUndoCheckpoint()
                    eraseUndoRecorded = true
                }
                document = document.copy(tapes = remainingTapes)
                callbacks.onReplaceTapes(remainingTapes)
            }
        }

        lastEraseWorldX = wx
        lastEraseWorldY = wy
    }

    private fun handleNodeTapOrDragStart(nodeId: String, wx: Float, wy: Float) {
        callbacks.onNodeSelected(nodeId)
        gestureMode = GestureMode.NODE_DRAG
        dragNodeId = nodeId
        lastDragWorldX = wx
        lastDragWorldY = wy
        dragUndoRecorded = false
    }

    private fun triggerNodeEdit(nodeId: String) {
        when {
            document.textBoxes.any { it.id == nodeId } -> callbacks.onTextBoxDoubleTap(nodeId)
            document.stickyNotes.any { it.id == nodeId } -> callbacks.onStickyDoubleTap(nodeId)
            document.images.any { it.id == nodeId } -> callbacks.onImageDoubleTap(nodeId)
        }
    }

    private fun isNodeLocked(nodeId: String): Boolean {
        document.textBoxes.firstOrNull { it.id == nodeId }?.let { return it.locked || document.isLayerLocked(it.layerId) }
        document.stickyNotes.firstOrNull { it.id == nodeId }?.let { return it.locked || document.isLayerLocked(it.layerId) }
        document.images.firstOrNull { it.id == nodeId }?.let { return it.locked || document.isLayerLocked(it.layerId) }
        return false
    }

    private fun hitTestCardJumpChip(wx: Float, wy: Float): String? {
        for (sn in document.stickyNotes.asReversed()) {
            val fid = sn.linkedFrameId ?: continue
            if (!document.isLayerVisible(sn.layerId)) continue
            val chipRect = WorldRect(sn.x + 8f, sn.y + sn.height - 34f, sn.x + sn.width - 8f, sn.y + sn.height - 4f)
            if (chipRect.contains(wx, wy)) return fid
        }
        for (tb in document.textBoxes.asReversed()) {
            val fid = tb.linkedFrameId ?: continue
            if (!document.isLayerVisible(tb.layerId)) continue
            val chipRect = WorldRect(tb.x + 8f, tb.y + tb.height - 34f, tb.x + tb.width - 8f, tb.y + tb.height - 4f)
            if (chipRect.contains(wx, wy)) return fid
        }
        return null
    }

    private fun hitTestAudioStroke(wx: Float, wy: Float): Stroke? {
        val r = (16f / viewport.scale.toFloat()).coerceIn(8f, 36f)
        val candidates = strokeIndex.query(WorldRect(wx - r, wy - r, wx + r, wy + r))
        for (s in candidates.asReversed()) {
            if (s.audioClipId == null || s.audioOffsetMs == null) continue
            for (i in 1 until s.points.size) {
                if (ShapeRecognizer.pointToSegmentDist(wx, wy, s.points[i - 1].x, s.points[i - 1].y, s.points[i].x, s.points[i].y) <= r) {
                    return s
                }
            }
        }
        return null
    }

    private fun hitTestNodeId(wx: Float, wy: Float, includeLocked: Boolean): String? {
        document.textBoxes.asReversed().firstOrNull {
            document.isLayerVisible(it.layerId) && (includeLocked || !it.locked) && it.bounds.contains(wx, wy)
        }?.let { return it.id }
        document.stickyNotes.asReversed().firstOrNull {
            document.isLayerVisible(it.layerId) && (includeLocked || !it.locked) && it.bounds.contains(wx, wy)
        }?.let { return it.id }
        document.images.asReversed().firstOrNull {
            document.isLayerVisible(it.layerId) && (includeLocked || !it.locked) && it.bounds.contains(wx, wy)
        }?.let { return it.id }
        return null
    }

    private fun makeStrokePoint(sx: Float, sy: Float, pressure: Float, tilt: Float, time: Long): StrokePoint {
        var wx = viewport.screenToWorldX(sx)
        var wy = viewport.screenToWorldY(sy)

        val edgeSide = activeRulerEdgeSide
        if (edgeSide != null && rulerState.visible) {
            val snapped = RulerEngine.projectOntoRulerEdge(wx, wy, rulerState, edgeSide, penOffset = activePenSlot.baseWidth * 0.5f + 1.5f)
            wx = snapped.x
            wy = snapped.y
        }

        val effectivePressure = if (activePenSlot.pressureEnabled) {
            pressure.takeIf { it > 0f }?.coerceIn(0.05f, 1.0f) ?: 0.55f
        } else {
            0.55f
        }
        return StrokePoint(
            x = wx,
            y = wy,
            pressure = effectivePressure,
            tilt = tilt.coerceIn(0f, 1.4f),
            timestamp = time
        )
    }

    private fun startFling(vx: Float, vy: Float) {
        flingVx = vx
        flingVy = vy
        lastFlingFrameMs = SystemClock.uptimeMillis()
        isFlinging = true
        postInvalidateOnAnimation()
    }

    private fun stopFling() {
        isFlinging = false
        flingVx = 0f
        flingVy = 0f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        if (isFlinging) {
            val now = SystemClock.uptimeMillis()
            val dtSec = ((now - lastFlingFrameMs).coerceIn(1L, 32L)) / 1000f
            lastFlingFrameMs = now
            viewport.panBy(flingVx * dtSec, flingVy * dtSec)
            val decay = Math.pow(0.04, dtSec.toDouble()).toFloat()
            flingVx *= decay
            flingVy *= decay
            if (hypot(flingVx.toDouble(), flingVy.toDouble()) < 28.0) {
                stopFling()
                callbacks.onViewportChanged(viewport.toState())
                updateVisiblePageIndex()
            } else {
                updateVisiblePageIndex()
                postInvalidateOnAnimation()
            }
        }

        val nowMs = SystemClock.uptimeMillis()
        val liveLasers = ArrayList<Pair<Stroke, Float>>()
        if (laserTrails.isNotEmpty()) {
            val iter = laserTrails.iterator()
            while (iter.hasNext()) {
                val item = iter.next()
                val age = nowMs - item.createdAtMs
                if (age >= 1200L) iter.remove()
                else liveLasers.add(item.stroke to (1f - age / 1200f).coerceIn(0f, 1f))
            }
            if (laserTrails.isNotEmpty()) postInvalidateOnAnimation()
        }

        val hoverRadiusWorld = when (activeTool) {
            EditorTool.ERASER -> eraserRadiusScreen / viewport.scale.toFloat()
            EditorTool.TAPE -> tapeWidth * 0.5f
            else -> activePenSlot.baseWidth * 0.6f
        }

        val needsMoreTileFrames = renderer.renderViewport(
            canvas = canvas,
            viewWidth = width,
            viewHeight = height,
            doc = document,
            viewport = viewport,
            strokeIndex = strokeIndex,
            smartDarkInversion = smartDarkInversion,
            activeStroke = activeStrokePreview,
            activeTape = activeTapePreview,
            laserTrails = liveLasers,
            selection = selection,
            lassoPolygon = lassoPolygon,
            selectedNodeId = selectedNodeId,
            pendingConnectorFromId = pendingConnectorFromId,
            ruler = rulerState,
            zoomBoxWorld = zoomBoxWorld,
            playingAudioClipId = playingAudioClipId,
            playingAudioPosMs = playingAudioPosMs,
            hoverWorldPos = hoverWorldPos,
            hoverRadiusWorld = hoverRadiusWorld,
            showHoverCursor = isHovering,
            pullAddPageProgress = pullAddPageProgress,
            croppingImageId = croppingImageId,
            cropWorldRect = cropWorldRect,
            lassoPreviewRect = lassoPreviewRect,
            lassoDragDx = lassoDragOffsetX,
            lassoDragDy = lassoDragOffsetY,
            lassoScaleFactor = lassoScaleFactor,
            lassoScalePivotX = lassoScalePivotX,
            lassoScalePivotY = lassoScalePivotY,
            activeEraseWorldPos = activeEraseWorldPos,
            activeEraserRadiusWorld = (eraserRadiusScreen / viewport.scale.toFloat()).coerceIn(4f, 240f)
        )
        if (needsMoreTileFrames) {
            postInvalidateOnAnimation()
        }

        val fs = frameStartWorld
        val fe = frameCurrentWorld
        if (gestureMode == GestureMode.FRAME_DRAW && fs != null && fe != null) {
            val left = viewport.worldToScreenX(min(fs.x, fe.x))
            val top = viewport.worldToScreenY(min(fs.y, fe.y))
            val right = viewport.worldToScreenX(max(fs.x, fe.x))
            val bottom = viewport.worldToScreenY(max(fs.y, fe.y))
            canvas.drawRoundRect(left, top, right, bottom, 16f, 16f, framePreviewFillPaint)
            canvas.drawRoundRect(left, top, right, bottom, 16f, 16f, framePreviewStrokePaint)
        }
    }

    private fun spacing(event: MotionEvent): Float {
        if (event.pointerCount < 2) return 0f
        val dx = event.getX(0) - event.getX(1)
        val dy = event.getY(0) - event.getY(1)
        return hypot(dx.toDouble(), dy.toDouble()).toFloat()
    }

    private fun midX(event: MotionEvent): Float =
        if (event.pointerCount >= 2) (event.getX(0) + event.getX(1)) * 0.5f else event.x

    private fun midY(event: MotionEvent): Float =
        if (event.pointerCount >= 2) (event.getY(0) + event.getY(1)) * 0.5f else event.y
}
