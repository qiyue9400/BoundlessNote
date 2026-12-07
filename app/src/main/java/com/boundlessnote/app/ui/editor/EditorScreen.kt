package com.boundlessnote.app.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoNotTouch
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.boundlessnote.app.data.AudioPlaybackState
import com.boundlessnote.app.engine.LassoSelection
import com.boundlessnote.app.engine.Vec2
import com.boundlessnote.app.model.BrushType
import com.boundlessnote.app.model.ConnectorStyle
import com.boundlessnote.app.model.EditorTool
import com.boundlessnote.app.model.ImageItem
import com.boundlessnote.app.model.LassoMode
import com.boundlessnote.app.model.NoteMode
import com.boundlessnote.app.model.PresetPalette
import com.boundlessnote.app.model.RulerState
import com.boundlessnote.app.model.Stroke
import com.boundlessnote.app.model.TapeStroke
import com.boundlessnote.app.model.ViewportState
import com.boundlessnote.app.model.WorldRect
import com.boundlessnote.app.ui.canvas.CanvasCallbacks
import com.boundlessnote.app.ui.canvas.InfiniteCanvasView
import com.boundlessnote.app.ui.theme.BoundlessColors
import com.boundlessnote.app.ui.theme.GlassPillSurface
import com.boundlessnote.app.ui.theme.liquidBounceClickable
import com.boundlessnote.app.viewmodel.AppUiState
import com.boundlessnote.app.viewmodel.AppViewModel
import com.boundlessnote.app.viewmodel.ViewportCommand
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class EditorLayoutTier {
    PHONE,
    SPLIT_HALF,
    TABLET_WIDE
}

