package com.boundlessnote.app.engine

import com.boundlessnote.app.model.BrushType
import com.boundlessnote.app.model.StrokePoint
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class Vec2(val x: Float, val y: Float)

/**
 * Generates smooth Bezier-fitted stroke spines and variable-width polygon ribbons
 * responding to stylus pressure, tilt, and stroke velocity.
 */
object StrokeSmoother {

    fun smoothPoints(raw: List<StrokePoint>): List<StrokePoint> {
        if (raw.size <= 2) return raw
        val result = ArrayList<StrokePoint>(raw.size)
        result.add(raw.first())

        var prevP = raw.first().pressure.coerceIn(0.05f, 1f)
        for (i in 1 until raw.size - 1) {
            val prev = raw[i - 1]
            val curr = raw[i]
            val next = raw[i + 1]
            val sx = prev.x * 0.22f + curr.x * 0.56f + next.x * 0.22f
            val sy = prev.y * 0.22f + curr.y * 0.56f + next.y * 0.22f
            val p = prevP * 0.45f + curr.pressure.coerceIn(0.05f, 1f) * 0.55f
            prevP = p
            result.add(curr.copy(x = sx, y = sy, pressure = p))
        }
        result.add(raw.last())
        return result
    }

    fun computeRadius(
        brushType: BrushType,
        baseWidth: Float,
        pressure: Float,
        tilt: Float,
        speedPxPerMs: Float,
        progress: Float,
        pressureEnabled: Boolean
    ): Float {
        val half = max(0.5f, baseWidth * 0.5f)
        val p = if (pressureEnabled) pressure.coerceIn(0.08f, 1.0f) else 0.55f

        val rawFactor = when (brushType) {
            BrushType.FOUNTAIN_PEN -> {
                val pressureFactor = 0.36f + p * 1.12f
                val speedThinning = (1.0f - (speedPxPerMs * 0.11f).coerceIn(0f, 0.28f))
                val taperStart = (progress / 0.08f).coerceIn(0.55f, 1f)
                val taperEnd = ((1f - progress) / 0.10f).coerceIn(0.35f, 1f)
                pressureFactor * speedThinning * min(taperStart, taperEnd)
            }
            BrushType.BALLPOINT -> 0.88f + p * 0.22f
            BrushType.PENCIL -> {
                val tiltSpread = 1.0f + tilt.coerceIn(0f, 1.2f) * 1.35f
                (0.55f + p * 0.65f) * tiltSpread
            }
            BrushType.HIGHLIGHTER -> 1.0f
            BrushType.LASER -> 1.0f
        }
        return max(0.45f, half * rawFactor)
    }

    /**
     * Builds a closed ribbon outline polygon around the smoothed spine for variable-width brushes.
     */
    fun buildRibbonPolygon(
        rawPoints: List<StrokePoint>,
        brushType: BrushType,
        baseWidth: Float,
        pressureEnabled: Boolean
    ): List<Vec2> {
        if (rawPoints.size < 2) return emptyList()
        val pts = smoothPoints(rawPoints)
        val n = pts.size
        val left = ArrayList<Vec2>(n)
        val right = ArrayList<Vec2>(n)

        var lastNx = 0f
        var lastNy = 1f

        for (i in 0 until n) {
            val curr = pts[i]
            val prev = if (i > 0) pts[i - 1] else curr
            val next = if (i < n - 1) pts[i + 1] else curr

            val dx = next.x - prev.x
            val dy = next.y - prev.y
            val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()

            val nx: Float
            val ny: Float
            if (len > 1e-4f) {
                nx = -dy / len
                ny = dx / len
                lastNx = nx
                lastNy = ny
            } else {
                nx = lastNx
                ny = lastNy
            }

            val dt = if (i > 0) max(1L, curr.timestamp - prev.timestamp) else 16L
            val segLen = if (i > 0) hypot((curr.x - prev.x).toDouble(), (curr.y - prev.y).toDouble()).toFloat() else 0f
            val speed = segLen / dt.toFloat()
            val progress = if (n > 1) i.toFloat() / (n - 1).toFloat() else 0.5f

            val r = computeRadius(
                brushType = brushType,
                baseWidth = baseWidth,
                pressure = curr.pressure,
                tilt = curr.tilt,
                speedPxPerMs = speed,
                progress = progress,
                pressureEnabled = pressureEnabled
            )

            left.add(Vec2(curr.x + nx * r, curr.y + ny * r))
            right.add(Vec2(curr.x - nx * r, curr.y - ny * r))
        }

        val polygon = ArrayList<Vec2>(n * 2)
        polygon.addAll(left)
        for (i in n - 1 downTo 0) {
            polygon.add(right[i])
        }
        return polygon
    }
}
