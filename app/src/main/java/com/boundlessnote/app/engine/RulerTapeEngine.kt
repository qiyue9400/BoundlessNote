package com.boundlessnote.app.engine

import com.boundlessnote.app.model.RulerState
import com.boundlessnote.app.model.Stroke
import com.boundlessnote.app.model.StrokePoint
import com.boundlessnote.app.model.TapeStroke
import com.boundlessnote.app.model.WorldRect
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.sin

/**
 * Pure geometry helpers for:
 * 1. Virtual Ruler & Protractor snapping
 * 2. Study Occlusion Tape hit-testing & erasing
 * 3. Ramer-Douglas-Peucker stroke point decimation (cuts redundant points ~50-65% with lossless visual curves)
 */
object RulerEngine {
    const val RULER_HALF_THICKNESS_WORLD = 34f
    private val SNAP_ANGLES = floatArrayOf(0f, 30f, 45f, 60f, 90f, 120f, 135f, 150f, 180f, -30f, -45f, -60f, -90f, -120f, -135f, -150f, -180f)

    fun normalizeAngleDeg(deg: Float): Float {
        var a = deg % 360f
        if (a > 180f) a -= 360f
        if (a < -180f) a += 360f
        return a
    }

    fun snapAngleDeg(rawDeg: Float, thresholdDeg: Float = 4.2f): Float {
        val norm = normalizeAngleDeg(rawDeg)
        for (target in SNAP_ANGLES) {
            if (abs(norm - target) <= thresholdDeg) {
                return if (target == -180f) 180f else target
            }
        }
        return round(norm * 2f) / 2f
    }