@Composable
fun EditorScreen(
    viewModel: AppViewModel,
    state: AppUiState,
    onPickImage: (Float, Float) -> Unit,
    onPickPdf: (Float, Float) -> Unit,
    onRequestAudioRecord: () -> Unit,
    onRequestPhotoPermission: () -> Unit = {},
    onShareExportedFile: (File, String) -> Unit
) {
    val activeTab = state.activeTab ?: return
    val doc = activeTab.document
    val isDark = doc.paperBackground.isDark

    var canvasViewRef by remember { mutableStateOf<InfiniteCanvasView?>(null) }
    var canvasWidthPx by remember { mutableIntStateOf(1280) }
    var canvasHeightPx by remember { mutableIntStateOf(800) }

    // Popovers & dialogs
    var showPenPopover by remember { mutableStateOf(false) }
    var showEraserPopover by remember { mutableStateOf(false) }
    var showTapePopover by remember { mutableStateOf(false) }
    var showToolbarScalePopover by remember { mutableStateOf(false) }
    var showRecentPhotosPopover by remember { mutableStateOf(false) }
    var showPaperDialog by remember { mutableStateOf(false) }
    var showPageNavDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showFramesDialog by remember { mutableStateOf(false) }
    var showLayersDialog by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showInDocSearchDialog by remember { mutableStateOf(false) }
    var showStickerDialog by remember { mutableStateOf(false) }
    var showInsertDialog by remember { mutableStateOf(false) }
    var showZoomMenu by remember { mutableStateOf(false) }
    var showLassoRecolorMenu by remember { mutableStateOf(false) }
    var showSaveStickerPrompt by remember { mutableStateOf(false) }
    var showPackFramePrompt by remember { mutableStateOf(false) }
    var showRenameNotePrompt by remember { mutableStateOf(false) }

    var editingTextBoxId by remember { mutableStateOf<String?>(null) }
    var newlyCreatedTextBoxId by remember { mutableStateOf<String?>(null) }
    var editingStickyId by remember { mutableStateOf<String?>(null) }
    var newlyCreatedStickyId by remember { mutableStateOf<String?>(null) }
    var editingImageId by remember { mutableStateOf<String?>(null) }
    var pendingInsertWorld by remember { mutableStateOf<Vec2?>(null) }

    LaunchedEffect(showRecentPhotosPopover, showInsertDialog) {
        if (showRecentPhotosPopover || showInsertDialog) {
            viewModel.refreshRecentPhotos(limit = 8)
        }
    }

    LaunchedEffect(state.viewportCommand) {
        val cmd = state.viewportCommand ?: return@LaunchedEffect
        val cv = canvasViewRef
        if (cv != null) {
            when (cmd) {
                is ViewportCommand.FitBounds -> cv.animateToBounds(cmd.bounds)
                is ViewportCommand.FitContent -> cv.animateFitAllContent()
                is ViewportCommand.ResetZoom100 -> cv.animateResetZoom100()
                is ViewportCommand.ResetToCenter100 -> cv.animateResetToCenter100(state.currentPagedPageIndex)
                is ViewportCommand.GoOrigin -> cv.animateGoOrigin()
                is ViewportCommand.CenterOnWorld -> cv.animateCenterOnWorld(cmd.wx, cmd.wy)
                is ViewportCommand.GoToPage -> cv.animateToPage(cmd.pageIndex)
                is ViewportCommand.FitPageWidth -> cv.animateFitPageWidth(cmd.pageIndex)
            }
        }
        viewModel.consumeViewportCommand()
    }

    val callbacks = remember(viewModel) {
        object : CanvasCallbacks {
            override fun onCommitStroke(stroke: Stroke) = viewModel.commitStroke(stroke)
            override fun onCommitTape(tape: TapeStroke) = viewModel.commitTape(tape)
            override fun onToggleTapeReveal(tapeId: String) = viewModel.toggleTapeReveal(tapeId)
            override fun onReplaceTapes(tapes: List<TapeStroke>) = viewModel.replaceTapesWithoutUndo(tapes)
            override fun onRecordUndoCheckpoint() = viewModel.recordUndoCheckpoint()
            override fun onReplaceStrokes(newStrokes: List<Stroke>) = viewModel.replaceStrokesWithoutUndo(newStrokes)
            override fun onViewportChanged(viewport: ViewportState) = viewModel.onViewportChanged(viewport)
            override fun onRulerChanged(ruler: RulerState) = viewModel.updateRulerState(ruler)
            override fun onZoomBoxMoved(newOriginX: Float, newOriginY: Float) = viewModel.moveZoomBoxTo(newOriginX, newOriginY)
            override fun onTwoFingerUndo() = viewModel.undo()
            override fun onThreeFingerRedo() = viewModel.redo()
            override fun onStylusBarrelToggle() = viewModel.toggleStylusBarrelPenEraser()
            override fun onLassoSelected(selection: LassoSelection) = viewModel.setLassoSelection(selection)
            override fun onLassoTranslateLive(dx: Float, dy: Float) = viewModel.translateLassoLive(dx, dy)
            override fun onLassoScaleAtPivot(scaleFactor: Float, pivotX: Float, pivotY: Float) =
                viewModel.transformLassoAtPivot(scaleFactor, 0f, pivotX, pivotY)
            override fun onNodeSelected(nodeId: String?) = viewModel.selectNode(nodeId)
            override fun onNodeMoveLive(nodeId: String, dx: Float, dy: Float) = viewModel.moveNodeLive(nodeId, dx, dy)
            override fun onNodeResizeLive(nodeId: String, x: Float, y: Float, width: Float, height: Float) =
                viewModel.resizeNodeLive(nodeId, x, y, width, height)
            override fun onCropRectChanged(rect: WorldRect) = viewModel.updateCropRectLive(rect)
            override fun onJumpToLinkedFrame(frameId: String) = viewModel.jumpToLinkedFrame(frameId)
            override fun onTextBoxDoubleTap(id: String) {
                newlyCreatedTextBoxId = null
                editingTextBoxId = id
            }
            override fun onStickyDoubleTap(id: String) {
                newlyCreatedStickyId = null
                editingStickyId = id
            }
            override fun onImageDoubleTap(id: String) { editingImageId = id }
            override fun onCreateTextBoxAt(wx: Float, wy: Float) {
                val id = viewModel.addTextBox(wx, wy)
                newlyCreatedTextBoxId = id
                editingTextBoxId = id
            }
            override fun onCreateStickyAt(wx: Float, wy: Float) {
                val id = viewModel.addStickyNote(wx, wy)
                newlyCreatedStickyId = id
                editingStickyId = id
            }
            override fun onCreateFrameRect(x: Float, y: Float, w: Float, h: Float) {
                viewModel.addFrameAnchor("", x, y, w, h)
            }
            override fun onConnectorNodeTap(nodeId: String) = viewModel.handleConnectorNodeTap(nodeId)
            override fun onLongPressBlank(wx: Float, wy: Float) {
                // Intentionally disabled to prevent accidental palm-rest insert popups; use toolbar Insert / Quick Photos instead.
            }
            override fun onColorPicked(argb: Int) = viewModel.onEyedropperColorPicked(argb)
            override fun onAudioStrokeSeek(audioClipId: String, offsetMs: Long) =
                viewModel.seekAudioFromStroke(audioClipId, offsetMs)
            override fun onLayerLockedWarning() = viewModel.postMessage("当前活动图层已锁定，请在图层管理中解锁或切换图层")
            override fun onKeyboardShortcut(keyCode: Int, isCtrl: Boolean, isShift: Boolean) =
                viewModel.handleKeyboardShortcut(keyCode, isCtrl, isShift)
            override fun onPullToAddPage() = viewModel.addPagedPage(jumpToNew = true)
            override fun onCurrentPageChanged(pageIndex: Int) = viewModel.onCurrentPageChanged(pageIndex)
            override fun onCalibrateFullScreenPageSize(widthWorld: Float, heightWorld: Float) =
                viewModel.calibrateFullScreenPageSize(widthWorld, heightWorld)
        }
    }

    val recordingAudioId = if (state.audioState.isRecording && state.audioState.recordingNoteId == doc.id) {
        state.audioState.recordingClipId
    } else null
    val playingAudioId = if (state.audioState.isPlaying) state.audioState.activeClipId else null

    var rootOriginX by remember { mutableFloatStateOf(0f) }
    var rootOriginY by remember { mutableFloatStateOf(0f) }
    val toolButtonBounds = remember { HashMap<String, Rect>() }
    val reportAnchorBounds: (String, Rect) -> Unit = { key, rect ->
        toolButtonBounds[key] = rect
    }
    var activePopoverAnchorKey by remember { mutableStateOf("") }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                rootOriginX = p.x
                rootOriginY = p.y
            }
    ) {
        val density = LocalDensity.current
        val layoutTier = when {
            maxWidth < 500.dp -> EditorLayoutTier.PHONE
            maxWidth < 840.dp -> EditorLayoutTier.SPLIT_HALF
            else -> EditorLayoutTier.TABLET_WIDE
        }
        val isPhoneLayout = layoutTier == EditorLayoutTier.PHONE
        val isCompactWidth = layoutTier != EditorLayoutTier.TABLET_WIDE
        val phoneBottomDockOffset = if (isPhoneLayout) {
            if (state.phoneToolbarCollapsed) 58.dp else 74.dp
        } else 0.dp
        val containerWPx = with(density) { maxWidth.toPx() }
        val containerHPx = with(density) { maxHeight.toPx() }
        val statusBarPx = WindowInsets.statusBars.getTop(density).toFloat()
        val marginPx = with(density) { 10.dp.toPx() }
        val defaultTopYPx = statusBarPx + with(density) { (if (state.isFocusMode) 14.dp else 68.dp).toPx() }

        var toolbarW by remember { mutableIntStateOf(0) }
        var toolbarH by remember { mutableIntStateOf(0) }
        var liveToolbarScale by remember { mutableFloatStateOf(state.preferences.toolbarScale.coerceIn(0.72f, 1.35f)) }
        var liveOffsetX by remember { mutableFloatStateOf(-1f) }
        var liveOffsetY by remember { mutableFloatStateOf(-1f) }
        var isResizingToolbar by remember { mutableStateOf(false) }
        var toolbarSnapSide by remember { mutableStateOf<String?>(null) }
        val isToolbarVertical = state.preferences.toolbarVertical
        val snapZoneBasePx = with(density) { 64.dp.toPx() }

        LaunchedEffect(
            state.preferences.toolbarScale,
            state.preferences.toolbarOffsetXRatio,
            state.preferences.toolbarOffsetYRatio,
            state.preferences.toolbarVertical,
            containerWPx,
            containerHPx,
            toolbarW,
            toolbarH
        ) {
            liveToolbarScale = state.preferences.toolbarScale.coerceIn(0.72f, 1.35f)
            if (toolbarW > 0 && toolbarH > 0) {
                val maxX = (containerWPx - toolbarW - marginPx).coerceAtLeast(marginPx)
                val maxY = (containerHPx - toolbarH - marginPx).coerceAtLeast(defaultTopYPx)
                if (state.preferences.toolbarOffsetXRatio < 0f || state.preferences.toolbarOffsetYRatio < 0f) {
                    liveOffsetX = ((containerWPx - toolbarW) * 0.5f).coerceIn(marginPx, maxX)
                    liveOffsetY = defaultTopYPx.coerceIn(statusBarPx + marginPx, maxY)
                } else {
                    liveOffsetX = (marginPx + state.preferences.toolbarOffsetXRatio * (maxX - marginPx)).coerceIn(marginPx, maxX)
                    liveOffsetY = (statusBarPx + marginPx + state.preferences.toolbarOffsetYRatio * (maxY - statusBarPx - marginPx))
                        .coerceIn(statusBarPx + marginPx, maxY)
                }
            }
        }

        // Full-bleed hardware-accelerated InfiniteCanvasView
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged {
                    canvasWidthPx = it.width
                    canvasHeightPx = it.height
                },
            factory = { ctx ->
                InfiniteCanvasView(ctx, viewModel.bitmapCache, callbacks).also {
                    canvasViewRef = it
                }
            },
            update = { view ->
                canvasViewRef = view
                view.syncState(
                    doc = doc,
                    revision = activeTab.revision,
                    tool = state.activeTool,
                    penSlot = state.activePenSlot,
                    eraserMode = state.preferences.eraserMode,
                    eraserRadius = state.preferences.eraserRadius,
                    lassoMode = state.preferences.lassoMode,
                    tapeColorArgb = state.preferences.tapeColorArgb,
                    tapePattern = state.preferences.tapePattern,
                    tapeWidth = state.preferences.tapeWidth,
                    fingerWriting = state.preferences.fingerWritingEnabled,
                    zoomLocked = state.preferences.zoomLocked,
                    autoStraightenHighlighter = state.preferences.autoStraightenHighlighter,
                    smartDarkInversion = state.preferences.smartDarkInversion,
                    selection = activeTab.selection,
                    selectedNodeId = state.selectedNodeId,
                    croppingImageId = state.croppingImageId,
                    cropWorldRect = state.cropWorldRect,
                    pendingConnectorFromId = state.pendingConnectorFromId,
                    rulerState = state.rulerState,
                    zoomBoxWorld = if (state.zoomWindowOpen) state.zoomBoxWorld else null,
                    recordingAudioClipId = recordingAudioId,
                    recordingOffsetProvider = { viewModel.audioSyncManager.currentRecordingOffsetMs() },
                    playingAudioClipId = playingAudioId,
                    playingAudioPosMs = state.audioState.playbackPosMs
                )
            }
        )

        // Top Compact Bar
        AnimatedVisibility(
            visible = !state.isFocusMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = if (isPhoneLayout) 8.dp else 12.dp, vertical = if (isPhoneLayout) 6.dp else 8.dp)
        ) {
            TopEditorBar(
                state = state,
                isDark = isDark,
                layoutTier = layoutTier,
                showZoomMenu = showZoomMenu,
                onToggleZoomMenu = { showZoomMenu = !showZoomMenu },
                onBack = { viewModel.returnToBookshelf() },
                onSwitchTab = { viewModel.switchTab(it) },
                onCloseTab = { viewModel.closeTab(it) },
                onRenameActiveNote = { showRenameNotePrompt = true },
                onNewInfiniteTab = { viewModel.createAndOpenNote(NoteMode.INFINITE) },
                onZoomReset100 = { viewModel.issueViewportCommand(ViewportCommand.ResetZoom100) },
                onResetCenter100 = { viewModel.issueViewportCommand(ViewportCommand.ResetToCenter100) },
                onZoomFitAll = { viewModel.issueViewportCommand(ViewportCommand.FitContent) },
                onFitPageWidth = { viewModel.issueViewportCommand(ViewportCommand.FitPageWidth(state.currentPagedPageIndex)) },
                onZoomOrigin = { viewModel.issueViewportCommand(ViewportCommand.GoOrigin) },
                onToggleZoomLock = { viewModel.toggleZoomLock() },
                onOpenSearch = { showInDocSearchDialog = true },
                onOpenFrames = { showFramesDialog = true },
                onOpenPageNav = { showPageNavDialog = true },
                onOpenLayers = { showLayersDialog = true },
                onToggleRuler = {
                    val c = canvasViewRef?.getCurrentCenterWorld()
                    viewModel.toggleRuler(c?.x, c?.y)
                },
                onToggleZoomWindow = {
                    val c = canvasViewRef?.getCurrentCenterWorld()
                    viewModel.toggleZoomWindow(c?.x, c?.y)
                },
                onOpenAudio = { showAudioDialog = true },
                onUndo = { viewModel.undo() },
                onRedo = { viewModel.redo() },
                onToggleFocus = { viewModel.toggleFocusMode() },
                onOpenPaper = { showPaperDialog = true },
                onOpenExport = { showExportDialog = true }
            )
        }

        if (state.isFocusMode) {
            GlassPillSurface(
                darkSurface = isDark,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(14.dp)
            ) {
                IconButton(onClick = { viewModel.toggleFocusMode() }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.FullscreenExit, contentDescription = "退出专注模式", tint = if (isDark) Color.White else BoundlessColors.InkPrimary)
                }
            }
        }

        // Free-Draggable & Scalable iOS Liquid Glass Floating Toolbar
        val maxXAllowed = (containerWPx - toolbarW - marginPx).coerceAtLeast(marginPx)
        val minYAllowed = statusBarPx + marginPx
        val maxYAllowed = (containerHPx - toolbarH - marginPx).coerceAtLeast(minYAllowed)
        val clampedToolbarX = if (liveOffsetX < 0f) {
            ((containerWPx - toolbarW) * 0.5f).coerceIn(marginPx, maxXAllowed)
        } else {
            liveOffsetX.coerceIn(marginPx, maxXAllowed)
        }
        val clampedToolbarY = if (liveOffsetY < 0f) {
            defaultTopYPx.coerceIn(minYAllowed, maxYAllowed)
        } else {
            liveOffsetY.coerceIn(minYAllowed, maxYAllowed)
        }

        val handleSelectPenSlot: (Int) -> Unit = { idx ->
            val alreadyActive = state.activeTool == EditorTool.PEN && state.preferences.activePenSlotIndex == idx
            if (alreadyActive) {
                activePopoverAnchorKey = "pen_$idx"
                showPenPopover = !showPenPopover
                showEraserPopover = false
                showTapePopover = false
                showToolbarScalePopover = false
                showRecentPhotosPopover = false
            } else {
                viewModel.selectPenSlot(idx)
                showPenPopover = false
                showEraserPopover = false
                showTapePopover = false
                showRecentPhotosPopover = false
            }
        }
        val handleSelectTool: (EditorTool) -> Unit = { tool ->
            when {
                tool == EditorTool.ERASER && state.activeTool == EditorTool.ERASER -> {
                    activePopoverAnchorKey = "eraser"
                    showEraserPopover = !showEraserPopover
                    showPenPopover = false
                    showTapePopover = false
                    showToolbarScalePopover = false
                    showRecentPhotosPopover = false
                }
                tool == EditorTool.TAPE && state.activeTool == EditorTool.TAPE -> {
                    activePopoverAnchorKey = "tape"
                    showTapePopover = !showTapePopover
                    showPenPopover = false
                    showEraserPopover = false
                    showToolbarScalePopover = false
                    showRecentPhotosPopover = false
                }
                tool == EditorTool.CONNECTOR && state.activeTool == EditorTool.CONNECTOR -> {
                    val styles = ConnectorStyle.entries
                    val next = styles[(styles.indexOf(state.connectorStyle) + 1) % styles.size]
                    viewModel.setConnectorStyle(next)
                }
                else -> {
                    viewModel.selectTool(tool)
                    showPenPopover = false
                    showEraserPopover = false
                    showTapePopover = false
                    showRecentPhotosPopover = false
                }
            }
        }
        val handleOpenQuickPhotos: () -> Unit = {
            pendingInsertWorld = canvasViewRef?.getCurrentCenterWorld() ?: Vec2(320f, 240f)
            activePopoverAnchorKey = "photos"
            showRecentPhotosPopover = !showRecentPhotosPopover
            showPenPopover = false
            showEraserPopover = false
            showTapePopover = false
            showToolbarScalePopover = false
        }
        val handleOpenInsert: () -> Unit = {
            pendingInsertWorld = canvasViewRef?.getCurrentCenterWorld() ?: Vec2(320f, 240f)
            showRecentPhotosPopover = false
            showInsertDialog = true
        }

        if (isPhoneLayout) {
            PhoneBottomToolDock(
                state = state,
                isDark = isDark,
                collapsed = state.phoneToolbarCollapsed,
                quickPhotosActive = showRecentPhotosPopover,
                onSelectPenSlot = handleSelectPenSlot,
                onSelectTool = handleSelectTool,
                onOpenQuickPhotos = handleOpenQuickPhotos,
                onOpenInsert = handleOpenInsert,
                onToggleFingerWrite = { viewModel.toggleFingerWriting() },
                onToggleCollapsed = { viewModel.togglePhoneToolbarCollapsed() },
                onReportAnchorBounds = reportAnchorBounds,
                modifier = Modifier
                    .align(if (state.phoneToolbarCollapsed) Alignment.BottomStart else Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .widthIn(max = maxWidth - 20.dp)
            )
        } else {
            // Magnetic Left / Right Edge Dock Indicator while dragging toolbar near edge
            if (toolbarSnapSide == "LEFT" || toolbarSnapSide == "RIGHT") {
                val alignEnd = toolbarSnapSide == "RIGHT"
                Box(
                    modifier = Modifier
                        .align(if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (alignEnd) {
                            GlassPillSurface(darkSurface = isDark, shape = RoundedCornerShape(14.dp)) {
                                Text(
                                    text = "松手贴合右侧",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = BoundlessColors.StarSeaBlue,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .width(6.dp)
                                .height(148.dp)
                                .clip(CircleShape)
                                .background(BoundlessColors.StarSeaBlue.copy(alpha = 0.85f))
                                .border(1.dp, Color.White.copy(alpha = 0.75f), CircleShape)
                        )
                        if (!alignEnd) {
                            GlassPillSurface(darkSurface = isDark, shape = RoundedCornerShape(14.dp)) {
                                Text(
                                    text = "松手贴合左侧",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = BoundlessColors.StarSeaBlue,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            FloatingToolPill(
                state = state,
                isDark = isDark,
                vertical = isToolbarVertical,
                scaleFactor = liveToolbarScale,
                isResizing = isResizingToolbar,
                quickPhotosActive = showRecentPhotosPopover,
                isCompact = isCompactWidth,
                onSelectPenSlot = handleSelectPenSlot,
                onSelectTool = handleSelectTool,
                onOpenQuickPhotos = handleOpenQuickPhotos,
                onOpenInsert = handleOpenInsert,
                onToggleFingerWrite = { viewModel.toggleFingerWriting() },
                onDragBy = { dx, dy ->
                    val curX = if (liveOffsetX < 0f) clampedToolbarX else liveOffsetX
                    val curY = if (liveOffsetY < 0f) clampedToolbarY else liveOffsetY
                    val nextX = (curX + dx).coerceIn(marginPx, maxXAllowed)
                    val nextY = (curY + dy).coerceIn(minYAllowed, maxYAllowed)
                    liveOffsetX = nextX
                    liveOffsetY = nextY

                    val freeSpanX = (maxXAllowed - marginPx).coerceAtLeast(1f)
                    val effectiveSnapPx = min(snapZoneBasePx, max(20f, freeSpanX * 0.28f))
                    val distLeft = nextX - marginPx
                    val distRight = maxXAllowed - nextX
                    toolbarSnapSide = when {
                        distLeft <= effectiveSnapPx && distLeft <= distRight -> "LEFT"
                        distRight <= effectiveSnapPx && distRight < distLeft -> "RIGHT"
                        else -> null
                    }
                },
                onDragEnd = {
                    val spanX = (maxXAllowed - marginPx).coerceAtLeast(1f)
                    val spanY = (maxYAllowed - minYAllowed).coerceAtLeast(1f)
                    val rx = ((liveOffsetX - marginPx) / spanX).coerceIn(0f, 1f)
                    val ry = ((liveOffsetY - minYAllowed) / spanY).coerceIn(0f, 1f)
                    when (toolbarSnapSide) {
                        "LEFT" -> {
                            val targetRy = if (isToolbarVertical) ry else 0.5f
                            liveOffsetX = marginPx
                            viewModel.updateToolbarTransform(
                                offsetXRatio = 0f,
                                offsetYRatio = targetRy,
                                vertical = true
                            )
                        }
                        "RIGHT" -> {
                            val targetRy = if (isToolbarVertical) ry else 0.5f
                            liveOffsetX = maxXAllowed
                            viewModel.updateToolbarTransform(
                                offsetXRatio = 1f,
                                offsetYRatio = targetRy,
                                vertical = true
                            )
                        }
                        else -> {
                            val detachThreshold = snapZoneBasePx * 1.25f
                            val pulledAwayFromSides = isToolbarVertical &&
                                (liveOffsetX - marginPx) > detachThreshold &&
                                (maxXAllowed - liveOffsetX) > detachThreshold
                            if (pulledAwayFromSides) {
                                viewModel.updateToolbarTransform(
                                    offsetXRatio = rx,
                                    offsetYRatio = ry,
                                    vertical = false
                                )
                            } else {
                                viewModel.updateToolbarTransform(offsetXRatio = rx, offsetYRatio = ry)
                            }
                        }
                    }
                    toolbarSnapSide = null
                },
                onScaleLive = { newScale ->
                    isResizingToolbar = true
                    liveToolbarScale = newScale.coerceIn(0.72f, 1.35f)
                },
                onScaleEnd = {
                    isResizingToolbar = false
                    viewModel.updateToolbarTransform(scale = liveToolbarScale)
                },
                onToggleScalePopover = { anchorKey ->
                    val togglingSame = showToolbarScalePopover && activePopoverAnchorKey == anchorKey
                    activePopoverAnchorKey = anchorKey
                    showToolbarScalePopover = !togglingSame
                    showRecentPhotosPopover = false
                    showPenPopover = false
                    showEraserPopover = false
                    showTapePopover = false
                },
                onReportAnchorBounds = reportAnchorBounds,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(clampedToolbarX.roundToInt(), clampedToolbarY.roundToInt()) }
                    .onSizeChanged {
                        toolbarW = it.width
                        toolbarH = it.height
                    }
                    .widthIn(max = maxWidth - 16.dp)
                    .heightIn(max = (maxHeight - 84.dp).coerceAtLeast(240.dp))
            )
        }

        // Floating Action Pill above Currently Selected Image (Crop / Rotate / Lock / Props / Delete / Done)
        val selectedImg = doc.images.firstOrNull { it.id == state.selectedNodeId }
        if (selectedImg != null) {
            val isCroppingSelected = state.croppingImageId == selectedImg.id && state.cropWorldRect != null
            val activeImgRect = if (isCroppingSelected) state.cropWorldRect!! else selectedImg.bounds
            val vp = doc.viewport
            val screenCenterX = (activeImgRect.centerX * vp.scale + vp.tx).toFloat()
            val screenTopY = (activeImgRect.minY * vp.scale + vp.ty).toFloat()
            val screenBottomY = (activeImgRect.maxY * vp.scale + vp.ty).toFloat()

            var imgBarW by remember { mutableIntStateOf(0) }
            var imgBarH by remember { mutableIntStateOf(0) }
            val barGapPx = with(density) { 12.dp.toPx() }
            val safeTopPx = statusBarPx + with(density) { (if (state.isFocusMode) 12.dp else 64.dp).toPx() }
            val safeBottomPx = containerHPx - with(density) { 18.dp.toPx() }
            val maxBarX = (containerWPx - imgBarW - marginPx).coerceAtLeast(marginPx)
            val barX = (screenCenterX - imgBarW * 0.5f).coerceIn(marginPx, maxBarX)
            val preferredAboveY = screenTopY - imgBarH - barGapPx
            val preferredBelowY = screenBottomY + barGapPx
            val barY = when {
                preferredAboveY >= safeTopPx -> preferredAboveY.coerceAtMost((safeBottomPx - imgBarH).coerceAtLeast(safeTopPx))
                preferredBelowY + imgBarH <= safeBottomPx -> preferredBelowY
                else -> safeTopPx
            }

            SelectedImageActionPill(
                image = selectedImg,
                isCropping = isCroppingSelected,
                isCompact = isCompactWidth,
                darkSurface = isDark,
                onStartCrop = { viewModel.startImageCrop(selectedImg.id) },
                onConfirmCrop = { viewModel.confirmImageCrop() },
                onCancelCrop = { viewModel.cancelImageCrop() },
                onResetCrop = { viewModel.resetImageCropToFull(selectedImg.id) },
                onRotate90 = { viewModel.rotateImage90(selectedImg.id) },
                onToggleLock = { viewModel.toggleImageLock(selectedImg.id) },
                onOpenProps = { editingImageId = selectedImg.id },
                onDelete = { viewModel.deleteImage(selectedImg.id) },
                onDone = { viewModel.selectNode(null) },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(barX.roundToInt(), barY.roundToInt()) }
                    .onSizeChanged {
                        imgBarW = it.width
                        imgBarH = it.height
                    }
                    .widthIn(max = maxWidth - 20.dp)
            )
        }

        // Floating Action Pill above Currently Selected TextBox or StickyNote (Edit / Font Size / Lock / Delete / Done)
        val selectedTb = if (selectedImg == null) doc.textBoxes.firstOrNull { it.id == state.selectedNodeId } else null
        val selectedSn = if (selectedImg == null && selectedTb == null) doc.stickyNotes.firstOrNull { it.id == state.selectedNodeId } else null
        val cardBounds = selectedTb?.bounds ?: selectedSn?.bounds
        if (cardBounds != null) {
            val vp = doc.viewport
            val screenCenterX = (cardBounds.centerX * vp.scale + vp.tx).toFloat()
            val screenTopY = (cardBounds.minY * vp.scale + vp.ty).toFloat()
            val screenBottomY = (cardBounds.maxY * vp.scale + vp.ty).toFloat()

            var cardBarW by remember { mutableIntStateOf(0) }
            var cardBarH by remember { mutableIntStateOf(0) }
            val barGapPx = with(density) { 12.dp.toPx() }
            val safeTopPx = statusBarPx + with(density) { (if (state.isFocusMode) 12.dp else 64.dp).toPx() }
            val safeBottomPx = containerHPx - with(density) { (18.dp + phoneBottomDockOffset).toPx() }
            val maxBarX = (containerWPx - cardBarW - marginPx).coerceAtLeast(marginPx)
            val barX = (screenCenterX - cardBarW * 0.5f).coerceIn(marginPx, maxBarX)
            val preferredAboveY = screenTopY - cardBarH - barGapPx
            val preferredBelowY = screenBottomY + barGapPx
            val barY = when {
                preferredAboveY >= safeTopPx -> preferredAboveY.coerceAtMost((safeBottomPx - cardBarH).coerceAtLeast(safeTopPx))
                preferredBelowY + cardBarH <= safeBottomPx -> preferredBelowY
                else -> safeTopPx
            }

            SelectedCardActionPill(
                isTextBox = selectedTb != null,
                fontSizeSp = selectedTb?.fontSize?.roundToInt(),
                locked = selectedTb?.locked ?: selectedSn?.locked ?: false,
                darkSurface = isDark,
                onEdit = {
                    if (selectedTb != null) editingTextBoxId = selectedTb.id
                    else if (selectedSn != null) editingStickyId = selectedSn.id
                },
                onDecreaseFont = { selectedTb?.let { viewModel.adjustTextBoxFontSize(it.id, -3f) } },
                onIncreaseFont = { selectedTb?.let { viewModel.adjustTextBoxFontSize(it.id, +3f) } },
                onToggleLock = {
                    val id = selectedTb?.id ?: selectedSn?.id ?: return@SelectedCardActionPill
                    viewModel.toggleCardLock(id)
                },
                onDelete = {
                    if (selectedTb != null) viewModel.deleteTextBox(selectedTb.id)
                    else if (selectedSn != null) viewModel.deleteStickyNote(selectedSn.id)
                },
                onDone = { viewModel.selectNode(null) },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(barX.roundToInt(), barY.roundToInt()) }
                    .onSizeChanged {
                        cardBarW = it.width
                        cardBarH = it.height
                    }
                    .widthIn(max = maxWidth - 20.dp)
            )
        }

        // Lasso Mode Quick Switch & One-Tap Select-All-To-Move Bar (anchored directly near Lasso button / toolbar)
        val topBannerOffset = when {
            state.isFocusMode -> if (isPhoneLayout || isToolbarVertical) 14.dp else 72.dp
            isPhoneLayout || isToolbarVertical -> 64.dp
            else -> 128.dp
        }
        if (state.activeTool == EditorTool.LASSO) {
            var lassoBarW by remember { mutableIntStateOf(0) }
            var lassoBarH by remember { mutableIntStateOf(0) }
            val lassoAnchorModifier = if (isPhoneLayout || isToolbarVertical) {
                val align = when {
                    isPhoneLayout -> Alignment.TopCenter
                    clampedToolbarX + toolbarW * 0.5f < containerWPx * 0.5f -> Alignment.TopStart
                    else -> Alignment.TopEnd
                }
                Modifier
                    .align(align)
                    .statusBarsPadding()
                    .padding(top = topBannerOffset, start = 12.dp, end = 12.dp)
                    .widthIn(max = maxWidth - 24.dp)
            } else {
                val gapPx = with(density) { 8.dp.toPx() }
                val lassoRaw = toolButtonBounds["lasso"]
                val anchorCx = lassoRaw?.let { (it.left + it.right) * 0.5f - rootOriginX }
                    ?: (clampedToolbarX + toolbarW * 0.5f)
                val estW = if (lassoBarW > 0) lassoBarW.toFloat() else with(density) { 360.dp.toPx() }.coerceAtMost(containerWPx - marginPx * 2f)
                val estH = if (lassoBarH > 0) lassoBarH.toFloat() else with(density) { 44.dp.toPx() }
                val safeMaxX = (containerWPx - estW - marginPx).coerceAtLeast(marginPx)
                val safeMinY = statusBarPx + marginPx
                val safeMaxY = (containerHPx - estH - marginPx).coerceAtLeast(safeMinY)
                val px = (anchorCx - estW * 0.5f).coerceIn(marginPx, safeMaxX)
                val barBottom = max(lassoRaw?.let { it.bottom - rootOriginY } ?: 0f, clampedToolbarY + toolbarH)
                val barTop = lassoRaw?.let { min(it.top - rootOriginY, clampedToolbarY) } ?: clampedToolbarY
                val belowY = barBottom + gapPx
                val aboveY = barTop - estH - gapPx
                val py = if (belowY + estH <= containerHPx - marginPx || aboveY < safeMinY) {
                    belowY.coerceIn(safeMinY, safeMaxY)
                } else {
                    aboveY.coerceIn(safeMinY, safeMaxY)
                }
                Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(px.roundToInt(), py.roundToInt()) }
                    .onSizeChanged {
                        lassoBarW = it.width
                        lassoBarH = it.height
                    }
                    .widthIn(max = maxWidth - 16.dp)
            }
            LassoModeBar(
                lassoMode = state.preferences.lassoMode,
                isPaged = doc.mode == NoteMode.PAGED,
                hasMultiPages = doc.mode == NoteMode.PAGED && doc.pageCount > 1,
                isCompact = isCompactWidth,
                darkSurface = isDark,
                onSelectMode = { viewModel.setLassoMode(it) },
                onSelectAllCurrent = { viewModel.selectAllForMove(currentPageOnly = doc.mode == NoteMode.PAGED) },
                onSelectAllWholeDoc = { viewModel.selectAllForMove(currentPageOnly = false) },
                onExitLasso = {
                    viewModel.clearLassoSelection()
                    viewModel.selectTool(EditorTool.PEN)
                },
                modifier = lassoAnchorModifier
            )
        }

        // Eyedropper mode helper banner
        if (state.activeTool == EditorTool.EYEDROPPER) {
            GlassPillSurface(
                darkSurface = isDark,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = topBannerOffset)
            ) {
                Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Colorize, contentDescription = null, tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("轻点画布任意位置吸取颜色", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (isDark) Color.White else BoundlessColors.InkPrimary)
                }
            }
        }

        val zoomWindowHeight = (maxHeight * 0.29f).coerceIn(176.dp, 248.dp)

        // Live Audio Recording / Sync Playback Control Pill
        if (state.audioState.isRecording || state.audioState.activeClipId != null) {
            AudioLiveBar(
                audioState = state.audioState,
                isDark = isDark,
                onStopRecord = { viewModel.toggleAudioRecording() },
                onTogglePause = { viewModel.toggleAudioPauseResume() },
                onSeek = { viewModel.seekAudioTo(it) },
                onStopPlay = { viewModel.stopAudioPlayback() },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(
                        top = if (state.activeTool == EditorTool.LASSO) topBannerOffset + 46.dp else topBannerOffset,
                        end = 12.dp,
                        start = 12.dp
                    )
                    .widthIn(max = maxWidth - 24.dp)
            )
        }

        // Lasso Selection Floating Action Bar
        if (!activeTab.selection.isEmpty) {
            LassoActionPill(
                count = activeTab.selection.totalCount,
                isCompact = isCompactWidth,
                darkSurface = isDark,
                showRecolorMenu = showLassoRecolorMenu,
                onToggleRecolor = { showLassoRecolorMenu = !showLassoRecolorMenu },
                onRecolor = { color ->
                    viewModel.recolorLasso(color)
                    showLassoRecolorMenu = false
                },
                onDuplicate = { viewModel.duplicateLasso() },
                onScaleDown = { viewModel.transformLasso(0.88f, 0f) },
                onScaleUp = { viewModel.transformLasso(1.14f, 0f) },
                onRotate = { viewModel.transformLasso(1f, Math.toRadians(15.0).toFloat()) },
                onPackFrame = { showPackFramePrompt = true },
                onSaveSticker = { showSaveStickerPrompt = true },
                onDelete = { viewModel.deleteLasso() },
                onDone = { viewModel.clearLassoSelection() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = (if (state.zoomWindowOpen) zoomWindowHeight + 14.dp else 20.dp) + phoneBottomDockOffset)
                    .widthIn(max = maxWidth - 16.dp)
            )
        }

        // Collapsible Minimap (automatically lifted above Zoom Window & Phone Bottom Dock)
        if (doc.mode == NoteMode.INFINITE && !state.isFocusMode) {
            MinimapOverlay(
                document = doc,
                revision = activeTab.revision,
                viewWidthPx = canvasWidthPx,
                viewHeightPx = canvasHeightPx,
                expanded = state.showMinimap && !state.zoomWindowOpen,
                onToggleExpanded = { viewModel.toggleMinimap() },
                onJumpToWorld = { wx, wy ->
                    viewModel.issueViewportCommand(ViewportCommand.CenterOnWorld(wx, wy))
                },
                onFitAll = { viewModel.issueViewportCommand(ViewportCommand.FitContent) },
                compact = isCompactWidth,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 12.dp, bottom = (if (state.zoomWindowOpen) zoomWindowHeight + 12.dp else 16.dp) + phoneBottomDockOffset)
            )
        }

        // Paged Mode Huawei-Notes-style Page Scrub, Template Badge & Quick Add Pill
        if (doc.mode == NoteMode.PAGED && !state.isFocusMode && !state.zoomWindowOpen) {
            val safePageIdx = state.currentPagedPageIndex.coerceIn(0, doc.pageCount.coerceAtLeast(1) - 1)
            val currentTemplate = doc.templateForPage(safePageIdx)
            val fgPill = if (isDark) Color.White else BoundlessColors.InkPrimary
            val mutedPill = if (isDark) Color(0xFF9CA3AF) else BoundlessColors.InkSecondary
            GlassPillSurface(
                darkSurface = isDark,
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 12.dp, bottom = 14.dp + phoneBottomDockOffset)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { viewModel.goToPagedPage(safePageIdx - 1) },
                        enabled = safePageIdx > 0,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "上一页",
                            tint = if (safePageIdx > 0) fgPill else mutedPill.copy(alpha = 0.35f),
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showPageNavDialog = true }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.GridView, contentDescription = null, tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(15.dp))
                        Text(
                            text = "第 ${safePageIdx + 1} / ${doc.pageCount} 页",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = fgPill
                        )
                        if (!isCompactWidth) {
                            Text(
                                text = "· ${currentTemplate.displayName}",
                                fontSize = 11.sp,
                                color = mutedPill
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.goToPagedPage(safePageIdx + 1) },
                        enabled = safePageIdx < doc.pageCount - 1,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "下一页",
                            tint = if (safePageIdx < doc.pageCount - 1) fgPill else mutedPill.copy(alpha = 0.35f),
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(18.dp)
                            .background(if (isDark) Color(0x33FFFFFF) else Color(0x22000000))
                    )

                    IconButton(
                        onClick = { viewModel.addPagedPage(jumpToNew = true) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "新增页面", tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }

        // Docked Bottom Zoom Writing Window (放大书写窗)
        if (state.zoomWindowOpen) {
            ZoomWindowOverlay(
                doc = doc,
                revision = activeTab.revision,
                bitmapCache = viewModel.bitmapCache,
                zoomBoxWorld = state.zoomBoxWorld,
                zoomScale = state.preferences.zoomWindowScale,
                autoAdvance = state.preferences.zoomWindowAutoAdvance,
                activeTool = state.activeTool,
                activePenSlot = state.activePenSlot,
                eraserMode = state.preferences.eraserMode,
                eraserRadius = state.preferences.eraserRadius,
                fingerWriting = state.preferences.fingerWritingEnabled,
                recordingAudioClipId = recordingAudioId,
                recordingOffsetProvider = { viewModel.audioSyncManager.currentRecordingOffsetMs() },
                onCommitStroke = { viewModel.commitStroke(it) },
                onRecordUndoCheckpoint = { viewModel.recordUndoCheckpoint() },
                onReplaceStrokes = { viewModel.replaceStrokesWithoutUndo(it) },
                onPanZoomBoxBy = { dwx, dwy -> viewModel.panZoomBoxBy(dwx, dwy) },
                onShiftLeft = { viewModel.shiftZoomBoxHorizontal(-1) },
                onShiftRight = { viewModel.shiftZoomBoxHorizontal(+1) },
                onCarriageReturn = { viewModel.zoomWindowCarriageReturn() },
                onCycleZoomScale = { viewModel.cycleZoomWindowScale() },
                onToggleAutoAdvance = { viewModel.toggleZoomAutoAdvance() },
                onClose = { viewModel.toggleZoomWindow() },
                heightDp = zoomWindowHeight,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = phoneBottomDockOffset)
            )
        }

        // Topmost Floating Popovers with Click-Outside-To-Dismiss Scrim & Smart Proximity Placement
        val anyFloatingPopoverOpen = showToolbarScalePopover ||
            showRecentPhotosPopover ||
            showPenPopover ||
            showEraserPopover ||
            showTapePopover

        if (anyFloatingPopoverOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            showToolbarScalePopover = false
                            showRecentPhotosPopover = false
                            showPenPopover = false
                            showEraserPopover = false
                            showTapePopover = false
                        }
                    )
            )
        }

        val activePopoverKey = when {
            showPenPopover -> "pen:$activePopoverAnchorKey"
            showEraserPopover -> "eraser:$activePopoverAnchorKey"
            showTapePopover -> "tape:$activePopoverAnchorKey"
            showRecentPhotosPopover -> "photos:$activePopoverAnchorKey"
            showToolbarScalePopover -> "scale:$activePopoverAnchorKey"
            else -> "none"
        }
        val activePopoverDefaultWDp = when {
            showPenPopover -> 272.dp
            showEraserPopover -> 244.dp
            showTapePopover -> 248.dp
            showRecentPhotosPopover -> 288.dp
            showToolbarScalePopover -> 244.dp
            else -> 264.dp
        }
        var popoverW by remember(activePopoverKey) { mutableIntStateOf(0) }
        var popoverH by remember(activePopoverKey) { mutableIntStateOf(0) }
        val popoverMaxHeight = (maxHeight * 0.54f).coerceAtLeast(180.dp)
        val rawAnchor = toolButtonBounds[activePopoverAnchorKey]
        val anchorLocal: Rect? = rawAnchor?.let { r ->
            Rect(
                left = r.left - rootOriginX,
                top = r.top - rootOriginY,
                right = r.right - rootOriginX,
                bottom = r.bottom - rootOriginY
            )
        }

        val gapPx = with(density) { 8.dp.toPx() }
        val maxAllowedW = (containerWPx - marginPx * 2f).coerceAtLeast(200f)
        val defaultWPx = with(density) { activePopoverDefaultWDp.toPx() }.coerceAtMost(maxAllowedW)
        val estW = if (popoverW > 0) popoverW.toFloat() else defaultWPx
        val estH = if (popoverH > 0) popoverH.toFloat() else with(density) { 172.dp.toPx() }
        val safeMinX = marginPx
        val safeMaxX = (containerWPx - estW - marginPx).coerceAtLeast(safeMinX)
        val safeMinY = statusBarPx + marginPx
        val safeMaxY = (containerHPx - estH - marginPx).coerceAtLeast(safeMinY)
        val tbCenterX = clampedToolbarX + toolbarW * 0.5f
        val tbCenterY = clampedToolbarY + toolbarH * 0.5f
        val anchorCx = anchorLocal?.let { (it.left + it.right) * 0.5f } ?: tbCenterX
        val anchorCy = anchorLocal?.let { (it.top + it.bottom) * 0.5f } ?: tbCenterY

        val (popoverPx, popoverPy) = when {
            isPhoneLayout -> {
                val x = (anchorCx - estW * 0.5f).coerceIn(safeMinX, safeMaxX)
                val fallbackBottomReserve = with(density) { (phoneBottomDockOffset + 16.dp).toPx() }
                val aboveDockY = if (anchorLocal != null) {
                    anchorLocal.top - estH - gapPx
                } else {
                    containerHPx - estH - fallbackBottomReserve
                }
                val y = aboveDockY.coerceIn(safeMinY, safeMaxY)
                x to y
            }
            isToolbarVertical && tbCenterX < containerWPx * 0.5f -> {
                val rightEdge = max(anchorLocal?.right ?: 0f, clampedToolbarX + toolbarW)
                val x = (rightEdge + gapPx).coerceIn(safeMinX, safeMaxX)
                val y = (anchorCy - estH * 0.5f).coerceIn(safeMinY, safeMaxY)
                x to y
            }
            isToolbarVertical -> {
                val leftEdge = if (anchorLocal != null) min(anchorLocal.left, clampedToolbarX) else clampedToolbarX
                val x = (leftEdge - estW - gapPx).coerceIn(safeMinX, safeMaxX)
                val y = (anchorCy - estH * 0.5f).coerceIn(safeMinY, safeMaxY)
                x to y
            }
            else -> {
                val x = (anchorCx - estW * 0.5f).coerceIn(safeMinX, safeMaxX)
                val barBottom = max(anchorLocal?.bottom ?: 0f, clampedToolbarY + toolbarH)
                val barTop = if (anchorLocal != null) min(anchorLocal.top, clampedToolbarY) else clampedToolbarY
                val belowY = barBottom + gapPx
                val aboveY = barTop - estH - gapPx
                val y = if (belowY + estH <= containerHPx - marginPx || aboveY < safeMinY) {
                    belowY.coerceIn(safeMinY, safeMaxY)
                } else {
                    aboveY.coerceIn(safeMinY, safeMaxY)
                }
                x to y
            }
        }
        val popoverAnchorModifier = Modifier
            .align(Alignment.TopStart)
            .offset { IntOffset(popoverPx.roundToInt(), popoverPy.roundToInt()) }
            .onSizeChanged {
                popoverW = it.width
                popoverH = it.height
            }
            .widthIn(max = (maxWidth - 20.dp).coerceAtLeast(220.dp))
            .heightIn(max = popoverMaxHeight)

        if (showToolbarScalePopover) {
            ToolbarScalePopover(
                scale = liveToolbarScale,
                vertical = isToolbarVertical,
                darkSurface = isDark,
                onScaleChange = { s ->
                    liveToolbarScale = s.coerceIn(0.72f, 1.35f)
                    viewModel.updateToolbarTransform(scale = liveToolbarScale)
                },
                onToggleVertical = {
                    viewModel.updateToolbarTransform(vertical = !isToolbarVertical)
                },
                onReset = {
                    liveOffsetX = -1f
                    liveOffsetY = -1f
                    liveToolbarScale = 1f
                    viewModel.resetToolbarTransform()
                    showToolbarScalePopover = false
                },
                onDismiss = { showToolbarScalePopover = false },
                modifier = popoverAnchorModifier
            )
        }

        if (showRecentPhotosPopover) {
            val target = pendingInsertWorld ?: canvasViewRef?.getCurrentCenterWorld() ?: Vec2(320f, 240f)
            RecentPhotosPopover(
                photos = state.recentPhotos,
                hasPermission = state.hasPhotoPermission,
                isLoading = state.recentPhotosLoading,
                darkSurface = isDark,
                onInsertPhoto = { uri ->
                    viewModel.importImageToActiveNote(uri, target.x, target.y)
                    showRecentPhotosPopover = false
                },
                onRequestPermission = onRequestPhotoPermission,
                onRefresh = { viewModel.refreshRecentPhotos(limit = 8) },
                onOpenSystemPicker = { onPickImage(target.x, target.y) },
                onDismiss = { showRecentPhotosPopover = false },
                modifier = popoverAnchorModifier
            )
        }

        if (showPenPopover) {
            PenSettingsPopover(
                slot = state.activePenSlot,
                customColors = state.preferences.customColors,
                autoStraightenHighlighter = state.preferences.autoStraightenHighlighter,
                darkSurface = isDark,
                onUpdate = { viewModel.updatePenSlot(state.preferences.activePenSlotIndex, it) },
                onToggleAutoStraightenHighlighter = { viewModel.toggleAutoStraightenHighlighter() },
                onPickEyedropper = { viewModel.selectTool(EditorTool.EYEDROPPER) },
                onDismiss = { showPenPopover = false },
                modifier = popoverAnchorModifier
            )
        }
        if (showEraserPopover) {
            EraserSettingsPopover(
                mode = state.preferences.eraserMode,
                radius = state.preferences.eraserRadius,
                darkSurface = isDark,
                onModeChange = { viewModel.setEraserMode(it) },
                onRadiusChange = { viewModel.setEraserRadius(it) },
                onDismiss = { showEraserPopover = false },
                clearPageLabel = if (doc.mode == NoteMode.PAGED) "清空第 ${state.currentPagedPageIndex + 1} 页" else "清空当前画布",
                onClearCurrentPage = { viewModel.clearCurrentPageOrCanvas() },
                modifier = popoverAnchorModifier
            )
        }
        if (showTapePopover) {
            TapeSettingsPopover(
                colorArgb = state.preferences.tapeColorArgb,
                pattern = state.preferences.tapePattern,
                width = state.preferences.tapeWidth,
                darkSurface = isDark,
                onUpdate = { c, p, w -> viewModel.setTapeSettings(c, p, w) },
                onRevealAll = { viewModel.setAllTapesRevealed(true) },
                onCoverAll = { viewModel.setAllTapesRevealed(false) },
                onDismiss = { showTapePopover = false },
                modifier = popoverAnchorModifier
            )
        }
    }

    // Dialogs
    if (showPaperDialog) {
        PaperSettingsDialog(
            doc = doc,
            currentPageIndex = state.currentPagedPageIndex,
            smartDarkInversion = state.preferences.smartDarkInversion,
            onPaperChange = { viewModel.updatePaperSettings(background = it) },
            onTemplateApply = { pageIdx, pattern, applyAll ->
                viewModel.setPagedTemplate(pageIdx, pattern, applyAll)
            },
            onSpacingChange = { viewModel.updatePaperSettings(gridSpacing = it) },
            onOpacityChange = { viewModel.updatePaperSettings(gridOpacity = it) },
            onTogglePageFooter = { viewModel.updatePaperSettings(showPageFooter = !doc.showPageFooter) },
            onPresetChange = { viewModel.updatePaperSettings(pagePreset = it) },
            onToggleSmartInversion = { viewModel.toggleSmartDarkInversion() },
            onAddPage = { viewModel.addPagedPage(jumpToNew = true) },
            onDismiss = { showPaperDialog = false }
        )
    }

    if (showPageNavDialog && doc.mode == NoteMode.PAGED) {
        PageNavigatorDialog(
            doc = doc,
            currentPageIndex = state.currentPagedPageIndex,
            onJumpToPage = { viewModel.goToPagedPage(it) },
            onAppendPage = { viewModel.addPagedPage(jumpToNew = true) },
            onInsertPageAfter = { viewModel.insertPagedPageAfter(it) },
            onDuplicatePage = { viewModel.duplicatePagedPage(it) },
            onChangePageTemplate = { showPaperDialog = true },
            onClearPage = { viewModel.clearPagedPage(it) },
            onDeletePage = { viewModel.deletePagedPage(it) },
            onDismiss = { showPageNavDialog = false }
        )
    }

    if (showExportDialog) {
        ExportDialog(
            doc = doc,
            onExportPng = { light -> viewModel.exportActiveAsPng(light, onShareExportedFile) },
            onExportPdf = { light -> viewModel.exportActiveAsPdf(light, onShareExportedFile) },
            onExportBnote = { viewModel.exportActiveAsBnote(onShareExportedFile) },
            onDismiss = { showExportDialog = false }
        )
    }

    if (showFramesDialog) {
        FramesManagerDialog(
            frames = doc.frames,
            onJumpToFrame = { frame ->
                viewModel.issueViewportCommand(ViewportCommand.FitBounds(frame.bounds.expanded(32f)))
            },
            onCreateFrameAtCenter = { name ->
                val center = canvasViewRef?.getCurrentCenterWorld() ?: Vec2(480f, 320f)
                viewModel.addFrameAnchor(name, center.x - 450f, center.y - 300f, 900f, 600f)
            },
            onDeleteFrame = { viewModel.deleteFrameAnchor(it) },
            onDismiss = { showFramesDialog = false }
        )
    }

    if (showLayersDialog) {
        LayersManagerDialog(
            layers = doc.effectiveLayers(),
            activeLayerId = doc.activeLayerId,
            onSelectActive = { viewModel.selectActiveLayer(it) },
            onAddLayer = { viewModel.addLayer(it) },
            onToggleVisible = { viewModel.toggleLayerVisible(it) },
            onToggleLocked = { viewModel.toggleLayerLocked(it) },
            onOpacityChange = { id, op -> viewModel.setLayerOpacity(id, op) },
            onMoveOrder = { id, delta -> viewModel.moveLayerOrder(id, delta) },
            onDeleteLayer = { viewModel.deleteLayer(it) },
            onDismiss = { showLayersDialog = false }
        )
    }

    if (showAudioDialog) {
        AudioNotesDialog(
            clips = doc.audioClips,
            audioState = state.audioState,
            onToggleRecord = { onRequestAudioRecord() },
            onPlayClip = { clip -> viewModel.playAudioClip(clip) },
            onStopPlayback = { viewModel.stopAudioPlayback() },
            onDeleteClip = { viewModel.deleteAudioClip(it) },
            onDismiss = { showAudioDialog = false }
        )
    }

    if (showInDocSearchDialog) {
        InDocumentSearchDialog(
            doc = doc,
            onSelectHit = { hit ->
                hit.targetBounds?.let { b ->
                    viewModel.issueViewportCommand(ViewportCommand.FitBounds(b))
                }
            },
            onDismiss = { showInDocSearchDialog = false }
        )
    }

    if (showStickerDialog) {
        StickerPickerDialog(
            stickers = state.library.stickers,
            onPickSticker = { sticker ->
                val center = pendingInsertWorld ?: canvasViewRef?.getCurrentCenterWorld() ?: Vec2(320f, 240f)
                viewModel.placeStickerAt(sticker, center.x, center.y)
            },
            onDeleteSticker = { viewModel.deleteSticker(it) },
            onDismiss = { showStickerDialog = false }
        )
    }

    if (showInsertDialog) {
        val target = pendingInsertWorld ?: canvasViewRef?.getCurrentCenterWorld() ?: Vec2(320f, 240f)
        QuickInsertDialog(
            darkSurface = isDark,
            recentPhotos = state.recentPhotos,
            hasPhotoPermission = state.hasPhotoPermission,
            recentPhotosLoading = state.recentPhotosLoading,
            onInsertRecentPhoto = { uri -> viewModel.importImageToActiveNote(uri, target.x, target.y) },
            onRequestPhotoPermission = onRequestPhotoPermission,
            onRefreshRecentPhotos = { viewModel.refreshRecentPhotos(limit = 8) },
            onInsertText = {
                val id = viewModel.addTextBox(target.x, target.y)
                newlyCreatedTextBoxId = id
                editingTextBoxId = id
            },
            onInsertSticky = {
                val id = viewModel.addStickyNote(target.x, target.y)
                newlyCreatedStickyId = id
                editingStickyId = id
            },
            onInsertImage = { onPickImage(target.x, target.y) },
            onInsertPdf = { onPickPdf(target.x, target.y) },
            onInsertFrame = { viewModel.addFrameAnchor("", target.x - 440f, target.y - 280f, 880f, 560f) },
            onOpenStickers = { showStickerDialog = true },
            onDismiss = { showInsertDialog = false }
        )
    }

    editingTextBoxId?.let { id ->
        val item = doc.textBoxes.firstOrNull { it.id == id }
        if (item != null) {
            TextBoxEditorDialog(
                item = item,
                frames = doc.frames,
                onSave = { t, c, fs, linkId, locked ->
                    if (t.isBlank() && newlyCreatedTextBoxId == id) {
                        viewModel.discardEmptyTextBox(id)
                    } else {
                        viewModel.updateTextBox(id, t, c, fs, linkId, locked)
                    }
                    newlyCreatedTextBoxId = null
                    editingTextBoxId = null
                },
                onDelete = {
                    viewModel.deleteTextBox(id)
                    newlyCreatedTextBoxId = null
                    editingTextBoxId = null
                },
                onDismiss = {
                    if (newlyCreatedTextBoxId == id && item.text.isBlank()) {
                        viewModel.discardEmptyTextBox(id)
                    }
                    newlyCreatedTextBoxId = null
                    editingTextBoxId = null
                }
            )
        }
    }

    editingStickyId?.let { id ->
        val item = doc.stickyNotes.firstOrNull { it.id == id }
        if (item != null) {
            StickyNoteEditorDialog(
                item = item,
                frames = doc.frames,
                onSave = { t, bg, linkId, locked ->
                    if (t.isBlank() && newlyCreatedStickyId == id) {
                        viewModel.discardEmptyStickyNote(id)
                    } else {
                        viewModel.updateStickyNote(id, t, bg, linkId, locked)
                    }
                    newlyCreatedStickyId = null
                    editingStickyId = null
                },
                onDelete = {
                    viewModel.deleteStickyNote(id)
                    newlyCreatedStickyId = null
                    editingStickyId = null
                },
                onDismiss = {
                    if (newlyCreatedStickyId == id && item.text.isBlank()) {
                        viewModel.discardEmptyStickyNote(id)
                    }
                    newlyCreatedStickyId = null
                    editingStickyId = null
                }
            )
        }
    }

    editingImageId?.let { id ->
        val item = doc.images.firstOrNull { it.id == id }
        if (item != null) {
            ImagePropsDialog(
                item = item,
                onUpdate = { a, r, s, locked, cl, ct, cr, cb ->
                    viewModel.updateImageProps(id, a, r, s, locked, cl, ct, cr, cb)
                },
                onDelete = {
                    viewModel.deleteImage(id)
                    editingImageId = null
                },
                onDismiss = { editingImageId = null }
            )
        }
    }

    if (showSaveStickerPrompt) {
        SimpleNamePromptDialog(
            title = "收藏为手绘贴纸",
            placeholder = "输入贴纸名称",
            onConfirm = { name ->
                viewModel.saveLassoAsSticker(name)
                showSaveStickerPrompt = false
            },
            onDismiss = { showSaveStickerPrompt = false }
        )
    }

    if (showPackFramePrompt) {
        SimpleNamePromptDialog(
            title = "打包为画板锚点",
            placeholder = "输入画板标题",
            onConfirm = { name ->
                viewModel.packLassoAsFrame(name)
                showPackFramePrompt = false
            },
            onDismiss = { showPackFramePrompt = false }
        )
    }

    if (showRenameNotePrompt) {
        SimpleNamePromptDialog(
            title = "重命名当前笔记",
            placeholder = "输入新的笔记名称",
            initialValue = doc.title,
            onConfirm = { newTitle ->
                val trimmed = newTitle.trim()
                if (trimmed.isNotEmpty() && trimmed != doc.title) {
                    viewModel.renameNote(doc.id, trimmed)
                    viewModel.postMessage("已重命名为「$trimmed」")
                }
                showRenameNotePrompt = false
            },
            onDismiss = { showRenameNotePrompt = false }
        )
    }
}

