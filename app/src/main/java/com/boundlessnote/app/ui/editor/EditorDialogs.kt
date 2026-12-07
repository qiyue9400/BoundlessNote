package com.boundlessnote.app.ui.editor

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.boundlessnote.app.data.AudioPlaybackState
import com.boundlessnote.app.data.RecentPhotoItem
import com.boundlessnote.app.engine.PagedNotebookPolicy
import com.boundlessnote.app.model.AudioClip
import com.boundlessnote.app.model.BrushType
import com.boundlessnote.app.model.DocumentSearchHit
import com.boundlessnote.app.model.EraserMode
import com.boundlessnote.app.model.FrameAnchor
import com.boundlessnote.app.model.GridPattern
import com.boundlessnote.app.model.ImageItem
import com.boundlessnote.app.model.LayerItem
import com.boundlessnote.app.model.LineStyle
import com.boundlessnote.app.model.NoteDocument
import com.boundlessnote.app.model.NoteMode
import com.boundlessnote.app.model.PagePreset
import com.boundlessnote.app.model.PaperBackground
import com.boundlessnote.app.model.PenSlot
import com.boundlessnote.app.model.PresetPalette
import com.boundlessnote.app.model.StickerAsset
import com.boundlessnote.app.model.StickyNoteItem
import com.boundlessnote.app.model.TapePattern
import com.boundlessnote.app.model.TextBoxItem
import com.boundlessnote.app.ui.theme.BoundlessColors
import com.boundlessnote.app.ui.theme.GlassPillSurface
import com.boundlessnote.app.ui.theme.liquidBounceClickable
import kotlin.math.roundToInt

