package com.boundlessnote.app.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

const val DEFAULT_LAYER_ID = "layer_main"
const val BASE_LAYER_ID = "layer_base"

@Serializable
enum class NoteMode(val displayName: String) {
    INFINITE("无界"),
    PAGED("笔记")
}

@Serializable
enum class PaperBackground(
    val colorArgb: Int,
    val displayName: String,
    val isDark: Boolean,
    val gridColorArgb: Int
) {
    WARM_PAPER(0xFFFAF9F5.toInt(), "纸白", false, 0xFFD9D6CE.toInt()),
    PURE_WHITE(0xFFFFFFFF.toInt(), "纯白", false, 0xFFDADDE3.toInt()),
    PARCHMENT(0xFFF4EFE6.toInt(), "羊皮纸", false, 0xFFD5CCB9.toInt()),
    EYE_CARE_GREEN(0xFFEEF5EE.toInt(), "豆沙绿", false, 0xFFC5DAC6.toInt()),
    DARK_NIGHT(0xFF1C1D20.toInt(), "暗夜灰", true, 0xFF32353B.toInt()),
    DEEP_SPACE(0xFF161B22.toInt(), "深海墨", true, 0xFF283242.toInt())
}

@Serializable
enum class GridPattern(val displayName: String) {
    NONE("空白"),
    GRID("横竖格"),
    LINED("宽横线"),
    NARROW_LINED("窄横格"),
    DOTS("点阵"),
    SMALL_WAVE("小波纹"),
    MEDIUM_PLAID("中格纹"),
    CORNELL("康奈尔"),
    TODO_LIST("待办清单"),
    ENGLISH_FOUR_LINE("英文四线"),
    ISOMETRIC("等距网格"),
    MUSIC_STAFF("五线谱")
}

@Serializable
enum class PagePreset(
    val widthWorld: Float,
    val heightWorld: Float,
    val displayName: String
) {
    FULL_LANDSCAPE(1280f, 800f, "满屏"),
    A4_LANDSCAPE(1123f, 794f, "A4 横版"),
    A4(794f, 1123f, "A4 竖版"),
    B5(665f, 940f, "B5 竖版"),
    WIDESCREEN_16_9(1280f, 720f, "16:9 宽屏")
}

@Serializable
enum class BrushType(val displayName: String) {
    FOUNTAIN_PEN("钢笔"),
    BALLPOINT("圆珠笔"),
    PENCIL("铅笔"),
    HIGHLIGHTER("荧光笔"),
    LASER("激光笔")
}

@Serializable
enum class LineStyle(val displayName: String) {
    SOLID("实线"),
    DASHED("虚线"),
    DOTTED("点线")
}

@Serializable
enum class TapePattern(val displayName: String) {
    STRIPES("斜纹遮罩"),
    SOLID_MASK("纯色遮罩"),
    DOT_GRID("点纹遮罩")
}

@Serializable
enum class EraserMode(val displayName: String) {
    STROKE("整笔擦除"),
    PIXEL("局部擦除"),
    HIGHLIGHTER_ONLY("仅擦荧光")
}

@Serializable
enum class LassoMode(val displayName: String) {
    FREEFORM("自由圈选"),
    RECTANGLE("矩形框选")
}

@Serializable
enum class EditorTool(val displayName: String) {
    PEN("画笔"),
    ERASER("橡皮"),
    TAPE("遮挡胶带"),
    LASSO("框选"),
    SHAPE("图形"),
    CONNECTOR("连线"),
    TEXT("文本"),
    STICKY("便利贴"),
    FRAME("画板"),
    EYEDROPPER("吸管"),
    HAND("抓手")
}

@Serializable
enum class ToolbarDock(val displayName: String) {
    TOP("顶部"),
    LEFT("左侧"),
    RIGHT("右侧")
}

@Serializable
enum class NoteSortMode(val displayName: String) {
    UPDATED_DESC("最近修改"),
    CREATED_DESC("最新创建"),
    TITLE_ASC("按名称")
}

