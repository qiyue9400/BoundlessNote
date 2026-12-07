package com.boundlessnote.app.engine

import com.boundlessnote.app.model.ImageItem
import com.boundlessnote.app.model.WorldRect
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Handle8 {
    TL, T, TR, R, BR, B, BL, L
}

/**
 * Pure geometry helpers for 8-handle interactive resizing and on-canvas rectangular image cropping.
 */
object ImageTransformEngine {

    fun handlePositions(rect: WorldRect): List<Pair<Handle8, Vec2>> {
        val cx = rect.centerX
        val cy = rect.centerY
        return listOf(
            Handle8.TL to Vec2(rect.minX, rect.minY),
            Handle8.T to Vec2(cx, rect.minY),
            Handle8.TR to Vec2(rect.maxX, rect.minY),
            Handle8.R to Vec2(rect.maxX, cy),
            Handle8.BR to Vec2(rect.maxX, rect.maxY),
            Handle8.B to Vec2(cx, rect.maxY),
            Handle8.BL to Vec2(rect.minX, rect.maxY),
            Handle8.L to Vec2(rect.minX, cy)
        )
    }

    fun hitTestHandle8(wx: Float, wy: Float, rect: WorldRect, hitRadiusWorld: Float): Handle8? {
        var best: Handle8? = null
        var bestDist = hitRadiusWorld
        for ((handle, pos) in handlePositions(rect)) {
            val d = hypot((wx - pos.x).toDouble(), (wy - pos.y).toDouble()).toFloat()
            if (d <= bestDist) {
                bestDist = d
                best = handle
            }
        }
        return best
    }

    /**
     * Resizes [orig] via one of its 8 handles.
     * - Corner handles preserve aspect ratio when [preserveAspectOnCorners] is true (keeps photos undistorted).
     * - Side midpoint handles resize width or height independently.
     */
    fun resizeRectByHandle8(
        orig: WorldRect,
        handle: Handle8,
        wx: Float,
        wy: Float,
        preserveAspectOnCorners: Boolean,
        minW: Float = 64f,
        minH: Float = 48f
    ): WorldRect {
        var l = orig.minX
        var t = orig.minY
        var r = orig.maxX
        var b = orig.maxY
        val origW = max(1f, orig.width)
        val origH = max(1f, orig.height)
        val aspect = origW / origH

        when (handle) {
            Handle8.T -> t = min(wy, b - minH)
            Handle8.B -> b = max(wy, t + minH)
            Handle8.L -> l = min(wx, r - minW)
            Handle8.R -> r = max(wx, l + minW)
            Handle8.TL, Handle8.TR, Handle8.BL, Handle8.BR -> {
                if (!preserveAspectOnCorners) {
                    when (handle) {
                        Handle8.TL -> { l = min(wx, r - minW); t = min(wy, b - minH) }
                        Handle8.TR -> { r = max(wx, l + minW); t = min(wy, b - minH) }
                        Handle8.BL -> { l = min(wx, r - minW); b = max(wy, t + minH) }
                        Handle8.BR -> { r = max(wx, l + minW); b = max(wy, t + minH) }
                        else -> Unit
                    }
                } else {
                    val anchorX = if (handle == Handle8.TL || handle == Handle8.BL) orig.maxX else orig.minX
                    val anchorY = if (handle == Handle8.TL || handle == Handle8.TR) orig.maxY else orig.minY
                    val rawW = abs(wx - anchorX).coerceAtLeast(minW)
                    val rawH = abs(wy - anchorY).coerceAtLeast(minH)
                    val scaleByW = rawW / origW
                    val scaleByH = rawH / origH
                    val uniformScale = max(scaleByW, scaleByH)
                    val newW = (origW * uniformScale).coerceIn(minW, 3000f)
                    val newH = (newW / aspect).coerceIn(minH, 3000f)
                    val finalW = newH * aspect
                    when (handle) {
                        Handle8.TL -> { l = anchorX - finalW; r = anchorX; t = anchorY - newH; b = anchorY }
                        Handle8.TR -> { l = anchorX; r = anchorX + finalW; t = anchorY - newH; b = anchorY }
                        Handle8.BL -> { l = anchorX - finalW; r = anchorX; t = anchorY; b = anchorY + newH }
                        Handle8.BR -> { l = anchorX; r = anchorX + finalW; t = anchorY; b = anchorY + newH }
                        else -> Unit
                    }
                }
            }
        }
        return WorldRect(l, t, r, b)
    }

    /**
     * Adjusts an interactive crop rectangle via any of its 8 handles, strictly clamped within [imageBounds].
     */
    fun adjustCropRectByHandle8(
        imageBounds: WorldRect,
        origCrop: WorldRect,
        handle: Handle8,
        wx: Float,
        wy: Float,
        minSize: Float = 40f
    ): WorldRect {
        val safeMinW = min(minSize, imageBounds.width * 0.5f).coerceAtLeast(12f)
        val safeMinH = min(minSize, imageBounds.height * 0.5f).coerceAtLeast(12f)
        val cx = wx.coerceIn(imageBounds.minX, imageBounds.maxX)
        val cy = wy.coerceIn(imageBounds.minY, imageBounds.maxY)

        var l = origCrop.minX
        var t = origCrop.minY
        var r = origCrop.maxX
        var b = origCrop.maxY

        when (handle) {
            Handle8.TL -> { l = min(cx, r - safeMinW); t = min(cy, b - safeMinH) }
            Handle8.T -> { t = min(cy, b - safeMinH) }
            Handle8.TR -> { r = max(cx, l + safeMinW); t = min(cy, b - safeMinH) }
            Handle8.R -> { r = max(cx, l + safeMinW) }
            Handle8.BR -> { r = max(cx, l + safeMinW); b = max(cy, t + safeMinH) }
            Handle8.B -> { b = max(cy, t + safeMinH) }
            Handle8.BL -> { l = min(cx, r - safeMinW); b = max(cy, t + safeMinH) }
            Handle8.L -> { l = min(cx, r - safeMinW) }
        }
        return WorldRect(
            minX = l.coerceIn(imageBounds.minX, imageBounds.maxX - safeMinW),
            minY = t.coerceIn(imageBounds.minY, imageBounds.maxY - safeMinH),
            maxX = r.coerceIn(imageBounds.minX + safeMinW, imageBounds.maxX),
            maxY = b.coerceIn(imageBounds.minY + safeMinH, imageBounds.maxY)
        )
    }