@Composable
private fun AudioLiveBar(
    audioState: AudioPlaybackState,
    isDark: Boolean,
    onStopRecord: () -> Unit,
    onTogglePause: () -> Unit,
    onSeek: (Long) -> Unit,
    onStopPlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fg = if (isDark) Color.White else BoundlessColors.InkPrimary
    GlassPillSurface(darkSurface = isDark, shape = RoundedCornerShape(18.dp), modifier = modifier) {
        if (audioState.isRecording) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(BoundlessColors.DangerRed))
                Text("同步录音 ${formatDurationMs(audioState.recordingElapsedMs)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg)
                IconButton(onClick = onStopRecord, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Stop, contentDescription = "停止录音", tint = BoundlessColors.DangerRed, modifier = Modifier.size(18.dp))
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .widthIn(min = 188.dp, max = 252.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onTogglePause, modifier = Modifier.size(30.dp)) {
                    Icon(
                        if (audioState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = BoundlessColors.StarSeaBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
                val dur = audioState.playbackDurationMs.coerceAtLeast(1L).toFloat()
                Slider(
                    value = audioState.playbackPosMs.toFloat().coerceIn(0f, dur),
                    onValueChange = { onSeek(it.toLong()) },
                    valueRange = 0f..dur,
                    modifier = Modifier.weight(1f).height(26.dp)
                )
                Text(formatDurationMs(audioState.playbackPosMs), fontSize = 11.sp, color = fg)
                IconButton(onClick = onStopPlay, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭播放", tint = fg, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun TopEditorBar(
    state: AppUiState,
    isDark: Boolean,
    layoutTier: EditorLayoutTier,
    showZoomMenu: Boolean,
    onToggleZoomMenu: () -> Unit,
    onBack: () -> Unit,
    onSwitchTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onRenameActiveNote: () -> Unit,
    onNewInfiniteTab: () -> Unit,
    onZoomReset100: () -> Unit,
    onResetCenter100: () -> Unit,
    onZoomFitAll: () -> Unit,
    onFitPageWidth: () -> Unit,
    onZoomOrigin: () -> Unit,
    onToggleZoomLock: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenFrames: () -> Unit,
    onOpenPageNav: () -> Unit,
    onOpenLayers: () -> Unit,
    onToggleRuler: () -> Unit,
    onToggleZoomWindow: () -> Unit,
    onOpenAudio: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleFocus: () -> Unit,
    onOpenPaper: () -> Unit,
    onOpenExport: () -> Unit
) {
    val activeTab = state.activeTab ?: return
    val fg = if (isDark) Color(0xFFEAECEF) else BoundlessColors.InkPrimary
    val subFg = if (isDark) Color(0xFF9CA3AF) else BoundlessColors.InkSecondary
    val isCanvasLocked = state.preferences.zoomLocked
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showTabSwitcherMenu by remember { mutableStateOf(false) }

    GlassPillSurface(
        darkSurface = isDark,
        shape = RoundedCornerShape(if (layoutTier == EditorLayoutTier.PHONE) 20.dp else 24.dp),
        shadowElevation = 12.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (layoutTier == EditorLayoutTier.TABLET_WIDE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回书架", tint = fg)
                }

                // Multi-document tab strip
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    state.openTabs.forEachIndexed { idx, tab ->
                        val selected = idx == state.activeTabIndex
                        val tabBg = when {
                            selected && isDark -> Color(0x36FFFFFF)
                            selected && !isDark -> Color(0xCCFFFFFF)
                            else -> Color.Transparent
                        }
                        val tabBorder = when {
                            selected && isDark -> Color(0x4AFFFFFF)
                            selected && !isDark -> Color(0xEEFFFFFF)
                            else -> Color.Transparent
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(tabBg)
                                .border(1.dp, tabBorder, RoundedCornerShape(16.dp))
                                .liquidBounceClickable(pressedScale = 0.96f) {
                                    if (selected) onRenameActiveNote() else onSwitchTab(idx)
                                }
                                .padding(start = 11.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (tab.document.mode == NoteMode.INFINITE) BoundlessColors.StarSeaBlue else BoundlessColors.Emerald
                                    )
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tab.document.title,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) fg else subFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 130.dp)
                            )
                            if (selected) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "点击重命名",
                                    tint = subFg.copy(alpha = 0.72f),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            IconButton(onClick = { onCloseTab(idx) }, modifier = Modifier.size(20.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "关闭标签", tint = subFg, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                    IconButton(onClick = onNewInfiniteTab, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = "新建无界标签", tint = subFg, modifier = Modifier.size(17.dp))
                    }
                }

                // Zoom percentage pill + Full Canvas Viewport Lock + Reset 100%
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isDark) Color(0x20FFFFFF) else Color(0x99FFFFFF))
                                .border(0.8.dp, if (isDark) Color(0x33FFFFFF) else Color(0xCCFFFFFF), RoundedCornerShape(14.dp))
                                .liquidBounceClickable(onClick = onToggleZoomMenu)
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${state.zoomPercent}%",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = fg
                            )
                        }
                        DropdownMenu(expanded = showZoomMenu, onDismissRequest = onToggleZoomMenu) {
                            DropdownMenuItem(
                                text = { Text(if (isCanvasLocked) "解除画面锁定（允许缩放与滑动）" else "锁定画面（禁止缩放与手指滑动）") },
                                onClick = { onToggleZoomMenu(); onToggleZoomLock() }
                            )
                            if (activeTab.document.mode == NoteMode.PAGED) {
                                DropdownMenuItem(
                                    text = { Text("适配当前页满屏") },
                                    onClick = { onToggleZoomMenu(); onFitPageWidth() }
                                )
                            }
                            DropdownMenuItem(text = { Text("恢复 100%") }, onClick = { onToggleZoomMenu(); onZoomReset100() })
                            DropdownMenuItem(text = { Text("适配全部内容") }, onClick = { onToggleZoomMenu(); onZoomFitAll() })
                            DropdownMenuItem(text = { Text("回到画布原点") }, onClick = { onToggleZoomMenu(); onZoomOrigin() })
                        }
                    }

                    Row(
                        modifier = Modifier
                            .widthIn(min = 112.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isCanvasLocked) BoundlessColors.StarSeaBlue
                                else if (isDark) Color(0x26FFFFFF) else Color(0xB8FFFFFF)
                            )
                            .border(
                                width = 1.dp,
                                color = if (isCanvasLocked) Color(0x99FFFFFF) else if (isDark) Color(0x38FFFFFF) else Color(0xEEFFFFFF),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .liquidBounceClickable(pressedScale = 0.94f, onClick = onToggleZoomLock)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isCanvasLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = if (isCanvasLocked) "解除画面锁定" else "锁定缩放与移动",
                            tint = if (isCanvasLocked) Color.White else fg,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (isCanvasLocked) "已锁定" else "锁定画面",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isCanvasLocked) Color.White else fg
                        )
                    }

                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isDark) Color(0x22FFFFFF) else Color(0xA6FFFFFF))
                            .border(
                                width = 1.dp,
                                color = if (isDark) Color(0x36FFFFFF) else Color(0xE0FFFFFF),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .liquidBounceClickable(pressedScale = 0.94f, onClick = onResetCenter100)
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CenterFocusStrong,
                            contentDescription = "回归 100% 长宽及中心位置",
                            tint = BoundlessColors.StarSeaBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(text = "复位", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg)
                    }
                }

                IconButton(onClick = onOpenSearch, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Search, contentDescription = "画布内搜索", tint = fg, modifier = Modifier.size(19.dp))
                }
                if (activeTab.document.mode == NoteMode.INFINITE) {
                    IconButton(onClick = onOpenFrames, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Bookmark, contentDescription = "画板锚点", tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(19.dp))
                    }
                } else {
                    IconButton(onClick = onOpenPageNav, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.GridView, contentDescription = "页面管理总览", tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(19.dp))
                    }
                }
                IconButton(onClick = onOpenLayers, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Layers, contentDescription = "图层管理", tint = fg, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onToggleRuler, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.Straighten,
                        contentDescription = "虚拟直尺",
                        tint = if (state.rulerState.visible) BoundlessColors.StarSeaBlue else fg,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onToggleZoomWindow, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.ZoomIn,
                        contentDescription = "放大书写窗",
                        tint = if (state.zoomWindowOpen) BoundlessColors.StarSeaBlue else fg,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onOpenAudio, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.Mic,
                        contentDescription = "语音同步笔记",
                        tint = if (state.audioState.isRecording) BoundlessColors.DangerRed
                        else if (state.audioState.isPlaying) BoundlessColors.StarSeaBlue else fg,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onUndo, enabled = activeTab.undoRedo.canUndo, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "撤销", tint = if (activeTab.undoRedo.canUndo) fg else subFg.copy(alpha = 0.35f), modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onRedo, enabled = activeTab.undoRedo.canRedo, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "重做", tint = if (activeTab.undoRedo.canRedo) fg else subFg.copy(alpha = 0.35f), modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onOpenPaper, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.GridOn, contentDescription = "纸张与底纹", tint = fg, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onOpenExport, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.IosShare, contentDescription = "导出", tint = fg, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onToggleFocus, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Fullscreen, contentDescription = "全屏专注", tint = fg, modifier = Modifier.size(19.dp))
                }
            }
        } else {
            // SPLIT_HALF (500..839dp, e.g. Fenbi + BoundlessNote) & PHONE (< 500dp): clean zero-overflow layout
            val isPhone = layoutTier == EditorLayoutTier.PHONE
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isPhone) 4.dp else 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isPhone) 2.dp else 5.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(if (isPhone) 34.dp else 36.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回书架", tint = fg, modifier = Modifier.size(20.dp))
                }

                // Compact Active Note Title & Multi-Tab Dropdown Switcher
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isDark) Color(0x20FFFFFF) else Color(0x99FFFFFF))
                            .border(0.8.dp, if (isDark) Color(0x32FFFFFF) else Color(0xCCFFFFFF), RoundedCornerShape(14.dp))
                            .liquidBounceClickable(pressedScale = 0.97f) { showTabSwitcherMenu = true }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (activeTab.document.mode == NoteMode.INFINITE) BoundlessColors.StarSeaBlue else BoundlessColors.Emerald)
                        )
                        Text(
                            text = activeTab.document.title,
                            fontSize = if (isPhone) 12.5.sp else 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (state.openTabs.size > 1) {
                            Text(
                                text = "${state.openTabs.size}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = BoundlessColors.StarSeaBlue,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(BoundlessColors.StarSeaBlue.copy(alpha = 0.16f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "切换标签", tint = subFg, modifier = Modifier.size(16.dp))
                    }

                    DropdownMenu(expanded = showTabSwitcherMenu, onDismissRequest = { showTabSwitcherMenu = false }) {
                        state.openTabs.forEachIndexed { idx, tab ->
                            val selected = idx == state.activeTabIndex
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = tab.document.title,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) BoundlessColors.StarSeaBlue else Color.Unspecified,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailingIcon = if (state.openTabs.size > 1) {
                                    {
                                        IconButton(
                                            onClick = {
                                                onCloseTab(idx)
                                                showTabSwitcherMenu = false
                                            },
                                            modifier = Modifier.size(22.dp)
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = "关闭", modifier = Modifier.size(14.dp))
                                        }
                                    }
                                } else null,
                                onClick = {
                                    onSwitchTab(idx)
                                    showTabSwitcherMenu = false
                                }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            text = { Text("重命名当前笔记") },
                            onClick = {
                                showTabSwitcherMenu = false
                                onRenameActiveNote()
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            text = { Text("新建无界标签") },
                            onClick = {
                                showTabSwitcherMenu = false
                                onNewInfiniteTab()
                            }
                        )
                    }
                }

                if (!isPhone) {
                    // Half-Screen: wide Lock Pill + Reset 100% Pill directly on bar
                    Row(
                        modifier = Modifier
                            .widthIn(min = 90.dp)
                            .height(33.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isCanvasLocked) BoundlessColors.StarSeaBlue
                                else if (isDark) Color(0x26FFFFFF) else Color(0xB8FFFFFF)
                            )
                            .border(
                                1.dp,
                                if (isCanvasLocked) Color(0x99FFFFFF) else if (isDark) Color(0x38FFFFFF) else Color(0xEEFFFFFF),
                                RoundedCornerShape(16.dp)
                            )
                            .liquidBounceClickable(pressedScale = 0.94f, onClick = onToggleZoomLock)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isCanvasLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = if (isCanvasLocked) "解除锁定" else "锁定画面",
                            tint = if (isCanvasLocked) Color.White else fg,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isCanvasLocked) "已锁定" else "锁定画面",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isCanvasLocked) Color.White else fg
                        )
                    }

                    Row(
                        modifier = Modifier
                            .height(33.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isDark) Color(0x22FFFFFF) else Color(0xA6FFFFFF))
                            .border(1.dp, if (isDark) Color(0x36FFFFFF) else Color(0xE0FFFFFF), RoundedCornerShape(16.dp))
                            .liquidBounceClickable(pressedScale = 0.94f, onClick = onResetCenter100)
                            .padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Rounded.CenterFocusStrong, contentDescription = "复位 100%", tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(15.dp))
                        Text("复位", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = fg)
                    }
                } else {
                    // Phone: compact Lock toggle pill
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 32.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isCanvasLocked) BoundlessColors.StarSeaBlue
                                else if (isDark) Color(0x24FFFFFF) else Color(0xAAFFFFFF)
                            )
                            .border(
                                0.8.dp,
                                if (isCanvasLocked) Color(0x99FFFFFF) else if (isDark) Color(0x36FFFFFF) else Color(0xDDFFFFFF),
                                RoundedCornerShape(14.dp)
                            )
                            .liquidBounceClickable(pressedScale = 0.94f, onClick = onToggleZoomLock),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isCanvasLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = if (isCanvasLocked) "解除画面锁定" else "锁定画面",
                            tint = if (isCanvasLocked) Color.White else fg,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                IconButton(onClick = onUndo, enabled = activeTab.undoRedo.canUndo, modifier = Modifier.size(if (isPhone) 32.dp else 34.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "撤销", tint = if (activeTab.undoRedo.canUndo) fg else subFg.copy(alpha = 0.35f), modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onRedo, enabled = activeTab.undoRedo.canRedo, modifier = Modifier.size(if (isPhone) 32.dp else 34.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "重做", tint = if (activeTab.undoRedo.canRedo) fg else subFg.copy(alpha = 0.35f), modifier = Modifier.size(19.dp))
                }

                // Overflow "More" menu cleanly housing all secondary tools
                Box {
                    IconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.size(if (isPhone) 32.dp else 34.dp)) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = "更多功能", tint = fg, modifier = Modifier.size(20.dp))
                    }
                    DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            text = { Text("重命名当前笔记") },
                            onClick = { showOverflowMenu = false; onRenameActiveNote() }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.CenterFocusStrong, contentDescription = null, tint = BoundlessColors.StarSeaBlue) },
                            text = { Text("一键复位（100% 居中 · 当前 ${state.zoomPercent}%）") },
                            onClick = { showOverflowMenu = false; onResetCenter100() }
                        )
                        if (activeTab.document.mode == NoteMode.PAGED) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.GridView, contentDescription = null, tint = BoundlessColors.StarSeaBlue) },
                                text = { Text("页面总览（共 ${activeTab.document.pageCount} 页）") },
                                onClick = { showOverflowMenu = false; onOpenPageNav() }
                            )
                        } else {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = BoundlessColors.StarSeaBlue) },
                                text = { Text("画板锚点") },
                                onClick = { showOverflowMenu = false; onOpenFrames() }
                            )
                        }
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.GridOn, contentDescription = null) },
                            text = { Text("纸张底色与模板") },
                            onClick = { showOverflowMenu = false; onOpenPaper() }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            text = { Text("画布内搜索") },
                            onClick = { showOverflowMenu = false; onOpenSearch() }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Layers, contentDescription = null) },
                            text = { Text("图层管理") },
                            onClick = { showOverflowMenu = false; onOpenLayers() }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Straighten, contentDescription = null) },
                            text = { Text(if (state.rulerState.visible) "隐藏虚拟直尺" else "打开虚拟直尺") },
                            onClick = { showOverflowMenu = false; onToggleRuler() }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.ZoomIn, contentDescription = null) },
                            text = { Text(if (state.zoomWindowOpen) "关闭放大书写窗" else "打开放大书写窗") },
                            onClick = { showOverflowMenu = false; onToggleZoomWindow() }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Mic, contentDescription = null) },
                            text = { Text("语音同步笔记") },
                            onClick = { showOverflowMenu = false; onOpenAudio() }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.ZoomOut, contentDescription = null) },
                            text = { Text("适配全部内容") },
                            onClick = { showOverflowMenu = false; onZoomFitAll() }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.IosShare, contentDescription = null) },
                            text = { Text("导出图片 / PDF / 备份") },
                            onClick = { showOverflowMenu = false; onOpenExport() }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Fullscreen, contentDescription = null) },
                            text = { Text("全屏专注模式") },
                            onClick = { showOverflowMenu = false; onToggleFocus() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingToolPill(
    state: AppUiState,
    isDark: Boolean,
    vertical: Boolean,
    scaleFactor: Float,
    isResizing: Boolean,
    quickPhotosActive: Boolean,
    isCompact: Boolean,
    onSelectPenSlot: (Int) -> Unit,
    onSelectTool: (EditorTool) -> Unit,
    onOpenQuickPhotos: () -> Unit,
    onOpenInsert: () -> Unit,
    onToggleFingerWrite: () -> Unit,
    onDragBy: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onScaleLive: (Float) -> Unit,
    onScaleEnd: () -> Unit,
    onToggleScalePopover: (String) -> Unit,
    onReportAnchorBounds: (String, Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = scaleFactor.coerceIn(0.72f, 1.35f)
    // Always keep all 5 pen slots reachable (bar scrolls cleanly in half-screen) so active pen never disappears
    val visibleSlots = state.preferences.penSlots
    var pinchScaleSnapshot by remember { mutableFloatStateOf(s) }
    pinchScaleSnapshot = s
    val currentOnDragBy by rememberUpdatedState(onDragBy)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnScaleLive by rememberUpdatedState(onScaleLive)
    val currentOnScaleEnd by rememberUpdatedState(onScaleEnd)
    val currentOnToggleScalePopover by rememberUpdatedState(onToggleScalePopover)

    GlassPillSurface(
        darkSurface = isDark,
        shape = RoundedCornerShape((26f * s).dp),
        shadowElevation = 14.dp,
        modifier = modifier.pointerInput(Unit) {
            // Two-finger pinch directly on the toolbar scales it smoothly without blocking single-finger button taps
            awaitEachGesture {
                var pinching = false
                do {
                    val event = awaitPointerEvent()
                    val pressedCount = event.changes.count { it.pressed }
                    if (pressedCount >= 2) {
                        val zoom = event.calculateZoom()
                        if (zoom != 1f && zoom.isFinite()) {
                            pinching = true
                            val next = (pinchScaleSnapshot * zoom).coerceIn(0.72f, 1.35f)
                            pinchScaleSnapshot = next
                            currentOnScaleLive(next)
                            event.changes.forEach { it.consume() }
                        }
                    }
                } while (event.changes.any { it.pressed })
                if (pinching) {
                    currentOnScaleEnd()
                }
            }
        }
    ) {
        val content: @Composable () -> Unit = {
            // Draggable iOS Liquid Glass Grab Handle (drag to move anywhere; tap for scale/orientation popover)
            Box(
                modifier = Modifier
                    .onGloballyPositioned { onReportAnchorBounds("scale_drag", it.boundsInRoot()) }
                    .size(width = (if (vertical) 36f else 28f * s).dp, height = (if (vertical) 28f * s else 36f * s).dp)
                    .clip(RoundedCornerShape((12f * s).dp))
                    .background(if (isDark) Color(0x1EFFFFFF) else Color(0x88FFFFFF))
                    .border(0.7.dp, if (isDark) Color(0x30FFFFFF) else Color(0xCCFFFFFF), RoundedCornerShape((12f * s).dp))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = { currentOnDragEnd() },
                            onDragCancel = { currentOnDragEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                currentOnDragBy(dragAmount.x, dragAmount.y)
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { currentOnToggleScalePopover("scale_drag") })
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.DragIndicator,
                    contentDescription = "拖动工具栏或点击调大小",
                    tint = if (isDark) Color(0xAAFFFFFF) else BoundlessColors.InkSecondary,
                    modifier = Modifier.size((18f * s).dp)
                )
            }

            visibleSlots.forEachIndexed { idx, slot ->
                val isSelected = state.activeTool == EditorTool.PEN && state.preferences.activePenSlotIndex == idx
                PenSlotButton(
                    colorArgb = slot.colorArgb,
                    brushType = slot.brushType,
                    width = slot.baseWidth,
                    selected = isSelected,
                    isDark = isDark,
                    scaleFactor = s,
                    modifier = Modifier.onGloballyPositioned { onReportAnchorBounds("pen_$idx", it.boundsInRoot()) },
                    onClick = { onSelectPenSlot(idx) }
                )
            }

            ToolDivider(vertical, isDark, s)

            ToolIconBtn(
                Icons.Rounded.AutoFixNormal, "橡皮", state.activeTool == EditorTool.ERASER, isDark, s,
                modifier = Modifier.onGloballyPositioned { onReportAnchorBounds("eraser", it.boundsInRoot()) }
            ) { onSelectTool(EditorTool.ERASER) }
            ToolIconBtn(
                Icons.Rounded.VisibilityOff, "遮挡胶带", state.activeTool == EditorTool.TAPE, isDark, s,
                modifier = Modifier.onGloballyPositioned { onReportAnchorBounds("tape", it.boundsInRoot()) }
            ) { onSelectTool(EditorTool.TAPE) }
            ToolIconBtn(
                Icons.Rounded.SelectAll, "框选/圈选", state.activeTool == EditorTool.LASSO, isDark, s,
                modifier = Modifier.onGloballyPositioned { onReportAnchorBounds("lasso", it.boundsInRoot()) }
            ) { onSelectTool(EditorTool.LASSO) }
            ToolIconBtn(Icons.Rounded.AutoAwesome, "图形", state.activeTool == EditorTool.SHAPE, isDark, s) { onSelectTool(EditorTool.SHAPE) }
            ToolIconBtn(Icons.Rounded.Hub, "连线", state.activeTool == EditorTool.CONNECTOR, isDark, s) { onSelectTool(EditorTool.CONNECTOR) }
            ToolIconBtn(Icons.Rounded.TextFields, "文本", state.activeTool == EditorTool.TEXT, isDark, s) { onSelectTool(EditorTool.TEXT) }
            ToolIconBtn(Icons.AutoMirrored.Rounded.StickyNote2, "便签", state.activeTool == EditorTool.STICKY, isDark, s) { onSelectTool(EditorTool.STICKY) }
            if (!isCompact) {
                ToolIconBtn(Icons.Rounded.CropFree, "画板", state.activeTool == EditorTool.FRAME, isDark, s) { onSelectTool(EditorTool.FRAME) }
            }
            ToolIconBtn(
                Icons.Rounded.PhotoLibrary, "快捷插图", quickPhotosActive, isDark, s,
                modifier = Modifier.onGloballyPositioned { onReportAnchorBounds("photos", it.boundsInRoot()) },
                onClick = onOpenQuickPhotos
            )
            ToolIconBtn(Icons.Rounded.Add, "插入", false, isDark, s, onClick = onOpenInsert)
            ToolIconBtn(Icons.Rounded.PanTool, "抓手", state.activeTool == EditorTool.HAND, isDark, s) { onSelectTool(EditorTool.HAND) }

            ToolDivider(vertical, isDark, s)

            if (!vertical && !isCompact) {
                val stylusOnlyMode = !state.preferences.fingerWritingEnabled
                val pillBg = if (stylusOnlyMode) BoundlessColors.StarSeaBlue.copy(alpha = if (isDark) 0.34f else 0.16f)
                else if (isDark) Color(0x1CFFFFFF) else Color(0x88FFFFFF)
                val pillFg = if (stylusOnlyMode) BoundlessColors.StarSeaBlue else if (isDark) Color(0xFFEAECEF) else BoundlessColors.InkPrimary
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape((14f * s).dp))
                        .background(pillBg)
                        .border(
                            0.8.dp,
                            if (stylusOnlyMode) BoundlessColors.StarSeaBlue.copy(alpha = 0.45f) else if (isDark) Color(0x28FFFFFF) else Color(0xCCFFFFFF),
                            RoundedCornerShape((14f * s).dp)
                        )
                        .liquidBounceClickable(onClick = onToggleFingerWrite)
                        .padding(horizontal = (10f * s).dp, vertical = (7f * s).dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((4f * s).dp)
                ) {
                    Icon(
                        imageVector = if (stylusOnlyMode) Icons.Rounded.DoNotTouch else Icons.Rounded.TouchApp,
                        contentDescription = null,
                        tint = pillFg,
                        modifier = Modifier.size((15f * s).dp)
                    )
                    Text(
                        text = if (stylusOnlyMode) "笔写手滑" else "手指可写",
                        fontSize = (11.5f * s).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = pillFg
                    )
                }
            } else {
                ToolIconBtn(
                    icon = if (state.preferences.fingerWritingEnabled) Icons.Rounded.TouchApp else Icons.Rounded.DoNotTouch,
                    label = if (state.preferences.fingerWritingEnabled) "手指可写" else "笔写手滑",
                    selected = !state.preferences.fingerWritingEnabled,
                    isDark = isDark,
                    scaleFactor = s,
                    onClick = onToggleFingerWrite
                )
            }

            // Drag-to-Scale / Tap-for-Scale-Popover Resize Handle
            var dragScaleAccum by remember { mutableFloatStateOf(s) }
            Box(
                modifier = Modifier
                    .onGloballyPositioned { onReportAnchorBounds("scale_resize", it.boundsInRoot()) }
                    .size(width = (if (isResizing) 46f else 32f * s).dp, height = (34f * s).dp)
                    .clip(RoundedCornerShape((12f * s).dp))
                    .background(
                        if (isResizing) BoundlessColors.StarSeaBlue.copy(alpha = 0.22f)
                        else if (isDark) Color(0x1EFFFFFF) else Color(0x88FFFFFF)
                    )
                    .border(
                        0.7.dp,
                        if (isResizing) BoundlessColors.StarSeaBlue else if (isDark) Color(0x30FFFFFF) else Color(0xCCFFFFFF),
                        RoundedCornerShape((12f * s).dp)
                    )
                    .pointerInput(vertical) {
                        detectDragGestures(
                            onDragStart = { dragScaleAccum = pinchScaleSnapshot },
                            onDragEnd = { currentOnScaleEnd() },
                            onDragCancel = { currentOnScaleEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val delta = if (vertical) dragAmount.y else dragAmount.x
                                dragScaleAccum = (dragScaleAccum + delta / 260f).coerceIn(0.72f, 1.35f)
                                currentOnScaleLive(dragScaleAccum)
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { currentOnToggleScalePopover("scale_resize") })
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isResizing) {
                    Text(
                        text = "${(s * 100).roundToInt()}%",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = BoundlessColors.StarSeaBlue
                    )
                } else {
                    Icon(
                        Icons.Rounded.OpenInFull,
                        contentDescription = "拖动缩放工具栏",
                        tint = if (isDark) Color(0xAAFFFFFF) else BoundlessColors.InkSecondary,
                        modifier = Modifier.size((15f * s).dp)
                    )
                }
            }
        }

        if (vertical) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = (7f * s).dp, vertical = (9f * s).dp),
                verticalArrangement = Arrangement.spacedBy((4f * s).dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) { content() }
        } else {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = (9f * s).dp, vertical = (6f * s).dp),
                horizontalArrangement = Arrangement.spacedBy((4f * s).dp),
                verticalAlignment = Alignment.CenterVertically
            ) { content() }
        }
    }
}

