package com.boundlessnote.app.engine

import com.boundlessnote.app.model.RecognizedShapeType
import com.boundlessnote.app.model.StrokePoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class RecognizedShapeResult(
    val shapeType: RecognizedShapeType,
    val points: List<StrokePoint>
)

/**
 * Hold-to-Shape (一笔成形) geometric recognizer.
 * Detects Line, Arrow, Circle, Ellipse, Rectangle, and Triangle without interfering with handwriting.
 */
object ShapeRecognizer {

    fun recognize(raw: List<StrokePoint>): RecognizedShapeResult? {
        if (raw.size < 6) return null

        val pathLen = polylineLength(raw)
        if (pathLen < 28f) return null

        val first = raw.first()
        val last = raw.last()
        val chordLen = dist(first.x, first.y, last.x, last.y)

        // 1. Check straight line first (open stroke with low perpendicular deviation)
        if (chordLen > 24f && chordLen / pathLen > 0.90f) {
            val maxDev = maxPerpendicularDistance(raw, first, last)
            if (maxDev / chordLen < 0.085f) {
                return RecognizedShapeResult(
                    shapeType = RecognizedShapeType.LINE,
                    points = interpolateLine(first, last, 16)
                )
            }
        }

        // 2. Check arrow (straight main shaft + sharp short V-barb at the tip)
        tryRecognizeArrow(raw, pathLen)?.let { return it }

        // 3. Closed shapes: start & end relatively close compared to perimeter
        val bounds = computeMinMax(raw)
        val bw = bounds.maxX - bounds.minX
        val bh = bounds.maxY - bounds.minY
        val diag = hypot(bw.toDouble(), bh.toDouble()).toFloat()
        if (diag < 32f) return null

        val closeThreshold = max(48f, min(diag * 0.42f, pathLen * 0.24f))
        if (chordLen > closeThreshold) return null

        // Close polygon cleanly for analysis
        val closed = raw + first.copy(timestamp = last.timestamp)

        // 4. Test Circle / Ellipse via normalized radial error
        val cx = (bounds.minX + bounds.maxX) * 0.5f
        val cy = (bounds.minY + bounds.maxY) * 0.5f
        val rx = max(1f, bw * 0.5f)
        val ry = max(1f, bh * 0.5f)

        var ellipseErrorSum = 0f
        var ellipseErrorMax = 0f
        for (pt in raw) {
            val nx = (pt.x - cx) / rx
            val ny = (pt.y - cy) / ry
            val err = abs(hypot(nx.toDouble(), ny.toDouble()).toFloat() - 1f)
            ellipseErrorSum += err
            if (err > ellipseErrorMax) ellipseErrorMax = err
        }
        val meanEllipseErr = ellipseErrorSum / raw.size

        // Also simplify with Douglas-Peucker to check polygon corners
        val simplified = douglasPeucker(closed, max(10f, diag * 0.068f))
        val uniqueCorners = extractPolygonVertices(simplified, diag * 0.14f)

        // Check rectangularity vs elliptical fit
        val rectFillRatio = computeAxisRectFitError(raw, bounds.minX, bounds.minY, bounds.maxX, bounds.maxY, diag)

        // Distinguish Triangle (3 distinct corners)
        if (uniqueCorners.size == 3 && meanEllipseErr > 0.11f) {
            return RecognizedShapeResult(
                shapeType = RecognizedShapeType.TRIANGLE,
                points = buildClosedPolygonPoints(uniqueCorners, 12)
            )
        }

        // Distinguish Rectangle (4 corners or tight box fit)
        if (uniqueCorners.size == 4 && rectFillRatio < 0.095f && rectFillRatio < meanEllipseErr * 0.9f) {
            val rectCorners = listOf(
                StrokePoint(bounds.minX, bounds.minY, 0.5f),
                StrokePoint(bounds.maxX, bounds.minY, 0.5f),
                StrokePoint(bounds.maxX, bounds.maxY, 0.5f),
                StrokePoint(bounds.minX, bounds.maxY, 0.5f)
            )
            return RecognizedShapeResult(
                shapeType = RecognizedShapeType.RECTANGLE,
                points = buildClosedPolygonPoints(rectCorners, 12)
            )
        }

        // Circle or Ellipse
        if (meanEllipseErr < 0.155f && ellipseErrorMax < 0.36f) {
            val aspect = min(rx, ry) / max(rx, ry)
            if (aspect >= 0.80f) {
                val r = (rx + ry) * 0.5f
                return RecognizedShapeResult(
                    shapeType = RecognizedShapeType.CIRCLE,
                    points = generateEllipsePoints(cx, cy, r, r, 64)
                )
            } else {
                return RecognizedShapeResult(
                    shapeType = RecognizedShapeType.ELLIPSE,
                    points = generateEllipsePoints(cx, cy, rx, ry, 64)
                )
            }
        }

        // Fallback rectangle for slightly hand-wobbled 4-corner loops
        if (uniqueCorners.size == 4 && rectFillRatio < 0.13f) {
            val rectCorners = listOf(
                StrokePoint(bounds.minX, bounds.minY, 0.5f),
                StrokePoint(bounds.maxX, bounds.minY, 0.5f),
                StrokePoint(bounds.maxX, bounds.maxY, 0.5f),
                StrokePoint(bounds.minX, bounds.maxY, 0.5f)
            )
            return RecognizedShapeResult(
                shapeType = RecognizedShapeType.RECTANGLE,
                points = buildClosedPolygonPoints(rectCorners, 12)
            )
        }

        return null
    }

