package com.boundlessnote.app.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boundlessnote.app.model.NoteDocument
import com.boundlessnote.app.model.WorldRect
import com.boundlessnote.app.ui.theme.BoundlessColors
import com.boundlessnote.app.ui.theme.GlassPillSurface
import kotlin.math.max
import kotlin.math.min

/**
 * Collapsible infinite-canvas minimap with cached content bitmap rendering (zero per-frame Path allocation
 * during panning/zooming; only the lightweight blue viewport box updates on camera motion!).
 */
@Composable
fun MinimapOverlay(
    document: NoteDocument,
    revision: Long,
    viewWidthPx: Int,
    viewHeightPx: Int,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onJumpToWorld: (Float, Float) -> Unit,
    onFitAll: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isDark = document.paperBackground.isDark

    if (!expanded) {
        GlassPillSurface(
            darkSurface = isDark,
            shape = RoundedCornerShape(16.dp),
            modifier = modifier.clickable(onClick = onToggleExpanded)
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = if (compact) 9.dp else 12.dp,
                    vertical = if (compact) 6.dp else 8.dp
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Map,
                    contentDescription = "展开小地图",
                    tint = if (isDark) Color(0xFFEAECEF) else BoundlessColors.InkPrimary,
                    modifier = Modifier.size(if (compact) 14.dp else 16.dp)
                )
                Spacer(Modifier.width(if (compact) 4.dp else 6.dp))
                Text(
                    text = "小地图",
                    fontSize = if (compact) 11.sp else 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isDark) Color(0xFFEAECEF) else BoundlessColors.InkPrimary
                )
            }
        }
        return
    }

    val vp = document.viewport
    val vpWorld = if (viewWidthPx > 0 && viewHeightPx > 0 && vp.scale > 0.0) {
        WorldRect(
            minX = ((0.0 - vp.tx) / vp.scale).toFloat(),
            minY = ((0.0 - vp.ty) / vp.scale).toFloat(),
            maxX = ((viewWidthPx - vp.tx) / vp.scale).toFloat(),
            maxY = ((viewHeightPx - vp.ty) / vp.scale).toFloat()
        )
    } else {
        WorldRect(0f, 0f, 1280f, 800f)
    }

    val contentBounds = remember(document.id, revision) { document.computeContentBounds() }
    val mapBounds = (if (contentBounds.isEmpty) vpWorld else contentBounds.union(vpWorld)).expanded(160f)

    // Pre-render the static minimap content into a tiny 360x220 offscreen bitmap only when content/paper changes
    val cachedContentBitmap = remember(document.id, revision, document.paperBackground, mapBounds) {
        renderMinimapContentBitmap(document, mapBounds, widthPx = 360, heightPx = 210)
    }

    GlassPillSurface(
        darkSurface = isDark,
        shape = RoundedCornerShape(if (compact) 15.dp else 18.dp),
        modifier = modifier.width(if (compact) 160.dp else 216.dp)
    ) {
        Column(modifier = Modifier.padding(if (compact) 6.dp else 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (compact) "小地图" else "画布小地图",
                    fontSize = if (compact) 10.5.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDark) Color(0xFFD1D5DB) else BoundlessColors.InkSecondary,
                    modifier = Modifier.padding(start = 4.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onFitAll, modifier = Modifier.size(if (compact) 22.dp else 24.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.CenterFocusStrong,
                            contentDescription = "适配全部内容",
                            tint = BoundlessColors.StarSeaBlue,
                            modifier = Modifier.size(if (compact) 14.dp else 15.dp)
                        )
                    }
                    IconButton(onClick = onToggleExpanded, modifier = Modifier.size(if (compact) 22.dp else 24.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "收起小地图",
                            tint = if (isDark) Color(0xFF9CA3AF) else BoundlessColors.InkSecondary,
                            modifier = Modifier.size(if (compact) 14.dp else 15.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(if (compact) 3.dp else 4.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 92.dp else 126.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(mapBounds) {
                            detectTapGestures { offset ->
                                val (wx, wy) = screenToMinimapWorld(offset, size.width.toFloat(), size.height.toFloat(), mapBounds)
                                onJumpToWorld(wx, wy)
                            }
                        }
                        .pointerInput(mapBounds) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val (wx, wy) = screenToMinimapWorld(change.position, size.width.toFloat(), size.height.toFloat(), mapBounds)
                                onJumpToWorld(wx, wy)
                            }
                        }
                ) {
                    drawImage(
                        image = cachedContentBitmap.asImageBitmap(),
                        dstSize = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
                    )

                    val scale = min(
                        size.width / max(1f, mapBounds.width),
                        size.height / max(1f, mapBounds.height)
                    )
                    val offsetX = (size.width - mapBounds.width * scale) * 0.5f - mapBounds.minX * scale
                    val offsetY = (size.height - mapBounds.height * scale) * 0.5f - mapBounds.minY * scale

                    val vx1 = vpWorld.minX * scale + offsetX
                    val vy1 = vpWorld.minY * scale + offsetY
                    val vw = max(12f, vpWorld.width * scale)
                    val vh = max(10f, vpWorld.height * scale)

                    drawRoundRect(
                        color = BoundlessColors.StarSeaBlue.copy(alpha = 0.14f),
                        topLeft = Offset(vx1, vy1),
                        size = Size(vw, vh),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    drawRoundRect(
                        color = BoundlessColors.StarSeaBlue,
                        topLeft = Offset(vx1, vy1),
                        size = Size(vw, vh),
                        cornerRadius = CornerRadius(4f, 4f),
                        style = Stroke(width = 2.2f)
                    )
                }
            }
        }
    }
}