    /**
     * Converts world point into ruler-local coordinates:
     * localX along the ruler length, localY perpendicular to the ruler edge.
     */
    fun worldToRulerLocal(wx: Float, wy: Float, ruler: RulerState): Vec2 {
        val rad = Math.toRadians(ruler.angleDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val dx = wx - ruler.centerX
        val dy = wy - ruler.centerY
        val lx = dx * cosA + dy * sinA
        val ly = -dx * sinA + dy * cosA
        return Vec2(lx, ly)
    }

    fun rulerLocalToWorld(lx: Float, ly: Float, ruler: RulerState): Vec2 {
        val rad = Math.toRadians(ruler.angleDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val wx = ruler.centerX + lx * cosA - ly * sinA
        val wy = ruler.centerY + lx * sinA + ly * cosA
        return Vec2(wx, wy)
    }

    fun hitTestRulerBody(wx: Float, wy: Float, ruler: RulerState, halfThickness: Float = RULER_HALF_THICKNESS_WORLD): Boolean {
        if (!ruler.visible) return false
        val local = worldToRulerLocal(wx, wy, ruler)
        return abs(local.x) <= ruler.lengthWorld * 0.5f && abs(local.y) <= halfThickness
    }

    /**
     * Returns +1f (bottom edge) or -1f (top edge) if point is within magnetic snap zone of either edge, else null.
     */
    fun detectRulerEdgeSide(
        wx: Float,
        wy: Float,
        ruler: RulerState,
        snapMargin: Float = 26f,
        halfThickness: Float = RULER_HALF_THICKNESS_WORLD
    ): Float? {
        if (!ruler.visible) return null
        val local = worldToRulerLocal(wx, wy, ruler)
        if (abs(local.x) > ruler.lengthWorld * 0.52f) return null
        val distToTop = abs(local.y - (-halfThickness))
        val distToBottom = abs(local.y - halfThickness)
        return when {
            distToTop <= snapMargin && distToTop <= distToBottom -> -1f
            distToBottom <= snapMargin -> 1f
            else -> null
        }
    }

    fun projectOntoRulerEdge(
        wx: Float,
        wy: Float,
        ruler: RulerState,
        edgeSide: Float,
        halfThickness: Float = RULER_HALF_THICKNESS_WORLD,
        penOffset: Float = 2f
    ): Vec2 {
        val local = worldToRulerLocal(wx, wy, ruler)
        val clampedX = local.x.coerceIn(-ruler.lengthWorld * 0.5f, ruler.lengthWorld * 0.5f)
        val edgeY = edgeSide * (halfThickness + penOffset)
        return rulerLocalToWorld(clampedX, edgeY, ruler)
    }
}

object TapeEngine {
    fun hitTestTape(tapes: List<TapeStroke>, wx: Float, wy: Float, extraRadius: Float = 8f): TapeStroke? {
        for (tape in tapes.asReversed()) {
            val threshold = tape.width * 0.55f + extraRadius
            if (!tape.bounds.expanded(extraRadius).contains(wx, wy)) continue
            val pts = tape.points
            if (pts.isEmpty()) continue
            if (pts.size == 1 && hypot((pts[0].x - wx).toDouble(), (pts[0].y - wy).toDouble()) <= threshold) {
                return tape
            }
            for (i in 1 until pts.size) {
                val d = ShapeRecognizer.pointToSegmentDist(wx, wy, pts[i - 1].x, pts[i - 1].y, pts[i].x, pts[i].y)
                if (d <= threshold) return tape
            }
        }
        return null
    }

    fun toggleTapeReveal(tapes: List<TapeStroke>, tapeId: String): List<TapeStroke> =
        tapes.map { if (it.id == tapeId) it.copy(revealed = !it.revealed) else it }

    fun setAllTapesRevealed(tapes: List<TapeStroke>, revealed: Boolean): List<TapeStroke> =
        tapes.map { it.copy(revealed = revealed) }

    fun eraseTapesAt(
        tapes: List<TapeStroke>,
        x: Float,
        y: Float,
        prevX: Float,
        prevY: Float,
        eraserRadiusWorld: Float,
        isLayerLocked: (String) -> Boolean
    ): Triple<Boolean, List<TapeStroke>, WorldRect> {
        val rect = WorldRect(
            minOf(x, prevX) - eraserRadiusWorld,
            minOf(y, prevY) - eraserRadiusWorld,
            maxOf(x, prevX) + eraserRadiusWorld,
            maxOf(y, prevY) + eraserRadiusWorld
        )
        var changed = false
        var dirty = WorldRect.EMPTY
        val kept = ArrayList<TapeStroke>(tapes.size)
        for (tape in tapes) {
            if (isLayerLocked(tape.layerId) || !tape.bounds.intersects(rect)) {
                kept.add(tape)
                continue
            }
            val hitDist = eraserRadiusWorld + tape.width * 0.5f
            var hit = false
            val pts = tape.points
            for (i in 1 until pts.size) {
                if (ShapeRecognizer.pointToSegmentDist(x, y, pts[i - 1].x, pts[i - 1].y, pts[i].x, pts[i].y) <= hitDist) {
                    hit = true
                    break
                }
            }
            if (pts.size == 1 && hypot((pts[0].x - x).toDouble(), (pts[0].y - y).toDouble()) <= hitDist) {
                hit = true
            }
            if (hit) {
                changed = true
                dirty = dirty.union(tape.bounds)
            } else {
                kept.add(tape)
            }
        }
        return Triple(changed, kept, dirty)
    }
}

object StrokeDecimator {
    /**
     * Simplifies dense 120Hz-240Hz sampled strokes while preserving pressure transitions
     * and geometric corners via Ramer-Douglas-Peucker with a pressure-change guard.
     */
    fun decimate(points: List<StrokePoint>, epsilonWorld: Float = 0.65f): List<StrokePoint> {
        if (points.size <= 4) return points
        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.lastIndex] = true
        rdpRecurse(points, 0, points.lastIndex, epsilonWorld, keep)
        val out = ArrayList<StrokePoint>(points.size / 2 + 2)
        for (i in points.indices) {
            if (keep[i]) out.add(points[i])
        }
        return out
    }

    private fun rdpRecurse(
        pts: List<StrokePoint>,
        start: Int,
        end: Int,
        eps: Float,
        keep: BooleanArray
    ) {
        if (end - start <= 1) return
        val a = pts[start]
        val b = pts[end]
        var maxScore = 0f
        var splitIdx = -1

        for (i in start + 1 until end) {
            val p = pts[i]
            val geomDist = ShapeRecognizer.pointToSegmentDist(p.x, p.y, a.x, a.y, b.x, b.y)
            val t = (i - start).toFloat() / (end - start).toFloat()
            val expectedP = a.pressure + (b.pressure - a.pressure) * t
            val pressureDiff = abs(p.pressure - expectedP) * 5.0f
            val score = maxOf(geomDist, pressureDiff)
            if (score > maxScore) {
                maxScore = score
                splitIdx = i
            }
        }

        if (maxScore > eps && splitIdx in (start + 1) until end) {
            keep[splitIdx] = true
            rdpRecurse(pts, start, splitIdx, eps, keep)
            rdpRecurse(pts, splitIdx, end, eps, keep)
        }
    }

    fun simplifyStroke(stroke: Stroke, epsilonWorld: Float = 0.65f): Stroke {
        if (stroke.points.size <= 6) return stroke
        val simplified = decimate(stroke.points, epsilonWorld)
        return if (simplified.size < stroke.points.size) {
            stroke.copy(
                points = simplified,
                bounds = Stroke.computeBounds(simplified, stroke.baseWidth * 1.5f)
            )
        } else {
            stroke
        }
    }
}