@Composable
internal fun CompactOptionPill(
    label: String,
    selected: Boolean,
    darkSurface: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = BoundlessColors.StarSeaBlue
) {
    val bg = when {
        selected -> activeColor
        darkSurface -> Color(0x1EFFFFFF)
        else -> Color(0x88FFFFFF)
    }
    val borderColor = when {
        selected -> activeColor
        darkSurface -> Color(0x30FFFFFF)
        else -> Color(0x220F172A)
    }
    val textColor = when {
        selected -> Color.White
        darkSurface -> Color(0xFFE5E7EB)
        else -> BoundlessColors.InkPrimary
    }
    Box(
        modifier = modifier
            .height(27.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(0.8.dp, borderColor, RoundedCornerShape(9.dp))
            .liquidBounceClickable(pressedScale = 0.95f, onClick = onClick)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
    }
}

@Composable
fun PenSettingsPopover(
    slot: PenSlot,
    customColors: List<Int>,
    autoStraightenHighlighter: Boolean,
    darkSurface: Boolean,
    onUpdate: (PenSlot) -> Unit,
    onToggleAutoStraightenHighlighter: () -> Unit,
    onPickEyedropper: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fg = if (darkSurface) Color(0xFFEAECEF) else BoundlessColors.InkPrimary
    val subFg = if (darkSurface) Color(0xFF9CA3AF) else BoundlessColors.InkSecondary
    val dividerColor = if (darkSurface) Color(0x26FFFFFF) else Color(0x180F172A)

    GlassPillSurface(
        darkSurface = darkSurface,
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 14.dp,
        tintBoost = 1.08f,
        modifier = modifier
            .widthIn(max = 272.dp)
            .fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Row 1: 5 compact brush pills + Eyedropper button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrushType.entries.forEach { brush ->
                    val shortLabel = when (brush) {
                        BrushType.FOUNTAIN_PEN -> "钢笔"
                        BrushType.BALLPOINT -> "圆珠"
                        BrushType.PENCIL -> "铅笔"
                        BrushType.HIGHLIGHTER -> "荧光"
                        BrushType.LASER -> "激光"
                    }
                    CompactOptionPill(
                        label = shortLabel,
                        selected = slot.brushType == brush,
                        darkSurface = darkSurface,
                        onClick = {
                            val defaultW = when (brush) {
                                BrushType.HIGHLIGHTER -> 20f
                                BrushType.LASER -> 5f
                                BrushType.PENCIL -> 4.2f
                                else -> if (slot.baseWidth > 14f) 3.6f else slot.baseWidth
                            }
                            onUpdate(slot.copy(brushType = brush, baseWidth = defaultW))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(27.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(BoundlessColors.StarSeaBlue.copy(alpha = if (darkSurface) 0.28f else 0.14f))
                        .border(0.8.dp, BoundlessColors.StarSeaBlue.copy(alpha = 0.42f), RoundedCornerShape(9.dp))
                        .liquidBounceClickable(pressedScale = 0.93f) {
                            onDismiss()
                            onPickEyedropper()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Colorize,
                        contentDescription = "吸管取色",
                        tint = BoundlessColors.StarSeaBlue,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            // Row 2: 3 thickness presets + slim slider + readout
            val isHighlighter = slot.brushType == BrushType.HIGHLIGHTER
            val range = if (isHighlighter) 10f..40f else 1.5f..18f
            val presets = if (isHighlighter) listOf(14f, 22f, 32f) else listOf(2.4f, 4.5f, 8.5f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                presets.forEachIndexed { idx, presetW ->
                    val isNear = kotlin.math.abs(slot.baseWidth - presetW) < (if (isHighlighter) 3.5f else 0.9f)
                    val dotDp = (5 + idx * 3).dp
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(
                                if (isNear) BoundlessColors.StarSeaBlue.copy(alpha = if (darkSurface) 0.34f else 0.16f)
                                else if (darkSurface) Color(0x1AFFFFFF) else Color(0x70FFFFFF)
                            )
                            .border(
                                0.8.dp,
                                if (isNear) BoundlessColors.StarSeaBlue else dividerColor,
                                CircleShape
                            )
                            .clickable { onUpdate(slot.copy(baseWidth = presetW)) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(dotDp)
                                .clip(CircleShape)
                                .background(if (isNear) BoundlessColors.StarSeaBlue else fg)
                        )
                    }
                }
                Slider(
                    value = slot.baseWidth.coerceIn(range.start, range.endInclusive),
                    onValueChange = { onUpdate(slot.copy(baseWidth = it)) },
                    valueRange = range,
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                )
                Text(
                    text = "${slot.baseWidth.roundToInt()}px",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = subFg
                )
            }

            // Row 3: Single compact horizontal scrollable palette (presets + custom colors)
            val palette = if (isHighlighter) PresetPalette.highlighterColors else PresetPalette.inkColors
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                palette.forEach { argb ->
                    ColorDot(argb = argb, selected = slot.colorArgb == argb, sizeDp = 24) {
                        onUpdate(slot.copy(colorArgb = argb))
                    }
                }
                if (customColors.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(18.dp)
                            .background(dividerColor)
                    )
                    customColors.take(6).forEach { argb ->
                        ColorDot(argb = argb, selected = slot.colorArgb == argb, sizeDp = 22) {
                            onUpdate(slot.copy(colorArgb = argb))
                        }
                    }
                }
            }

            HorizontalDivider(color = dividerColor)

            // Row 4: Line style + compact toggle chips (replaces 3 tall Material Switches)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LineStyle.entries.forEach { ls ->
                    CompactOptionPill(
                        label = ls.displayName,
                        selected = slot.lineStyle == ls,
                        darkSurface = darkSurface,
                        onClick = { onUpdate(slot.copy(lineStyle = ls)) }
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(16.dp)
                        .background(dividerColor)
                )
                CompactOptionPill(
                    label = "压感",
                    selected = slot.pressureEnabled,
                    darkSurface = darkSurface,
                    activeColor = BoundlessColors.Emerald,
                    onClick = { onUpdate(slot.copy(pressureEnabled = !slot.pressureEnabled)) }
                )
                CompactOptionPill(
                    label = "成形",
                    selected = slot.holdToShape,
                    darkSurface = darkSurface,
                    activeColor = BoundlessColors.Emerald,
                    onClick = { onUpdate(slot.copy(holdToShape = !slot.holdToShape)) }
                )
                if (isHighlighter) {
                    CompactOptionPill(
                        label = "拉直",
                        selected = autoStraightenHighlighter,
                        darkSurface = darkSurface,
                        activeColor = BoundlessColors.Emerald,
                        onClick = onToggleAutoStraightenHighlighter
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorDot(argb: Int, selected: Boolean, sizeDp: Int = 28, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(Color(argb))
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) BoundlessColors.StarSeaBlue else Color(0x33000000),
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = if (argb == 0xFFFACC15.toInt() || argb == 0xFFFFFFFF.toInt()) Color.Black else Color.White,
                modifier = Modifier.size((sizeDp * 0.56f).dp)
            )
        }
    }
}

@Composable
fun TapeSettingsPopover(
    colorArgb: Int,
    pattern: TapePattern,
    width: Float,
    darkSurface: Boolean,
    onUpdate: (color: Int?, pattern: TapePattern?, width: Float?) -> Unit,
    onRevealAll: () -> Unit,
    onCoverAll: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val subFg = if (darkSurface) Color(0xFF9CA3AF) else BoundlessColors.InkSecondary
    val dividerColor = if (darkSurface) Color(0x26FFFFFF) else Color(0x180F172A)

    GlassPillSurface(
        darkSurface = darkSurface,
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 14.dp,
        tintBoost = 1.08f,
        modifier = modifier
            .widthIn(max = 248.dp)
            .fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                TapePattern.entries.forEach { p ->
                    CompactOptionPill(
                        label = p.displayName.removeSuffix("遮罩"),
                        selected = pattern == p,
                        darkSurface = darkSurface,
                        onClick = { onUpdate(null, p, null) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PresetPalette.tapeColors.forEach { c ->
                    ColorDot(argb = c, selected = colorArgb == c, sizeDp = 23) {
                        onUpdate(c, null, null)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("宽度", fontSize = 11.sp, color = subFg)
                Slider(
                    value = width.coerceIn(14f, 64f),
                    onValueChange = { onUpdate(null, null, it) },
                    valueRange = 14f..64f,
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                )
                Text("${width.roundToInt()}px", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = subFg)
            }

            HorizontalDivider(color = dividerColor)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactOptionPill(
                    label = "全部揭开",
                    selected = false,
                    darkSurface = darkSurface,
                    onClick = { onRevealAll(); onDismiss() },
                    modifier = Modifier.weight(1f)
                )
                CompactOptionPill(
                    label = "全部遮盖",
                    selected = true,
                    darkSurface = darkSurface,
                    onClick = { onCoverAll(); onDismiss() },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun EraserSettingsPopover(
    mode: EraserMode,
    radius: Float,
    darkSurface: Boolean,
    onModeChange: (EraserMode) -> Unit,
    onRadiusChange: (Float) -> Unit,
    onDismiss: () -> Unit,
    clearPageLabel: String = "清空本页",
    onClearCurrentPage: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val subFg = if (darkSurface) Color(0xFF9CA3AF) else BoundlessColors.InkSecondary
    val dividerColor = if (darkSurface) Color(0x26FFFFFF) else Color(0x180F172A)
    var confirmClear by remember { mutableStateOf(false) }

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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                EraserMode.entries.forEach { m ->
                    CompactOptionPill(
                        label = m.displayName,
                        selected = mode == m,
                        darkSurface = darkSurface,
                        onClick = { onModeChange(m) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("范围", fontSize = 11.sp, color = subFg)
                Slider(
                    value = radius.coerceIn(8f, 64f),
                    onValueChange = onRadiusChange,
                    valueRange = 8f..64f,
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                )
                Text("${radius.roundToInt()}px", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = subFg)
            }

            if (onClearCurrentPage != null) {
                HorizontalDivider(color = dividerColor)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (confirmClear) BoundlessColors.DangerRed
                            else BoundlessColors.DangerRed.copy(alpha = if (darkSurface) 0.20f else 0.10f)
                        )
                        .border(
                            0.8.dp,
                            BoundlessColors.DangerRed.copy(alpha = if (confirmClear) 0.9f else 0.35f),
                            RoundedCornerShape(10.dp)
                        )
                        .liquidBounceClickable(pressedScale = 0.96f) {
                            if (confirmClear) {
                                onClearCurrentPage()
                                confirmClear = false
                                onDismiss()
                            } else {
                                confirmClear = true
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Rounded.DeleteSweep,
                        contentDescription = null,
                        tint = if (confirmClear) Color.White else BoundlessColors.DangerRed,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (confirmClear) "再次点击确认清空（可撤销）" else clearPageLabel,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (confirmClear) Color.White else BoundlessColors.DangerRed
                    )
                }
            }
        }
    }
}

@Composable
fun LayersManagerDialog(
    layers: List<LayerItem>,
    activeLayerId: String,
    onSelectActive: (String) -> Unit,
    onAddLayer: (String) -> Unit,
    onToggleVisible: (String) -> Unit,
    onToggleLocked: (String) -> Unit,
    onOpacityChange: (String, Float) -> Unit,
    onMoveOrder: (String, Int) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    // Display top layer first (highest order on top)
    val sortedDesc = remember(layers) { layers.sortedByDescending { it.order } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Layers, contentDescription = null, tint = BoundlessColors.StarSeaBlue)
                Spacer(Modifier.width(8.dp))
                Text("图层管理", fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("新建图层名称（如：草稿层）") }
                    )
                    Button(onClick = {
                        onAddLayer(newName)
                        newName = ""
                    }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }

                LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sortedDesc, key = { it.id }) { layer ->
                        val isActive = layer.id == activeLayerId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isActive) BoundlessColors.StarSeaBlue.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectActive(layer.id) }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (isActive) "● ${layer.name}" else layer.name,
                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { onMoveOrder(layer.id, +1) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "上移", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { onMoveOrder(layer.id, -1) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "下移", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { onToggleVisible(layer.id) }, modifier = Modifier.size(28.dp)) {
                                        Icon(
                                            if (layer.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                            contentDescription = "显隐",
                                            tint = if (layer.visible) BoundlessColors.StarSeaBlue else Color.Gray,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    IconButton(onClick = { onToggleLocked(layer.id) }, modifier = Modifier.size(28.dp)) {
                                        Icon(
                                            if (layer.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                            contentDescription = "锁定",
                                            tint = if (layer.locked) BoundlessColors.DangerRed else Color.Gray,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    if (layers.size > 1) {
                                        IconButton(onClick = { onDeleteLayer(layer.id) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "删除图层", tint = BoundlessColors.DangerRed, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("透明度 ${(layer.opacity * 100).toInt()}%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(8.dp))
                                    Slider(
                                        value = layer.opacity,
                                        onValueChange = { onOpacityChange(layer.id, it) },
                                        valueRange = 0.1f..1f,
                                        modifier = Modifier.weight(1f).height(26.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } }
    )
}

@Composable
fun AudioNotesDialog(
    clips: List<AudioClip>,
    audioState: AudioPlaybackState,
    onToggleRecord: () -> Unit,
    onPlayClip: (AudioClip) -> Unit,
    onStopPlayback: () -> Unit,
    onDeleteClip: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = BoundlessColors.StarSeaBlue)
                Spacer(Modifier.width(8.dp))
                Text("语音同步笔记", fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "边录音边手写时，系统会为每条笔画绑定精确时间戳；回放时用抓手工具点一下字迹，即可秒跳到当时讲到的位置。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onToggleRecord,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (audioState.isRecording) BoundlessColors.DangerRed else BoundlessColors.StarSeaBlue
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(if (audioState.isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (audioState.isRecording) "停止录音 (${formatDurationMs(audioState.recordingElapsedMs)})"
                        else "开始同步录音"
                    )
                }

                if (clips.isEmpty()) {
                    Text("当前笔记还没有录音记录。", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(clips.reversed(), key = { it.id }) { clip ->
                            val isThisPlaying = audioState.activeClipId == clip.id && audioState.isPlaying
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { if (isThisPlaying) onStopPlayback() else onPlayClip(clip) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        if (isThisPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = BoundlessColors.StarSeaBlue
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(clip.title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    Text("时长 ${formatDurationMs(clip.durationMs)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { onDeleteClip(clip.id) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "删除录音", tint = BoundlessColors.DangerRed, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
fun InDocumentSearchDialog(
    doc: NoteDocument,
    onSelectHit: (DocumentSearchHit) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val hits = remember(query, doc.updatedAt) { doc.searchHits(query) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("画布内全文定位", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("搜索画板名、文本框、便利贴内容...") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (query.isBlank()) {
                    Text("输入关键词后点击结果，视野将平滑飞到对应卡片或画板位置。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (hits.isEmpty()) {
                    Text("当前笔记内未找到匹配内容。", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(hits, key = { "${it.kind}_${it.itemId}" }) { hit ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .clickable {
                                        onSelectHit(hit)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(shape = RoundedCornerShape(6.dp), color = BoundlessColors.StarSeaBlue.copy(alpha = 0.16f)) {
                                    Text(
                                        hit.kind.label,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = BoundlessColors.StarSeaBlue,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(hit.snippet, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
fun PaperTemplateMiniature(
    pattern: GridPattern,
    paper: PaperBackground,
    modifier: Modifier = Modifier,
    gridSpacing: Float = 36f,
    gridOpacity: Float = 1.0f
) {
    Canvas(modifier = modifier.background(Color(paper.colorArgb))) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas

        val op = gridOpacity.coerceIn(0.35f, 1.45f)
        val density = (36f / gridSpacing.coerceIn(18f, 72f)).coerceIn(0.55f, 1.8f)
        val lineColor = Color(paper.gridColorArgb)
        val accentColor = if (paper.isDark) Color(0xFF60A5FA) else Color(0xFFE11D48)
        fun lc(alpha: Float) = lineColor.copy(alpha = (alpha * op).coerceIn(0.08f, 1f))
        fun ac(alpha: Float) = accentColor.copy(alpha = (alpha * op).coerceIn(0.10f, 1f))

        when (pattern) {
            GridPattern.NONE -> Unit

            GridPattern.GRID -> {
                val cols = (6f * density).roundToInt().coerceIn(3, 12)
                val rows = (4f * density).roundToInt().coerceIn(2, 9)
                for (i in 1 until cols) {
                    val x = w * i / cols
                    drawLine(lc(0.72f), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                }
                for (j in 1 until rows) {
                    val y = h * j / rows
                    drawLine(lc(0.72f), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                }
            }

            GridPattern.LINED -> {
                val rows = (5f * density).roundToInt().coerceIn(3, 10)
                for (j in 1..rows) {
                    val y = h * (j / (rows + 1f))
                    drawLine(lc(0.85f), Offset(0f, y), Offset(w, y), strokeWidth = 1.1f)
                }
            }

            GridPattern.NARROW_LINED -> {
                val rows = (8f * density).roundToInt().coerceIn(4, 14)
                for (j in 1..rows) {
                    val y = h * (j / (rows + 1f))
                    drawLine(lc(0.82f), Offset(0f, y), Offset(w, y), strokeWidth = 0.9f)
                }
                drawLine(ac(0.55f), Offset(w * 0.14f, 0f), Offset(w * 0.14f, h), strokeWidth = 1.1f)
            }

            GridPattern.DOTS -> {
                val cols = (7f * density).roundToInt().coerceIn(4, 12)
                val rows = (5f * density).roundToInt().coerceIn(3, 9)
                for (i in 1 until cols) {
                    for (j in 1 until rows) {
                        drawCircle(lc(0.9f), radius = 1.4f, center = Offset(w * i / cols, h * j / rows))
                    }
                }
            }

            GridPattern.SMALL_WAVE -> {
                val rows = (6f * density).roundToInt().coerceIn(3, 11)
                val waves = (6f * density).roundToInt().coerceIn(4, 10)
                val halfStep = w / (waves * 2f)
                val amp = (h * 0.032f).coerceIn(1.5f, 3.2f)
                for (j in 1..rows) {
                    val y = h * (j / (rows + 1f))
                    val p = Path()
                    p.moveTo(0f, y)
                    var x = 0f
                    var up = true
                    while (x < w + halfStep) {
                        p.quadraticTo(x + halfStep * 0.5f, if (up) y - amp else y + amp, x + halfStep, y)
                        x += halfStep
                        up = !up
                    }
                    drawPath(p, color = lc(0.88f), style = Stroke(width = 1.1f))
                }
            }

            GridPattern.MEDIUM_PLAID -> {
                val cols = (4f * density).roundToInt().coerceIn(2, 8)
                val rows = (3f * density).roundToInt().coerceIn(2, 6)
                val cellW = w / cols
                val cellH = h / rows
                for (j in 0 until rows step 2) {
                    drawRect(lc(0.28f), Offset(0f, j * cellH), Size(w, cellH * 0.48f))
                }
                for (i in 0 until cols step 2) {
                    drawRect(lc(0.24f), Offset(i * cellW, 0f), Size(cellW * 0.48f, h))
                }
                for (i in 1 until cols) {
                    drawLine(lc(0.65f), Offset(i * cellW, 0f), Offset(i * cellW, h), strokeWidth = 0.9f)
                }
                for (j in 1 until rows) {
                    drawLine(lc(0.65f), Offset(0f, j * cellH), Offset(w, j * cellH), strokeWidth = 0.9f)
                }
            }

            GridPattern.CORNELL -> {
                val headerY = h * 0.20f
                val summaryY = h * 0.80f
                val cueX = w * 0.28f
                val rows = (4f * density).roundToInt().coerceIn(2, 8)
                for (j in 1..rows) {
                    val y = headerY + (summaryY - headerY) * (j / (rows + 1f))
                    drawLine(lc(0.72f), Offset(0f, y), Offset(w, y), strokeWidth = 0.9f)
                }
                drawLine(ac(0.72f), Offset(0f, headerY), Offset(w, headerY), strokeWidth = 1.3f)
                drawLine(ac(0.72f), Offset(0f, summaryY), Offset(w, summaryY), strokeWidth = 1.3f)
                drawLine(ac(0.72f), Offset(cueX, headerY), Offset(cueX, summaryY), strokeWidth = 1.3f)
            }

            GridPattern.TODO_LIST -> {
                val rows = (5f * density).roundToInt().coerceIn(3, 9)
                val boxSize = (h * 0.085f).coerceIn(3.5f, 8f)
                val divX = w * 0.24f
                drawLine(lc(0.65f), Offset(divX, 0f), Offset(divX, h), strokeWidth = 0.9f)
                for (j in 1..rows) {
                    val y = h * (j / (rows + 1f))
                    drawLine(lc(0.78f), Offset(0f, y), Offset(w, y), strokeWidth = 0.9f)
                    drawRoundRect(
                        color = lc(0.95f),
                        topLeft = Offset(w * 0.08f, y - boxSize - 2f),
                        size = Size(boxSize, boxSize),
                        cornerRadius = CornerRadius(1.8f, 1.8f),
                        style = Stroke(width = 1.0f)
                    )
                }
            }

            GridPattern.ENGLISH_FOUR_LINE -> {
                val groups = (3f * density).roundToInt().coerceIn(2, 5)
                val groupPitch = h / (groups + 0.5f)
                val sub = groupPitch * 0.18f
                val padX = w * 0.08f
                for (g in 0 until groups) {
                    val baseTop = groupPitch * 0.35f + g * groupPitch
                    drawLine(lc(0.65f), Offset(padX, baseTop), Offset(w - padX, baseTop), strokeWidth = 0.8f)
                    drawLine(lc(0.8f), Offset(padX, baseTop + sub), Offset(w - padX, baseTop + sub), strokeWidth = 0.8f)
                    drawLine(ac(0.8f), Offset(padX, baseTop + sub * 2f), Offset(w - padX, baseTop + sub * 2f), strokeWidth = 1.1f)
                    drawLine(lc(0.65f), Offset(padX, baseTop + sub * 3f), Offset(w - padX, baseTop + sub * 3f), strokeWidth = 0.8f)
                }
            }

            GridPattern.ISOMETRIC -> {
                val cols = (5f * density).roundToInt().coerceIn(3, 9)
                val step = w / cols.toFloat()
                val slope = 0.57735f
                for (i in 1 until cols) {
                    drawLine(lc(0.55f), Offset(i * step, 0f), Offset(i * step, h), strokeWidth = 0.8f)
                }
                for (k in -4..8) {
                    val y0 = k * step * slope * 2f
                    drawLine(lc(0.55f), Offset(0f, y0), Offset(w, y0 + w * slope), strokeWidth = 0.8f)
                    drawLine(lc(0.55f), Offset(0f, y0 + w * slope), Offset(w, y0), strokeWidth = 0.8f)
                }
            }

            GridPattern.MUSIC_STAFF -> {
                val staves = (2f * density).roundToInt().coerceIn(1, 4)
                val pitch = h / (staves + 0.25f)
                val gap = (h * 0.048f / (staves / 2f).coerceAtLeast(0.85f)).coerceIn(2.2f, 5.5f)
                val padX = w * 0.1f
                for (s in 0 until staves) {
                    val topY = h * 0.14f + s * pitch
                    for (l in 0..4) {
                        val y = topY + l * gap
                        drawLine(lc(0.9f), Offset(padX, y), Offset(w - padX, y), strokeWidth = 0.9f)
                    }
                    drawLine(lc(0.95f), Offset(padX, topY), Offset(padX, topY + 4 * gap), strokeWidth = 1.2f)
                    drawLine(lc(0.95f), Offset(w - padX, topY), Offset(w - padX, topY + 4 * gap), strokeWidth = 1.2f)
                }
            }
        }
    }
}

@Composable
fun PaperTemplateGalleryGrid(
    selectedPattern: GridPattern,
    paper: PaperBackground,
    onSelect: (GridPattern) -> Unit,
    columns: Int = 3,
    gridSpacing: Float = 36f,
    gridOpacity: Float = 1.0f
) {
    val rows = remember(columns) { GridPattern.entries.chunked(columns) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { pat ->
                    val selected = pat == selectedPattern
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) BoundlessColors.StarSeaBlue.copy(alpha = 0.10f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            )
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) BoundlessColors.StarSeaBlue else Color(0x22000000),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelect(pat) }
                            .padding(6.dp)
                    ) {
                        PaperTemplateMiniature(
                            pattern = pat,
                            paper = paper,
                            gridSpacing = gridSpacing,
                            gridOpacity = gridOpacity,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(if (columns >= 4) 1.85f else 1.55f)
                                .clip(RoundedCornerShape(7.dp))
                                .border(0.8.dp, Color(0x22000000), RoundedCornerShape(7.dp))
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = pat.displayName,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) BoundlessColors.StarSeaBlue else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                repeat(columns - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaperSettingsDialog(
    doc: NoteDocument,
    currentPageIndex: Int,
    smartDarkInversion: Boolean,
    onPaperChange: (PaperBackground) -> Unit,
    onTemplateApply: (pageIndex: Int, pattern: GridPattern, applyToAll: Boolean) -> Unit,
    onSpacingChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onTogglePageFooter: () -> Unit,
    onPresetChange: (PagePreset) -> Unit,
    onToggleSmartInversion: () -> Unit,
    onAddPage: () -> Unit,
    onDismiss: () -> Unit
) {
    var applyToAllPages by remember(doc.id) { mutableStateOf(false) }
    val safePageIdx = currentPageIndex.coerceIn(0, doc.pageCount.coerceAtLeast(1) - 1)
    val effectiveSelectedPattern = if (doc.mode == NoteMode.PAGED && !applyToAllPages) {
        doc.templateForPage(safePageIdx)
    } else {
        doc.gridPattern
    }
    val darkChrome = doc.paperBackground.isDark
    val fg = if (darkChrome) Color(0xFFF0F2F5) else BoundlessColors.InkPrimary
    val subFg = if (darkChrome) Color(0xFF9AA3B2) else BoundlessColors.InkSecondary
    val dialogScrollState = rememberScrollState()
    LaunchedEffect(Unit) { dialogScrollState.scrollTo(0) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            GlassPillSurface(
                darkSurface = darkChrome,
                shape = RoundedCornerShape(28.dp),
                shadowElevation = 22.dp,
                tintBoost = 1.12f,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 18.dp)
                    .widthIn(max = 880.dp)
                    .fillMaxWidth()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            ) {
            BoxWithConstraints(modifier = Modifier.padding(22.dp)) {
                val wideTwoCol = maxWidth >= 660.dp

                val templatesPane: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (doc.mode == NoteMode.PAGED) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("纸张模板（12 款）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = subFg)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = !applyToAllPages,
                                        onClick = { applyToAllPages = false },
                                        label = { Text("仅第 ${safePageIdx + 1} 页", fontSize = 11.sp) }
                                    )
                                    FilterChip(
                                        selected = applyToAllPages,
                                        onClick = { applyToAllPages = true },
                                        label = { Text("全部页", fontSize = 11.sp) }
                                    )
                                }
                            }
                        } else {
                            Text("底纹模板（12 款）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = subFg)
                        }

                        PaperTemplateGalleryGrid(
                            selectedPattern = effectiveSelectedPattern,
                            paper = doc.paperBackground,
                            onSelect = { pat ->
                                onTemplateApply(safePageIdx, pat, doc.mode != NoteMode.PAGED || applyToAllPages)
                            },
                            columns = if (wideTwoCol) 4 else 3,
                            gridSpacing = doc.gridSpacing,
                            gridOpacity = doc.gridOpacity
                        )
                    }
                }

                val controlsPane: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("纸张底色", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = subFg)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PaperBackground.entries.forEach { bg ->
                                val selected = doc.paperBackground == bg
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.liquidBounceClickable { onPaperChange(bg) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(Color(bg.colorArgb))
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) BoundlessColors.StarSeaBlue else Color(0x33000000),
                                                shape = RoundedCornerShape(11.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = if (bg.isDark) Color.White else BoundlessColors.StarSeaBlue,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(bg.displayName, fontSize = 10.sp, color = fg)
                                }
                            }
                        }

                        if (doc.mode == NoteMode.PAGED) {
                            HorizontalDivider(color = if (darkChrome) Color(0x22FFFFFF) else Color(0x16000000))
                            Text("页面比例", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = subFg)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                PagePreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = doc.pagePreset == preset,
                                        onClick = { onPresetChange(preset) },
                                        label = { Text(preset.displayName, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = if (darkChrome) Color(0x22FFFFFF) else Color(0x16000000))

                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("行高 / 网格间距", fontSize = 12.sp, color = subFg)
                                Text("${doc.gridSpacing.toInt()} px", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg)
                            }
                            Slider(value = doc.gridSpacing.coerceIn(18f, 72f), onValueChange = onSpacingChange, valueRange = 18f..72f)
                        }

                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("底纹线条深浅", fontSize = 12.sp, color = subFg)
                                Text("${(doc.gridOpacity * 100).roundToInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg)
                            }
                            Slider(value = doc.gridOpacity.coerceIn(0.35f, 1.45f), onValueChange = onOpacityChange, valueRange = 0.35f..1.45f)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("暗色笔迹智能反色", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg)
                                Text("切暗夜纸面自动提亮黑字", fontSize = 10.sp, color = subFg)
                            }
                            Switch(checked = smartDarkInversion, onCheckedChange = { onToggleSmartInversion() })
                        }

                        if (doc.mode == NoteMode.PAGED) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("显示页码水印", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg)
                                Switch(checked = doc.showPageFooter, onCheckedChange = { onTogglePageFooter() })
                            }
                            OutlinedButton(onClick = onAddPage, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                                Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("末尾新增一页（共 ${doc.pageCount} 页）", fontSize = 12.sp)
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("纸张底色与模板中心", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = fg)
                        TextButton(onClick = onDismiss) { Text("完成", fontWeight = FontWeight.SemiBold) }
                    }

                    if (wideTwoCol) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(modifier = Modifier.weight(1.55f)) { templatesPane() }
                            Box(modifier = Modifier.weight(1f)) { controlsPane() }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 520.dp)
                                .verticalScroll(dialogScrollState),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            controlsPane()
                            templatesPane()
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
fun PageNavigatorDialog(
    doc: NoteDocument,
    currentPageIndex: Int,
    onJumpToPage: (Int) -> Unit,
    onAppendPage: () -> Unit,
    onInsertPageAfter: (Int) -> Unit,
    onDuplicatePage: (Int) -> Unit,
    onChangePageTemplate: (Int) -> Unit,
    onClearPage: (Int) -> Unit,
    onDeletePage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val pageCount = doc.pageCount.coerceAtLeast(1)
    val itemCounts = remember(doc.updatedAt, doc.pageCount, doc.strokes.size, doc.textBoxes.size, doc.stickyNotes.size, doc.images.size) {
        PagedNotebookPolicy.countItemsPerPage(doc)
    }
    val darkChrome = doc.paperBackground.isDark
    val fg = if (darkChrome) Color(0xFFF0F2F5) else BoundlessColors.InkPrimary
    val subFg = if (darkChrome) Color(0xFF9AA3B2) else BoundlessColors.InkSecondary
    val aspect = (doc.effectivePageWidth() / doc.effectivePageHeight()).coerceIn(0.75f, 1.85f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            GlassPillSurface(
                darkSurface = darkChrome,
                shape = RoundedCornerShape(28.dp),
                shadowElevation = 22.dp,
                tintBoost = 1.12f,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .widthIn(max = 920.dp)
                    .fillMaxWidth()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            ) {
            BoxWithConstraints(modifier = Modifier.padding(20.dp)) {
                val cols = if (maxWidth >= 560.dp) 4 else 2

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.GridView, contentDescription = null, tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("页面总览（共 $pageCount 页）", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = fg)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = onAppendPage,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = BoundlessColors.StarSeaBlue)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("末尾加页", fontSize = 12.sp)
                            }
                            TextButton(onClick = onDismiss) { Text("完成", fontWeight = FontWeight.SemiBold) }
                        }
                    }

                    Text(
                        "点击页面立即跳转；每页支持插页、复制、单独换模板、清空与删除。在最后一页底边继续上拉也会自动新增下一页。",
                        fontSize = 11.sp,
                        color = subFg
                    )

                    Column(
                        modifier = Modifier
                            .heightIn(max = 500.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val pageIndices = (0 until pageCount).toList()
                        val rows = pageIndices.chunked(cols)
                        rows.forEach { rowPages ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowPages.forEach { pageIdx ->
                                    val isCurrent = pageIdx == currentPageIndex
                                    val tpl = doc.templateForPage(pageIdx)
                                    val count = itemCounts.getOrElse(pageIdx) { 0 }

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(
                                                if (isCurrent) BoundlessColors.StarSeaBlue.copy(alpha = if (darkChrome) 0.24f else 0.10f)
                                                else if (darkChrome) Color(0x20FFFFFF) else Color(0xA6FFFFFF)
                                            )
                                            .border(
                                                width = if (isCurrent) 2.dp else 1.dp,
                                                color = if (isCurrent) BoundlessColors.StarSeaBlue
                                                else if (darkChrome) Color(0x30FFFFFF) else Color(0xDCFFFFFF),
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                            .liquidBounceClickable(pressedScale = 0.97f) {
                                                onJumpToPage(pageIdx)
                                                onDismiss()
                                            }
                                            .padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(aspect)
                                                .clip(RoundedCornerShape(9.dp))
                                                .border(0.8.dp, Color(0x22000000), RoundedCornerShape(9.dp))
                                        ) {
                                            PaperTemplateMiniature(
                                                pattern = tpl,
                                                paper = doc.paperBackground,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(7.dp),
                                                color = if (isCurrent) BoundlessColors.StarSeaBlue else Color(0xAA111827),
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(5.dp)
                                            ) {
                                                Text(
                                                    "P${pageIdx + 1}",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(7.dp),
                                                color = Color(0x99111827),
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(5.dp)
                                            ) {
                                                Text(
                                                    if (count == 0) "空白" else "${count} 项",
                                                    fontSize = 9.sp,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        Text(
                                            text = "第 ${pageIdx + 1} 页 · ${tpl.displayName}",
                                            fontSize = 11.sp,
                                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                            color = fg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(onClick = { onInsertPageAfter(pageIdx) }, modifier = Modifier.size(24.dp)) {
                                                Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = "后插一页", tint = fg, modifier = Modifier.size(14.dp))
                                            }
                                            IconButton(onClick = { onDuplicatePage(pageIdx) }, modifier = Modifier.size(24.dp)) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = "复制本页", tint = fg, modifier = Modifier.size(13.dp))
                                            }
                                            IconButton(
                                                onClick = {
                                                    onJumpToPage(pageIdx)
                                                    onDismiss()
                                                    onChangePageTemplate(pageIdx)
                                                },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(Icons.Rounded.Palette, contentDescription = "换本页模板", tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(14.dp))
                                            }
                                            IconButton(onClick = { onClearPage(pageIdx) }, modifier = Modifier.size(24.dp)) {
                                                Icon(Icons.Rounded.DeleteSweep, contentDescription = "清空本页", tint = subFg, modifier = Modifier.size(14.dp))
                                            }
                                            IconButton(onClick = { onDeletePage(pageIdx) }, modifier = Modifier.size(24.dp)) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "删除本页", tint = BoundlessColors.DangerRed, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    }
                                }
                                repeat(cols - rowPages.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
fun ExportDialog(
    doc: NoteDocument,
    onExportPng: (Boolean) -> Unit,
    onExportPdf: (Boolean) -> Unit,
    onExportBnote: () -> Unit,
    onDismiss: () -> Unit
) {
    var forceLightPaper by remember { mutableStateOf(doc.paperBackground.isDark) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导出与备份", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (doc.paperBackground.isDark) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("导出转为护眼白底", fontSize = 13.sp)
                        Switch(checked = forceLightPaper, onCheckedChange = { forceLightPaper = it })
                    }
                }

                OutlinedButton(
                    onClick = { onDismiss(); onExportPdf(forceLightPaper) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    val hint = if (doc.mode == NoteMode.INFINITE && doc.frames.isNotEmpty()) {
                        "导出多页 PDF（按 ${doc.frames.size} 个画板分页）"
                    } else "导出 PDF 文档"
                    Text(hint)
                }

                OutlinedButton(
                    onClick = { onDismiss(); onExportPng(forceLightPaper) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("导出高清 PNG 图片")
                }

                OutlinedButton(
                    onClick = { onDismiss(); onExportBnote() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("导出 .bnote 原始备份包")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextBoxEditorDialog(
    item: TextBoxItem,
    frames: List<FrameAnchor>,
    onSave: (String, Int, Float, String?, Boolean) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(item.id) { mutableStateOf(item.text) }
    var colorArgb by remember(item.id) { mutableIntStateOf(item.colorArgb) }
    var fontSize by remember(item.id) { mutableFloatStateOf(item.fontSize) }
    var linkedFrameId by remember(item.id) { mutableStateOf(item.linkedFrameId) }
    var locked by remember(item.id) { mutableStateOf(item.locked) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑 Markdown 文本框", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("# " to "标题", "## " to "副标题", "- " to "列表", "- [ ] " to "待办", "`代码`" to "代码").forEach { (snippet, label) ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                val prefix = if (text.isNotEmpty() && !text.endsWith("\n")) "\n" else ""
                                text = text + prefix + snippet
                            },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 200.dp),
                    placeholder = { Text("输入笔记内容，支持 # 标题、- [ ] 待办、- 列表...") }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PresetPalette.inkColors.take(6).forEach { argb ->
                        ColorDot(argb = argb, selected = colorArgb == argb, sizeDp = 24) { colorArgb = argb }
                    }
                    Spacer(Modifier.weight(1f))
                    Text("${fontSize.toInt()}sp", fontSize = 12.sp)
                }

                Slider(value = fontSize, onValueChange = { fontSize = it }, valueRange = 12f..36f)

                if (frames.isNotEmpty()) {
                    Text("点击卡片跳转画板（双向链接）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(selected = linkedFrameId == null, onClick = { linkedFrameId = null }, label = { Text("无链接", fontSize = 11.sp) })
                        frames.forEach { f ->
                            FilterChip(
                                selected = linkedFrameId == f.id,
                                onClick = { linkedFrameId = f.id },
                                label = { Text("↗ ${f.name}", fontSize = 11.sp) }
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("锁定位置防误拖", fontSize = 12.sp)
                    Switch(checked = locked, onCheckedChange = { locked = it })
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = BoundlessColors.DangerRed, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("删除文本框", color = BoundlessColors.DangerRed, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(text, colorArgb, fontSize, linkedFrameId, locked) }) { Text("保存") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StickyNoteEditorDialog(
    item: StickyNoteItem,
    frames: List<FrameAnchor>,
    onSave: (String, Int, String?, Boolean) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(item.id) { mutableStateOf(item.text) }
    var bgColor by remember(item.id) { mutableIntStateOf(item.bgColorArgb) }
    var linkedFrameId by remember(item.id) { mutableStateOf(item.linkedFrameId) }
    var locked by remember(item.id) { mutableStateOf(item.locked) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑便利贴", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PresetPalette.stickyColors.forEach { argb ->
                        ColorDot(argb = argb, selected = bgColor == argb, sizeDp = 30) { bgColor = argb }
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp, max = 200.dp),
                    placeholder = { Text("写下想法、摘录或思维导图节点...") }
                )
                if (frames.isNotEmpty()) {
                    Text("卡片跳转画板链接", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(selected = linkedFrameId == null, onClick = { linkedFrameId = null }, label = { Text("无链接", fontSize = 11.sp) })
                        frames.forEach { f ->
                            FilterChip(
                                selected = linkedFrameId == f.id,
                                onClick = { linkedFrameId = f.id },
                                label = { Text("↗ ${f.name}", fontSize = 11.sp) }
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("锁定位置防误拖", fontSize = 12.sp)
                    Switch(checked = locked, onCheckedChange = { locked = it })
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = BoundlessColors.DangerRed, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("删除便利贴", color = BoundlessColors.DangerRed, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(text, bgColor, linkedFrameId, locked) }) { Text("保存") }
        }
    )
}

@Composable
fun ImagePropsDialog(
    item: ImageItem,
    onUpdate: (alpha: Float, rotationDeg: Float, scaleMultiplier: Float, locked: Boolean, cropL: Float, cropT: Float, cropR: Float, cropB: Float) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var alpha by remember(item.id) { mutableFloatStateOf(item.alpha) }
    var rotation by remember(item.id) { mutableFloatStateOf(item.rotationDeg) }
    var locked by remember(item.id) { mutableStateOf(item.locked) }
    var cropL by remember(item.id) { mutableFloatStateOf(item.cropLeft) }
    var cropT by remember(item.id) { mutableFloatStateOf(item.cropTop) }
    var cropR by remember(item.id) { mutableFloatStateOf(item.cropRight) }
    var cropB by remember(item.id) { mutableFloatStateOf(item.cropBottom) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (item.isPdfPage) item.pdfPageLabel.ifBlank { "PDF 页面设置" } else "图片裁剪与锁定", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("锁定置底防误拖", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("批注 PDF 或临摹底图时防止手误移动", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = locked, onCheckedChange = { locked = it })
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("不透明度", fontSize = 12.sp)
                    Text("${(alpha * 100).toInt()}%", fontSize = 12.sp)
                }
                Slider(value = alpha, onValueChange = { alpha = it }, valueRange = 0.2f..1f)

                HorizontalDivider()
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("矩形裁剪（左/右/上/下）", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    TextButton(onClick = { cropL = 0f; cropT = 0f; cropR = 1f; cropB = 1f }) { Text("重置裁剪", fontSize = 11.sp) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("左 ${(cropL * 100).toInt()}%", fontSize = 10.sp)
                        Slider(value = cropL, onValueChange = { cropL = it.coerceAtMost(cropR - 0.15f) }, valueRange = 0f..0.75f)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("右 ${(cropR * 100).toInt()}%", fontSize = 10.sp)
                        Slider(value = cropR, onValueChange = { cropR = it.coerceAtLeast(cropL + 0.15f) }, valueRange = 0.25f..1f)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("上 ${(cropT * 100).toInt()}%", fontSize = 10.sp)
                        Slider(value = cropT, onValueChange = { cropT = it.coerceAtMost(cropB - 0.15f) }, valueRange = 0f..0.75f)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("下 ${(cropB * 100).toInt()}%", fontSize = 10.sp)
                        Slider(value = cropB, onValueChange = { cropB = it.coerceAtLeast(cropT + 0.15f) }, valueRange = 0.25f..1f)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { rotation = (rotation + 90f) % 360f }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("旋转 90°", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { onUpdate(alpha, rotation, 0.85f, locked, cropL, cropT, cropR, cropB) }, modifier = Modifier.weight(1f)) {
                        Text("缩小", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { onUpdate(alpha, rotation, 1.18f, locked, cropL, cropT, cropR, cropB) }, modifier = Modifier.weight(1f)) {
                        Text("放大", fontSize = 12.sp)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDelete) { Text("删除", color = BoundlessColors.DangerRed) }
        },
        confirmButton = {
            Button(onClick = {
                onUpdate(alpha, rotation, 1f, locked, cropL, cropT, cropR, cropB)
                onDismiss()
            }) { Text("应用") }
        }
    )
}

@Composable
fun FramesManagerDialog(
    frames: List<FrameAnchor>,
    onJumpToFrame: (FrameAnchor) -> Unit,
    onCreateFrameAtCenter: (String) -> Unit,
    onDeleteFrame: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("画板锚点与目录", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "点击画板可瞬移到对应区域；导出 PDF 时会按此顺序自动分页。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("输入新画板名称") }
                    )
                    Button(onClick = {
                        onCreateFrameAtCenter(newName.ifBlank { "画板 ${frames.size + 1}" })
                        newName = ""
                    }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }

                if (frames.isEmpty()) {
                    Text(
                        "暂无画板，点击上方 + 或用工具栏「画板」工具在画布框选创建。",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(frames.sortedBy { it.order }, key = { it.id }) { frame ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .clickable {
                                        onJumpToFrame(frame)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = Color(frame.accentColorArgb), modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(frame.name, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                IconButton(onClick = { onDeleteFrame(frame.id) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "删除画板", tint = BoundlessColors.DangerRed, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
fun StickerPickerDialog(
    stickers: List<StickerAsset>,
    onPickSticker: (StickerAsset) -> Unit,
    onDeleteSticker: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("手绘贴纸库", fontWeight = FontWeight.SemiBold) },
        text = {
            if (stickers.isEmpty()) {
                Text(
                    "贴纸库还是空的。\n用「套索」工具圈选画布上的手写图形或公式，点「存贴纸」即可反复复用。",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(stickers, key = { it.id }) { sticker ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .clickable {
                                    onPickSticker(sticker)
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sticker.name, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                Text("${sticker.strokes.size} 条矢量笔画", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDeleteSticker(sticker.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Delete, contentDescription = "删除贴纸", tint = BoundlessColors.DangerRed, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
fun RecentPhotosGridSection(
    photos: List<RecentPhotoItem>,
    hasPermission: Boolean,
    isLoading: Boolean,
    darkSurface: Boolean,
    onInsertPhoto: (Uri) -> Unit,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSystemPicker: () -> Unit,
    compact: Boolean = false
) {
    val fg = if (darkSurface) Color(0xFFF0F2F5) else BoundlessColors.InkPrimary
    val subFg = if (darkSurface) Color(0xFF9AA3B2) else BoundlessColors.InkSecondary
    val tileGap = if (compact) 6.dp else 8.dp
    val tileRadius = if (compact) 9.dp else 12.dp

    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(15.dp))
                Text(
                    text = if (compact) "最近 8 张（点图直插）" else "最近 8 张照片（点图直插）",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = fg
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (hasPermission) {
                    IconButton(onClick = onRefresh, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "刷新相册", tint = subFg, modifier = Modifier.size(14.dp))
                    }
                }
                Row(
                    modifier = Modifier
                        .height(25.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(BoundlessColors.StarSeaBlue.copy(alpha = if (darkSurface) 0.26f else 0.12f))
                        .border(0.8.dp, BoundlessColors.StarSeaBlue.copy(alpha = 0.36f), RoundedCornerShape(8.dp))
                        .liquidBounceClickable(pressedScale = 0.95f, onClick = onOpenSystemPicker)
                        .padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(13.dp))
                    Text("系统相册", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.StarSeaBlue)
                }
            }
        }

        when {
            !hasPermission -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (darkSurface) Color(0x1EFFFFFF) else Color(0x88FFFFFF))
                        .border(0.8.dp, if (darkSurface) Color(0x30FFFFFF) else Color(0xCCFFFFFF), RoundedCornerShape(14.dp))
                        .padding(if (compact) 9.dp else 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "授权访问相册后，可直接预览最近 8 张截屏与照片，轻点贴入当前位置。",
                        fontSize = 11.sp,
                        color = subFg
                    )
                    Button(
                        onClick = onRequestPermission,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BoundlessColors.StarSeaBlue)
                    ) {
                        Text("授权预览最近图片", fontSize = 11.5.sp)
                    }
                }
            }
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (compact) 84.dp else 110.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.2.dp)
                }
            }
            photos.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (darkSurface) Color(0x18FFFFFF) else Color(0x66FFFFFF))
                        .padding(vertical = if (compact) 14.dp else 18.dp, horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("本地暂无最近图片，可截屏后点刷新或点右上角系统相册。", fontSize = 11.sp, color = subFg)
                }
            }
            else -> {
                val rows = photos.take(8).chunked(4)
                Column(verticalArrangement = Arrangement.spacedBy(tileGap)) {
                    rows.forEach { rowPhotos ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(tileGap)
                        ) {
                            rowPhotos.forEach { photo ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(tileRadius))
                                        .background(if (darkSurface) Color(0x22FFFFFF) else Color(0xFFE5EAF2))
                                        .border(
                                            0.8.dp,
                                            if (darkSurface) Color(0x38FFFFFF) else Color(0xDDFFFFFF),
                                            RoundedCornerShape(tileRadius)
                                        )
                                        .liquidBounceClickable(pressedScale = 0.93f) {
                                            onInsertPhoto(photo.uri)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    val bmp = photo.thumbnail
                                    if (bmp != null && !bmp.isRecycled) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = photo.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Image, contentDescription = null, tint = subFg, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            repeat(4 - rowPhotos.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RecentPhotosPopover(
    photos: List<RecentPhotoItem>,
    hasPermission: Boolean,
    isLoading: Boolean,
    darkSurface: Boolean,
    onInsertPhoto: (Uri) -> Unit,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSystemPicker: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassPillSurface(
        darkSurface = darkSurface,
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 14.dp,
        tintBoost = 1.08f,
        modifier = modifier
            .widthIn(max = 288.dp)
            .fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(10.dp)
        ) {
            RecentPhotosGridSection(
                photos = photos,
                hasPermission = hasPermission,
                isLoading = isLoading,
                darkSurface = darkSurface,
                onInsertPhoto = { uri ->
                    onInsertPhoto(uri)
                    onDismiss()
                },
                onRequestPermission = onRequestPermission,
                onRefresh = onRefresh,
                onOpenSystemPicker = {
                    onDismiss()
                    onOpenSystemPicker()
                },
                compact = true
            )
        }
    }
}

@Composable
fun QuickInsertDialog(
    darkSurface: Boolean,
    recentPhotos: List<RecentPhotoItem>,
    hasPhotoPermission: Boolean,
    recentPhotosLoading: Boolean,
    onInsertRecentPhoto: (Uri) -> Unit,
    onRequestPhotoPermission: () -> Unit,
    onRefreshRecentPhotos: () -> Unit,
    onInsertText: () -> Unit,
    onInsertSticky: () -> Unit,
    onInsertImage: () -> Unit,
    onInsertPdf: () -> Unit,
    onInsertFrame: () -> Unit,
    onOpenStickers: () -> Unit,
    onDismiss: () -> Unit
) {
    val fg = if (darkSurface) Color(0xFFF0F2F5) else BoundlessColors.InkPrimary
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            GlassPillSurface(
                darkSurface = darkSurface,
                shape = RoundedCornerShape(26.dp),
                shadowElevation = 20.dp,
                tintBoost = 1.12f,
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .heightIn(max = 580.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("插入到此位置", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = fg)
                    TextButton(onClick = onDismiss) { Text("取消") }
                }

                RecentPhotosGridSection(
                    photos = recentPhotos,
                    hasPermission = hasPhotoPermission,
                    isLoading = recentPhotosLoading,
                    darkSurface = darkSurface,
                    onInsertPhoto = { uri ->
                        onInsertRecentPhoto(uri)
                        onDismiss()
                    },
                    onRequestPermission = onRequestPhotoPermission,
                    onRefresh = onRefreshRecentPhotos,
                    onOpenSystemPicker = {
                        onDismiss()
                        onInsertImage()
                    }
                )

                HorizontalDivider(color = if (darkSurface) Color(0x22FFFFFF) else Color(0x16000000))

                InsertRowItem(Icons.Rounded.TextFields, "Markdown 文本框", fg) { onDismiss(); onInsertText() }
                InsertRowItem(Icons.AutoMirrored.Rounded.StickyNote2, "彩色便利贴", fg) { onDismiss(); onInsertSticky() }
                InsertRowItem(Icons.Rounded.Image, "从系统相册/文件选图", fg) { onDismiss(); onInsertImage() }
                InsertRowItem(Icons.Rounded.Description, "PDF 拆页贴入批注（自动锁定置底）", fg) { onDismiss(); onInsertPdf() }
                InsertRowItem(Icons.Rounded.CropFree, "新建画板锚点", fg) { onDismiss(); onInsertFrame() }
                InsertRowItem(Icons.Rounded.Bookmark, "从贴纸库放置", fg) { onDismiss(); onOpenStickers() }
            }
        }
        }
    }
}

@Composable
private fun InsertRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    textColor: Color = BoundlessColors.InkPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .liquidBounceClickable(pressedScale = 0.97f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = textColor)
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "${min.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
}