private fun renderMinimapContentBitmap(
    document: NoteDocument,
    mapBounds: WorldRect,
    widthPx: Int,
    heightPx: Int
): Bitmap {
    val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    val rect = android.graphics.RectF()
    val path = android.graphics.Path()
    val isDark = document.paperBackground.isDark

    paint.style = android.graphics.Paint.Style.FILL
    paint.color = document.paperBackground.colorArgb
    rect.set(0f, 0f, widthPx.toFloat(), heightPx.toFloat())
    c.drawRoundRect(rect, 16f, 16f, paint)

    val scale = min(widthPx / max(1f, mapBounds.width), heightPx / max(1f, mapBounds.height))
    val offsetX = (widthPx - mapBounds.width * scale) * 0.5f - mapBounds.minX * scale
    val offsetY = (heightPx - mapBounds.height * scale) * 0.5f - mapBounds.minY * scale

    fun mx(wx: Float) = wx * scale + offsetX
    fun my(wy: Float) = wy * scale + offsetY

    for (frame in document.frames) {
        paint.color = frame.accentColorArgb
        paint.alpha = 64
        rect.set(mx(frame.x), my(frame.y), mx(frame.x + frame.width), my(frame.y + frame.height))
        c.drawRoundRect(rect, 6f, 6f, paint)
    }

    paint.alpha = 255
    for (img in document.images) {
        if (!document.isLayerVisible(img.layerId)) continue
        paint.color = 0x8894A3B8.toInt()
        rect.set(mx(img.x), my(img.y), mx(img.x + img.width), my(img.y + img.height))
        c.drawRect(rect, paint)
    }

    for (sn in document.stickyNotes) {
        if (!document.isLayerVisible(sn.layerId)) continue
        paint.color = sn.bgColorArgb
        rect.set(mx(sn.x), my(sn.y), mx(sn.x + sn.width), my(sn.y + sn.height))
        c.drawRoundRect(rect, 5f, 5f, paint)
    }

    for (tb in document.textBoxes) {
        if (!document.isLayerVisible(tb.layerId)) continue
        paint.color = 0x7764748B
        rect.set(mx(tb.x), my(tb.y), mx(tb.x + tb.width), my(tb.y + tb.height))
        c.drawRect(rect, paint)
    }

    paint.style = android.graphics.Paint.Style.STROKE
    paint.strokeWidth = 2f
    val step = max(1, document.strokes.size / 400)
    var idx = 0
    while (idx < document.strokes.size) {
        val s = document.strokes[idx]
        if (document.isLayerVisible(s.layerId) && s.points.size >= 2) {
            path.reset()
            path.moveTo(mx(s.points[0].x), my(s.points[0].y))
            val ptStep = max(1, s.points.size / 14)
            var p = ptStep
            while (p < s.points.size) {
                path.lineTo(mx(s.points[p].x), my(s.points[p].y))
                p += ptStep
            }
            path.lineTo(mx(s.points.last().x), my(s.points.last().y))
            paint.color = if (isDark) 0xFFE2E8F0.toInt() else s.colorArgb
            c.drawPath(path, paint)
        }
        idx += step
    }

    return bmp
}

private fun screenToMinimapWorld(
    pos: Offset,
    w: Float,
    h: Float,
    mapBounds: WorldRect
): Pair<Float, Float> {
    val scale = min(w / max(1f, mapBounds.width), h / max(1f, mapBounds.height))
    val offsetX = (w - mapBounds.width * scale) * 0.5f - mapBounds.minX * scale
    val offsetY = (h - mapBounds.height * scale) * 0.5f - mapBounds.minY * scale
    val wx = (pos.x - offsetX) / max(1e-4f, scale)
    val wy = (pos.y - offsetY) / max(1e-4f, scale)
    return wx to wy
}