@Composable
private fun PhoneBottomToolDock(
    state: AppUiState,
    isDark: Boolean,
    collapsed: Boolean,
    quickPhotosActive: Boolean,
    onSelectPenSlot: (Int) -> Unit,
    onSelectTool: (EditorTool) -> Unit,
    onOpenQuickPhotos: () -> Unit,
    onOpenInsert: () -> Unit,
    onToggleFingerWrite: () -> Unit,
    onToggleCollapsed: () -> Unit,
    onReportAnchorBounds: (String, Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val fg = if (isDark) Color(0xFFF2F4F8) else BoundlessColors.InkPrimary
    if (collapsed) {
        GlassPillSurface(
            darkSurface = isDark,
            shape = RoundedCornerShape(22.dp),
            shadowElevation = 12.dp,
            modifier = modifier.liquidBounceClickable(onClick = onToggleCollapsed)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.Rounded.Draw, contentDescription = null, tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(16.dp))
                Text("工具栏", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg)
                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "展开工具栏", tint = fg, modifier = Modifier.size(16.dp))
            }
        }
        return
    }

    val s = 0.92f
    GlassPillSurface(
        darkSurface = isDark,
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 14.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 7.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isDark) Color(0x1EFFFFFF) else Color(0x88FFFFFF))
                    .liquidBounceClickable(onClick = onToggleCollapsed),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "收起工具栏", tint = fg, modifier = Modifier.size(18.dp))
            }

            state.preferences.penSlots.forEachIndexed { idx, slot ->
                val isSelected = state.activeTool == EditorTool.PEN && state.preferences.activePenSlotIndex == idx
                PenSlotButton(
                    colorArgb = slot.colorArgb,
                    brushType = slot.brushType,
                    width = slot.baseWidth,
                    selected = isSelected,
                    isDark = isDark,
                    scaleFactor = s,
                    modifier = Modifier.onGloballyPositioned { onReportAnchorBounds("pen_$idx", it.boundsInRoot()) },
                    onClick = { onSelectPenSlot(idx) }
                )
            }

            ToolDivider(vertical = false, isDark = isDark, scaleFactor = s)

            ToolIconBtn(
                Icons.Rounded.AutoFixNormal, "橡皮", state.activeTool == EditorTool.ERASER, isDark, s,
                modifier = Modifier.onGloballyPositioned { onReportAnchorBounds("eraser", it.boundsInRoot()) }
            ) { onSelectTool(EditorTool.ERASER) }
            ToolIconBtn(
                Icons.Rounded.SelectAll, "框选/圈选", state.activeTool == EditorTool.LASSO, isDark, s,
                modifier = Modifier.onGloballyPositioned { onReportAnchorBounds("lasso", it.boundsInRoot()) }
            ) { onSelectTool(EditorTool.LASSO) }
            ToolIconBtn(
                Icons.Rounded.PhotoLibrary, "快捷插图", quickPhotosActive, isDark, s,
                modifier = Modifier.onGloballyPositioned { onReportAnchorBounds("photos", it.boundsInRoot()) },
                onClick = onOpenQuickPhotos
            )
            ToolIconBtn(Icons.Rounded.Add, "插入", false, isDark, s, onClick = onOpenInsert)

            val fingerOn = state.preferences.fingerWritingEnabled
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(13.dp))
                    .background(
                        if (fingerOn) BoundlessColors.StarSeaBlue.copy(alpha = if (isDark) 0.34f else 0.16f)
                        else if (isDark) Color(0x1EFFFFFF) else Color(0x88FFFFFF)
                    )
                    .border(
                        0.8.dp,
                        if (fingerOn) BoundlessColors.StarSeaBlue.copy(alpha = 0.45f)
                        else if (isDark) Color(0x28FFFFFF) else Color(0xCCFFFFFF),
                        RoundedCornerShape(13.dp)
                    )
                    .liquidBounceClickable(onClick = onToggleFingerWrite)
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = if (fingerOn) Icons.Rounded.TouchApp else Icons.Rounded.DoNotTouch,
                    contentDescription = null,
                    tint = if (fingerOn) BoundlessColors.StarSeaBlue else fg,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (fingerOn) "手写" else "滑屏",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (fingerOn) BoundlessColors.StarSeaBlue else fg
                )
            }

            ToolDivider(vertical = false, isDark = isDark, scaleFactor = s)

            ToolIconBtn(
                Icons.Rounded.VisibilityOff, "遮挡胶带", state.activeTool == EditorTool.TAPE, isDark, s,
                modifier = Modifier.onGloballyPositioned { onReportAnchorBounds("tape", it.boundsInRoot()) }
            ) { onSelectTool(EditorTool.TAPE) }
            ToolIconBtn(Icons.Rounded.AutoAwesome, "图形", state.activeTool == EditorTool.SHAPE, isDark, s) { onSelectTool(EditorTool.SHAPE) }
            ToolIconBtn(Icons.Rounded.TextFields, "文本", state.activeTool == EditorTool.TEXT, isDark, s) { onSelectTool(EditorTool.TEXT) }
            ToolIconBtn(Icons.AutoMirrored.Rounded.StickyNote2, "便签", state.activeTool == EditorTool.STICKY, isDark, s) { onSelectTool(EditorTool.STICKY) }
            ToolIconBtn(Icons.Rounded.Hub, "连线", state.activeTool == EditorTool.CONNECTOR, isDark, s) { onSelectTool(EditorTool.CONNECTOR) }
            ToolIconBtn(Icons.Rounded.PanTool, "抓手", state.activeTool == EditorTool.HAND, isDark, s) { onSelectTool(EditorTool.HAND) }
        }
    }
}