@Serializable
enum class ConnectorStyle(val displayName: String) {
    CURVED("曲线"),
    ORTHOGONAL("折线"),
    STRAIGHT("直线")
}

@Serializable
enum class RecognizedShapeType {
    NONE,
    LINE,
    ARROW,
    CIRCLE,
    ELLIPSE,
    RECTANGLE,
    TRIANGLE
}

@Serializable
data class WorldRect(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float
) {
    val width: Float get() = max(0f, maxX - minX)
    val height: Float get() = max(0f, maxY - minY)
    val centerX: Float get() = (minX + maxX) * 0.5f
    val centerY: Float get() = (minY + maxY) * 0.5f
    val isEmpty: Boolean get() = maxX < minX || maxY < minY

    fun intersects(other: WorldRect): Boolean {
        if (isEmpty || other.isEmpty) return false
        return minX <= other.maxX && maxX >= other.minX &&
            minY <= other.maxY && maxY >= other.minY
    }

    fun contains(x: Float, y: Float): Boolean {
        return x in minX..maxX && y in minY..maxY
    }

    fun expanded(padding: Float): WorldRect = WorldRect(
        minX = minX - padding,
        minY = minY - padding,
        maxX = maxX + padding,
        maxY = maxY + padding
    )

    fun union(other: WorldRect): WorldRect {
        if (isEmpty) return other
        if (other.isEmpty) return this
        return WorldRect(
            minX = min(minX, other.minX),
            minY = min(minY, other.minY),
            maxX = max(maxX, other.maxX),
            maxY = max(maxY, other.maxY)
        )
    }

    companion object {
        val EMPTY = WorldRect(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY)

        fun fromXYWH(x: Float, y: Float, w: Float, h: Float): WorldRect =
            WorldRect(x, y, x + w, y + h)
    }
}

@Serializable
data class StrokePoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 0.5f,
    val tilt: Float = 0f,
    val timestamp: Long = 0L
)

/**
 * Compact flat-array JSON serializer for stroke points:
 * Encodes as [baseTimestamp, x0, y0, p0, tilt0, dt0, x1, y1, ...] (approx 65% smaller than object arrays),
 * while remaining 100% backward-compatible with v1.0 object-array documents on decode.
 */
object CompactStrokePointsSerializer : KSerializer<List<StrokePoint>> {
    private val fallbackListSerializer = ListSerializer(StrokePoint.serializer())
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("CompactStrokePoints")

    override fun serialize(encoder: Encoder, value: List<StrokePoint>) {
        if (encoder !is JsonEncoder) {
            encoder.encodeSerializableValue(fallbackListSerializer, value)
            return
        }
        if (value.isEmpty()) {
            encoder.encodeJsonElement(JsonArray(emptyList()))
            return
        }
        val baseTs = value.first().timestamp
        val elems = ArrayList<JsonPrimitive>(1 + value.size * 5)
        elems.add(JsonPrimitive(baseTs))
        for (pt in value) {
            elems.add(JsonPrimitive(round2(pt.x)))
            elems.add(JsonPrimitive(round2(pt.y)))
            elems.add(JsonPrimitive(round3(pt.pressure)))
            elems.add(JsonPrimitive(round2(pt.tilt)))
            elems.add(JsonPrimitive((pt.timestamp - baseTs).coerceAtLeast(0L)))
        }
        encoder.encodeJsonElement(JsonArray(elems))
    }