    fun translateCropRectWithinBounds(
        imageBounds: WorldRect,
        origCrop: WorldRect,
        dx: Float,
        dy: Float
    ): WorldRect {
        val w = origCrop.width.coerceAtMost(imageBounds.width)
        val h = origCrop.height.coerceAtMost(imageBounds.height)
        val newL = (origCrop.minX + dx).coerceIn(imageBounds.minX, imageBounds.maxX - w)
        val newT = (origCrop.minY + dy).coerceIn(imageBounds.minY, imageBounds.maxY - h)
        return WorldRect(newL, newT, newL + w, newT + h)
    }

    /**
     * Commits an interactive world-space crop rectangle onto [img] without distorting or shifting visible pixels.
     * Supports repeated crops (composes with existing crop UV bounds) and 90-degree rotations.
     */
    fun commitWorldCropToImage(img: ImageItem, cropWorldRect: WorldRect): ImageItem {
        val imgW = max(1f, img.width)
        val imgH = max(1f, img.height)
        val relL = ((cropWorldRect.minX - img.x) / imgW).coerceIn(0f, 0.94f)
        val relT = ((cropWorldRect.minY - img.y) / imgH).coerceIn(0f, 0.94f)
        val relR = ((cropWorldRect.maxX - img.x) / imgW).coerceIn(relL + 0.05f, 1f)
        val relB = ((cropWorldRect.maxY - img.y) / imgH).coerceIn(relT + 0.05f, 1f)

        val quad = (((img.rotationDeg / 90f).roundToInt() % 4) + 4) % 4
        val (u0, v0, u1, v1) = when (quad) {
            1 -> Quad4(relT, 1f - relR, relB, 1f - relL)
            2 -> Quad4(1f - relR, 1f - relB, 1f - relL, 1f - relT)
            3 -> Quad4(1f - relB, relL, 1f - relT, relR)
            else -> Quad4(relL, relT, relR, relB)
        }

        val spanU = (img.cropRight - img.cropLeft).coerceAtLeast(0.05f)
        val spanV = (img.cropBottom - img.cropTop).coerceAtLeast(0.05f)
        val nextL = (img.cropLeft + u0 * spanU).coerceIn(0f, 0.94f)
        val nextT = (img.cropTop + v0 * spanV).coerceIn(0f, 0.94f)
        val nextR = (img.cropLeft + u1 * spanU).coerceIn(nextL + 0.05f, 1f)
        val nextB = (img.cropTop + v1 * spanV).coerceIn(nextT + 0.05f, 1f)

        return img.copy(
            x = cropWorldRect.minX,
            y = cropWorldRect.minY,
            width = cropWorldRect.width.coerceAtLeast(32f),
            height = cropWorldRect.height.coerceAtLeast(32f),
            cropLeft = nextL,
            cropTop = nextT,
            cropRight = nextR,
            cropBottom = nextB
        )
    }

    fun rotateImage90(img: ImageItem): ImageItem {
        val cx = img.x + img.width * 0.5f
        val cy = img.y + img.height * 0.5f
        val newW = img.height
        val newH = img.width
        return img.copy(
            x = cx - newW * 0.5f,
            y = cy - newH * 0.5f,
            width = newW,
            height = newH,
            rotationDeg = (img.rotationDeg + 90f) % 360f
        )
    }

    fun resetCropToFullImage(img: ImageItem): ImageItem {
        if (img.cropLeft <= 0.001f && img.cropTop <= 0.001f && img.cropRight >= 0.999f && img.cropBottom >= 0.999f) {
            return img
        }
        val quad = (((img.rotationDeg / 90f).roundToInt() % 4) + 4) % 4
        val (relL, relT, relR, relB) = when (quad) {
            1 -> Quad4(1f - img.cropBottom, img.cropLeft, 1f - img.cropTop, img.cropRight)
            2 -> Quad4(1f - img.cropRight, 1f - img.cropBottom, 1f - img.cropLeft, 1f - img.cropTop)
            3 -> Quad4(img.cropTop, 1f - img.cropRight, img.cropBottom, 1f - img.cropLeft)
            else -> Quad4(img.cropLeft, img.cropTop, img.cropRight, img.cropBottom)
        }
        val spanX = (relR - relL).coerceAtLeast(0.05f)
        val spanY = (relB - relT).coerceAtLeast(0.05f)
        val fullW = (img.width / spanX).coerceIn(64f, 2400f)
        val fullH = (img.height / spanY).coerceIn(48f, 2400f)
        val fullX = img.x - relL * fullW
        val fullY = img.y - relT * fullH
        return img.copy(
            x = fullX,
            y = fullY,
            width = fullW,
            height = fullH,
            cropLeft = 0f,
            cropTop = 0f,
            cropRight = 1f,
            cropBottom = 1f
        )
    }

    private data class Quad4(val u0: Float, val v0: Float, val u1: Float, val v1: Float)
}