@Composable
private fun ToolbarScalePopover(
    scale: Float,
    vertical: Boolean,
    darkSurface: Boolean,
    onScaleChange: (Float) -> Unit,
    onToggleVertical: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val subFg = if (darkSurface) Color(0xFF9AA3B2) else BoundlessColors.InkSecondary
    val dividerColor = if (darkSurface) Color(0x26FFFFFF) else Color(0x180F172A)

    GlassPillSurface(
        darkSurface = darkSurface,
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 14.dp,
        tintBoost = 1.08f,
        modifier = modifier
            .widthIn(max = 244.dp)
            .fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("缩放", fontSize = 11.sp, color = subFg)
                Slider(
                    value = scale.coerceIn(0.72f, 1.35f),
                    onValueChange = onScaleChange,
                    valueRange = 0.72f..1.35f,
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                )
                Text(
                    text = "${(scale * 100).roundToInt()}%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BoundlessColors.StarSeaBlue
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                CompactOptionPill("紧凑 82%", scale < 0.88f, darkSurface, { onScaleChange(0.82f) }, Modifier.weight(1f))
                CompactOptionPill("标准 100%", scale in 0.92f..1.08f, darkSurface, { onScaleChange(1.0f) }, Modifier.weight(1f))
                CompactOptionPill("放大 120%", scale > 1.12f, darkSurface, { onScaleChange(1.20f) }, Modifier.weight(1f))
            }

            HorizontalDivider(color = dividerColor)

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                CompactOptionPill(
                    label = if (vertical) "切换横排" else "切换竖排",
                    selected = vertical,
                    darkSurface = darkSurface,
                    onClick = { onToggleVertical(); onDismiss() },
                    modifier = Modifier.weight(1f)
                )
                CompactOptionPill(
                    label = "恢复默认",
                    selected = false,
                    darkSurface = darkSurface,
                    onClick = onReset,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PenSlotButton(
    colorArgb: Int,
    brushType: BrushType,
    width: Float,
    selected: Boolean,
    isDark: Boolean,
    scaleFactor: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = when {
        selected && isDark -> Color(0x38FFFFFF)
        selected && !isDark -> Color(0xDBFFFFFF)
        else -> Color.Transparent
    }
    val borderColor = when {
        selected && isDark -> Color(0x55FFFFFF)
        selected && !isDark -> Color(0xF5FFFFFF)
        else -> Color.Transparent
    }
    val r = (colorArgb shr 16) and 0xFF
    val g = (colorArgb shr 8) and 0xFF
    val b = colorArgb and 0xFF
    val luminance = 0.299f * r + 0.587f * g + 0.114f * b
    val onDotTint = if (luminance > 186f) Color(0xFF1E293B) else Color.White
    val swatchBorder = if (selected) BoundlessColors.StarSeaBlue else if (isDark) Color(0x55FFFFFF) else Color(0x33000000)

    Box(
        modifier = modifier
            .size((38f * scaleFactor).dp)
            .clip(RoundedCornerShape((14f * scaleFactor).dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape((14f * scaleFactor).dp))
            .liquidBounceClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        when (brushType) {
            BrushType.HIGHLIGHTER -> {
                // Wide translucent rounded chisel swatch clearly distinct from round ink pens
                val barW = ((width.coerceIn(10f, 36f) * 0.22f + 16f).coerceIn(17f, 24f) * scaleFactor).dp
                val barH = (12.5f * scaleFactor).dp
                Box(
                    modifier = Modifier
                        .size(width = barW, height = barH)
                        .clip(RoundedCornerShape((4.5f * scaleFactor).dp))
                        .background(Color(colorArgb).copy(alpha = 0.72f))
                        .border(if (selected) 2.dp else 1.dp, swatchBorder, RoundedCornerShape((4.5f * scaleFactor).dp))
                )
            }
            BrushType.LASER -> {
                val outerSize = (22f * scaleFactor).dp
                Box(
                    modifier = Modifier
                        .size(outerSize)
                        .clip(CircleShape)
                        .background(Color(0x38EF4444))
                        .border(if (selected) 2.dp else 1.2.dp, if (selected) BoundlessColors.StarSeaBlue else Color(0xCCEF4444), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size((14f * scaleFactor).dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Gesture,
                            contentDescription = brushType.displayName,
                            tint = Color.White,
                            modifier = Modifier.size((9.5f * scaleFactor).dp)
                        )
                    }
                }
            }
            BrushType.FOUNTAIN_PEN -> {
                val dotSize = ((width.coerceIn(2f, 18f) * 0.42f + 14.5f).coerceIn(15.5f, 22f) * scaleFactor).dp
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(Color(colorArgb))
                        .border(if (selected) 2.dp else 1.dp, swatchBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = brushType.displayName,
                        tint = onDotTint,
                        modifier = Modifier.size((10f * scaleFactor).dp)
                    )
                }
            }
            BrushType.PENCIL -> {
                val dotSize = ((width.coerceIn(2f, 18f) * 0.42f + 14.5f).coerceIn(15.5f, 22f) * scaleFactor).dp
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(Color(colorArgb).copy(alpha = 0.85f))
                        .border(if (selected) 2.dp else 1.dp, swatchBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Draw,
                        contentDescription = brushType.displayName,
                        tint = onDotTint,
                        modifier = Modifier.size((10f * scaleFactor).dp)
                    )
                }
            }
            BrushType.BALLPOINT -> {
                val dotSize = ((width.coerceIn(2f, 18f) * 0.48f + 11.5f).coerceIn(12.5f, 21f) * scaleFactor).dp
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(Color(colorArgb))
                        .border(if (selected) 2.dp else 1.dp, swatchBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    // Subtle metallic roller-tip highlight distinguishes Ballpoint from Fountain Pen
                    Box(
                        modifier = Modifier
                            .size((4.5f * scaleFactor).dp)
                            .clip(CircleShape)
                            .background(onDotTint.copy(alpha = 0.85f))
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolIconBtn(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    isDark: Boolean,
    scaleFactor: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = when {
        selected && isDark -> BoundlessColors.StarSeaBlue.copy(alpha = 0.36f)
        selected && !isDark -> Color(0xDBFFFFFF)
        else -> Color.Transparent
    }
    val borderColor = when {
        selected && isDark -> BoundlessColors.StarSeaBlue.copy(alpha = 0.65f)
        selected && !isDark -> Color(0xF5FFFFFF)
        else -> Color.Transparent
    }
    val tint = when {
        selected -> BoundlessColors.StarSeaBlue
        isDark -> Color(0xFFEAECEF)
        else -> BoundlessColors.InkPrimary
    }
    Box(
        modifier = modifier
            .size((38f * scaleFactor).dp)
            .clip(RoundedCornerShape((14f * scaleFactor).dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape((14f * scaleFactor).dp))
            .liquidBounceClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size((20f * scaleFactor).dp))
    }
}

@Composable
private fun ToolDivider(vertical: Boolean, isDark: Boolean, scaleFactor: Float) {
    val c = if (isDark) Color(0x2EFFFFFF) else Color(0x1E0F172A)
    if (vertical) Box(modifier = Modifier.width((24f * scaleFactor).dp).height(1.dp).background(c))
    else Box(modifier = Modifier.width(1.dp).height((24f * scaleFactor).dp).background(c))
}

@Composable
private fun SelectedCardActionPill(
    isTextBox: Boolean,
    fontSizeSp: Int?,
    locked: Boolean,
    darkSurface: Boolean,
    onEdit: () -> Unit,
    onDecreaseFont: () -> Unit,
    onIncreaseFont: () -> Unit,
    onToggleLock: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fg = if (darkSurface) Color(0xFFF2F4F8) else BoundlessColors.InkPrimary
    val dividerColor = if (darkSurface) Color(0x2EFFFFFF) else Color(0x1E0F172A)

    GlassPillSurface(
        darkSurface = darkSurface,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 12.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(BoundlessColors.StarSeaBlue.copy(alpha = if (darkSurface) 0.30f else 0.14f))
                    .border(1.dp, BoundlessColors.StarSeaBlue.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .liquidBounceClickable(onClick = onEdit)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = "编辑内容", tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(15.dp))
                Text(
                    text = if (isTextBox) "编辑文本" else "编辑便签",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BoundlessColors.StarSeaBlue
                )
            }

            if (isTextBox && fontSizeSp != null) {
                Box(modifier = Modifier.width(1.dp).height(20.dp).background(dividerColor))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (darkSurface) Color(0x1EFFFFFF) else Color(0x88FFFFFF))
                        .liquidBounceClickable(onClick = onDecreaseFont)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("A-", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = fg)
                }
                Text("${fontSizeSp}", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = fg, modifier = Modifier.padding(horizontal = 2.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (darkSurface) Color(0x1EFFFFFF) else Color(0x88FFFFFF))
                        .liquidBounceClickable(onClick = onIncreaseFont)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("A+", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = fg)
                }
            }

            Box(modifier = Modifier.width(1.dp).height(20.dp).background(dividerColor))

            IconButton(onClick = onToggleLock, modifier = Modifier.size(34.dp)) {
                Icon(
                    if (locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    contentDescription = if (locked) "解锁卡片" else "锁定位置",
                    tint = if (locked) BoundlessColors.StarSeaBlue else fg,
                    modifier = Modifier.size(18.dp)
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(BoundlessColors.DangerRed.copy(alpha = if (darkSurface) 0.24f else 0.12f))
                    .border(1.dp, BoundlessColors.DangerRed.copy(alpha = 0.36f), RoundedCornerShape(14.dp))
                    .liquidBounceClickable(onClick = onDelete)
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = "删除", tint = BoundlessColors.DangerRed, modifier = Modifier.size(15.dp))
                Text("删除", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.DangerRed)
            }

            Box(modifier = Modifier.width(1.dp).height(20.dp).background(dividerColor))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (darkSurface) Color(0x22FFFFFF) else Color(0x99FFFFFF))
                    .liquidBounceClickable(onClick = onDone)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "完成", tint = fg, modifier = Modifier.size(15.dp))
                Text("完成", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg)
            }
        }
    }
}

@Composable
private fun SelectedImageActionPill(
    image: ImageItem,
    isCropping: Boolean,
    isCompact: Boolean,
    darkSurface: Boolean,
    onStartCrop: () -> Unit,
    onConfirmCrop: () -> Unit,
    onCancelCrop: () -> Unit,
    onResetCrop: () -> Unit,
    onRotate90: () -> Unit,
    onToggleLock: () -> Unit,
    onOpenProps: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fg = if (darkSurface) Color(0xFFF2F4F8) else BoundlessColors.InkPrimary
    val mutedFg = if (darkSurface) Color(0xFF9BA3B4) else BoundlessColors.InkSecondary
    val dividerColor = if (darkSurface) Color(0x2EFFFFFF) else Color(0x1E0F172A)
    val hasPartialCrop = image.cropLeft > 0.001f || image.cropTop > 0.001f ||
        image.cropRight < 0.999f || image.cropBottom < 0.999f

    GlassPillSurface(
        darkSurface = darkSurface,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 12.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isCropping) {
                if (!isCompact) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Crop,
                            contentDescription = null,
                            tint = BoundlessColors.StarSeaBlue,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "拖动 8 个点自由选区",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = mutedFg
                        )
                    }
                    Box(modifier = Modifier.width(1.dp).height(20.dp).background(dividerColor))
                }
                if (hasPartialCrop) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (darkSurface) Color(0x1EFFFFFF) else Color(0x88FFFFFF))
                            .liquidBounceClickable(onClick = onResetCrop)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("还原全图", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg)
                    }
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (darkSurface) Color(0x1EFFFFFF) else Color(0x88FFFFFF))
                        .liquidBounceClickable(onClick = onCancelCrop)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "取消裁剪", tint = mutedFg, modifier = Modifier.size(15.dp))
                    Text("取消", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(BoundlessColors.StarSeaBlue)
                        .liquidBounceClickable(onClick = onConfirmCrop)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "确认裁剪", tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("确认裁剪", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            } else {
                if (!image.locked) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(BoundlessColors.StarSeaBlue.copy(alpha = if (darkSurface) 0.30f else 0.14f))
                            .border(
                                1.dp,
                                BoundlessColors.StarSeaBlue.copy(alpha = 0.45f),
                                RoundedCornerShape(14.dp)
                            )
                            .liquidBounceClickable(onClick = onStartCrop)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Crop,
                            contentDescription = "矩形裁剪",
                            tint = BoundlessColors.StarSeaBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "矩形裁剪",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = BoundlessColors.StarSeaBlue
                        )
                    }
                    Box(modifier = Modifier.width(1.dp).height(20.dp).background(dividerColor))
                    IconButton(onClick = onRotate90, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "旋转 90°", tint = fg, modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(onClick = onToggleLock, modifier = Modifier.size(34.dp)) {
                    Icon(
                        if (image.locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = if (image.locked) "解锁图片" else "置底锁定",
                        tint = if (image.locked) BoundlessColors.StarSeaBlue else fg,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onOpenProps, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Tune, contentDescription = "图片属性", tint = fg, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Delete, contentDescription = "删除图片", tint = BoundlessColors.DangerRed, modifier = Modifier.size(18.dp))
                }
                Box(modifier = Modifier.width(1.dp).height(20.dp).background(dividerColor))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (darkSurface) Color(0x22FFFFFF) else Color(0x99FFFFFF))
                        .liquidBounceClickable(onClick = onDone)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "完成选图", tint = fg, modifier = Modifier.size(15.dp))
                    Text("完成", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg)
                }
            }
        }
    }
}