    override fun deserialize(decoder: Decoder): List<StrokePoint> {
        if (decoder !is JsonDecoder) {
            return decoder.decodeSerializableValue(fallbackListSerializer)
        }
        val arr = decoder.decodeJsonElement() as? JsonArray ?: return emptyList()
        if (arr.isEmpty()) return emptyList()

        // Backward compatibility: v1.0 saved points as JsonObject elements
        if (arr[0] is JsonObject) {
            return arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                StrokePoint(
                    x = obj["x"]?.jsonPrimitive?.floatOrNull ?: 0f,
                    y = obj["y"]?.jsonPrimitive?.floatOrNull ?: 0f,
                    pressure = obj["pressure"]?.jsonPrimitive?.floatOrNull ?: 0.5f,
                    tilt = obj["tilt"]?.jsonPrimitive?.floatOrNull ?: 0f,
                    timestamp = obj["timestamp"]?.jsonPrimitive?.longOrNull ?: 0L
                )
            }
        }

        // Compact v2 format: [baseTs, x0, y0, p0, tilt0, dt0, ...]
        val baseTs = arr[0].jsonPrimitive.longOrNull ?: 0L
        val count = (arr.size - 1) / 5
        val out = ArrayList<StrokePoint>(count)
        var i = 1
        while (i + 4 < arr.size) {
            val x = arr[i].jsonPrimitive.floatOrNull ?: 0f
            val y = arr[i + 1].jsonPrimitive.floatOrNull ?: 0f
            val p = arr[i + 2].jsonPrimitive.floatOrNull ?: 0.5f
            val tilt = arr[i + 3].jsonPrimitive.floatOrNull ?: 0f
            val dt = arr[i + 4].jsonPrimitive.longOrNull ?: 0L
            out.add(StrokePoint(x, y, p, tilt, baseTs + dt))
            i += 5
        }
        return out
    }

    private fun round2(v: Float): Float = round(v * 100f) / 100f
    private fun round3(v: Float): Float = round(v * 1000f) / 1000f
}

@Serializable
data class LayerItem(
    val id: String = newId(),
    val name: String,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val opacity: Float = 1f,
    val order: Int = 0
)

@Serializable
data class Stroke(
    val id: String = newId(),
    val brushType: BrushType = BrushType.FOUNTAIN_PEN,
    val colorArgb: Int = 0xFF1F2329.toInt(),
    val baseWidth: Float = 4f,
    @Serializable(with = CompactStrokePointsSerializer::class)
    val points: List<StrokePoint> = emptyList(),
    val bounds: WorldRect = computeBounds(points, baseWidth * 1.5f),
    val shapeType: RecognizedShapeType = RecognizedShapeType.NONE,
    val lineStyle: LineStyle = LineStyle.SOLID,
    val layerId: String = DEFAULT_LAYER_ID,
    val audioClipId: String? = null,
    val audioOffsetMs: Long? = null
) {
    companion object {
        fun computeBounds(points: List<StrokePoint>, padding: Float = 4f): WorldRect {
            if (points.isEmpty()) return WorldRect.EMPTY
            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (pt in points) {
                if (pt.x < minX) minX = pt.x
                if (pt.y < minY) minY = pt.y
                if (pt.x > maxX) maxX = pt.x
                if (pt.y > maxY) maxY = pt.y
            }
            return WorldRect(minX - padding, minY - padding, maxX + padding, maxY + padding)
        }
    }
}

/**
 * Study-mode occlusion tape (背诵遮挡胶带).
 * Tap to temporarily reveal hidden formulas/answers; tap again to cover back up.
 */
@Serializable
data class TapeStroke(
    val id: String = newId(),
    @Serializable(with = CompactStrokePointsSerializer::class)
    val points: List<StrokePoint> = emptyList(),
    val width: Float = 28f,
    val colorArgb: Int = 0xFF2563EB.toInt(),
    val pattern: TapePattern = TapePattern.STRIPES,
    val revealed: Boolean = false,
    val layerId: String = DEFAULT_LAYER_ID,
    val bounds: WorldRect = Stroke.computeBounds(points, width * 0.8f)
)