    /**
     * Saber-inspired highlighter auto-straighten:
     * Straightens quick straight-ish highlighter underlines while preserving intentional circles/boxes.
     * Slightly snaps near-horizontal or near-vertical strokes for clean textbook highlighting.
     */
    fun tryStraightenHighlighter(raw: List<StrokePoint>): List<StrokePoint>? {
        if (raw.size < 4) return null
        val pathLen = polylineLength(raw)
        if (pathLen < 28f) return null
        val first = raw.first()
        val last = raw.last()
        val chordLen = dist(first.x, first.y, last.x, last.y)
        if (chordLen < 28f) return null
        if (chordLen / pathLen < 0.84f) return null

        val maxDev = maxPerpendicularDistance(raw, first, last)
        if (maxDev / chordLen > 0.14f) return null

        val dx = last.x - first.x
        val dy = last.y - first.y
        val startPt: StrokePoint
        val endPt: StrokePoint
        when {
            abs(dy) < abs(dx) * 0.14f -> {
                val avgY = (first.y + last.y) * 0.5f
                startPt = first.copy(y = avgY, pressure = 0.55f)
                endPt = last.copy(y = avgY, pressure = 0.55f)
            }
            abs(dx) < abs(dy) * 0.14f -> {
                val avgX = (first.x + last.x) * 0.5f
                startPt = first.copy(x = avgX, pressure = 0.55f)
                endPt = last.copy(x = avgX, pressure = 0.55f)
            }
            else -> {
                startPt = first.copy(pressure = 0.55f)
                endPt = last.copy(pressure = 0.55f)
            }
        }
        return interpolateLine(startPt, endPt, 12)
    }

    private fun tryRecognizeArrow(raw: List<StrokePoint>, pathLen: Float): RecognizedShapeResult? {
        if (raw.size < 10) return null
        val start = raw.first()
        // Find point farthest from start; in a single-stroke arrow, the tip is near ~65%-88% along the stroke
        var tipIdx = -1
        var maxDist = 0f
        for (i in 2 until raw.size - 2) {
            val d = dist(start.x, start.y, raw[i].x, raw[i].y)
            if (d > maxDist) {
                maxDist = d
                tipIdx = i
            }
        }
        if (tipIdx <= 3 || tipIdx >= raw.size - 2 || maxDist < 55f) return null

        val shaft = raw.subList(0, tipIdx + 1)
        val tail = raw.subList(tipIdx, raw.size)
        val shaftLen = polylineLength(shaft)
        val tailLen = polylineLength(tail)
        if (tailLen < 14f || tailLen > shaftLen * 0.55f) return null

        val tip = raw[tipIdx]
        val shaftDev = maxPerpendicularDistance(shaft, start, tip)
        if (shaftDev / maxDist > 0.09f) return null

        // Verify tail reverses sharply back toward start (angle > 115 degrees)
        val endPt = raw.last()
        val v1x = tip.x - start.x
        val v1y = tip.y - start.y
        val v2x = endPt.x - tip.x
        val v2y = endPt.y - tip.y
        val len2 = hypot(v2x.toDouble(), v2y.toDouble()).toFloat()
        if (len2 < 10f) return null
        val dot = (v1x * v2x + v1y * v2y) / (maxDist * len2)
        if (dot > -0.35f) return null // must turn back

        // Build clean symmetric arrow geometry
        val angle = atan2(v1y.toDouble(), v1x.toDouble())
        val barbLen = (maxDist * 0.18f).coerceIn(18f, 36f)
        val barbAngle = Math.toRadians(28.0)

        val leftBarb = StrokePoint(
            x = (tip.x - barbLen * cos(angle - barbAngle)).toFloat(),
            y = (tip.y - barbLen * sin(angle - barbAngle)).toFloat(),
            pressure = 0.5f
        )
        val rightBarb = StrokePoint(
            x = (tip.x - barbLen * cos(angle + barbAngle)).toFloat(),
            y = (tip.y - barbLen * sin(angle + barbAngle)).toFloat(),
            pressure = 0.5f
        )

        val result = ArrayList<StrokePoint>()
        result.addAll(interpolateLine(start, tip, 12))
        result.addAll(interpolateLine(tip, leftBarb, 4).drop(1))
        result.addAll(interpolateLine(leftBarb, tip, 3).drop(1))
        result.addAll(interpolateLine(tip, rightBarb, 4).drop(1))
        return RecognizedShapeResult(RecognizedShapeType.ARROW, result)
    }