@Composable
private fun LassoModeBar(
    lassoMode: LassoMode,
    isPaged: Boolean,
    hasMultiPages: Boolean,
    isCompact: Boolean,
    darkSurface: Boolean,
    onSelectMode: (LassoMode) -> Unit,
    onSelectAllCurrent: () -> Unit,
    onSelectAllWholeDoc: () -> Unit,
    onExitLasso: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fg = if (darkSurface) Color(0xFFF2F4F8) else BoundlessColors.InkPrimary
    val mutedFg = if (darkSurface) Color(0xFF9BA3B4) else BoundlessColors.InkSecondary
    val dividerColor = if (darkSurface) Color(0x2EFFFFFF) else Color(0x1E0F172A)

    GlassPillSurface(
        darkSurface = darkSurface,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 10.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            val freeActive = lassoMode == LassoMode.FREEFORM
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (freeActive) BoundlessColors.StarSeaBlue else Color.Transparent)
                    .border(
                        1.dp,
                        if (freeActive) BoundlessColors.StarSeaBlue else dividerColor,
                        RoundedCornerShape(14.dp)
                    )
                    .liquidBounceClickable { onSelectMode(LassoMode.FREEFORM) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Rounded.Gesture,
                    contentDescription = "自由圈选",
                    tint = if (freeActive) Color.White else fg,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    "自由圈选",
                    fontSize = 12.sp,
                    fontWeight = if (freeActive) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (freeActive) Color.White else fg
                )
            }

            val rectActive = lassoMode == LassoMode.RECTANGLE
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (rectActive) BoundlessColors.StarSeaBlue else Color.Transparent)
                    .border(
                        1.dp,
                        if (rectActive) BoundlessColors.StarSeaBlue else dividerColor,
                        RoundedCornerShape(14.dp)
                    )
                    .liquidBounceClickable { onSelectMode(LassoMode.RECTANGLE) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Rounded.SelectAll,
                    contentDescription = "矩形框选",
                    tint = if (rectActive) Color.White else fg,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    "矩形框选",
                    fontSize = 12.sp,
                    fontWeight = if (rectActive) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (rectActive) Color.White else fg
                )
            }

            Box(modifier = Modifier.width(1.dp).height(20.dp).background(dividerColor))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(BoundlessColors.StarSeaBlue.copy(alpha = if (darkSurface) 0.28f else 0.13f))
                    .border(1.dp, BoundlessColors.StarSeaBlue.copy(alpha = 0.40f), RoundedCornerShape(14.dp))
                    .liquidBounceClickable(onClick = onSelectAllCurrent)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Rounded.DoneAll,
                    contentDescription = "一键全选",
                    tint = BoundlessColors.StarSeaBlue,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (isPaged) "一键全选本页" else "一键全选笔记",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BoundlessColors.StarSeaBlue
                )
            }

            if (hasMultiPages && !isCompact) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (darkSurface) Color(0x1EFFFFFF) else Color(0x88FFFFFF))
                        .liquidBounceClickable(onClick = onSelectAllWholeDoc)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("全选整篇", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg)
                }
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (darkSurface) Color(0x1EFFFFFF) else Color(0x88FFFFFF))
                    .liquidBounceClickable(onClick = onExitLasso)
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "退出框选", tint = mutedFg, modifier = Modifier.size(14.dp))
                Text("退出", fontSize = 12.sp, color = fg)
            }
        }
    }
}