@Serializable
data class AudioClip(
    val id: String = newId(),
    val title: String,
    val assetPath: String,
    val durationMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class TextBoxItem(
    val id: String = newId(),
    val x: Float,
    val y: Float,
    val width: Float = 320f,
    val height: Float = 160f,
    val text: String = "",
    val colorArgb: Int = 0xFF1F2329.toInt(),
    val fontSize: Float = 18f,
    val layerId: String = DEFAULT_LAYER_ID,
    val locked: Boolean = false,
    val linkedFrameId: String? = null
) {
    val bounds: WorldRect get() = WorldRect.fromXYWH(x, y, width, height)
}

@Serializable
data class StickyNoteItem(
    val id: String = newId(),
    val x: Float,
    val y: Float,
    val width: Float = 220f,
    val height: Float = 200f,
    val text: String = "",
    val bgColorArgb: Int = 0xFFFFF3B0.toInt(),
    val textColorArgb: Int = 0xFF2B2A27.toInt(),
    val layerId: String = DEFAULT_LAYER_ID,
    val locked: Boolean = false,
    val linkedFrameId: String? = null
) {
    val bounds: WorldRect get() = WorldRect.fromXYWH(x, y, width, height)
}

@Serializable
data class ImageItem(
    val id: String = newId(),
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val assetPath: String,
    val alpha: Float = 1f,
    val rotationDeg: Float = 0f,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val isPdfPage: Boolean = false,
    val pdfPageLabel: String = "",
    val locked: Boolean = false,
    val layerId: String = BASE_LAYER_ID
) {
    val bounds: WorldRect get() = WorldRect.fromXYWH(x, y, width, height)
}

@Serializable
data class ConnectorItem(
    val id: String = newId(),
    val fromNodeId: String,
    val toNodeId: String,
    val colorArgb: Int = 0xFF2563EB.toInt(),
    val strokeWidth: Float = 3f,
    val style: ConnectorStyle = ConnectorStyle.CURVED,
    val arrowEnd: Boolean = true,
    val label: String = ""
)

@Serializable
data class FrameAnchor(
    val id: String = newId(),
    val name: String,
    val x: Float,
    val y: Float,
    val width: Float = 960f,
    val height: Float = 640f,
    val accentColorArgb: Int = 0xFF2563EB.toInt(),
    val order: Int = 0
) {
    val bounds: WorldRect get() = WorldRect.fromXYWH(x, y, width, height)
}

@Serializable
data class ViewportState(
    val tx: Double = 0.0,
    val ty: Double = 0.0,
    val scale: Double = 1.0
)

data class RulerState(
    val visible: Boolean = false,
    val centerX: Float = 520f,
    val centerY: Float = 380f,
    val angleDeg: Float = 0f,
    val lengthWorld: Float = 560f
)

enum class SearchHitKind(val label: String) {
    FRAME("画板"),
    TEXT_BOX("文本框"),
    STICKY_NOTE("便利贴"),
    TITLE("标题")
}

data class DocumentSearchHit(
    val noteId: String,
    val noteTitle: String,
    val itemId: String,
    val kind: SearchHitKind,
    val snippet: String,
    val targetBounds: WorldRect?
)

@Serializable
data class NoteDocument(
    val id: String = newId(),
    val title: String = "未命名无界笔记",
    val mode: NoteMode = NoteMode.INFINITE,
    val folderId: String? = null,
    val tags: List<String> = emptyList(),
    val isFavorite: Boolean = false,
    val isTrashed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val paperBackground: PaperBackground = PaperBackground.WARM_PAPER,
    val gridPattern: GridPattern = GridPattern.DOTS,
    val gridSpacing: Float = 36f,
    val gridOpacity: Float = 1.0f,
    val showPageFooter: Boolean = true,
    val pagePreset: PagePreset = PagePreset.FULL_LANDSCAPE,
    val customPageWidth: Float = 0f,
    val customPageHeight: Float = 0f,
    val pageCount: Int = 1,
    val pageTemplates: Map<Int, GridPattern> = emptyMap(),
    val viewport: ViewportState = ViewportState(),
    val layers: List<LayerItem> = defaultLayers(),
    val activeLayerId: String = DEFAULT_LAYER_ID,
    val strokes: List<Stroke> = emptyList(),
    val tapes: List<TapeStroke> = emptyList(),
    val audioClips: List<AudioClip> = emptyList(),
    val textBoxes: List<TextBoxItem> = emptyList(),
    val stickyNotes: List<StickyNoteItem> = emptyList(),
    val images: List<ImageItem> = emptyList(),
    val connectors: List<ConnectorItem> = emptyList(),
    val frames: List<FrameAnchor> = emptyList()
) {
    companion object {
        fun defaultLayers(): List<LayerItem> = listOf(
            LayerItem(id = BASE_LAYER_ID, name = "底图与 PDF 层", visible = true, locked = false, opacity = 1f, order = 0),
            LayerItem(id = DEFAULT_LAYER_ID, name = "正文手写层", visible = true, locked = false, opacity = 1f, order = 1)
        )
    }

    fun effectiveLayers(): List<LayerItem> =
        if (layers.isEmpty()) defaultLayers() else layers.sortedBy { it.order }

    fun findLayer(layerId: String): LayerItem? =
        effectiveLayers().firstOrNull { it.id == layerId }

    fun isLayerVisible(layerId: String): Boolean =
        findLayer(layerId)?.visible ?: true

    fun isLayerLocked(layerId: String): Boolean =
        findLayer(layerId)?.locked ?: false

    fun layerOpacity(layerId: String): Float =
        findLayer(layerId)?.opacity ?: 1f

    fun templateForPage(pageIndex: Int): GridPattern =
        pageTemplates[pageIndex] ?: gridPattern

    fun effectivePageWidth(): Float =
        if (pagePreset == PagePreset.FULL_LANDSCAPE && customPageWidth > 200f) customPageWidth else pagePreset.widthWorld

    fun effectivePageHeight(): Float =
        if (pagePreset == PagePreset.FULL_LANDSCAPE && customPageHeight > 200f) customPageHeight else pagePreset.heightWorld

    fun computeContentBounds(): WorldRect {
        var acc = WorldRect.EMPTY
        for (s in strokes) acc = acc.union(s.bounds)
        for (t in tapes) acc = acc.union(t.bounds)
        for (tb in textBoxes) acc = acc.union(tb.bounds)
        for (n in stickyNotes) acc = acc.union(n.bounds)
        for (i in images) acc = acc.union(i.bounds)
        for (f in frames) acc = acc.union(f.bounds)
        return acc
    }

    fun findNodeBounds(nodeId: String): WorldRect? {
        textBoxes.firstOrNull { it.id == nodeId }?.let { return it.bounds }
        stickyNotes.firstOrNull { it.id == nodeId }?.let { return it.bounds }
        images.firstOrNull { it.id == nodeId }?.let { return it.bounds }
        frames.firstOrNull { it.id == nodeId }?.let { return it.bounds }
        return null
    }

    fun buildSearchSnippetIndex(): String {
        val sb = StringBuilder()
        sb.append(title).append(' ')
        tags.forEach { sb.append(it).append(' ') }
        frames.forEach { sb.append(it.name).append(' ') }
        textBoxes.forEach { sb.append(it.text).append(' ') }
        stickyNotes.forEach { sb.append(it.text).append(' ') }
        return sb.toString().replace('\n', ' ').take(4000)
    }

    fun searchHits(query: String): List<DocumentSearchHit> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val hits = ArrayList<DocumentSearchHit>()

        for (f in frames) {
            if (f.name.lowercase().contains(q)) {
                hits.add(DocumentSearchHit(id, title, f.id, SearchHitKind.FRAME, f.name, f.bounds.expanded(32f)))
            }
        }
        for (tb in textBoxes) {
            if (tb.text.lowercase().contains(q)) {
                hits.add(DocumentSearchHit(id, title, tb.id, SearchHitKind.TEXT_BOX, extractSnippet(tb.text, q), tb.bounds.expanded(80f)))
            }
        }
        for (sn in stickyNotes) {
            if (sn.text.lowercase().contains(q)) {
                hits.add(DocumentSearchHit(id, title, sn.id, SearchHitKind.STICKY_NOTE, extractSnippet(sn.text, q), sn.bounds.expanded(80f)))
            }
        }
        if (hits.isEmpty() && (title.lowercase().contains(q) || tags.any { it.lowercase().contains(q) })) {
            hits.add(DocumentSearchHit(id, title, id, SearchHitKind.TITLE, title, null))
        }
        return hits
    }

    private fun extractSnippet(full: String, lowerQuery: String): String {
        val flat = full.replace("\n", " ").trim()
        val idx = flat.lowercase().indexOf(lowerQuery)
        if (idx < 0) return flat.take(64)
        val start = (idx - 16).coerceAtLeast(0)
        val end = (idx + lowerQuery.length + 32).coerceAtMost(flat.length)
        return (if (start > 0) "…" else "") + flat.substring(start, end) + (if (end < flat.length) "…" else "")
    }

    fun toSummary(thumbnailVersion: Long = System.currentTimeMillis()): NoteSummary = NoteSummary(
        id = id,
        title = title,
        mode = mode,
        folderId = folderId,
        tags = tags,
        isFavorite = isFavorite,
        isTrashed = isTrashed,
        createdAt = createdAt,
        updatedAt = updatedAt,
        paperBackground = paperBackground,
        strokeCount = strokes.size,
        frameCount = frames.size,
        thumbnailVersion = thumbnailVersion,
        searchSnippetIndex = buildSearchSnippetIndex()
    )
}