    private fun computeAxisRectFitError(
        pts: List<StrokePoint>,
        minX: Float,
        minY: Float,
        maxX: Float,
        maxY: Float,
        diag: Float
    ): Float {
        var sum = 0f
        for (p in pts) {
            val dEdge = min(
                min(abs(p.x - minX), abs(p.x - maxX)),
                min(abs(p.y - minY), abs(p.y - maxY))
            )
            sum += dEdge / diag
        }
        return sum / pts.size
    }

    private fun extractPolygonVertices(simplified: List<StrokePoint>, mergeDist: Float): List<StrokePoint> {
        if (simplified.size < 3) return simplified
        val verts = ArrayList<StrokePoint>()
        for (pt in simplified) {
            if (verts.isEmpty() || dist(verts.last().x, verts.last().y, pt.x, pt.y) >= mergeDist) {
                verts.add(pt)
            }
        }
        if (verts.size > 1 && dist(verts.first().x, verts.first().y, verts.last().x, verts.last().y) < mergeDist) {
            verts.removeAt(verts.lastIndex)
        }
        return verts
    }

    private fun douglasPeucker(pts: List<StrokePoint>, epsilon: Float): List<StrokePoint> {
        if (pts.size < 3) return pts
        var maxDist = 0f
        var index = 0
        val start = pts.first()
        val end = pts.last()
        for (i in 1 until pts.size - 1) {
            val d = pointToSegmentDist(pts[i].x, pts[i].y, start.x, start.y, end.x, end.y)
            if (d > maxDist) {
                maxDist = d
                index = i
            }
        }
        return if (maxDist > epsilon) {
            val left = douglasPeucker(pts.subList(0, index + 1), epsilon)
            val right = douglasPeucker(pts.subList(index, pts.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun generateEllipsePoints(cx: Float, cy: Float, rx: Float, ry: Float, segments: Int): List<StrokePoint> {
        val list = ArrayList<StrokePoint>(segments + 1)
        for (i in 0..segments) {
            val theta = (i.toDouble() / segments.toDouble()) * 2.0 * PI
            list.add(
                StrokePoint(
                    x = (cx + rx * cos(theta)).toFloat(),
                    y = (cy + ry * sin(theta)).toFloat(),
                    pressure = 0.5f
                )
            )
        }
        return list
    }

    private fun buildClosedPolygonPoints(corners: List<StrokePoint>, stepsPerEdge: Int): List<StrokePoint> {
        val out = ArrayList<StrokePoint>()
        for (i in corners.indices) {
            val a = corners[i]
            val b = corners[(i + 1) % corners.size]
            val seg = interpolateLine(a, b, stepsPerEdge)
            if (out.isEmpty()) out.addAll(seg) else out.addAll(seg.drop(1))
        }
        return out
    }

    private fun interpolateLine(a: StrokePoint, b: StrokePoint, steps: Int): List<StrokePoint> {
        val out = ArrayList<StrokePoint>(steps + 1)
        for (i in 0..steps) {
            val t = i.toFloat() / steps.toFloat()
            out.add(
                StrokePoint(
                    x = a.x + (b.x - a.x) * t,
                    y = a.y + (b.y - a.y) * t,
                    pressure = 0.5f
                )
            )
        }
        return out
    }

    private fun polylineLength(pts: List<StrokePoint>): Float {
        var total = 0f
        for (i in 1 until pts.size) {
            total += dist(pts[i - 1].x, pts[i - 1].y, pts[i].x, pts[i].y)
        }
        return total
    }

    private fun maxPerpendicularDistance(pts: List<StrokePoint>, a: StrokePoint, b: StrokePoint): Float {
        var maxD = 0f
        for (p in pts) {
            val d = pointToSegmentDist(p.x, p.y, a.x, a.y, b.x, b.y)
            if (d > maxD) maxD = d
        }
        return maxD
    }

    private data class MinMax(val minX: Float, val minY: Float, val maxX: Float, val maxY: Float)

    private fun computeMinMax(pts: List<StrokePoint>): MinMax {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in pts) {
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
        }
        return MinMax(minX, minY, maxX, maxY)
    }

    private fun dist(x1: Float, y1: Float, x2: Float, y2: Float): Float =
        hypot((x2 - x1).toDouble(), (y2 - y1).toDouble()).toFloat()

    internal fun pointToSegmentDist(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-6f) return dist(px, py, x1, y1)
        val t = (((px - x1) * dx + (py - y1) * dy) / lenSq).coerceIn(0f, 1f)
        return dist(px, py, x1 + t * dx, y1 + t * dy)
    }
}
