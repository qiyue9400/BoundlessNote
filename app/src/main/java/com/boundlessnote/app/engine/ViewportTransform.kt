package com.boundlessnote.app.engine

import com.boundlessnote.app.model.ViewportState
import com.boundlessnote.app.model.WorldRect
import kotlin.math.max
import kotlin.math.min

class ViewportTransform(
    var tx: Double = 0.0,
    var ty: Double = 0.0,
    var scale: Double = 1.0
) {
    companion object {
        const val MIN_SCALE = 0.10
        const val MAX_SCALE = 8.00
    }

    fun fromState(state: ViewportState) {
        tx = state.tx
        ty = state.ty
        scale = state.scale.coerceIn(MIN_SCALE, MAX_SCALE)
    }

    fun toState(): ViewportState = ViewportState(tx = tx, ty = ty, scale = scale)

    fun worldToScreenX(wx: Float): Float = (wx.toDouble() * scale + tx).toFloat()
    fun worldToScreenY(wy: Float): Float = (wy.toDouble() * scale + ty).toFloat()

    fun screenToWorldX(sx: Float): Float = ((sx.toDouble() - tx) / scale).toFloat()
    fun screenToWorldY(sy: Float): Float = ((sy.toDouble() - ty) / scale).toFloat()

    fun visibleWorldRect(viewWidth: Int, viewHeight: Int, marginPx: Float = 0f): WorldRect {
        if (viewWidth <= 0 || viewHeight <= 0) return WorldRect.EMPTY
        val minX = screenToWorldX(-marginPx)
        val minY = screenToWorldY(-marginPx)
        val maxX = screenToWorldX(viewWidth + marginPx)
        val maxY = screenToWorldY(viewHeight + marginPx)
        return WorldRect(minX, minY, maxX, maxY)
    }

    fun panBy(dxScreen: Float, dyScreen: Float) {
        tx += dxScreen.toDouble()
        ty += dyScreen.toDouble()
    }

    fun zoomAt(factor: Double, pivotScreenX: Float, pivotScreenY: Float) {
        if (factor <= 0.0 || !factor.isFinite()) return
        val newScale = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        val actualFactor = newScale / scale
        tx = pivotScreenX.toDouble() - (pivotScreenX.toDouble() - tx) * actualFactor
        ty = pivotScreenY.toDouble() - (pivotScreenY.toDouble() - ty) * actualFactor
        scale = newScale
    }

    fun fitBounds(bounds: WorldRect, viewWidth: Int, viewHeight: Int, paddingPx: Float = 72f) {
        if (bounds.isEmpty || viewWidth <= 0 || viewHeight <= 0) return
        val availW = max(64.0, viewWidth.toDouble() - paddingPx * 2.0)
        val availH = max(64.0, viewHeight.toDouble() - paddingPx * 2.0)
        val bw = max(1.0, bounds.width.toDouble())
        val bh = max(1.0, bounds.height.toDouble())
        val targetScale = min(availW / bw, availH / bh).coerceIn(MIN_SCALE, min(2.0, MAX_SCALE))
        scale = targetScale
        tx = viewWidth * 0.5 - bounds.centerX.toDouble() * scale
        ty = viewHeight * 0.5 - bounds.centerY.toDouble() * scale
    }

    fun setZoomCentered(targetScale: Double, viewWidth: Int, viewHeight: Int) {
        if (viewWidth <= 0 || viewHeight <= 0) {
            scale = targetScale.coerceIn(MIN_SCALE, MAX_SCALE)
            return
        }
        val cx = viewWidth * 0.5f
        val cy = viewHeight * 0.5f
        zoomAt(targetScale / scale, cx, cy)
    }

    fun zoomPercent(): Int = (scale * 100.0).toInt().coerceIn(10, 800)
}
