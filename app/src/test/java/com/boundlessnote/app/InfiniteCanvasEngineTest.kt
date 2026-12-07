package com.boundlessnote.app

import com.boundlessnote.app.data.NoteRepository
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
import com.boundlessnote.app.engine.SmartColorMapper
import com.boundlessnote.app.engine.StrokeDecimator
import com.boundlessnote.app.engine.StrokeSmoother
import com.boundlessnote.app.engine.TapeEngine
import com.boundlessnote.app.engine.TiledCanvasRenderer
import com.boundlessnote.app.engine.TouchIntent
import com.boundlessnote.app.engine.UndoRedoManager
import com.boundlessnote.app.engine.Vec2
import com.boundlessnote.app.engine.ViewportTransform
import com.boundlessnote.app.model.AppPreferences
import com.boundlessnote.app.model.BASE_LAYER_ID
import com.boundlessnote.app.model.BrushType
import com.boundlessnote.app.model.ConnectorItem
import com.boundlessnote.app.model.ConnectorStyle
import com.boundlessnote.app.model.DEFAULT_LAYER_ID
import com.boundlessnote.app.model.EditorTool
import com.boundlessnote.app.model.EraserMode
import com.boundlessnote.app.model.GridPattern
import com.boundlessnote.app.model.ImageItem
import com.boundlessnote.app.model.LassoMode
import com.boundlessnote.app.model.LayerItem
import com.boundlessnote.app.model.NoteDocument
import com.boundlessnote.app.model.NoteMode
import com.boundlessnote.app.model.NoteSortMode
import com.boundlessnote.app.model.PagePreset
import com.boundlessnote.app.model.PaperBackground
import com.boundlessnote.app.model.RecognizedShapeType
import com.boundlessnote.app.model.RulerState
import com.boundlessnote.app.model.SearchHitKind
import com.boundlessnote.app.model.StickyNoteItem
import com.boundlessnote.app.model.Stroke
import com.boundlessnote.app.model.StrokePoint
import com.boundlessnote.app.model.TapeStroke
import com.boundlessnote.app.model.TextBoxItem
import com.boundlessnote.app.model.WorldRect
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class InfiniteCanvasEngineTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun viewportZoomPreservesPivotAndClampsScale() {
        val vp = ViewportTransform(tx = 120.0, ty = -40.0, scale = 1.0)
        val pivotSx = 640f
        val pivotSy = 400f
        val worldBeforeX = vp.screenToWorldX(pivotSx)
        val worldBeforeY = vp.screenToWorldY(pivotSy)

        vp.zoomAt(2.5, pivotSx, pivotSy)
        assertEquals(2.5, vp.scale, 1e-4)
        assertEquals(worldBeforeX, vp.screenToWorldX(pivotSx), 1e-3f)
        assertEquals(worldBeforeY, vp.screenToWorldY(pivotSy), 1e-3f)

        vp.zoomAt(100.0, pivotSx, pivotSy)
        assertEquals(ViewportTransform.MAX_SCALE, vp.scale, 1e-4)

        vp.zoomAt(0.0001, pivotSx, pivotSy)
        assertEquals(ViewportTransform.MIN_SCALE, vp.scale, 1e-4)
    }

    @Test
    fun spatialIndexHandlesInfiniteNegativeAndLargeCoordinatesInOrder() {
        val index = InfiniteSpatialIndex<Stroke>(
            idSelector = { it.id },
            boundsSelector = { it.bounds }
        )

        val total = 10_000
        for (i in 0 until total) {
            val x = (i - 5000) * 100f
            val y = ((i % 7) - 3) * 100f
            val pts = listOf(StrokePoint(x, y), StrokePoint(x + 40f, y + 30f))
            index.insert(Stroke(id = "s_$i", points = pts, bounds = Stroke.computeBounds(pts, 4f)))
        }

        assertEquals(total, index.size)

        val queryRect = WorldRect(-250f, -250f, 350f, 350f)
        val hits = index.query(queryRect)
        assertTrue("Expected hits near origin", hits.isNotEmpty())
        assertTrue("Expected culling far below total", hits.size < 30)

        val expectedCount = (0 until total).count { i ->
            val x = (i - 5000) * 100f
            val y = ((i % 7) - 3) * 100f
            val b = Stroke.computeBounds(listOf(StrokePoint(x, y), StrokePoint(x + 40f, y + 30f)), 4f)
            b.intersects(queryRect)
        }
        assertEquals(expectedCount, hits.size)

        val farNegHits = index.query(WorldRect(-500_050f, -400f, -499_850f, 400f))
        assertTrue("Expected hits at far negative coordinates", farNegHits.isNotEmpty())

        val ids = hits.map { it.id.removePrefix("s_").toInt() }
        assertEquals(ids.sorted(), ids)

        val removedId = hits.first().id
        index.remove(removedId)
        assertFalse(index.query(queryRect).any { it.id == removedId })
    }

    @Test
    fun incrementalSpatialSyncReturnsLocalizedDirtyBoundsOnly() {
        val index = InfiniteSpatialIndex<Stroke>(
            idSelector = { it.id },
            boundsSelector = { it.bounds }
        )
        val initial = (0 until 500).map { i ->
            val pts = listOf(StrokePoint(i * 50f, 0f), StrokePoint(i * 50f + 20f, 20f))
            Stroke(id = "st_$i", points = pts, bounds = Stroke.computeBounds(pts, 4f))
        }
        index.rebuild(initial)

        // Append a single stroke far away: dirty rect must match ONLY that stroke's local bounds!
        val appendedPts = listOf(StrokePoint(80_000f, -12_000f), StrokePoint(80_060f, -11_940f))
        val appended = Stroke(id = "st_new", points = appendedPts, bounds = Stroke.computeBounds(appendedPts, 4f))
        val dirtyAppend = index.syncIncremental(initial + appended)

        assertEquals(501, index.size)
        assertTrue(dirtyAppend.width < 100f)
        assertTrue(dirtyAppend.contains(80_030f, -11_970f))
        assertEquals(1, index.query(WorldRect(79_900f, -12_100f, 80_200f, -11_800f)).size)

        // Remove 2 strokes: dirty rect covers only those 2 removed strokes
        val withoutTwo = initial.drop(2)
        val dirtyRemove = index.syncIncremental(withoutTwo)
        assertEquals(498, index.size)
        assertTrue(dirtyRemove.contains(10f, 10f))
    }

    @Test
    fun strokeDecimatorReducesCollinearPointsWhilePreservingCornersAndPressure() {
        // 100-point straight line with uniform pressure -> should compress dramatically
        val straight = (0..100).map { i -> StrokePoint(i * 4f, 100f, 0.5f, 0f, i * 8L) }
        val decimatedStraight = StrokeDecimator.decimate(straight, epsilonWorld = 0.65f)
        assertTrue("Expected >80% reduction on straight segment, got ${decimatedStraight.size}", decimatedStraight.size <= 5)
        assertEquals(straight.first().x, decimatedStraight.first().x, 1e-3f)
        assertEquals(straight.last().x, decimatedStraight.last().x, 1e-3f)

        // L-shape corner must preserve the corner vertex
        val cornerPts = (0..20).map { StrokePoint(it * 10f, 0f, 0.5f) } +
            (1..20).map { StrokePoint(200f, it * 10f, 0.5f) }
        val decimatedCorner = StrokeDecimator.decimate(cornerPts, epsilonWorld = 0.65f)
        assertTrue(decimatedCorner.any { abs(it.x - 200f) < 1f && abs(it.y) < 1f })
    }

    @Test
    fun compactStrokeSerializerShrinksJsonAndDecodesLegacyV1Format() {
        val pts = (0..60).map { i ->
            StrokePoint(i * 3.5f, i * 1.25f, 0.45f, 0.2f, 1_700_000_000_000L + i * 16L)
        }
        val stroke = Stroke(id = "s_compact", points = pts, bounds = Stroke.computeBounds(pts, 4f))
        val encoded = json.encodeToString(stroke)

        // Verify compact array format (no repeated "pressure" keys for every point)
        assertFalse("Compact serialization should not repeat object keys per point", encoded.contains("\"pressure\""))

        val decoded = json.decodeFromString<Stroke>(encoded)
        assertEquals(pts.size, decoded.points.size)
        assertEquals(pts.last().x, decoded.points.last().x, 0.02f)
        assertEquals(pts.last().timestamp, decoded.points.last().timestamp)

        // Verify backward compatibility with v1.0 object-array stroke JSON
        val legacyJson = """
            {
              "id": "legacy_1",
              "brushType": "FOUNTAIN_PEN",
              "colorArgb": -14736599,
              "baseWidth": 4.0,
              "points": [
                {"x": 10.5, "y": 20.5, "pressure": 0.6, "tilt": 0.1, "timestamp": 1000},
                {"x": 30.5, "y": 40.5, "pressure": 0.8, "tilt": 0.2, "timestamp": 1016}
              ],
              "bounds": {"minX": 4.5, "minY": 14.5, "maxX": 36.5, "maxY": 46.5}
            }
        """.trimIndent()
        val parsedLegacy = json.decodeFromString<Stroke>(legacyJson)
        assertEquals(2, parsedLegacy.points.size)
        assertEquals(30.5f, parsedLegacy.points[1].x, 1e-3f)
        assertEquals(DEFAULT_LAYER_ID, parsedLegacy.layerId)
    }

    @Test
    fun rulerSnapsAnglesAndProjectsPointsOntoRotatedEdge() {
        assertEquals(45f, RulerEngine.snapAngleDeg(43.2f), 1e-3f)
        assertEquals(90f, RulerEngine.snapAngleDeg(88.5f), 1e-3f)
        assertEquals(0f, RulerEngine.snapAngleDeg(-2.5f), 1e-3f)

        val ruler = RulerState(visible = true, centerX = 500f, centerY = 300f, angleDeg = 0f, lengthWorld = 400f)
        assertTrue(RulerEngine.hitTestRulerBody(500f, 300f, ruler))
        assertFalse(RulerEngine.hitTestRulerBody(500f, 420f, ruler))

        val side = RulerEngine.detectRulerEdgeSide(520f, 300f - RulerEngine.RULER_HALF_THICKNESS_WORLD - 5f, ruler)
        assertEquals(-1f, side)

        val projected = RulerEngine.projectOntoRulerEdge(550f, 250f, ruler, edgeSide = -1f, penOffset = 2f)
        assertEquals(550f, projected.x, 1e-3f)
        assertEquals(300f - RulerEngine.RULER_HALF_THICKNESS_WORLD - 2f, projected.y, 1e-3f)
    }

    @Test
    fun studyTapeHitTestsTogglesRevealAndRespectsLockedLayers() {
        val pts = listOf(StrokePoint(100f, 200f), StrokePoint(300f, 200f))
        val tape = TapeStroke(id = "t1", points = pts, width = 30f, revealed = false, layerId = DEFAULT_LAYER_ID)
        val lockedTape = TapeStroke(id = "t2", points = pts, width = 30f, revealed = false, layerId = BASE_LAYER_ID)

        assertNotNull(TapeEngine.hitTestTape(listOf(tape), 200f, 204f))
        assertNull(TapeEngine.hitTestTape(listOf(tape), 200f, 280f))

        val toggled = TapeEngine.toggleTapeReveal(listOf(tape), "t1")
        assertTrue(toggled.first().revealed)

        val (changed, remaining, _) = TapeEngine.eraseTapesAt(
            tapes = listOf(tape, lockedTape),
            x = 200f,
            y = 200f,
            prevX = 190f,
            prevY = 200f,
            eraserRadiusWorld = 18f,
            isLayerLocked = { it == BASE_LAYER_ID }
        )
        assertTrue(changed)
        assertEquals(1, remaining.size)
        assertEquals("t2", remaining.first().id)
    }

    @Test
    fun shapeRecognizerDetectsLineCircleRectangleTriangleAndArrow() {
        val linePts = (0..20).map { i -> StrokePoint(i * 12f, 50f + (i % 2) * 1.5f) }
        assertEquals(RecognizedShapeType.LINE, ShapeRecognizer.recognize(linePts)?.shapeType)

        val circlePts = (0..40).map { i ->
            val a = (i / 40.0) * 2.0 * PI
            StrokePoint((200 + 80 * cos(a)).toFloat(), (200 + 80 * sin(a)).toFloat())
        }
        assertEquals(RecognizedShapeType.CIRCLE, ShapeRecognizer.recognize(circlePts)?.shapeType)

        val rectPts = ArrayList<StrokePoint>()
        for (i in 0..10) rectPts.add(StrokePoint(0f + i * 20f, 0f))
        for (i in 1..10) rectPts.add(StrokePoint(200f, i * 12f))
        for (i in 1..10) rectPts.add(StrokePoint(200f - i * 20f, 120f))
        for (i in 1..10) rectPts.add(StrokePoint(0f, 120f - i * 12f))
        assertEquals(RecognizedShapeType.RECTANGLE, ShapeRecognizer.recognize(rectPts)?.shapeType)

        val triPts = ArrayList<StrokePoint>()
        val v1 = Vec2(100f, 0f)
        val v2 = Vec2(220f, 200f)
        val v3 = Vec2(0f, 200f)
        fun addEdge(a: Vec2, b: Vec2) {
            for (i in 0..10) {
                val t = i / 10f
                triPts.add(StrokePoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
            }
        }
        addEdge(v1, v2)
        addEdge(v2, v3)
        addEdge(v3, v1)
        assertEquals(RecognizedShapeType.TRIANGLE, ShapeRecognizer.recognize(triPts)?.shapeType)

        val arrowPts = ArrayList<StrokePoint>()
        for (i in 0..15) arrowPts.add(StrokePoint(i * 15f, 100f))
        arrowPts.add(StrokePoint(210f, 82f))
        arrowPts.add(StrokePoint(195f, 70f))
        assertEquals(RecognizedShapeType.ARROW, ShapeRecognizer.recognize(arrowPts)?.shapeType)

        val wavePts = (0..30).map { i -> StrokePoint(i * 10f, 100f + (sin(i * 0.8) * 35.0).toFloat()) }
        assertNull(ShapeRecognizer.recognize(wavePts))
    }

    @Test
    fun smartColorMapperInvertsBlackInkOnDarkPaperAndPreservesLightPaper() {
        val blackInk = 0xFF1F2329.toInt()
        assertEquals(
            blackInk,
            SmartColorMapper.mapStrokeColorForDisplay(blackInk, isDarkPaper = false, enabled = true, BrushType.FOUNTAIN_PEN)
        )

        val mappedDark = SmartColorMapper.mapStrokeColorForDisplay(blackInk, isDarkPaper = true, enabled = true, BrushType.FOUNTAIN_PEN)
        val r = (mappedDark ushr 16) and 0xFF
        val g = (mappedDark ushr 8) and 0xFF
        val b = mappedDark and 0xFF
        assertTrue("Dark ink should become bright soft white on dark paper, got ($r,$g,$b)", r > 195 && g > 195 && b > 195)
    }

    @Test
    fun eraserSupportsStrokeHighlighterOnlyPixelSplittingAndLayerLock() {
        val penPts = (0..20).map { i -> StrokePoint(i * 10f, 50f) }
        val penStroke = Stroke(id = "pen1", brushType = BrushType.FOUNTAIN_PEN, baseWidth = 4f, points = penPts, bounds = Stroke.computeBounds(penPts, 6f), layerId = DEFAULT_LAYER_ID)
        val lockedStroke = Stroke(id = "locked1", brushType = BrushType.FOUNTAIN_PEN, baseWidth = 4f, points = penPts, bounds = Stroke.computeBounds(penPts, 6f), layerId = BASE_LAYER_ID)
        val hlPts = (0..20).map { i -> StrokePoint(i * 10f, 50f) }
        val hlStroke = Stroke(id = "hl1", brushType = BrushType.HIGHLIGHTER, baseWidth = 20f, points = hlPts, bounds = Stroke.computeBounds(hlPts, 22f))

        val hlOnly = EraserEngine.eraseAt(listOf(penStroke, hlStroke), 100f, 50f, 95f, 50f, 15f, EraserMode.HIGHLIGHTER_ONLY)
        assertTrue(hlOnly.changed)
        assertEquals(1, hlOnly.strokes.size)
        assertEquals("pen1", hlOnly.strokes.first().id)

        val pixelSplit = EraserEngine.eraseAt(listOf(penStroke), 100f, 50f, 100f, 50f, 18f, EraserMode.PIXEL)
        assertTrue(pixelSplit.changed)
        assertEquals(2, pixelSplit.strokes.size)

        val lockRespect = EraserEngine.eraseAt(
            strokes = listOf(penStroke, lockedStroke),
            x = 100f,
            y = 50f,
            prevX = 100f,
            prevY = 50f,
            eraserRadiusWorld = 15f,
            mode = EraserMode.STROKE,
            isLayerEditable = { it != BASE_LAYER_ID }
        )
        assertTrue(lockRespect.changed)
        assertEquals(1, lockRespect.strokes.size)
        assertEquals("locked1", lockRespect.strokes.first().id)
    }

    @Test
    fun lassoSelectsTransformsPacksFrameExtractsStickerAndRespectsLockedLayers() {
        val s1Pts = listOf(StrokePoint(50f, 50f), StrokePoint(90f, 90f))
        val s1 = Stroke(id = "s1", points = s1Pts, bounds = Stroke.computeBounds(s1Pts, 6f), layerId = DEFAULT_LAYER_ID)
        val sLocked = Stroke(id = "sLocked", points = s1Pts, bounds = Stroke.computeBounds(s1Pts, 6f), layerId = BASE_LAYER_ID)
        val sticky = StickyNoteItem(id = "n1", x = 30f, y = 30f, width = 100f, height = 100f, text = "hello", layerId = DEFAULT_LAYER_ID)
        val tb = TextBoxItem(id = "t1", x = 500f, y = 500f, text = "outside", layerId = DEFAULT_LAYER_ID)
        val conn = ConnectorItem(id = "c1", fromNodeId = "n1", toNodeId = "t1")

        val doc = NoteDocument(
            layers = listOf(
                LayerItem(id = BASE_LAYER_ID, name = "底图", visible = true, locked = true, order = 0),
                LayerItem(id = DEFAULT_LAYER_ID, name = "正文", visible = true, locked = false, order = 1)
            ),
            strokes = listOf(s1, sLocked),
            stickyNotes = listOf(sticky),
            textBoxes = listOf(tb),
            connectors = listOf(conn)
        )

        val poly = listOf(Vec2(0f, 0f), Vec2(200f, 0f), Vec2(200f, 200f), Vec2(0f, 200f))
        val sel = LassoEngine.selectByPolygon(doc, poly)
        assertEquals(setOf("s1"), sel.strokeIds) // locked stroke excluded!
        assertEquals(setOf("n1"), sel.stickyNoteIds)
        assertTrue(sel.textBoxIds.isEmpty())

        val moved = LassoEngine.translateSelection(doc, sel, 100f, 50f)
        assertEquals(150f, moved.strokes.first { it.id == "s1" }.points.first().x, 1e-3f)
        assertEquals(50f, moved.strokes.first { it.id == "sLocked" }.points.first().x, 1e-3f)

        val packed = LassoEngine.packSelectionAsFrame(doc, sel, "重点区")
        assertEquals(1, packed.frames.size)

        val sticker = LassoEngine.extractSelectionAsSticker(doc, sel, "符号")
        assertNotNull(sticker)
        assertEquals(1, sticker!!.strokes.size)

        val deleted = LassoEngine.deleteSelection(doc, sel)
        assertTrue(deleted.connectors.isEmpty())
        assertEquals(1, deleted.strokes.size)
    }

    @Test
    fun undoRedoAndStrokeSmootherWorkDeterministically() {
        val mgr = UndoRedoManager(maxHistory = 10)
        val d0 = NoteDocument(title = "t")
        mgr.recordBeforeMutation(d0)
        val s1 = Stroke(id = "a", points = listOf(StrokePoint(0f, 0f, 0.2f, timestamp = 0), StrokePoint(30f, 10f, 0.9f, timestamp = 16), StrokePoint(60f, 20f, 0.4f, timestamp = 32)))
        val d1 = d0.copy(strokes = listOf(s1))

        val ribbon = StrokeSmoother.buildRibbonPolygon(s1.points, BrushType.FOUNTAIN_PEN, 5f, true)
        assertEquals(s1.points.size * 2, ribbon.size)

        val undone = mgr.undo(d1)
        assertNotNull(undone)
        assertTrue(undone!!.strokes.isEmpty())
        assertTrue(mgr.canRedo)

        val redone = mgr.redo(undone)
        assertNotNull(redone)
        assertEquals(1, redone!!.strokes.size)
    }

    @Test
    fun repositorySeedsSavesAndSupportsCrossNoteFullTextSpatialSearch() {
        val tempDir = Files.createTempDirectory("boundless_note_test").toFile()
        try {
            val repo = NoteRepository(tempDir)
            val lib = repo.loadOrSeedLibrary()
            assertTrue(lib.notes.isNotEmpty())
            assertTrue(lib.folders.isNotEmpty())

            // Full-text search inside seeded welcome note's textbox & frames
            val hits = repo.searchFullText("思维导图")
            assertTrue("Expected full-text search hits across cards/frames", hits.isNotEmpty())
            assertTrue(hits.any { it.kind == SearchHitKind.FRAME && it.targetBounds != null })

            val (created, _) = repo.createNote("物理力学白板", NoteMode.INFINITE)
            val withFormula = created.copy(
                textBoxes = listOf(TextBoxItem(x = 1200f, y = 800f, text = "拉格朗日方程与哈密顿原理"))
            )
            repo.saveDocument(withFormula)

            val formulaHits = repo.searchFullText("拉格朗日")
            assertEquals(1, formulaHits.size)
            assertEquals(created.id, formulaHits.first().noteId)
            assertNotNull(formulaHits.first().targetBounds)
            assertTrue(formulaHits.first().targetBounds!!.contains(1250f, 840f))

            repo.updateNoteMetadata(created.id, isTrashed = true)
            assertTrue(repo.searchFullText("拉格朗日").isEmpty())

            repo.deleteNotePermanently(created.id)
            assertNull(repo.loadDocument(created.id))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun inputRoutingPolicySeparatesStylusWriteFromFingerPanAndSuppressesOnlyFreshStylusProximity() {
        // Default "笔写手滑" mode (fingerWritingEnabled = false): finger ALWAYS scrolls screen
        assertEquals(
            TouchIntent.FINGER_NAVIGATE_OR_INTERACT,
            InputRoutingPolicy.resolvePrimaryIntent(
                device = InputDeviceKind.FINGER,
                activeTool = EditorTool.PEN,
                fingerWritingEnabled = false,
                spaceBarHeld = false,
                suppressFingerNearStylus = false
            )
        )
        assertEquals(
            TouchIntent.FINGER_NAVIGATE_OR_INTERACT,
            InputRoutingPolicy.resolvePrimaryIntent(
                device = InputDeviceKind.FINGER,
                activeTool = EditorTool.ERASER,
                fingerWritingEnabled = false,
                spaceBarHeld = false,
                suppressFingerNearStylus = false
            )
        )

        // Stylus writes immediately in PEN mode AND even when HAND mode is selected
        assertEquals(
            TouchIntent.DRAW_PEN,
            InputRoutingPolicy.resolvePrimaryIntent(
                device = InputDeviceKind.STYLUS,
                activeTool = EditorTool.PEN,
                fingerWritingEnabled = false,
                spaceBarHeld = false,
                suppressFingerNearStylus = false
            )
        )
        assertEquals(
            TouchIntent.DRAW_PEN,
            InputRoutingPolicy.resolvePrimaryIntent(
                device = InputDeviceKind.STYLUS,
                activeTool = EditorTool.HAND,
                fingerWritingEnabled = false,
                spaceBarHeld = false,
                suppressFingerNearStylus = false
            )
        )
        assertEquals(
            TouchIntent.ERASE,
            InputRoutingPolicy.resolvePrimaryIntent(
                device = InputDeviceKind.STYLUS_ERASER,
                activeTool = EditorTool.PEN,
                fingerWritingEnabled = false,
                spaceBarHeld = false,
                suppressFingerNearStylus = false
            )
        )

        // Fresh stylus hover suppresses finger within 180ms, but NEVER stays stuck after timeout
        assertTrue(
            InputRoutingPolicy.shouldSuppressFingerForStylusProximity(
                device = InputDeviceKind.FINGER,
                nowMs = 1120L,
                lastStylusHoverMs = 1000L,
                lastStylusUpMs = 0L
            )
        )
        assertFalse(
            InputRoutingPolicy.shouldSuppressFingerForStylusProximity(
                device = InputDeviceKind.FINGER,
                nowMs = 1300L,
                lastStylusHoverMs = 1000L,
                lastStylusUpMs = 0L
            )
        )
        assertEquals(
            TouchIntent.IGNORE_PALM,
            InputRoutingPolicy.resolvePrimaryIntent(
                device = InputDeviceKind.FINGER,
                activeTool = EditorTool.PEN,
                fingerWritingEnabled = false,
                spaceBarHeld = false,
                suppressFingerNearStylus = true
            )
        )

        // Palm-first takeover rollback window
        assertTrue(InputRoutingPolicy.shouldRollbackPalmPanOnStylusTakeover(1000L, 1080L, 24f))
        assertFalse(InputRoutingPolicy.shouldRollbackPalmPanOnStylusTakeover(1000L, 2000L, 300f))
    }

    @Test
    fun repositoryMigratesV1FingerWritingPreferenceOnceToStylusFirstDefault() {
        val tempDir = Files.createTempDirectory("boundless_pref_mig_test").toFile()
        try {
            val legacyIndex = """
                {
                  "folders": [],
                  "notes": [],
                  "stickers": [],
                  "preferences": {
                    "activePenSlotIndex": 0,
                    "fingerWritingEnabled": true
                  }
                }
            """.trimIndent()
            java.io.File(tempDir, "index.json").writeText(legacyIndex, Charsets.UTF_8)

            val repo = NoteRepository(tempDir)
            val migrated = repo.loadOrSeedLibrary()
            assertEquals(2, migrated.preferences.preferencesVersion)
            assertFalse("Legacy v1 preference should migrate to stylus-write + finger-scroll default", migrated.preferences.fingerWritingEnabled)

            // Explicit user choice to enable finger writing afterwards must persist
            repo.updatePreferences(migrated.preferences.copy(fingerWritingEnabled = true))
            val reloaded = repo.loadOrSeedLibrary()
            assertTrue(reloaded.preferences.fingerWritingEnabled)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun pagedTemplatesAndFullLandscapeSerializeWithBackwardCompatibility() {
        assertEquals(12, GridPattern.entries.size)
        assertTrue(GridPattern.entries.containsAll(listOf(
            GridPattern.NONE,
            GridPattern.GRID,
            GridPattern.NARROW_LINED,
            GridPattern.DOTS,
            GridPattern.SMALL_WAVE,
            GridPattern.MEDIUM_PLAID,
            GridPattern.TODO_LIST,
            GridPattern.ENGLISH_FOUR_LINE,
            GridPattern.MUSIC_STAFF
        )))

        val doc = NoteDocument(
            title = "华为横屏分页测试",
            mode = NoteMode.PAGED,
            paperBackground = PaperBackground.EYE_CARE_GREEN,
            gridPattern = GridPattern.NARROW_LINED,
            pagePreset = PagePreset.FULL_LANDSCAPE,
            pageCount = 3,
            pageTemplates = mapOf(1 to GridPattern.SMALL_WAVE, 2 to GridPattern.MEDIUM_PLAID)
        )
        assertEquals(GridPattern.NARROW_LINED, doc.templateForPage(0))
        assertEquals(GridPattern.SMALL_WAVE, doc.templateForPage(1))
        assertEquals(GridPattern.MEDIUM_PLAID, doc.templateForPage(2))

        val encoded = json.encodeToString(doc)
        val decoded = json.decodeFromString<NoteDocument>(encoded)
        assertEquals(PaperBackground.EYE_CARE_GREEN, decoded.paperBackground)
        assertEquals(PagePreset.FULL_LANDSCAPE, decoded.pagePreset)
        assertEquals(GridPattern.SMALL_WAVE, decoded.templateForPage(1))
        assertEquals(GridPattern.MEDIUM_PLAID, decoded.templateForPage(2))

        // Legacy v1.0 JSON without pageTemplates field must still decode cleanly
        val legacyDocJson = """{"id":"old1","title":"旧分页","mode":"PAGED","gridPattern":"CORNELL","pageCount":2}"""
        val legacyDecoded = json.decodeFromString<NoteDocument>(legacyDocJson)
        assertEquals(GridPattern.CORNELL, legacyDecoded.templateForPage(0))
        assertEquals(GridPattern.CORNELL, legacyDecoded.templateForPage(1))
    }

    @Test
    fun pagedPageOperationsInsertDuplicateClearDeleteShiftCoordinatesAndUndoCleanly() {
        val pitch = PagePreset.FULL_LANDSCAPE.heightWorld + TiledCanvasRenderer.PAGED_GAP_WORLD
        val sPage0 = Stroke(
            id = "s0",
            points = listOf(StrokePoint(100f, 120f), StrokePoint(220f, 120f)),
            bounds = Stroke.computeBounds(listOf(StrokePoint(100f, 120f), StrokePoint(220f, 120f)), 4f)
        )
        val sPage1 = Stroke(
            id = "s1",
            points = listOf(StrokePoint(100f, pitch + 150f), StrokePoint(220f, pitch + 150f)),
            bounds = Stroke.computeBounds(listOf(StrokePoint(100f, pitch + 150f), StrokePoint(220f, pitch + 150f)), 4f)
        )
        val doc = NoteDocument(
            mode = NoteMode.PAGED,
            gridPattern = GridPattern.NARROW_LINED,
            pagePreset = PagePreset.FULL_LANDSCAPE,
            pageCount = 2,
            pageTemplates = mapOf(1 to GridPattern.MEDIUM_PLAID),
            strokes = listOf(sPage0, sPage1)
        )

        val undoMgr = UndoRedoManager()
        undoMgr.recordBeforeMutation(doc)

        // Append inherits last page template (MEDIUM_PLAID -> page 2)
        val appended = PagedNotebookPolicy.appendPage(doc)
        assertEquals(3, appended.pageCount)
        assertEquals(GridPattern.MEDIUM_PLAID, appended.templateForPage(2))

        // Insert blank page after page 0 shifts sPage1 down to page 2 and shifts page 1 template to page 2
        val inserted = PagedNotebookPolicy.insertPageAfter(doc, afterIndex = 0)
        assertEquals(3, inserted.pageCount)
        assertEquals(GridPattern.NARROW_LINED, inserted.templateForPage(1))
        assertEquals(GridPattern.MEDIUM_PLAID, inserted.templateForPage(2))
        assertEquals(2, PagedNotebookPolicy.pageIndexForWorldY(inserted, inserted.strokes.first { it.id == "s1" }.bounds.centerY))

        // Duplicate page 0 clones sPage0 onto page 1 with a brand new ID
        val duped = PagedNotebookPolicy.duplicatePage(doc, pageIndex = 0)
        assertEquals(3, duped.pageCount)
        assertEquals(3, duped.strokes.size)
        val counts = PagedNotebookPolicy.countItemsPerPage(duped)
        assertEquals(1, counts[0])
        assertEquals(1, counts[1])
        assertEquals(1, counts[2])
        assertEquals(duped.strokes.map { it.id }.distinct().size, duped.strokes.size)

        // Delete page 1 collapses page 2 back up to page 1
        val deleted = PagedNotebookPolicy.deletePage(duped, pageIndex = 1)
        assertEquals(2, deleted.pageCount)
        assertEquals(2, deleted.strokes.size)
        assertEquals(1, PagedNotebookPolicy.pageIndexForWorldY(deleted, deleted.strokes.first { it.id == "s1" }.bounds.centerY))
        assertEquals(GridPattern.MEDIUM_PLAID, deleted.templateForPage(1))

        // Undo restores original page count & per-page templates
        val restored = undoMgr.undo(deleted)
        assertNotNull(restored)
        assertEquals(2, restored!!.pageCount)
        assertEquals(GridPattern.MEDIUM_PLAID, restored.templateForPage(1))
    }

    @Test
    fun pagedPullToAddPageAndFullScreenFitBehavePredictablyAcrossScreenSizes() {
        // Scenario 1: single full-landscape page on MatePad (height=1600, bottom rests at 1420)
        // Small accidental drag must NOT trigger
        assertEquals(
            0f,
            PagedNotebookPolicy.computePullAddPageProgress(
                viewHeight = 1600,
                gestureStartLastBottomScreenY = 1420f,
                currentLastBottomScreenY = 1390f,
                cumulativeDx = 0f,
                cumulativeDy = -30f
            ),
            1e-3f
        )
        // Horizontal pan must NOT trigger
        assertEquals(
            0f,
            PagedNotebookPolicy.computePullAddPageProgress(
                viewHeight = 1600,
                gestureStartLastBottomScreenY = 1420f,
                currentLastBottomScreenY = 1200f,
                cumulativeDx = 260f,
                cumulativeDy = -220f
            ),
            1e-3f
        )
        // Deliberate upward drag of 210px past page bottom triggers (>= 1.0f)
        val triggered = PagedNotebookPolicy.computePullAddPageProgress(
            viewHeight = 1600,
            gestureStartLastBottomScreenY = 1420f,
            currentLastBottomScreenY = 1210f,
            cumulativeDx = 12f,
            cumulativeDy = -210f
        )
        assertTrue("Expected deliberate pull past bottom to reach >= 1.0, got $triggered", triggered >= 1.0f)

        // Scenario 2: tall offscreen page (starts at 2200, scrolling down to 1650 still offscreen) must NOT trigger
        assertEquals(
            0f,
            PagedNotebookPolicy.computePullAddPageProgress(
                viewHeight = 1600,
                gestureStartLastBottomScreenY = 2200f,
                currentLastBottomScreenY = 1650f,
                cumulativeDx = 0f,
                cumulativeDy = -550f
            ),
            1e-3f
        )

        // Full-screen calibrated page fills 100% edge-to-edge on BOTH 16:10 (2560x1600) and 3:2 (2800x1840) tablets
        val (cw1, ch1) = PagedNotebookPolicy.calibrateFullScreenPageSize(2560, 1600)
        val doc1610 = NoteDocument(mode = NoteMode.PAGED, pagePreset = PagePreset.FULL_LANDSCAPE, customPageWidth = cw1, customPageHeight = ch1, pageCount = 2)
        val vp1610 = PagedNotebookPolicy.computeFitPageViewport(doc1610, pageIndex = 0, viewWidth = 2560, viewHeight = 1600, density = 2.0f)
        assertEquals(2560.0, doc1610.effectivePageWidth() * vp1610.scale, 1.0)
        assertEquals(1600.0, doc1610.effectivePageHeight() * vp1610.scale, 1.0)
        assertEquals(0.0, vp1610.tx, 1.0)
        assertEquals(0.0, vp1610.ty, 1.0)

        val (cw2, ch2) = PagedNotebookPolicy.calibrateFullScreenPageSize(2800, 1840)
        val doc32 = NoteDocument(mode = NoteMode.PAGED, pagePreset = PagePreset.FULL_LANDSCAPE, customPageWidth = cw2, customPageHeight = ch2, pageCount = 2)
        val vp32 = PagedNotebookPolicy.computeFitPageViewport(doc32, pageIndex = 0, viewWidth = 2800, viewHeight = 1840, density = 2.5f)
        assertEquals(2800.0, doc32.effectivePageWidth() * vp32.scale, 1.0)
        assertEquals(1840.0, doc32.effectivePageHeight() * vp32.scale, 1.0)

        // Tight page gap & natural naming
        assertTrue("Page gap should be minimal", TiledCanvasRenderer.PAGED_GAP_WORLD <= 12f)
        assertEquals("笔记", NoteMode.PAGED.displayName)

        // Toolbar drag & scale preferences serialize cleanly
        val prefs = AppPreferences(zoomLocked = true, toolbarScale = 1.18f, toolbarOffsetXRatio = 0.25f, toolbarOffsetYRatio = 0.72f, toolbarVertical = true)
        val decodedPrefs = json.decodeFromString<AppPreferences>(json.encodeToString(prefs))
        assertTrue(decodedPrefs.zoomLocked)
        assertEquals(1.18f, decodedPrefs.toolbarScale, 1e-3f)
        assertEquals(0.25f, decodedPrefs.toolbarOffsetXRatio, 1e-3f)
        assertTrue(decodedPrefs.toolbarVertical)
    }

    @Test
    fun highlighterAutoStraightenSnapsWobblyUnderlinesWithoutFlatteningLoops() {
        // Wobbly near-horizontal highlighter underline snaps into a clean horizontal straight line
        val wobblyUnderline = (0..18).map { i ->
            StrokePoint(100f + i * 16f, 300f + if (i % 2 == 0) 4f else -5f, 0.5f)
        }
        val straightened = ShapeRecognizer.tryStraightenHighlighter(wobblyUnderline)
        assertNotNull("Wobbly highlighter underline should auto-straighten", straightened)
        val ys = straightened!!.map { it.y }
        assertTrue("Near-horizontal highlight should snap flat", (ys.max() - ys.min()) < 0.01f)

        // Circular highlight loop around a keyword must NOT be flattened into a line
        val circleLoop = (0..28).map { i ->
            val a = (i / 28.0) * 2.0 * PI
            StrokePoint((200 + 60 * cos(a)).toFloat(), (200 + 40 * sin(a)).toFloat())
        }
        assertNull("Looping highlighter stroke must stay curved", ShapeRecognizer.tryStraightenHighlighter(circleLoop))
    }

    @Test
    fun repositoryCreateNotePersistsCustomLineHeightOpacityPageCountFooterAndTags() {
        val tempDir = Files.createTempDirectory("boundless_create_props_test").toFile()
        try {
            val repo = NoteRepository(tempDir)
            val (created, _) = repo.createNote(
                title = "线代随堂记录",
                mode = NoteMode.PAGED,
                paperBackground = PaperBackground.EYE_CARE_GREEN,
                gridPattern = GridPattern.SMALL_WAVE,
                pagePreset = PagePreset.FULL_LANDSCAPE,
                gridSpacing = 48f,
                gridOpacity = 0.65f,
                initialPageCount = 4,
                showPageFooter = false,
                tags = listOf("课堂", "复习", "课堂")
            )
            assertEquals(48f, created.gridSpacing, 1e-3f)
            assertEquals(0.65f, created.gridOpacity, 1e-3f)
            assertEquals(4, created.pageCount)
            assertFalse(created.showPageFooter)
            assertEquals(listOf("课堂", "复习"), created.tags)

            val reloaded = repo.loadDocument(created.id)
            assertNotNull(reloaded)
            assertEquals(48f, reloaded!!.gridSpacing, 1e-3f)
            assertEquals(0.65f, reloaded.gridOpacity, 1e-3f)
            assertEquals(4, reloaded.pageCount)
            assertFalse(reloaded.showPageFooter)
            assertEquals(listOf("课堂", "复习"), reloaded.tags)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun imageTransform8HandlesResizeAspectAndEdgeAxesAccurately() {
        val orig = WorldRect(100f, 200f, 500f, 400f) // 400x200, aspect = 2.0

        // Hit-test all 8 handles
        assertEquals(Handle8.TL, ImageTransformEngine.hitTestHandle8(102f, 202f, orig, 16f))
        assertEquals(Handle8.T, ImageTransformEngine.hitTestHandle8(300f, 198f, orig, 16f))
        assertEquals(Handle8.TR, ImageTransformEngine.hitTestHandle8(498f, 202f, orig, 16f))
        assertEquals(Handle8.R, ImageTransformEngine.hitTestHandle8(502f, 300f, orig, 16f))
        assertEquals(Handle8.BR, ImageTransformEngine.hitTestHandle8(497f, 403f, orig, 16f))
        assertEquals(Handle8.B, ImageTransformEngine.hitTestHandle8(300f, 402f, orig, 16f))
        assertEquals(Handle8.BL, ImageTransformEngine.hitTestHandle8(101f, 398f, orig, 16f))
        assertEquals(Handle8.L, ImageTransformEngine.hitTestHandle8(98f, 300f, orig, 16f))
        assertNull(ImageTransformEngine.hitTestHandle8(300f, 300f, orig, 16f))

        // Corner handle with preserveAspectOnCorners = true keeps exact 2:1 aspect ratio and anchors opposite corner
        val scaledBR = ImageTransformEngine.resizeRectByHandle8(orig, Handle8.BR, 700f, 450f, preserveAspectOnCorners = true)
        assertEquals(100f, scaledBR.minX, 1e-3f)
        assertEquals(200f, scaledBR.minY, 1e-3f)
        assertEquals(2.0f, scaledBR.width / scaledBR.height, 1e-3f)
        assertEquals(600f, scaledBR.width, 1e-3f)
        assertEquals(300f, scaledBR.height, 1e-3f)

        // Side midpoint handles adjust only width or height independently
        val stretchedR = ImageTransformEngine.resizeRectByHandle8(orig, Handle8.R, 620f, 350f, preserveAspectOnCorners = true)
        assertEquals(100f, stretchedR.minX, 1e-3f)
        assertEquals(620f, stretchedR.maxX, 1e-3f)
        assertEquals(200f, stretchedR.minY, 1e-3f)
        assertEquals(400f, stretchedR.maxY, 1e-3f)

        val shrunkT = ImageTransformEngine.resizeRectByHandle8(orig, Handle8.T, 250f, 260f, preserveAspectOnCorners = true)
        assertEquals(260f, shrunkT.minY, 1e-3f)
        assertEquals(400f, shrunkT.maxY, 1e-3f)
        assertEquals(400f, shrunkT.width, 1e-3f)
    }

    @Test
    fun interactiveRectangularCropSupportsClampingChainedCropRotationAndExactReset() {
        val img = ImageItem(
            id = "img1",
            assetPath = "test.png",
            x = 100f,
            y = 100f,
            width = 400f,
            height = 200f
        )

        // Crop handles stay strictly inside imageBounds and enforce minSize
        val adjusted = ImageTransformEngine.adjustCropRectByHandle8(
            imageBounds = img.bounds,
            origCrop = img.bounds,
            handle = Handle8.TL,
            wx = 20f,
            wy = 150f,
            minSize = 40f
        )
        assertEquals(100f, adjusted.minX, 1e-3f)
        assertEquals(150f, adjusted.minY, 1e-3f)
        assertEquals(500f, adjusted.maxX, 1e-3f)
        assertEquals(300f, adjusted.maxY, 1e-3f)

        // Translate crop rect stays clamped within imageBounds
        val movedCrop = ImageTransformEngine.translateCropRectWithinBounds(
            imageBounds = img.bounds,
            origCrop = WorldRect(150f, 120f, 350f, 220f),
            dx = 500f,
            dy = -200f
        )
        assertEquals(300f, movedCrop.minX, 1e-3f)
        assertEquals(500f, movedCrop.maxX, 1e-3f)
        assertEquals(100f, movedCrop.minY, 1e-3f)
        assertEquals(200f, movedCrop.maxY, 1e-3f)

        // First crop: right-half top-half [300..500] x [100..200] -> UV [0.5..1.0] x [0.0..0.5]
        val cropped1 = ImageTransformEngine.commitWorldCropToImage(img, WorldRect(300f, 100f, 500f, 200f))
        assertEquals(300f, cropped1.x, 1e-3f)
        assertEquals(100f, cropped1.y, 1e-3f)
        assertEquals(200f, cropped1.width, 1e-3f)
        assertEquals(100f, cropped1.height, 1e-3f)
        assertEquals(0.5f, cropped1.cropLeft, 1e-3f)
        assertEquals(0.0f, cropped1.cropTop, 1e-3f)
        assertEquals(1.0f, cropped1.cropRight, 1e-3f)
        assertEquals(0.5f, cropped1.cropBottom, 1e-3f)

        // Chained second crop on top of first crop: center half -> UV [0.625..0.875] x [0.125..0.375]
        val cropped2 = ImageTransformEngine.commitWorldCropToImage(cropped1, WorldRect(350f, 125f, 450f, 175f))
        assertEquals(0.625f, cropped2.cropLeft, 1e-3f)
        assertEquals(0.125f, cropped2.cropTop, 1e-3f)
        assertEquals(0.875f, cropped2.cropRight, 1e-3f)
        assertEquals(0.375f, cropped2.cropBottom, 1e-3f)

        // Reset restores exact original world bounds and full UV
        val restored = ImageTransformEngine.resetCropToFullImage(cropped2)
        assertEquals(100f, restored.x, 1e-2f)
        assertEquals(100f, restored.y, 1e-2f)
        assertEquals(400f, restored.width, 1e-2f)
        assertEquals(200f, restored.height, 1e-2f)
        assertEquals(0f, restored.cropLeft, 1e-4f)
        assertEquals(1f, restored.cropRight, 1e-4f)

        // 90-degree rotation swaps width/height around center, and asymmetric crop -> reset roundtrips cleanly
        val rotated = ImageTransformEngine.rotateImage90(img)
        assertEquals(90f, rotated.rotationDeg, 1e-3f)
        assertEquals(200f, rotated.width, 1e-3f)
        assertEquals(400f, rotated.height, 1e-3f)
        assertEquals(img.bounds.centerX, rotated.bounds.centerX, 1e-3f)
        assertEquals(img.bounds.centerY, rotated.bounds.centerY, 1e-3f)

        val rotCrop = ImageTransformEngine.commitWorldCropToImage(
            rotated,
            WorldRect(
                rotated.x + rotated.width * 0.1f,
                rotated.y + rotated.height * 0.1f,
                rotated.x + rotated.width * 0.5f,
                rotated.y + rotated.height * 0.6f
            )
        )
        assertEquals(0.1f, rotCrop.cropLeft, 1e-3f)
        assertEquals(0.6f, rotCrop.cropRight, 1e-3f)
        assertEquals(0.5f, rotCrop.cropTop, 1e-3f)
        assertEquals(0.9f, rotCrop.cropBottom, 1e-3f)

        val rotRestored = ImageTransformEngine.resetCropToFullImage(rotCrop)
        assertEquals(rotated.x, rotRestored.x, 1e-2f)
        assertEquals(rotated.y, rotRestored.y, 1e-2f)
        assertEquals(rotated.width, rotRestored.width, 1e-2f)
        assertEquals(rotated.height, rotRestored.height, 1e-2f)
    }

    @Test
    fun lassoSupportsRectangleBoxIrregularFreeformSelectAllAndFingerRouting() {
        val sPage1Pts = listOf(StrokePoint(80f, 80f), StrokePoint(140f, 120f))
        val sPage1 = Stroke(id = "sp1", points = sPage1Pts, bounds = Stroke.computeBounds(sPage1Pts, 5f), layerId = DEFAULT_LAYER_ID)
        val sPage2Pts = listOf(StrokePoint(80f, 1180f), StrokePoint(160f, 1220f))
        val sPage2 = Stroke(id = "sp2", points = sPage2Pts, bounds = Stroke.computeBounds(sPage2Pts, 5f), layerId = DEFAULT_LAYER_ID)
        val sLockedPts = listOf(StrokePoint(90f, 90f), StrokePoint(110f, 110f))
        val sLocked = Stroke(id = "slock", points = sLockedPts, bounds = Stroke.computeBounds(sLockedPts, 5f), layerId = BASE_LAYER_ID)
        val imgUnlocked = ImageItem(id = "imgU", assetPath = "a.png", x = 200f, y = 70f, width = 120f, height = 100f, locked = false, layerId = DEFAULT_LAYER_ID)
        val imgLocked = ImageItem(id = "imgL", assetPath = "b.png", x = 200f, y = 70f, width = 120f, height = 100f, locked = true, layerId = DEFAULT_LAYER_ID)

        val doc = NoteDocument(
            mode = NoteMode.PAGED,
            pagePreset = PagePreset.FULL_LANDSCAPE,
            customPageWidth = 1440f,
            customPageHeight = 900f,
            pageCount = 2,
            layers = listOf(
                LayerItem(id = BASE_LAYER_ID, name = "底图", visible = true, locked = true, order = 0),
                LayerItem(id = DEFAULT_LAYER_ID, name = "正文", visible = true, locked = false, order = 1)
            ),
            strokes = listOf(sPage1, sPage2, sLocked),
            images = listOf(imgUnlocked, imgLocked)
        )

        // 1. Rectangular box selection (supports normalized bounds and skips locked items)
        val boxSel = LassoEngine.selectByRect(doc, WorldRect(50f, 50f, 340f, 200f))
        assertEquals(setOf("sp1"), boxSel.strokeIds)
        assertEquals(setOf("imgU"), boxSel.imageIds)

        // 2. Irregular non-convex freeform polygon picks only page-1 stroke, excludes image at x=200..320
        val irregularLoop = listOf(
            Vec2(40f, 40f), Vec2(170f, 50f), Vec2(150f, 100f),
            Vec2(175f, 160f), Vec2(60f, 150f), Vec2(35f, 95f)
        )
        val freeSel = LassoEngine.selectByPolygon(doc, irregularLoop)
        assertEquals(setOf("sp1"), freeSel.strokeIds)
        assertTrue(freeSel.imageIds.isEmpty())

        // 3. One-tap selectAllEditable: current page only vs whole document
        val page0Rect = PagedNotebookPolicy.pageBoundsWorld(doc, 0)
        val page0Sel = LassoEngine.selectAllEditable(doc, page0Rect)
        assertEquals(setOf("sp1"), page0Sel.strokeIds)
        assertEquals(setOf("imgU"), page0Sel.imageIds)

        val allSel = LassoEngine.selectAllEditable(doc, null)
        assertEquals(setOf("sp1", "sp2"), allSel.strokeIds)
        assertEquals(setOf("imgU"), allSel.imageIds)

        // Translate moves selected page-1 stroke cleanly
        val moved = LassoEngine.translateSelection(doc, page0Sel, 50f, 30f)
        assertEquals(130f, moved.strokes.first { it.id == "sp1" }.points.first().x, 1e-3f)
        assertEquals(80f, moved.strokes.first { it.id == "sp2" }.points.first().x, 1e-3f)

        // 4. Finger can operate LASSO tool directly in default "笔写手滑" mode (unless palm-suppressed)
        assertEquals(
            TouchIntent.LASSO,
            InputRoutingPolicy.resolvePrimaryIntent(
                device = InputDeviceKind.FINGER,
                activeTool = EditorTool.LASSO,
                fingerWritingEnabled = false,
                spaceBarHeld = false,
                suppressFingerNearStylus = false
            )
        )
        assertEquals(
            TouchIntent.IGNORE_PALM,
            InputRoutingPolicy.resolvePrimaryIntent(
                device = InputDeviceKind.FINGER,
                activeTool = EditorTool.LASSO,
                fingerWritingEnabled = false,
                spaceBarHeld = false,
                suppressFingerNearStylus = true
            )
        )

        val prefs = AppPreferences(lassoMode = LassoMode.RECTANGLE)
        val decoded = json.decodeFromString<AppPreferences>(json.encodeToString(prefs))
        assertEquals(LassoMode.RECTANGLE, decoded.lassoMode)
    }

    @Test
    fun allEditorAndBookshelfPreferencesPersistAcrossRepositoryReloads() {
        val tempDir = Files.createTempDirectory("boundless_prefs_persist_test").toFile()
        try {
            val repo = NoteRepository(tempDir)
            repo.loadOrSeedLibrary()

            val customSlots = AppPreferences.defaultPenSlots().toMutableList().apply {
                this[1] = this[1].copy(brushType = BrushType.FOUNTAIN_PEN, baseWidth = 6.5f, pressureEnabled = false)
            }
            val savedPrefs = AppPreferences(
                penSlots = customSlots,
                activePenSlotIndex = 1,
                activeTool = EditorTool.LASSO,
                connectorStyle = ConnectorStyle.ORTHOGONAL,
                eraserMode = EraserMode.PIXEL,
                eraserRadius = 34f,
                lassoMode = LassoMode.RECTANGLE,
                fingerWritingEnabled = true,
                zoomLocked = true,
                autoStraightenHighlighter = false,
                toolbarScale = 1.15f,
                toolbarOffsetXRatio = 1f,
                toolbarOffsetYRatio = 0.45f,
                toolbarVertical = true,
                phoneToolbarCollapsed = true,
                smartDarkInversion = false,
                showMinimap = false,
                isFocusMode = true,
                rulerVisible = true,
                rulerAngleDeg = 45f,
                zoomWindowOpen = true,
                bookshelfGridView = false,
                bookshelfSortMode = NoteSortMode.TITLE_ASC,
                bookshelfSidebarOpen = false,
                newNotePaper = PaperBackground.EYE_CARE_GREEN,
                newNoteGrid = GridPattern.SMALL_WAVE,
                newNotePreset = PagePreset.A4,
                newNoteGridSpacing = 44f,
                newNoteGridOpacity = 0.72f,
                newNotePageCount = 5,
                newNoteShowFooter = false
            )
            repo.updatePreferences(savedPrefs)

            // Reload fresh repository instance simulating full app restart next day
            val reloadedRepo = NoteRepository(tempDir)
            val reloaded = reloadedRepo.loadOrSeedLibrary().preferences
            assertEquals(1, reloaded.activePenSlotIndex)
            assertEquals(BrushType.FOUNTAIN_PEN, reloaded.penSlots[1].brushType)
            assertEquals(6.5f, reloaded.penSlots[1].baseWidth, 1e-3f)
            assertEquals(EditorTool.LASSO, reloaded.activeTool)
            assertEquals(ConnectorStyle.ORTHOGONAL, reloaded.connectorStyle)
            assertEquals(LassoMode.RECTANGLE, reloaded.lassoMode)
            assertFalse(reloaded.showMinimap)
            assertTrue(reloaded.isFocusMode)
            assertTrue(reloaded.rulerVisible)
            assertEquals(45f, reloaded.rulerAngleDeg, 1e-3f)
            assertTrue(reloaded.zoomWindowOpen)
            assertFalse(reloaded.bookshelfGridView)
            assertEquals(NoteSortMode.TITLE_ASC, reloaded.bookshelfSortMode)
            assertFalse(reloaded.bookshelfSidebarOpen)
            assertTrue(reloaded.phoneToolbarCollapsed)
            assertEquals(PaperBackground.EYE_CARE_GREEN, reloaded.newNotePaper)
            assertEquals(GridPattern.SMALL_WAVE, reloaded.newNoteGrid)
            assertEquals(44f, reloaded.newNoteGridSpacing, 1e-3f)
            assertEquals(0.72f, reloaded.newNoteGridOpacity, 1e-3f)
            assertEquals(5, reloaded.newNotePageCount)
            assertFalse(reloaded.newNoteShowFooter)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun splitScreenRefitAdaptsWidthAndPreservesVerticalReadingAnchor() {
        val doc = NoteDocument(
            mode = NoteMode.PAGED,
            pagePreset = PagePreset.FULL_LANDSCAPE,
            customPageWidth = 1280f,
            customPageHeight = 800f,
            pageCount = 4
        )
        // User scrolled to page 2 (worldY ~ 1800) on full MatePad screen (2560x1600, scale = 2.0)
        val fullVp = ViewportTransform(tx = 0.0, ty = 1600.0 * 0.25 - 1800.0 * 2.0, scale = 2.0)
        val anchorBefore = fullVp.screenToWorldY(1600f * 0.25f)
        assertEquals(1800f, anchorBefore, 1e-2f)

        // Transition into 50/50 split screen (1260x1600) side-by-side with another app
        val splitVp = PagedNotebookPolicy.computeSplitScreenRefitViewport(
            doc = doc,
            currentViewport = fullVp,
            oldWidth = 2560,
            oldHeight = 1600,
            newWidth = 1260,
            newHeight = 1600
        )
        assertEquals(1260.0, doc.effectivePageWidth() * splitVp.scale, 1.0)
        assertEquals(0.0, splitVp.tx, 1.0)
        assertEquals(anchorBefore, splitVp.screenToWorldY(1600f * 0.25f), 2.0f)

        // Transition onto portrait phone (1080x2400)
        val phoneVp = PagedNotebookPolicy.computeSplitScreenRefitViewport(
            doc = doc,
            currentViewport = splitVp,
            oldWidth = 1260,
            oldHeight = 1600,
            newWidth = 1080,
            newHeight = 2400
        )
        assertEquals(1080.0, doc.effectivePageWidth() * phoneVp.scale, 1.0)
        assertEquals(0.0, phoneVp.tx, 1.0)
    }

    @Test
    fun strokeGeometryCacheKeyInvalidatesOnTranslateScaleAndRotate() {
        val pts = listOf(StrokePoint(100f, 100f), StrokePoint(180f, 120f), StrokePoint(220f, 160f))
        val stroke = Stroke(id = "s_move", points = pts, baseWidth = 4f, bounds = Stroke.computeBounds(pts, 6f))
        val doc = NoteDocument(strokes = listOf(stroke))
        val sel = LassoSelection(strokeIds = setOf("s_move"), bounds = stroke.bounds)

        val keyOrig = TiledCanvasRenderer.computeStrokeGeometryKey(stroke)
        assertEquals(keyOrig, TiledCanvasRenderer.computeStrokeGeometryKey(stroke.copy()))

        val moved = LassoEngine.translateSelection(doc, sel, 120f, 80f).strokes.first()
        val keyMoved = TiledCanvasRenderer.computeStrokeGeometryKey(moved)
        assertTrue("Cache key must change when stroke translates", keyOrig != keyMoved)

        val rotated = LassoEngine.transformSelection(doc, sel, 1f, 0.4f, stroke.bounds.centerX, stroke.bounds.centerY).strokes.first()
        val keyRotated = TiledCanvasRenderer.computeStrokeGeometryKey(rotated)
        assertTrue("Cache key must change when stroke rotates", keyOrig != keyRotated)

        val scaled = LassoEngine.transformSelection(doc, sel, 1.25f, 0f, stroke.bounds.centerX, stroke.bounds.centerY).strokes.first()
        val keyScaled = TiledCanvasRenderer.computeStrokeGeometryKey(scaled)
        assertTrue("Cache key must change when stroke scales", keyOrig != keyScaled)
    }

    @Test
    fun textBoxFree8HandleResizeSupportsCornersAndSideAxes() {
        val tbRect = WorldRect(100f, 100f, 420f, 260f) // 320x160
        // Corner free resize (non-proportional for TextBox)
        val widened = ImageTransformEngine.resizeRectByHandle8(
            orig = tbRect,
            handle = Handle8.BR,
            wx = 600f,
            wy = 310f,
            preserveAspectOnCorners = false,
            minW = 100f,
            minH = 56f
        )
        assertEquals(100f, widened.minX, 1e-3f)
        assertEquals(100f, widened.minY, 1e-3f)
        assertEquals(500f, widened.width, 1e-3f)
        assertEquals(210f, widened.height, 1e-3f)

        // Clamps cleanly at TextBox minimum bounds
        val clamped = ImageTransformEngine.resizeRectByHandle8(
            orig = tbRect,
            handle = Handle8.TL,
            wx = 500f,
            wy = 500f,
            preserveAspectOnCorners = false,
            minW = 100f,
            minH = 56f
        )
        assertEquals(100f, clamped.width, 1e-3f)
        assertEquals(56f, clamped.height, 1e-3f)
    }

    @Test
    fun lassoCornerPivotScalingPreservesAnchorCornerAndUpdatesStrokeCacheKey() {
        val pts = listOf(StrokePoint(100f, 100f), StrokePoint(200f, 200f))
        val stroke = Stroke(id = "s_corner", points = pts, baseWidth = 4f, bounds = Stroke.computeBounds(pts, 6f))
        val tb = TextBoxItem(id = "tb_corner", x = 100f, y = 100f, width = 100f, height = 80f, text = "标题", fontSize = 18f)
        val doc = NoteDocument(strokes = listOf(stroke), textBoxes = listOf(tb))
        val sel = LassoSelection(
            strokeIds = setOf("s_corner"),
            textBoxIds = setOf("tb_corner"),
            bounds = stroke.bounds.union(tb.bounds)
        )
        val keyBefore = TiledCanvasRenderer.computeStrokeGeometryKey(stroke)

        // Anchor at Top-Left (minX, minY) while dragging Bottom-Right outward to 1.5x
        val pivotX = sel.bounds.minX
        val pivotY = sel.bounds.minY
        val scaledDoc = LassoEngine.transformSelection(doc, sel, 1.5f, 0f, pivotX, pivotY)
        val scaledStroke = scaledDoc.strokes.first()
        val scaledTb = scaledDoc.textBoxes.first()

        // Distances from anchor scale by 1.5x
        assertEquals(pivotX + (200f - pivotX) * 1.5f, scaledStroke.points.last().x, 1e-2f)
        assertEquals(pivotY + (200f - pivotY) * 1.5f, scaledStroke.points.last().y, 1e-2f)
        assertEquals(6f, scaledStroke.baseWidth, 1e-2f)
        assertEquals(150f, scaledTb.width, 1e-2f)
        assertEquals(120f, scaledTb.height, 1e-2f)
        assertEquals(27f, scaledTb.fontSize, 1e-2f)
        assertTrue(
            "Stroke geometry cache key must invalidate after corner-pivot scaling",
            keyBefore != TiledCanvasRenderer.computeStrokeGeometryKey(scaledStroke)
        )
    }

    @Test
    fun undoRedoDiscardLatestIfMatchesOnlyPopsExactEmptyCardSnapshot() {
        val mgr = UndoRedoManager()
        val d0 = NoteDocument(title = "note")
        val s1 = Stroke(id = "s1", points = listOf(StrokePoint(10f, 10f), StrokePoint(40f, 40f)))
        val d1 = d0.copy(strokes = listOf(s1))

        // Real edit: draw stroke s1
        mgr.recordBeforeMutation(d0)
        assertEquals(1, mgr.undoDepth)

        // User taps Text tool creating an empty TextBox, then immediately cancels
        mgr.recordBeforeMutation(d1)
        assertEquals(2, mgr.undoDepth)
        val d2WithEmpty = d1.copy(textBoxes = listOf(TextBoxItem(id = "tb_empty", x = 0f, y = 0f, text = "")))
        val d2Cleaned = d2WithEmpty.copy(textBoxes = emptyList())

        // Exact match with d1 pops ONLY the redundant empty-box snapshot; real stroke undo remains intact!
        mgr.discardLatestIfMatches(d2Cleaned)
        assertEquals(1, mgr.undoDepth)

        // Non-matching doc must NOT pop the remaining real undo snapshot
        mgr.discardLatestIfMatches(d2Cleaned)
        assertEquals(1, mgr.undoDepth)
        val undone = mgr.undo(d2Cleaned)
        assertNotNull(undone)
        assertTrue(undone!!.strokes.isEmpty())
    }
}