@Serializable
data class NoteSummary(
    val id: String,
    val title: String,
    val mode: NoteMode,
    val folderId: String? = null,
    val tags: List<String> = emptyList(),
    val isFavorite: Boolean = false,
    val isTrashed: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
    val paperBackground: PaperBackground = PaperBackground.WARM_PAPER,
    val strokeCount: Int = 0,
    val frameCount: Int = 0,
    val thumbnailVersion: Long = 0L,
    val searchSnippetIndex: String = ""
)

@Serializable
data class FolderItem(
    val id: String = newId(),
    val name: String,
    val parentId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class StickerAsset(
    val id: String = newId(),
    val name: String,
    val strokes: List<Stroke>,
    val bounds: WorldRect,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class PenSlot(
    val id: Int,
    val brushType: BrushType,
    val colorArgb: Int,
    val baseWidth: Float,
    val holdToShape: Boolean = true,
    val pressureEnabled: Boolean = true,
    val lineStyle: LineStyle = LineStyle.SOLID
)

@Serializable
data class AppPreferences(
    val preferencesVersion: Int = 2,
    val penSlots: List<PenSlot> = defaultPenSlots(),
    val activePenSlotIndex: Int = 0,
    val activeTool: EditorTool = EditorTool.PEN,
    val connectorStyle: ConnectorStyle = ConnectorStyle.CURVED,
    val eraserMode: EraserMode = EraserMode.STROKE,
    val eraserRadius: Float = 22f,
    val lassoMode: LassoMode = LassoMode.FREEFORM,
    val fingerWritingEnabled: Boolean = false,
    val zoomLocked: Boolean = false,
    val autoStraightenHighlighter: Boolean = true,
    val toolbarDock: ToolbarDock = ToolbarDock.TOP,
    val toolbarScale: Float = 1.0f,
    val toolbarOffsetXRatio: Float = -1f,
    val toolbarOffsetYRatio: Float = -1f,
    val toolbarVertical: Boolean = false,
    val phoneToolbarCollapsed: Boolean = false,
    val smartDarkInversion: Boolean = true,
    val showMinimap: Boolean = true,
    val isFocusMode: Boolean = false,
    val rulerVisible: Boolean = false,
    val rulerAngleDeg: Float = 0f,
    val zoomWindowOpen: Boolean = false,
    val bookshelfGridView: Boolean = true,
    val bookshelfSortMode: NoteSortMode = NoteSortMode.UPDATED_DESC,
    val bookshelfSidebarOpen: Boolean = true,
    val newNotePaper: PaperBackground = PaperBackground.WARM_PAPER,
    val newNoteGrid: GridPattern = GridPattern.NARROW_LINED,
    val newNotePreset: PagePreset = PagePreset.FULL_LANDSCAPE,
    val newNoteGridSpacing: Float = 36f,
    val newNoteGridOpacity: Float = 1.0f,
    val newNotePageCount: Int = 1,
    val newNoteShowFooter: Boolean = true,
    val customColors: List<Int> = emptyList(),
    val tapeColorArgb: Int = 0xFF2563EB.toInt(),
    val tapePattern: TapePattern = TapePattern.STRIPES,
    val tapeWidth: Float = 28f,
    val zoomWindowScale: Float = 2.4f,
    val zoomWindowAutoAdvance: Boolean = true
) {
    companion object {
        fun defaultPenSlots(): List<PenSlot> = listOf(
            PenSlot(0, BrushType.FOUNTAIN_PEN, 0xFF1F2329.toInt(), 3.6f, holdToShape = true, pressureEnabled = true),
            PenSlot(1, BrushType.FOUNTAIN_PEN, 0xFF2563EB.toInt(), 3.6f, holdToShape = true, pressureEnabled = true),
            PenSlot(2, BrushType.BALLPOINT, 0xFFDC2626.toInt(), 3.2f, holdToShape = true, pressureEnabled = false),
            PenSlot(3, BrushType.HIGHLIGHTER, 0xFFFACC15.toInt(), 20f, holdToShape = true, pressureEnabled = false),
            PenSlot(4, BrushType.PENCIL, 0xFF4B5563.toInt(), 4.2f, holdToShape = false, pressureEnabled = true)
        )
    }
}

@Serializable
data class LibraryIndex(
    val folders: List<FolderItem> = emptyList(),
    val notes: List<NoteSummary> = emptyList(),
    val stickers: List<StickerAsset> = emptyList(),
    val preferences: AppPreferences = AppPreferences()
)

object PresetPalette {
    val inkColors: List<Int> = listOf(
        0xFF1F2329.toInt(), // 墨黑
        0xFF2563EB.toInt(), // 星海蓝
        0xFFDC2626.toInt(), // 朱红
        0xFF059669.toInt(), // 松绿
        0xFFD97706.toInt(), // 琥珀
        0xFF7C3AED.toInt(), // 暮紫
        0xFFDB2777.toInt(), // 樱粉
        0xFF6B7280.toInt()  // 铅灰
    )

    val highlighterColors: List<Int> = listOf(
        0xFFFACC15.toInt(), // 荧光黄
        0xFF4ADE80.toInt(), // 薄荷绿
        0xFF38BDF8.toInt(), // 天空蓝
        0xFFFB7185.toInt(), // 珊瑚粉
        0xFFC084FC.toInt()  // 淡紫
    )

    val stickyColors: List<Int> = listOf(
        0xFFFFF3B0.toInt(), // 暖黄
        0xFFD8F3DC.toInt(), // 薄荷
        0xFFD6EAFF.toInt(), // 晴空
        0xFFFFD6E0.toInt(), // 浅桃
        0xFFE9D8FD.toInt()  // 浅薰衣草
    )

    val tapeColors: List<Int> = listOf(
        0xFF2563EB.toInt(), // 星海蓝胶带
        0xFF059669.toInt(), // 翡翠绿胶带
        0xFFD97706.toInt(), // 琥珀橙胶带
        0xFF7C3AED.toInt(), // 暮紫胶带
        0xFF475569.toInt()  // 岩灰胶带
    )
}

fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)
