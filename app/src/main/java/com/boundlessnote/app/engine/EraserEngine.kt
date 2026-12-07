package com.boundlessnote.app.engine

import com.boundlessnote.app.model.BrushType
import com.boundlessnote.app.model.EraserMode
import com.boundlessnote.app.model.Stroke
import com.boundlessnote.app.model.StrokePoint
import com.boundlessnote.app.model.WorldRect
import com.boundlessnote.app.model.newId
import kotlin.math.hypot

data class EraseResult(
    val changed: Boolean,
    val strokes: List<Stroke>,
    val dirtyBounds: WorldRect
)

object EraserEngine {

    fun eraseAt(
        strokes: List<Stroke>,
        x: Float,
        y: Float,
        prevX: Float,
        prevY: Float,
        eraserRadiusWorld: Float,
        mode: EraserMode,
        isLayerEditable: (String) -> Boolean = { true }
    ): EraseResult {
        val eraserRect = WorldRect(
            minX = minOf(x, prevX) - eraserRadiusWorld,
            minY = minOf(y, prevY) - eraserRadiusWorld,
            maxX = maxOf(x, prevX) + eraserRadiusWorld,
            maxY = maxOf(y, prevY) + eraserRadiusWorld
        )

        var changed = false
        var dirty = WorldRect.EMPTY
        val result = ArrayList<Stroke>(strokes.size)

        for (stroke in strokes) {
            if (!isLayerEditable(stroke.layerId)) {
                result.add(stroke)
                continue
            }
            if (mode == EraserMode.HIGHLIGHTER_ONLY && stroke.brushType != BrushType.HIGHLIGHTER) {
                result.add(stroke)
                continue
            }
            if (!stroke.bounds.intersects(eraserRect)) {
                result.add(stroke)
                continue
            }

            val hitDist = eraserRadiusWorld + stroke.baseWidth * 0.5f
            when (mode) {
                EraserMode.STROKE, EraserMode.HIGHLIGHTER_ONLY -> {
                    if (strokeIntersectsEraserSegment(stroke, prevX, prevY, x, y, hitDist)) {
                        changed = true
                        dirty = dirty.union(stroke.bounds)
                    } else {
                        result.add(stroke)
                    }
                }
                EraserMode.PIXEL -> {
                    val split = splitStrokeByEraser(stroke, prevX, prevY, x, y, hitDist)
                    if (split == null) {
                        result.add(stroke)
                    } else {
                        changed = true
                        dirty = dirty.union(stroke.bounds)
                        result.addAll(split)
                    }
                }
            }
        }

        return EraseResult(changed, result, dirty)
    }

    private fun strokeIntersectsEraserSegment(
        stroke: Stroke,
        ex1: Float,
        ey1: Float,
        ex2: Float,
        ey2: Float,
        threshold: Float
    ): Boolean {
        val pts = stroke.points
        if (pts.isEmpty()) return false
        if (pts.size == 1) {
            return ShapeRecognizer.pointToSegmentDist(pts[0].x, pts[0].y, ex1, ey1, ex2, ey2) <= threshold
        }
        for (i in 1 until pts.size) {
            val a = pts[i - 1]
            val b = pts[i]
            // Fast endpoint check + midpoint + segment-to-segment distance
            if (ShapeRecognizer.pointToSegmentDist(a.x, a.y, ex1, ey1, ex2, ey2) <= threshold) return true
            if (ShapeRecognizer.pointToSegmentDist(b.x, b.y, ex1, ey1, ex2, ey2) <= threshold) return true
            if (ShapeRecognizer.pointToSegmentDist(ex2, ey2, a.x, a.y, b.x, b.y) <= threshold) return true
            if (ShapeRecognizer.pointToSegmentDist((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f, ex1, ey1, ex2, ey2) <= threshold) {
                return true
            }
        }
        return false
    }

    /**
     * Splits a stroke into sub-strokes excluding any points/segments touched by the eraser.
     * Returns null if the stroke was untouched.
     */
    private fun splitStrokeByEraser(
        stroke: Stroke,
        ex1: Float,
        ey1: Float,
        ex2: Float,
        ey2: Float,
        threshold: Float
    ): List<Stroke>? {
        val pts = stroke.points
        if (pts.isEmpty()) return null

        // Densify long segments slightly so pixel erasing through straight lines/shapes works cleanly
        val dense = densifyForEraser(pts, maxStep = (threshold * 0.6f).coerceIn(4f, 16f))
        var anyErased = false
        val runs = ArrayList<MutableList<StrokePoint>>()
        var currentRun = ArrayList<StrokePoint>()

        for (pt in dense) {
            val d = ShapeRecognizer.pointToSegmentDist(pt.x, pt.y, ex1, ey1, ex2, ey2)
            if (d <= threshold) {
                anyErased = true
                if (currentRun.size >= 2) {
                    runs.add(currentRun)
                }
                currentRun = ArrayList()
            } else {
                currentRun.add(pt)
            }
        }
        if (currentRun.size >= 2) {
            runs.add(currentRun)
        }

        if (!anyErased) return null
        if (runs.isEmpty()) return emptyList()

        return runs.map { run ->
            stroke.copy(
                id = newId(),
                points = run,
                bounds = Stroke.computeBounds(run, stroke.baseWidth * 1.5f)
            )
        }
    }

    private fun densifyForEraser(pts: List<StrokePoint>, maxStep: Float): List<StrokePoint> {
        if (pts.size < 2) return pts
        val out = ArrayList<StrokePoint>(pts.size)
        out.add(pts[0])
        for (i in 1 until pts.size) {
            val a = pts[i - 1]
            val b = pts[i]
            val d = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
            if (d > maxStep) {
                val steps = (d / maxStep).toInt().coerceAtMost(64)
                for (s in 1 until steps) {
                    val t = s.toFloat() / steps.toFloat()
                    out.add(
                        StrokePoint(
                            x = a.x + (b.x - a.x) * t,
                            y = a.y + (b.y - a.y) * t,
                            pressure = a.pressure + (b.pressure - a.pressure) * t,
                            tilt = a.tilt + (b.tilt - a.tilt) * t,
                            timestamp = a.timestamp
                        )
                    )
                }
            }
            out.add(b)
        }
        return out
    }
}
