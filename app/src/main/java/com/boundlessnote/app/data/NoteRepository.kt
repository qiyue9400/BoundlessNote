package com.boundlessnote.app.data

import com.boundlessnote.app.model.AppPreferences
import com.boundlessnote.app.model.BrushType
import com.boundlessnote.app.model.ConnectorItem
import com.boundlessnote.app.model.ConnectorStyle
import com.boundlessnote.app.model.DEFAULT_LAYER_ID
import com.boundlessnote.app.model.DocumentSearchHit
import com.boundlessnote.app.model.FolderItem
import com.boundlessnote.app.model.FrameAnchor
import com.boundlessnote.app.model.GridPattern
import com.boundlessnote.app.model.LibraryIndex
import com.boundlessnote.app.model.NoteDocument
import com.boundlessnote.app.model.NoteMode
import com.boundlessnote.app.model.PagePreset
import com.boundlessnote.app.model.PaperBackground
import com.boundlessnote.app.model.StickerAsset
import com.boundlessnote.app.model.StickyNoteItem
import com.boundlessnote.app.model.Stroke
import com.boundlessnote.app.model.StrokePoint
import com.boundlessnote.app.model.TapePattern
import com.boundlessnote.app.model.TapeStroke
import com.boundlessnote.app.model.TextBoxItem
import com.boundlessnote.app.model.ViewportState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class NoteRepository(private val rootDir: File) {

    private val lock = Any()
    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val indexFile: File get() = File(rootDir, "index.json")
    private val notesDir: File get() = File(rootDir, "notes")

    init {
        rootDir.mkdirs()
        notesDir.mkdirs()
    }

    fun noteDir(noteId: String): File {
        require(isSafeId(noteId)) { "Invalid note id: $noteId" }
        return File(notesDir, noteId)
    }

    fun noteDocumentFile(noteId: String): File = File(noteDir(noteId), "document.json")

    fun noteAssetsDir(noteId: String): File = File(noteDir(noteId), "assets").also { it.mkdirs() }

    fun noteThumbnailFile(noteId: String): File = File(noteDir(noteId), "thumb.png")

    fun resolveAssetFile(noteId: String, relativePath: String): File {
        val clean = relativePath.replace("\\", "/").substringAfterLast("/")
        require(clean.isNotBlank() && !clean.contains("..")) { "Unsafe asset path: $relativePath" }
        return File(noteAssetsDir(noteId), clean)
    }

    fun loadOrSeedLibrary(): LibraryIndex = synchronized(lock) {
        if (!indexFile.exists()) {
            return seedInitialLibrary()
        }
        return try {
            val raw = indexFile.readText(Charsets.UTF_8)
            val parsed = json.decodeFromString<LibraryIndex>(raw)
            // One-time migration from v1 preferences: enable stylus-write + finger-scroll mode by default
            if (!raw.contains("\"preferencesVersion\"") || parsed.preferences.preferencesVersion < 2) {
                val migrated = parsed.copy(
                    preferences = parsed.preferences.copy(
                        preferencesVersion = 2,
                        fingerWritingEnabled = false
                    )
                )
                saveLibraryIndex(migrated)
                migrated
            } else {
                parsed
            }
        } catch (_: Exception) {
            rebuildIndexFromDisk()
        }
    }

    fun saveLibraryIndex(index: LibraryIndex) = synchronized(lock) {
        atomicWriteText(indexFile, json.encodeToString(index))
    }

    fun loadDocument(noteId: String): NoteDocument? = synchronized(lock) {
        val file = noteDocumentFile(noteId)
        if (!file.exists()) return null
        return try {
            json.decodeFromString<NoteDocument>(file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    fun saveDocument(document: NoteDocument, keepThumbnailVersion: Long? = null): LibraryIndex = synchronized(lock) {
        val updated = document.copy(updatedAt = System.currentTimeMillis())
        val dir = noteDir(updated.id)
        dir.mkdirs()
        atomicWriteText(noteDocumentFile(updated.id), json.encodeToString(updated))

        val index = loadOrSeedLibrary()
        val prevThumb = index.notes.firstOrNull { it.id == updated.id }?.thumbnailVersion ?: System.currentTimeMillis()
        val summary = updated.toSummary(thumbnailVersion = keepThumbnailVersion ?: prevThumb)
        val existingIdx = index.notes.indexOfFirst { it.id == updated.id }
        val updatedNotes = if (existingIdx >= 0) {
            index.notes.toMutableList().apply { this[existingIdx] = summary }
        } else {
            listOf(summary) + index.notes
        }
        val newIndex = index.copy(notes = updatedNotes.sortedByDescending { it.updatedAt })
        saveLibraryIndex(newIndex)
        newIndex
    }

    fun bumpThumbnailVersion(noteId: String): LibraryIndex = synchronized(lock) {
        val index = loadOrSeedLibrary()
        val now = System.currentTimeMillis()
        val updatedNotes = index.notes.map { if (it.id == noteId) it.copy(thumbnailVersion = now) else it }
        val newIndex = index.copy(notes = updatedNotes)
        saveLibraryIndex(newIndex)
        newIndex
    }

    /**
     * Full-text search across all non-trashed notes' titles, tags, frames, textboxes, and sticky notes.
     * Uses NoteSummary.searchSnippetIndex as a fast pre-filter before loading matching documents for exact world coordinates.
     */
    fun searchFullText(query: String, maxResults: Int = 40): List<DocumentSearchHit> = synchronized(lock) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val index = loadOrSeedLibrary()
        val results = ArrayList<DocumentSearchHit>()

        for (summary in index.notes) {
            if (summary.isTrashed) continue
            val preMatch = summary.searchSnippetIndex.isEmpty() ||
                summary.searchSnippetIndex.lowercase().contains(q) ||
                summary.title.lowercase().contains(q) ||
                summary.tags.any { it.lowercase().contains(q) }
            if (!preMatch) continue

            val doc = loadDocument(summary.id) ?: continue
            results.addAll(doc.searchHits(q))
            if (results.size >= maxResults) break
        }
        results.take(maxResults)
    }

    fun createNote(
        title: String,
        mode: NoteMode,
        folderId: String? = null,
        paperBackground: PaperBackground = PaperBackground.WARM_PAPER,
        gridPattern: GridPattern = if (mode == NoteMode.INFINITE) GridPattern.DOTS else GridPattern.NARROW_LINED,
        pagePreset: PagePreset = PagePreset.FULL_LANDSCAPE,
        gridSpacing: Float = 36f,
        gridOpacity: Float = 1.0f,
        initialPageCount: Int = 1,
        showPageFooter: Boolean = true,
        tags: List<String> = emptyList()
    ): Pair<NoteDocument, LibraryIndex> = synchronized(lock) {
        val now = System.currentTimeMillis()
        val cleanTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val doc = NoteDocument(
            title = title.ifBlank { if (mode == NoteMode.INFINITE) "未命名无界笔记" else "未命名笔记" },
            mode = mode,
            folderId = folderId,
            tags = cleanTags,
            createdAt = now,
            updatedAt = now,
            paperBackground = paperBackground,
            gridPattern = gridPattern,
            gridSpacing = gridSpacing.coerceIn(18f, 72f),
            gridOpacity = gridOpacity.coerceIn(0.35f, 1.45f),
            showPageFooter = showPageFooter,
            pagePreset = pagePreset,
            pageCount = if (mode == NoteMode.PAGED) initialPageCount.coerceIn(1, 30) else 1,
            viewport = ViewportState(tx = 80.0, ty = 136.0, scale = 1.0)
        )
        val index = saveDocument(doc, keepThumbnailVersion = now)
        doc to index
    }

    fun updateNoteMetadata(
        noteId: String,
        title: String? = null,
        folderId: String? = null,
        updateFolder: Boolean = false,
        isFavorite: Boolean? = null,
        isTrashed: Boolean? = null,
        tags: List<String>? = null
    ): LibraryIndex = synchronized(lock) {
        val doc = loadDocument(noteId) ?: return loadOrSeedLibrary()
        val updated = doc.copy(
            title = title ?: doc.title,
            folderId = if (updateFolder) folderId else doc.folderId,
            isFavorite = isFavorite ?: doc.isFavorite,
            isTrashed = isTrashed ?: doc.isTrashed,
            tags = tags ?: doc.tags,
            updatedAt = System.currentTimeMillis()
        )
        saveDocument(updated)
    }

    fun deleteNotePermanently(noteId: String): LibraryIndex = synchronized(lock) {
        val dir = noteDir(noteId)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
        val index = loadOrSeedLibrary()
        val newIndex = index.copy(notes = index.notes.filterNot { it.id == noteId })
        saveLibraryIndex(newIndex)
        newIndex
    }

    fun createFolder(name: String, parentId: String? = null): LibraryIndex = synchronized(lock) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return loadOrSeedLibrary()
        val index = loadOrSeedLibrary()
        val folder = FolderItem(name = trimmed, parentId = parentId)
        val newIndex = index.copy(folders = index.folders + folder)
        saveLibraryIndex(newIndex)
        newIndex
    }

    fun renameFolder(folderId: String, newName: String): LibraryIndex = synchronized(lock) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return loadOrSeedLibrary()
        val index = loadOrSeedLibrary()
        val updated = index.folders.map { if (it.id == folderId) it.copy(name = trimmed) else it }
        val newIndex = index.copy(folders = updated)
        saveLibraryIndex(newIndex)
        newIndex
    }

    fun deleteFolder(folderId: String): LibraryIndex = synchronized(lock) {
        val index = loadOrSeedLibrary()
        val updatedNotes = index.notes.map { summary ->
            if (summary.folderId == folderId) {
                loadDocument(summary.id)?.let { doc ->
                    atomicWriteText(
                        noteDocumentFile(doc.id),
                        json.encodeToString(doc.copy(folderId = null))
                    )
                }
                summary.copy(folderId = null)
            } else {
                summary
            }
        }
        val newIndex = index.copy(
            folders = index.folders.filterNot { it.id == folderId },
            notes = updatedNotes
        )
        saveLibraryIndex(newIndex)
        newIndex
    }

    fun addSticker(sticker: StickerAsset): LibraryIndex = synchronized(lock) {
        val index = loadOrSeedLibrary()
        val newIndex = index.copy(stickers = listOf(sticker) + index.stickers)
        saveLibraryIndex(newIndex)
        newIndex
    }

    fun deleteSticker(stickerId: String): LibraryIndex = synchronized(lock) {
        val index = loadOrSeedLibrary()
        val newIndex = index.copy(stickers = index.stickers.filterNot { it.id == stickerId })
        saveLibraryIndex(newIndex)
        newIndex
    }

    fun updatePreferences(preferences: AppPreferences): LibraryIndex = synchronized(lock) {
        val index = loadOrSeedLibrary()
        val newIndex = index.copy(preferences = preferences)
        saveLibraryIndex(newIndex)
        newIndex
    }

    private fun seedInitialLibrary(): LibraryIndex {
        val studyFolder = FolderItem(id = "folder_study", name = "课程与复习")
        val boardFolder = FolderItem(id = "folder_board", name = "灵感无界板")

        val welcomeNote = buildWelcomeInfiniteDocument(boardFolder.id)
        val pagedNote = buildSamplePagedDocument(studyFolder.id)

        noteDir(welcomeNote.id).mkdirs()
        noteDir(pagedNote.id).mkdirs()
        atomicWriteText(noteDocumentFile(welcomeNote.id), json.encodeToString(welcomeNote))
        atomicWriteText(noteDocumentFile(pagedNote.id), json.encodeToString(pagedNote))

        val index = LibraryIndex(
            folders = listOf(boardFolder, studyFolder),
            notes = listOf(welcomeNote.toSummary(), pagedNote.toSummary()),
            stickers = emptyList(),
            preferences = AppPreferences()
        )
        saveLibraryIndex(index)
        return index
    }

    private fun rebuildIndexFromDisk(): LibraryIndex {
        val loadedSummaries = notesDir.listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { dir ->
                val docFile = File(dir, "document.json")
                if (!docFile.exists()) return@mapNotNull null
                runCatching {
                    json.decodeFromString<NoteDocument>(docFile.readText(Charsets.UTF_8)).toSummary()
                }.getOrNull()
            }
            ?.sortedByDescending { it.updatedAt }
            ?: emptyList()
        val recovered = LibraryIndex(notes = loadedSummaries)
        saveLibraryIndex(recovered)
        return recovered
    }

    private fun buildWelcomeInfiniteDocument(folderId: String): NoteDocument {
        val frame1 = FrameAnchor(
            id = "frame_overview",
            name = "01 欢迎与手势",
            x = 40f,
            y = 40f,
            width = 880f,
            height = 560f,
            accentColorArgb = 0xFF2563EB.toInt(),
            order = 0
        )
        val frame2 = FrameAnchor(
            id = "frame_mindmap",
            name = "02 思维导图示范",
            x = 1020f,
            y = 40f,
            width = 940f,
            height = 600f,
            accentColorArgb = 0xFF059669.toInt(),
            order = 1
        )

        val introText = TextBoxItem(
            id = "tb_intro",
            x = 80f,
            y = 96f,
            width = 430f,
            height = 264f,
            text = "# 界笔 · 无界工作台\n- 双指捏合可 10%~800% 平滑缩放画布\n- 双指轻点撤销，三指轻点重做\n- 画完图形停顿 300ms 自动一笔成形\n- [x] 放大书写窗、虚拟直尺、遮挡胶带、多图层\n- [x] 语音同步笔记与全局内容搜索定位",
            fontSize = 18f
        )

        val stickyTip = StickyNoteItem(
            id = "sn_tip",
            x = 550f,
            y = 104f,
            width = 330f,
            height = 232f,
            text = "使用小技巧\n\n顶部标签栏支持多文档切换；\n悬浮工具栏可停靠顶/左/右侧；\n选中卡片可拉四角缩放，点击下方跳转芯片直达右侧思维导图画板。",
            bgColorArgb = 0xFFFFF3B0.toInt(),
            linkedFrameId = frame2.id
        )

        val coreNode = StickyNoteItem(
            id = "mm_core",
            x = 1080f,
            y = 250f,
            width = 230f,
            height = 140f,
            text = "核心主题\n无界空间笔记",
            bgColorArgb = 0xFFD6EAFF.toInt()
        )
        val branchA = StickyNoteItem(
            id = "mm_a",
            x = 1450f,
            y = 110f,
            width = 230f,
            height = 120f,
            text = "压感与辅助\n放大书写窗 / 虚拟直尺\n实线·虚线·点线",
            bgColorArgb = 0xFFD8F3DC.toInt()
        )
        val branchB = StickyNoteItem(
            id = "mm_b",
            x = 1450f,
            y = 270f,
            width = 230f,
            height = 120f,
            text = "复习与组织\n遮挡胶带 / 多图层\n语音同步回放",
            bgColorArgb = 0xFFFFF3B0.toInt()
        )
        val branchC = StickyNoteItem(
            id = "mm_c",
            x = 1450f,
            y = 430f,
            width = 230f,
            height = 120f,
            text = "护眼与检索\n暗夜智能反色\n全文搜索直达定位",
            bgColorArgb = 0xFFE9D8FD.toInt()
        )

        val connectors = listOf(
            ConnectorItem(id = "conn_1", fromNodeId = coreNode.id, toNodeId = branchA.id, colorArgb = 0xFF2563EB.toInt(), style = ConnectorStyle.CURVED),
            ConnectorItem(id = "conn_2", fromNodeId = coreNode.id, toNodeId = branchB.id, colorArgb = 0xFF059669.toInt(), style = ConnectorStyle.CURVED),
            ConnectorItem(id = "conn_3", fromNodeId = coreNode.id, toNodeId = branchC.id, colorArgb = 0xFF7C3AED.toInt(), style = ConnectorStyle.CURVED)
        )

        val wavePoints = (0..64).map { i ->
            val t = (i / 64f) * (2f * PI.toFloat())
            val x = 310f + 160f * sin(t)
            val y = 465f + 54f * sin(t) * cos(t)
            val p = 0.35f + 0.55f * (0.5f + 0.5f * cos(t * 2f))
            StrokePoint(x = x, y = y, pressure = p, tilt = 0.2f, timestamp = i * 16L)
        }
        val demoStroke = Stroke(
            id = "stroke_infinity_demo",
            brushType = BrushType.FOUNTAIN_PEN,
            colorArgb = 0xFF2563EB.toInt(),
            baseWidth = 5.5f,
            points = wavePoints,
            bounds = Stroke.computeBounds(wavePoints, 10f),
            layerId = DEFAULT_LAYER_ID
        )

        val highlightPoints = listOf(
            StrokePoint(82f, 118f, 0.5f),
            StrokePoint(345f, 118f, 0.5f)
        )
        val demoHighlight = Stroke(
            id = "stroke_hl_demo",
            brushType = BrushType.HIGHLIGHTER,
            colorArgb = 0xFFFACC15.toInt(),
            baseWidth = 22f,
            points = highlightPoints,
            bounds = Stroke.computeBounds(highlightPoints, 24f),
            layerId = DEFAULT_LAYER_ID
        )

        // Sample study tape over a key phrase to demonstrate click-to-reveal
        val sampleTapePts = listOf(StrokePoint(575f, 465f, 0.5f), StrokePoint(835f, 465f, 0.5f))
        val demoTape = TapeStroke(
            id = "tape_demo_1",
            points = sampleTapePts,
            width = 30f,
            colorArgb = 0xFF2563EB.toInt(),
            pattern = TapePattern.STRIPES,
            revealed = false,
            layerId = DEFAULT_LAYER_ID,
            bounds = Stroke.computeBounds(sampleTapePts, 24f)
        )

        val formulaBehindTape = TextBoxItem(
            id = "tb_formula_tape",
            x = 560f,
            y = 420f,
            width = 300f,
            height = 96f,
            text = "背诵遮挡胶带示范（轻点胶带揭开）\nE = mc²   ·   F = ma",
            fontSize = 16f
        )

        return NoteDocument(
            id = "note_welcome_infinite",
            title = "欢迎使用界笔 · 无界工作台",
            mode = NoteMode.INFINITE,
            folderId = folderId,
            tags = listOf("入门指南", "无界白板"),
            isFavorite = true,
            paperBackground = PaperBackground.WARM_PAPER,
            gridPattern = GridPattern.DOTS,
            gridSpacing = 36f,
            viewport = ViewportState(tx = 24.0, ty = 168.0, scale = 0.62),
            strokes = listOf(demoHighlight, demoStroke),
            tapes = listOf(demoTape),
            textBoxes = listOf(introText, formulaBehindTape),
            stickyNotes = listOf(stickyTip, coreNode, branchA, branchB, branchC),
            connectors = connectors,
            frames = listOf(frame1, frame2)
        )
    }

    private fun buildSamplePagedDocument(folderId: String): NoteDocument {
        val notesBox = TextBoxItem(
            id = "tb_paged_sample",
            x = 72f,
            y = 146f,
            width = 620f,
            height = 240f,
            text = "# 课堂与工作笔记（示例）\n- 单页自动按屏幕比例铺满，直接落笔书写更舒展\n- 滑到最后一页底部继续上拉，松手即可自动新增下一页\n- 点击顶栏纸张图标可随时切换空白、横竖格、窄横格、点阵、小波纹、中格纹等 12 款模板\n- 点击顶栏锁图标可同时锁定缩放和手指滑动，防止写字时误碰移动",
            fontSize = 19f
        )
        return NoteDocument(
            id = "note_sample_paged",
            title = "课堂与工作笔记",
            mode = NoteMode.PAGED,
            folderId = folderId,
            tags = listOf("日常笔记", "窄横格"),
            paperBackground = PaperBackground.WARM_PAPER,
            gridPattern = GridPattern.NARROW_LINED,
            pagePreset = PagePreset.FULL_LANDSCAPE,
            pageCount = 2,
            pageTemplates = mapOf(1 to GridPattern.MEDIUM_PLAID),
            viewport = ViewportState(tx = 80.0, ty = 136.0, scale = 1.0),
            textBoxes = listOf(notesBox)
        )
    }

    private fun atomicWriteText(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tempFile = File(target.parentFile, "${target.name}.tmp")
        tempFile.writeText(content, Charsets.UTF_8)
        if (target.exists() && !target.delete()) {
            target.writeText(content, Charsets.UTF_8)
            tempFile.delete()
            return
        }
        if (!tempFile.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            tempFile.delete()
            if (!target.exists()) throw IOException("Failed to write file: ${target.absolutePath}")
        }
    }

    private fun isSafeId(id: String): Boolean =
        id.isNotBlank() && id.all { it.isLetterOrDigit() || it == '_' || it == '-' }
}