@Composable
private fun LassoActionPill(
    count: Int,
    isCompact: Boolean,
    darkSurface: Boolean,
    showRecolorMenu: Boolean,
    onToggleRecolor: () -> Unit,
    onRecolor: (Int) -> Unit,
    onDuplicate: () -> Unit,
    onScaleDown: () -> Unit,
    onScaleUp: () -> Unit,
    onRotate: () -> Unit,
    onPackFrame: () -> Unit,
    onSaveSticker: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fg = if (darkSurface) Color.White else BoundlessColors.InkPrimary
    GlassPillSurface(darkSurface = darkSurface, shape = RoundedCornerShape(20.dp), modifier = modifier) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = if (isCompact) "已选 $count 项" else "已选 $count 项 · 拖框移动 · 拖角缩放",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = BoundlessColors.StarSeaBlue,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Box {
                IconButton(onClick = onToggleRecolor, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Palette, contentDescription = "改色", tint = fg, modifier = Modifier.size(19.dp))
                }
                DropdownMenu(expanded = showRecolorMenu, onDismissRequest = onToggleRecolor) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PresetPalette.inkColors.forEach { argb ->
                            Box(modifier = Modifier.size(26.dp).clip(CircleShape).background(Color(argb)).clickable { onRecolor(argb) })
                        }
                    }
                }
            }
            IconButton(onClick = onDuplicate, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ContentCopy, contentDescription = "复制", tint = fg, modifier = Modifier.size(19.dp)) }
            IconButton(onClick = onScaleDown, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ZoomOut, contentDescription = "缩小", tint = fg, modifier = Modifier.size(19.dp)) }
            IconButton(onClick = onScaleUp, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ZoomIn, contentDescription = "放大", tint = fg, modifier = Modifier.size(19.dp)) }
            IconButton(onClick = onRotate, modifier = Modifier.size(36.dp)) { Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "旋转", tint = fg, modifier = Modifier.size(19.dp)) }
            IconButton(onClick = onPackFrame, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.CropFree, contentDescription = "打包画板", tint = fg, modifier = Modifier.size(19.dp)) }
            IconButton(onClick = onSaveSticker, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.SaveAlt, contentDescription = "存贴纸", tint = fg, modifier = Modifier.size(19.dp)) }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Delete, contentDescription = "删除", tint = BoundlessColors.DangerRed, modifier = Modifier.size(19.dp)) }
            Row(
                modifier = Modifier
                    .padding(start = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (darkSurface) Color(0x22FFFFFF) else Color(0x99FFFFFF))
                    .liquidBounceClickable(onClick = onDone)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "完成移动", tint = fg, modifier = Modifier.size(15.dp))
                Text("完成", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg)
            }
        }
    }
}

@Composable
private fun SimpleNamePromptDialog(
    title: String,
    placeholder: String,
    initialValue: String = "",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember(title, initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = { OutlinedTextField(value = input, onValueChange = { input = it }, singleLine = true, placeholder = { Text(placeholder) }) },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        confirmButton = { TextButton(onClick = { onConfirm(input) }) { Text("确定") } }
    )
}
