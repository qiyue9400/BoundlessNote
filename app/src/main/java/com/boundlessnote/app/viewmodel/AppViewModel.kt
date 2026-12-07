package com.boundlessnote.app.viewmodel

import android.app.Application
import android.net.Uri
import android.view.KeyEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.boundlessnote.app.data.AudioPlaybackState
import com.boundlessnote.app.data.AudioSyncManager
import com.boundlessnote.app.data.BitmapAssetCache
import com.boundlessnote.app.data.ExportImportManager
import com.boundlessnote.app.data.NoteRepository
import com.boundlessnote.app.data.RecentPhotoItem
import com.boundlessnote.app.data.RecentPhotosLoader
import com.boundlessnote.app.engine.ImageTransformEngine
import com.boundlessnote.app.engine.LassoEngine
import com.boundlessnote.app.engine.LassoSelection
import com.boundlessnote.app.engine.PagedNotebookPolicy
import com.boundlessnote.app.engine.TapeEngine
import com.boundlessnote.app.engine.UndoRedoManager
import com.boundlessnote.app.model.AppPreferences
import com.boundlessnote.app.model.AudioClip
import com.boundlessnote.app.model.BASE_LAYER_ID
import com.boundlessnote.app.model.ConnectorItem
import com.boundlessnote.app.model.ConnectorStyle
import com.boundlessnote.app.model.DocumentSearchHit
import com.boundlessnote.app.model.EditorTool
import com.boundlessnote.app.model.EraserMode
import com.boundlessnote.app.model.FrameAnchor
import com.boundlessnote.app.model.GridPattern
import com.boundlessnote.app.model.LassoMode
import com.boundlessnote.app.model.LayerItem
import com.boundlessnote.app.model.LibraryIndex
import com.boundlessnote.app.model.NoteDocument
import com.boundlessnote.app.model.NoteMode
import com.boundlessnote.app.model.NoteSortMode
import com.boundlessnote.app.model.NoteSummary
import com.boundlessnote.app.model.PagePreset
import com.boundlessnote.app.model.PaperBackground
import com.boundlessnote.app.model.PenSlot
import com.boundlessnote.app.model.PresetPalette
import com.boundlessnote.app.model.RulerState
import com.boundlessnote.app.model.StickerAsset
import com.boundlessnote.app.model.StickyNoteItem
import com.boundlessnote.app.model.Stroke
import com.boundlessnote.app.model.TapePattern
import com.boundlessnote.app.model.TapeStroke
import com.boundlessnote.app.model.TextBoxItem
import com.boundlessnote.app.model.ToolbarDock
import com.boundlessnote.app.model.ViewportState
import com.boundlessnote.app.model.WorldRect
import com.boundlessnote.app.model.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

enum class BookshelfFilter {
    ALL,
    RECENT,
    FAVORITES,
    TRASH,
    FOLDER
}

data class OpenNoteTab(
    val document: NoteDocument,
    val undoRedo: UndoRedoManager = UndoRedoManager(),
    val selection: LassoSelection = LassoSelection(),
    val revision: Long = 0L
)

data class AppUiState(
    val library: LibraryIndex = LibraryIndex(),
    val inEditor: Boolean = false,
    val bookshelfFilter: BookshelfFilter = BookshelfFilter.ALL,
    val selectedFolderId: String? = null,
    val selectedTag: String? = null,
    val searchQuery: String = "",
    val globalSearchHits: List<DocumentSearchHit> = emptyList(),
    val openTabs: List<OpenNoteTab> = emptyList(),
    val activeTabIndex: Int = -1,
    val activeTool: EditorTool = EditorTool.PEN,
    val pendingConnectorFromId: String? = null,
    val selectedNodeId: String? = null,
    val croppingImageId: String? = null,
    val cropWorldRect: WorldRect? = null,
    val rulerState: RulerState = RulerState(),
    val zoomBoxWorld: WorldRect = WorldRect(80f, 120f, 520f, 290f),
    val zoomLineStartX: Float = 80f,
    val audioState: AudioPlaybackState = AudioPlaybackState(),
    val zoomPercent: Int = 100,
    val currentPagedPageIndex: Int = 0,
    val recentPhotos: List<RecentPhotoItem> = emptyList(),
    val recentPhotosLoading: Boolean = false,
    val hasPhotoPermission: Boolean = false,
    val viewportCommand: ViewportCommand? = null,
    val statusMessage: String? = null,
    val isBusy: Boolean = false
) {
    val activeTab: OpenNoteTab?
        get() = openTabs.getOrNull(activeTabIndex)

    val activeDocument: NoteDocument?
        get() = activeTab?.document

    val preferences: AppPreferences
        get() = library.preferences

    val isGridView: Boolean
        get() = preferences.bookshelfGridView

    val sortMode: NoteSortMode
        get() = preferences.bookshelfSortMode

    val bookshelfSidebarOpen: Boolean
        get() = preferences.bookshelfSidebarOpen

    val connectorStyle: ConnectorStyle
        get() = preferences.connectorStyle

    val isFocusMode: Boolean
        get() = preferences.isFocusMode

    val showMinimap: Boolean
        get() = preferences.showMinimap

    val zoomWindowOpen: Boolean
        get() = preferences.zoomWindowOpen

    val phoneToolbarCollapsed: Boolean
        get() = preferences.phoneToolbarCollapsed

    val activePenSlot: PenSlot
        get() = preferences.penSlots.getOrElse(preferences.activePenSlotIndex) {
            AppPreferences.defaultPenSlots().first()
        }

    fun filteredNotes(): List<NoteSummary> {
        val base = when (bookshelfFilter) {
            BookshelfFilter.TRASH -> library.notes.filter { it.isTrashed }
            BookshelfFilter.FAVORITES -> library.notes.filter { !it.isTrashed && it.isFavorite }
            BookshelfFilter.FOLDER -> library.notes.filter { !it.isTrashed && it.folderId == selectedFolderId }
            BookshelfFilter.RECENT -> library.notes.filter { !it.isTrashed }.sortedByDescending { it.updatedAt }.take(12)
            BookshelfFilter.ALL -> library.notes.filter { !it.isTrashed }
        }
        val tagFiltered = if (selectedTag != null) {
            base.filter { selectedTag in it.tags }
        } else base

        val q = searchQuery.trim().lowercase()
        val searched = if (q.isEmpty()) tagFiltered else {
            tagFiltered.filter {
                it.title.lowercase().contains(q) ||
                    it.tags.any { t -> t.lowercase().contains(q) } ||
                    it.searchSnippetIndex.lowercase().contains(q)
            }
        }

        return when (sortMode) {
            NoteSortMode.UPDATED_DESC -> searched.sortedByDescending { it.updatedAt }
            NoteSortMode.CREATED_DESC -> searched.sortedByDescending { it.createdAt }
            NoteSortMode.TITLE_ASC -> searched.sortedBy { it.title.lowercase() }
        }
    }

    fun allTags(): List<String> =
        library.notes.filterNot { it.isTrashed }.flatMap { it.tags }.distinct().sorted()
}

sealed class ViewportCommand(val nonce: Long = System.nanoTime()) {
    data class FitBounds(val bounds: WorldRect) : ViewportCommand()
    data object FitContent : ViewportCommand()
    data object ResetZoom100 : ViewportCommand()
    data object ResetToCenter100 : ViewportCommand()
    data object GoOrigin : ViewportCommand()
    data class CenterOnWorld(val wx: Float, val wy: Float) : ViewportCommand()
    data class GoToPage(val pageIndex: Int) : ViewportCommand()
    data class FitPageWidth(val pageIndex: Int) : ViewportCommand()
}

class AppViewModel(application: Application) : AndroidViewModel(application) {

    val repository = NoteRepository(File(application.filesDir, "boundless_notes"))
    val bitmapCache = BitmapAssetCache(repository)
    val exportImportManager = ExportImportManager(application, repository, bitmapCache)
    val audioSyncManager = AudioSyncManager(application, repository)

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private var autoSaveJob: Job? = null
    private var thumbnailThrottleJob: Job? = null
    private var searchJob: Job? = null
    private var audioTickerJob: Job? = null
    private val prefsSaveMutex = Mutex()
    private var previousToolBeforeEraser: EditorTool = EditorTool.PEN

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val lib = repository.loadOrSeedLibrary()
            lib.notes.forEach { summary ->
                if (!repository.noteThumbnailFile(summary.id).exists()) {
                    repository.loadDocument(summary.id)?.let { doc ->
                        runCatching { exportImportManager.renderAndSaveThumbnail(doc) }
                    }
                }
            }
            val savedPrefs = lib.preferences
            val restoredTool = if (savedPrefs.activeTool == EditorTool.EYEDROPPER) EditorTool.PEN else savedPrefs.activeTool
            if (restoredTool != EditorTool.ERASER) {
                previousToolBeforeEraser = restoredTool
            }
            _uiState.update { state ->
                state.copy(
                    library = lib,
                    activeTool = restoredTool,
                    rulerState = state.rulerState.copy(
                        visible = savedPrefs.rulerVisible,
                        angleDeg = savedPrefs.rulerAngleDeg
                    )
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioTickerJob?.cancel()
        audioSyncManager.release()
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun consumeViewportCommand() {
        _uiState.update { it.copy(viewportCommand = null) }
    }

    fun postMessage(msg: String) {
        _uiState.update { it.copy(statusMessage = msg) }
    }

    // region Bookshelf navigation, full-text search & CRUD

    fun selectFilter(filter: BookshelfFilter, folderId: String? = null) {
        _uiState.update {
            it.copy(bookshelfFilter = filter, selectedFolderId = folderId, selectedTag = null)
        }
    }

    fun selectTag(tag: String?) {
        _uiState.update {
            it.copy(selectedTag = if (it.selectedTag == tag) null else tag)
        }
    }

    fun updateSearchQuery(q: String) {
        _uiState.update { it.copy(searchQuery = q) }
        searchJob?.cancel()
        if (q.trim().isEmpty()) {
            _uiState.update { it.copy(globalSearchHits = emptyList()) }
            return
        }
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            delay(160L)
            val hits = repository.searchFullText(q)
            _uiState.update { it.copy(globalSearchHits = hits) }
        }
    }

    fun openSearchHit(hit: DocumentSearchHit) {
        openNoteById(hit.noteId, targetBounds = hit.targetBounds)
    }

    fun toggleGridView() {
        val prefs = _uiState.value.preferences
        updatePreferences(prefs.copy(bookshelfGridView = !prefs.bookshelfGridView))
    }

    fun setSortMode(mode: NoteSortMode) {
        updatePreferences(_uiState.value.preferences.copy(bookshelfSortMode = mode))
    }

    fun setBookshelfSidebarOpen(open: Boolean) {
        updatePreferences(_uiState.value.preferences.copy(bookshelfSidebarOpen = open))
    }

    fun togglePhoneToolbarCollapsed() {
        val prefs = _uiState.value.preferences
        updatePreferences(prefs.copy(phoneToolbarCollapsed = !prefs.phoneToolbarCollapsed))
    }

    fun saveNewNoteDefaults(
        paper: PaperBackground,
        grid: GridPattern,
        preset: PagePreset,
        gridSpacing: Float,
        gridOpacity: Float,
        pageCount: Int,
        showFooter: Boolean
    ) {
        updatePreferences(
            _uiState.value.preferences.copy(
                newNotePaper = paper,
                newNoteGrid = grid,
                newNotePreset = preset,
                newNoteGridSpacing = gridSpacing.coerceIn(18f, 72f),
                newNoteGridOpacity = gridOpacity.coerceIn(0.35f, 1.45f),
                newNotePageCount = pageCount.coerceIn(1, 30),
                newNoteShowFooter = showFooter
            )
        )
    }

    fun createAndOpenNote(
        mode: NoteMode,
        title: String = "",
        paper: PaperBackground = PaperBackground.WARM_PAPER,
        grid: GridPattern = if (mode == NoteMode.INFINITE) GridPattern.DOTS else GridPattern.NARROW_LINED,
        pagePreset: PagePreset = PagePreset.FULL_LANDSCAPE,
        gridSpacing: Float = 36f,
        gridOpacity: Float = 1.0f,
        initialPageCount: Int = 1,
        showPageFooter: Boolean = true,
        tags: List<String> = emptyList()
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val folderId = _uiState.value.selectedFolderId
            val (doc, lib) = repository.createNote(
                title = title,
                mode = mode,
                folderId = folderId,
                paperBackground = paper,
                gridPattern = grid,
                pagePreset = pagePreset,
                gridSpacing = gridSpacing,
                gridOpacity = gridOpacity,
                initialPageCount = initialPageCount,
                showPageFooter = showPageFooter,
                tags = tags
            )
            runCatching { exportImportManager.renderAndSaveThumbnail(doc) }
            withContext(Dispatchers.Main) {
                openDocumentInTab(doc, lib)
            }
        }
    }

    fun refreshRecentPhotos(limit: Int = 8) {
        val appCtx = getApplication<Application>()
        val granted = RecentPhotosLoader.hasImageReadPermission(appCtx)
        if (!granted) {
            _uiState.update { it.copy(hasPhotoPermission = false, recentPhotos = emptyList(), recentPhotosLoading = false) }
            return
        }
        _uiState.update { it.copy(hasPhotoPermission = true, recentPhotosLoading = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val photos = RecentPhotosLoader.loadRecentPhotos(appCtx, limit = limit)
            _uiState.update {
                it.copy(
                    hasPhotoPermission = true,
                    recentPhotos = photos,
                    recentPhotosLoading = false
                )
            }
        }
    }

    fun openNoteById(noteId: String, targetBounds: WorldRect? = null) {
        val current = _uiState.value
        val existingIdx = current.openTabs.indexOfFirst { it.document.id == noteId }
        if (existingIdx >= 0) {
            _uiState.update {
                it.copy(
                    inEditor = true,
                    activeTabIndex = existingIdx,
                    zoomPercent = (it.openTabs[existingIdx].document.viewport.scale * 100.0).toInt(),
                    currentPagedPageIndex = 0,
                    pendingConnectorFromId = null,
                    selectedNodeId = null,
                    croppingImageId = null,
                    cropWorldRect = null,
                    viewportCommand = targetBounds?.let { b -> ViewportCommand.FitBounds(b) }
                )
            }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val doc = repository.loadDocument(noteId) ?: return@launch
            withContext(Dispatchers.Main) {
                openDocumentInTab(doc, _uiState.value.library, targetBounds)
            }
        }
    }

    private fun openDocumentInTab(doc: NoteDocument, updatedLib: LibraryIndex, targetBounds: WorldRect? = null) {
        _uiState.update { state ->
            val newTabs = state.openTabs + OpenNoteTab(document = doc)
            state.copy(
                library = updatedLib.copy(preferences = state.preferences),
                openTabs = newTabs,
                activeTabIndex = newTabs.lastIndex,
                inEditor = true,
                zoomPercent = (doc.viewport.scale * 100.0).toInt().coerceIn(10, 800),
                currentPagedPageIndex = 0,
                pendingConnectorFromId = null,
                selectedNodeId = null,
                croppingImageId = null,
                cropWorldRect = null,
                viewportCommand = targetBounds?.let { ViewportCommand.FitBounds(it) }
            )
        }
    }

    fun switchTab(index: Int) {
        flushActiveDocumentSave(regenerateThumbnail = true)
        _uiState.update { state ->
            if (index !in state.openTabs.indices) return@update state
            val doc = state.openTabs[index].document
            state.copy(
                activeTabIndex = index,
                zoomPercent = (doc.viewport.scale * 100.0).toInt().coerceIn(10, 800),
                currentPagedPageIndex = 0,
                pendingConnectorFromId = null,
                selectedNodeId = null,
                croppingImageId = null,
                cropWorldRect = null
            )
        }
    }

    fun closeTab(index: Int) {
        flushActiveDocumentSave(regenerateThumbnail = true)
        _uiState.update { state ->
            if (index !in state.openTabs.indices) return@update state
            val remaining = state.openTabs.toMutableList().apply { removeAt(index) }
            if (remaining.isEmpty()) {
                state.copy(
                    openTabs = emptyList(),
                    activeTabIndex = -1,
                    inEditor = false,
                    selectedNodeId = null,
                    croppingImageId = null,
                    cropWorldRect = null
                )
            } else {
                val nextIdx = (if (state.activeTabIndex >= remaining.size) remaining.lastIndex else state.activeTabIndex).coerceAtLeast(0)
                state.copy(
                    openTabs = remaining,
                    activeTabIndex = nextIdx,
                    zoomPercent = (remaining[nextIdx].document.viewport.scale * 100.0).toInt().coerceIn(10, 800),
                    selectedNodeId = null,
                    croppingImageId = null,
                    cropWorldRect = null
                )
            }
        }
    }

    fun returnToBookshelf() {
        flushActiveDocumentSave(regenerateThumbnail = true)
        _uiState.update {
            it.copy(
                inEditor = false,
                pendingConnectorFromId = null,
                selectedNodeId = null,
                croppingImageId = null,
                cropWorldRect = null
            )
        }
    }

    fun renameNote(noteId: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val lib = repository.updateNoteMetadata(noteId, title = trimmed)
            _uiState.update { state ->
                val tabs = state.openTabs.map { tab ->
                    if (tab.document.id == noteId) tab.copy(document = tab.document.copy(title = trimmed))
                    else tab
                }
                state.copy(library = lib.copy(preferences = state.preferences), openTabs = tabs)
            }
        }
    }

    fun toggleFavorite(noteId: String) {
        val currentFav = _uiState.value.library.notes.firstOrNull { it.id == noteId }?.isFavorite ?: false
        viewModelScope.launch(Dispatchers.IO) {
            val lib = repository.updateNoteMetadata(noteId, isFavorite = !currentFav)
            _uiState.update { it.copy(library = lib.copy(preferences = it.preferences)) }
        }
    }

    fun moveNoteToFolder(noteId: String, folderId: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            val lib = repository.updateNoteMetadata(noteId, folderId = folderId, updateFolder = true)
            _uiState.update { it.copy(library = lib.copy(preferences = it.preferences)) }
            postMessage("已移动到目标文件夹")
        }
    }

    fun moveNoteToTrash(noteId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val lib = repository.updateNoteMetadata(noteId, isTrashed = true)
            _uiState.update { state ->
                val filteredTabs = state.openTabs.filterNot { it.document.id == noteId }
                val nextIdx = if (filteredTabs.isEmpty()) -1 else state.activeTabIndex.coerceAtMost(filteredTabs.lastIndex)
                state.copy(
                    library = lib.copy(preferences = state.preferences),
                    openTabs = filteredTabs,
                    activeTabIndex = nextIdx,
                    inEditor = state.inEditor && filteredTabs.isNotEmpty()
                )
            }
            postMessage("已移入回收站")
        }
    }

    fun restoreNoteFromTrash(noteId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val lib = repository.updateNoteMetadata(noteId, isTrashed = false)
            _uiState.update { it.copy(library = lib.copy(preferences = it.preferences)) }
            postMessage("已恢复笔记")
        }
    }

    fun deleteNotePermanently(noteId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val lib = repository.deleteNotePermanently(noteId)
            _uiState.update { it.copy(library = lib.copy(preferences = it.preferences)) }
            postMessage("已彻底删除")
        }
    }

    fun createFolder(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val lib = repository.createFolder(name)
            _uiState.update { it.copy(library = lib.copy(preferences = it.preferences)) }
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val lib = repository.deleteFolder(folderId)
            _uiState.update { state ->
                val resetFilter = if (state.selectedFolderId == folderId) BookshelfFilter.ALL else state.bookshelfFilter
                state.copy(
                    library = lib.copy(preferences = state.preferences),
                    bookshelfFilter = resetFilter,
                    selectedFolderId = if (state.selectedFolderId == folderId) null else state.selectedFolderId
                )
            }
        }
    }

    // endregion

    // region Editor tools, ruler, zoom window, tape, eyedropper & keyboard shortcuts

    fun selectTool(tool: EditorTool) {
        if (tool != EditorTool.ERASER && tool != EditorTool.EYEDROPPER) {
            previousToolBeforeEraser = tool
        }
        _uiState.update { state ->
            val clearSel = if (tool != EditorTool.LASSO) LassoSelection() else state.activeTab?.selection ?: LassoSelection()
            val tabs = state.openTabs.mapIndexed { idx, tab ->
                if (idx == state.activeTabIndex) tab.copy(selection = clearSel) else tab
            }
            state.copy(
                activeTool = tool,
                openTabs = tabs,
                pendingConnectorFromId = if (tool == EditorTool.CONNECTOR) state.pendingConnectorFromId else null
            )
        }
        if (tool != EditorTool.EYEDROPPER && _uiState.value.preferences.activeTool != tool) {
            updatePreferences(_uiState.value.preferences.copy(activeTool = tool))
        }
    }

    fun toggleStylusBarrelPenEraser() {
        val current = _uiState.value.activeTool
        if (current == EditorTool.ERASER) {
            selectTool(previousToolBeforeEraser)
            postMessage("已切回${previousToolBeforeEraser.displayName}")
        } else {
            previousToolBeforeEraser = current
            selectTool(EditorTool.ERASER)
            postMessage("已切换为橡皮")
        }
    }

    fun handleKeyboardShortcut(keyCode: Int, isCtrl: Boolean, isShift: Boolean) {
        when {
            isCtrl && keyCode == KeyEvent.KEYCODE_Z && isShift -> redo()
            isCtrl && keyCode == KeyEvent.KEYCODE_Z -> undo()
            isCtrl && keyCode == KeyEvent.KEYCODE_Y -> redo()
            !isCtrl && keyCode in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_5 -> {
                selectPenSlot(keyCode - KeyEvent.KEYCODE_1)
            }
            !isCtrl && keyCode == KeyEvent.KEYCODE_E -> selectTool(EditorTool.ERASER)
            !isCtrl && keyCode == KeyEvent.KEYCODE_L -> selectTool(EditorTool.LASSO)
            !isCtrl && keyCode == KeyEvent.KEYCODE_T -> selectTool(EditorTool.TAPE)
            !isCtrl && keyCode == KeyEvent.KEYCODE_H -> selectTool(EditorTool.HAND)
            !isCtrl && keyCode == KeyEvent.KEYCODE_R -> toggleRuler()
            !isCtrl && keyCode == KeyEvent.KEYCODE_Z -> toggleZoomWindow()
        }
    }

    fun selectPenSlot(index: Int) {
        val prefs = _uiState.value.preferences
        if (index !in prefs.penSlots.indices) return
        updatePreferences(prefs.copy(activePenSlotIndex = index))
        selectTool(EditorTool.PEN)
    }

    fun updatePenSlot(index: Int, updated: PenSlot) {
        val prefs = _uiState.value.preferences
        if (index !in prefs.penSlots.indices) return
        val newList = prefs.penSlots.toMutableList().apply { this[index] = updated }
        updatePreferences(prefs.copy(penSlots = newList, activePenSlotIndex = index))
    }

    fun onEyedropperColorPicked(argb: Int) {
        val prefs = _uiState.value.preferences
        val idx = prefs.activePenSlotIndex.coerceIn(0, prefs.penSlots.lastIndex)
        val updatedSlots = prefs.penSlots.toMutableList().apply {
            this[idx] = this[idx].copy(colorArgb = argb)
        }
        val custom = (listOf(argb) + prefs.customColors.filterNot { it == argb }).take(8)
        updatePreferences(prefs.copy(penSlots = updatedSlots, customColors = custom))
        selectTool(EditorTool.PEN)
        postMessage("已从画布吸取颜色并应用到当前笔槽")
    }

    fun addCustomColor(argb: Int) {
        val prefs = _uiState.value.preferences
        val custom = (listOf(argb) + prefs.customColors.filterNot { it == argb }).take(8)
        updatePreferences(prefs.copy(customColors = custom))
    }

    fun setEraserMode(mode: EraserMode) {
        updatePreferences(_uiState.value.preferences.copy(eraserMode = mode))
    }

    fun setEraserRadius(radius: Float) {
        updatePreferences(_uiState.value.preferences.copy(eraserRadius = radius.coerceIn(8f, 64f)))
    }

    fun setLassoMode(mode: LassoMode) {
        updatePreferences(_uiState.value.preferences.copy(lassoMode = mode))
        selectTool(EditorTool.LASSO)
    }

    fun selectAllForMove(currentPageOnly: Boolean) {
        val state = _uiState.value
        val doc = state.activeDocument ?: return
        val region = if (currentPageOnly && doc.mode == NoteMode.PAGED) {
            PagedNotebookPolicy.pageBoundsWorld(doc, state.currentPagedPageIndex)
        } else null
        val sel = LassoEngine.selectAllEditable(doc, region)
        if (sel.isEmpty) {
            postMessage(if (region != null) "当前页暂无可移动的笔记内容" else "当前笔记暂无可移动内容")
            return
        }
        _uiState.update { cur ->
            val tab = cur.activeTab ?: return@update cur
            val newTabs = cur.openTabs.toMutableList().apply {
                this[cur.activeTabIndex] = tab.copy(selection = sel)
            }
            cur.copy(
                activeTool = EditorTool.LASSO,
                openTabs = newTabs,
                selectedNodeId = null,
                croppingImageId = null,
                cropWorldRect = null
            )
        }
        postMessage("已框选 ${sel.totalCount} 项内容，直接拖动蓝框即可整体移动")
    }

    fun clearLassoSelection() {
        setLassoSelection(LassoSelection())
    }

    fun setTapeSettings(colorArgb: Int? = null, pattern: TapePattern? = null, width: Float? = null) {
        val prefs = _uiState.value.preferences
        updatePreferences(
            prefs.copy(
                tapeColorArgb = colorArgb ?: prefs.tapeColorArgb,
                tapePattern = pattern ?: prefs.tapePattern,
                tapeWidth = width?.coerceIn(14f, 64f) ?: prefs.tapeWidth
            )
        )
    }

    fun toggleFingerWriting() {
        val next = !_uiState.value.preferences.fingerWritingEnabled
        updatePreferences(_uiState.value.preferences.copy(fingerWritingEnabled = next))
        postMessage(if (next) "已开启手指书写（单指写字，双指滑屏缩放）" else "笔写手滑模式：手写笔写字，手指滑动屏幕")
    }

    fun toggleZoomLock() {
        val next = !_uiState.value.preferences.zoomLocked
        updatePreferences(_uiState.value.preferences.copy(zoomLocked = next))
        postMessage(if (next) "画面已锁定（禁止缩放与手指滑动，笔写不受影响）" else "已解除画面锁定，可自由滑动与双指缩放")
    }

    fun updateToolbarTransform(
        scale: Float? = null,
        offsetXRatio: Float? = null,
        offsetYRatio: Float? = null,
        vertical: Boolean? = null
    ) {
        val prefs = _uiState.value.preferences
        updatePreferences(
            prefs.copy(
                toolbarScale = scale?.coerceIn(0.72f, 1.35f) ?: prefs.toolbarScale,
                toolbarOffsetXRatio = offsetXRatio ?: prefs.toolbarOffsetXRatio,
                toolbarOffsetYRatio = offsetYRatio ?: prefs.toolbarOffsetYRatio,
                toolbarVertical = vertical ?: prefs.toolbarVertical
            )
        )
    }

    fun resetToolbarTransform() {
        val prefs = _uiState.value.preferences
        updatePreferences(
            prefs.copy(
                toolbarScale = 1.0f,
                toolbarOffsetXRatio = -1f,
                toolbarOffsetYRatio = -1f,
                toolbarVertical = false,
                toolbarDock = ToolbarDock.TOP
            )
        )
        postMessage("已恢复工具栏默认位置与大小")
    }

    fun calibrateFullScreenPageSize(widthWorld: Float, heightWorld: Float) {
        mutateActiveDocument(recordUndo = false) { doc ->
            if (doc.mode == NoteMode.PAGED && doc.pagePreset == PagePreset.FULL_LANDSCAPE) {
                doc.copy(customPageWidth = widthWorld, customPageHeight = heightWorld)
            } else doc
        }
    }

    fun toggleAutoStraightenHighlighter() {
        val next = !_uiState.value.preferences.autoStraightenHighlighter
        updatePreferences(_uiState.value.preferences.copy(autoStraightenHighlighter = next))
        postMessage(if (next) "已开启荧光笔自动拉直" else "已关闭荧光笔自动拉直")
    }

    fun setToolbarDock(dock: ToolbarDock) {
        updatePreferences(_uiState.value.preferences.copy(toolbarDock = dock))
    }

    fun toggleSmartDarkInversion() {
        val next = !_uiState.value.preferences.smartDarkInversion
        updatePreferences(_uiState.value.preferences.copy(smartDarkInversion = next))
    }

    fun toggleFocusMode() {
        val next = !_uiState.value.preferences.isFocusMode
        updatePreferences(_uiState.value.preferences.copy(isFocusMode = next))
    }

    fun toggleMinimap() {
        val next = !_uiState.value.preferences.showMinimap
        updatePreferences(_uiState.value.preferences.copy(showMinimap = next))
    }

    fun setConnectorStyle(style: ConnectorStyle) {
        updatePreferences(_uiState.value.preferences.copy(connectorStyle = style))
    }

    // Virtual Ruler
    fun toggleRuler(centerWx: Float? = null, centerWy: Float? = null) {
        var nextVisible = false
        var angleDeg = 0f
        _uiState.update { state ->
            nextVisible = !state.rulerState.visible
            val updated = if (nextVisible && centerWx != null && centerWy != null) {
                state.rulerState.copy(visible = true, centerX = centerWx, centerY = centerWy)
            } else {
                state.rulerState.copy(visible = nextVisible)
            }
            angleDeg = updated.angleDeg
            state.copy(rulerState = updated)
        }
        updatePreferences(_uiState.value.preferences.copy(rulerVisible = nextVisible, rulerAngleDeg = angleDeg))
    }

    fun updateRulerState(ruler: RulerState) {
        val prevPrefs = _uiState.value.preferences
        _uiState.update { it.copy(rulerState = ruler) }
        if (prevPrefs.rulerVisible != ruler.visible || kotlin.math.abs(prevPrefs.rulerAngleDeg - ruler.angleDeg) >= 0.5f) {
            updatePreferences(prevPrefs.copy(rulerVisible = ruler.visible, rulerAngleDeg = ruler.angleDeg))
        }
    }

    // Zoom Writing Window
    fun toggleZoomWindow(centerWx: Float? = null, centerWy: Float? = null) {
        val nextOpen = !_uiState.value.preferences.zoomWindowOpen
        if (!nextOpen) {
            updatePreferences(_uiState.value.preferences.copy(zoomWindowOpen = false))
            return
        }
        val scale = _uiState.value.preferences.zoomWindowScale.coerceIn(1.8f, 4.0f)
        val boxW = 920f / scale
        val boxH = 260f / scale
        val cx = centerWx ?: 320f
        val cy = centerWy ?: 240f
        val x0 = cx - boxW * 0.5f
        val y0 = cy - boxH * 0.5f
        _uiState.update { state ->
            state.copy(
                zoomBoxWorld = WorldRect(x0, y0, x0 + boxW, y0 + boxH),
                zoomLineStartX = x0
            )
        }
        updatePreferences(_uiState.value.preferences.copy(zoomWindowOpen = true))
    }

    fun moveZoomBoxTo(x0: Float, y0: Float) {
        _uiState.update { state ->
            val w = state.zoomBoxWorld.width
            val h = state.zoomBoxWorld.height
            state.copy(
                zoomBoxWorld = WorldRect(x0, y0, x0 + w, y0 + h),
                zoomLineStartX = x0
            )
        }
    }

    fun panZoomBoxBy(dwx: Float, dwy: Float) {
        _uiState.update { state ->
            val b = state.zoomBoxWorld
            state.copy(
                zoomBoxWorld = WorldRect(b.minX + dwx, b.minY + dwy, b.maxX + dwx, b.maxY + dwy)
            )
        }
    }

    fun shiftZoomBoxHorizontal(direction: Int) {
        _uiState.update { state ->
            val b = state.zoomBoxWorld
            val step = b.width * 0.55f * direction
            state.copy(zoomBoxWorld = WorldRect(b.minX + step, b.minY, b.maxX + step, b.maxY))
        }
    }

    fun zoomWindowCarriageReturn() {
        _uiState.update { state ->
            val b = state.zoomBoxWorld
            val nextY = b.minY + b.height * 0.86f
            val x0 = state.zoomLineStartX
            state.copy(zoomBoxWorld = WorldRect(x0, nextY, x0 + b.width, nextY + b.height))
        }
    }

    fun cycleZoomWindowScale() {
        val cur = _uiState.value.preferences.zoomWindowScale
        val next = when {
            cur < 2.2f -> 2.4f
            cur < 3.0f -> 3.2f
            else -> 2.0f
        }
        updatePreferences(_uiState.value.preferences.copy(zoomWindowScale = next))
        _uiState.update { state ->
            val b = state.zoomBoxWorld
            val newW = 920f / next
            val newH = 260f / next
            state.copy(zoomBoxWorld = WorldRect(b.minX, b.minY, b.minX + newW, b.minY + newH))
        }
    }

    fun toggleZoomAutoAdvance() {
        val next = !_uiState.value.preferences.zoomWindowAutoAdvance
        updatePreferences(_uiState.value.preferences.copy(zoomWindowAutoAdvance = next))
    }

    private fun updatePreferences(newPrefs: AppPreferences) {
        _uiState.update { it.copy(library = it.library.copy(preferences = newPrefs)) }
        viewModelScope.launch(Dispatchers.IO) {
            prefsSaveMutex.withLock {
                // Always write the latest in-memory preferences snapshot so out-of-order writes can never revert settings!
                repository.updatePreferences(_uiState.value.preferences)
            }
        }
    }

    // endregion

    // region Layers management

    fun selectActiveLayer(layerId: String) {
        mutateActiveDocument(recordUndo = false) { doc ->
            doc.copy(activeLayerId = layerId)
        }
    }

    fun addLayer(name: String) {
        mutateActiveDocument(recordUndo = true) { doc ->
            val existing = doc.effectiveLayers()
            val newLayer = LayerItem(
                name = name.ifBlank { "图层 ${existing.size + 1}" },
                order = (existing.maxOfOrNull { it.order } ?: 0) + 1
            )
            doc.copy(layers = existing + newLayer, activeLayerId = newLayer.id)
        }
    }

    fun toggleLayerVisible(layerId: String) {
        mutateActiveDocument(recordUndo = true) { doc ->
            val updated = doc.effectiveLayers().map {
                if (it.id == layerId) it.copy(visible = !it.visible) else it
            }
            doc.copy(layers = updated)
        }
    }

    fun toggleLayerLocked(layerId: String) {
        mutateActiveDocument(recordUndo = true) { doc ->
            val updated = doc.effectiveLayers().map {
                if (it.id == layerId) it.copy(locked = !it.locked) else it
            }
            doc.copy(layers = updated)
        }
    }

    fun setLayerOpacity(layerId: String, opacity: Float) {
        mutateActiveDocument(recordUndo = false) { doc ->
            val updated = doc.effectiveLayers().map {
                if (it.id == layerId) it.copy(opacity = opacity.coerceIn(0.1f, 1f)) else it
            }
            doc.copy(layers = updated)
        }
    }

    fun moveLayerOrder(layerId: String, delta: Int) {
        mutateActiveDocument(recordUndo = true) { doc ->
            val list = doc.effectiveLayers().toMutableList()
            val idx = list.indexOfFirst { it.id == layerId }
            val targetIdx = idx + delta
            if (idx !in list.indices || targetIdx !in list.indices) return@mutateActiveDocument doc
            val item = list.removeAt(idx)
            list.add(targetIdx, item)
            val reindexed = list.mapIndexed { i, l -> l.copy(order = i) }
            doc.copy(layers = reindexed)
        }
    }

    fun deleteLayer(layerId: String) {
        mutateActiveDocument(recordUndo = true) { doc ->
            val existing = doc.effectiveLayers()
            if (existing.size <= 1) return@mutateActiveDocument doc
            val remaining = existing.filterNot { it.id == layerId }
            val fallbackId = remaining.last().id
            doc.copy(
                layers = remaining,
                activeLayerId = if (doc.activeLayerId == layerId) fallbackId else doc.activeLayerId,
                strokes = doc.strokes.filterNot { it.layerId == layerId },
                tapes = doc.tapes.filterNot { it.layerId == layerId },
                textBoxes = doc.textBoxes.filterNot { it.layerId == layerId },
                stickyNotes = doc.stickyNotes.filterNot { it.layerId == layerId },
                images = doc.images.filterNot { it.layerId == layerId }
            )
        }
    }

    // endregion

    // region Audio Sync Recording & Playback

    fun toggleAudioRecording() {
        val doc = _uiState.value.activeDocument ?: return
        if (audioSyncManager.isRecording) {
            val clip = audioSyncManager.stopRecording()
            stopAudioTicker()
            if (clip != null) {
                mutateActiveDocument(recordUndo = true) { d ->
                    d.copy(audioClips = d.audioClips + clip)
                }
                postMessage("已保存语音笔记：${clip.title}")
            }
            _uiState.update { it.copy(audioState = audioSyncManager.snapshotState()) }
        } else {
            val res = audioSyncManager.startRecording(doc.id)
            if (res.isSuccess) {
                startAudioTicker()
                _uiState.update { it.copy(audioState = audioSyncManager.snapshotState()) }
                postMessage("开始同步录音：此刻写下的笔画将自动关联语音时间点")
            } else {
                postMessage("无法启动录音：${res.exceptionOrNull()?.message ?: "请检查麦克风权限"}")
            }
        }
    }

    fun playAudioClip(clip: AudioClip, seekMs: Long? = null) {
        val doc = _uiState.value.activeDocument ?: return
        val res = audioSyncManager.playOrSeek(doc.id, clip, seekMs) {
            viewModelScope.launch(Dispatchers.Main) {
                stopAudioTicker()
                _uiState.update { it.copy(audioState = audioSyncManager.snapshotState()) }
            }
        }
        if (res.isSuccess) {
            startAudioTicker()
            _uiState.update { it.copy(audioState = audioSyncManager.snapshotState()) }
        } else {
            postMessage(res.exceptionOrNull()?.message ?: "播放音频失败")
        }
    }

    fun seekAudioFromStroke(audioClipId: String, offsetMs: Long) {
        val doc = _uiState.value.activeDocument ?: return
        val clip = doc.audioClips.firstOrNull { it.id == audioClipId } ?: return
        playAudioClip(clip, seekMs = offsetMs)
        val sec = offsetMs / 1000L
        postMessage("已跳至录音 ${sec / 60}:${(sec % 60).toString().padStart(2, '0')}")
    }

    fun toggleAudioPauseResume() {
        audioSyncManager.togglePauseResume()
        _uiState.update { it.copy(audioState = audioSyncManager.snapshotState()) }
    }

    fun seekAudioTo(posMs: Long) {
        audioSyncManager.seekTo(posMs)
        _uiState.update { it.copy(audioState = audioSyncManager.snapshotState()) }
    }

    fun stopAudioPlayback() {
        audioSyncManager.stopPlayback()
        stopAudioTicker()
        _uiState.update { it.copy(audioState = audioSyncManager.snapshotState()) }
    }

    fun deleteAudioClip(clipId: String) {
        if (_uiState.value.audioState.activeClipId == clipId) {
            stopAudioPlayback()
        }
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(audioClips = doc.audioClips.filterNot { it.id == clipId })
        }
    }

    private fun startAudioTicker() {
        audioTickerJob?.cancel()
        audioTickerJob = viewModelScope.launch {
            while (isActive) {
                val snap = audioSyncManager.snapshotState()
                _uiState.update { it.copy(audioState = snap) }
                if (!snap.isRecording && !snap.isPlaying) break
                delay(65L)
            }
        }
    }

    private fun stopAudioTicker() {
        audioTickerJob?.cancel()
        audioTickerJob = null
    }

    // endregion

    // region Canvas document mutations

    private fun mutateActiveDocument(
        recordUndo: Boolean = true,
        clearSelection: Boolean = false,
        transform: (NoteDocument) -> NoteDocument
    ) {
        _uiState.update { state ->
            val tab = state.activeTab ?: return@update state
            if (recordUndo) {
                tab.undoRedo.recordBeforeMutation(tab.document)
            }
            val updatedDoc = transform(tab.document).copy(updatedAt = System.currentTimeMillis())
            val nextSel = if (clearSelection) LassoSelection() else LassoEngine.recomputeBounds(updatedDoc, tab.selection)
            val newTabs = state.openTabs.toMutableList().apply {
                this[state.activeTabIndex] = tab.copy(
                    document = updatedDoc,
                    selection = nextSel,
                    revision = tab.revision + 1
                )
            }
            state.copy(openTabs = newTabs)
        }
        scheduleAutoSave()
    }

    fun onViewportChanged(viewport: ViewportState) {
        _uiState.update { state ->
            val tab = state.activeTab ?: return@update state
            val updatedDoc = tab.document.copy(viewport = viewport)
            val newTabs = state.openTabs.toMutableList().apply {
                this[state.activeTabIndex] = tab.copy(document = updatedDoc)
            }
            state.copy(
                openTabs = newTabs,
                zoomPercent = (viewport.scale * 100.0).toInt().coerceIn(10, 800)
            )
        }
    }

    fun issueViewportCommand(cmd: ViewportCommand) {
        _uiState.update { it.copy(viewportCommand = cmd) }
    }

    fun jumpToLinkedFrame(frameId: String) {
        val doc = _uiState.value.activeDocument ?: return
        val frame = doc.frames.firstOrNull { it.id == frameId } ?: return
        issueViewportCommand(ViewportCommand.FitBounds(frame.bounds.expanded(36f)))
        postMessage("已跳转至画板：${frame.name}")
    }

    fun commitStroke(stroke: Stroke) {
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(strokes = doc.strokes + stroke)
        }
    }

    fun commitTape(tape: TapeStroke) {
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(tapes = doc.tapes + tape)
        }
    }

    fun toggleTapeReveal(tapeId: String) {
        mutateActiveDocument(recordUndo = false) { doc ->
            doc.copy(tapes = TapeEngine.toggleTapeReveal(doc.tapes, tapeId))
        }
    }

    fun setAllTapesRevealed(revealed: Boolean) {
        mutateActiveDocument(recordUndo = false) { doc ->
            doc.copy(tapes = TapeEngine.setAllTapesRevealed(doc.tapes, revealed))
        }
        postMessage(if (revealed) "已全部揭开遮挡胶带" else "已全部重新遮盖")
    }

    fun replaceTapesWithoutUndo(tapes: List<TapeStroke>) {
        mutateActiveDocument(recordUndo = false) { doc ->
            doc.copy(tapes = tapes)
        }
    }

    fun recordUndoCheckpoint() {
        val tab = _uiState.value.activeTab ?: return
        tab.undoRedo.recordBeforeMutation(tab.document)
    }

    fun replaceStrokesWithoutUndo(newStrokes: List<Stroke>) {
        mutateActiveDocument(recordUndo = false) { doc ->
            doc.copy(strokes = newStrokes)
        }
    }

    fun undo() {
        _uiState.update { state ->
            val tab = state.activeTab ?: return@update state
            val restored = tab.undoRedo.undo(tab.document) ?: return@update state
            val newTabs = state.openTabs.toMutableList().apply {
                this[state.activeTabIndex] = tab.copy(
                    document = restored,
                    selection = LassoSelection(),
                    revision = tab.revision + 1
                )
            }
            state.copy(
                openTabs = newTabs,
                selectedNodeId = null,
                croppingImageId = null,
                cropWorldRect = null
            )
        }
        scheduleAutoSave()
    }

    fun redo() {
        _uiState.update { state ->
            val tab = state.activeTab ?: return@update state
            val restored = tab.undoRedo.redo(tab.document) ?: return@update state
            val newTabs = state.openTabs.toMutableList().apply {
                this[state.activeTabIndex] = tab.copy(
                    document = restored,
                    selection = LassoSelection(),
                    revision = tab.revision + 1
                )
            }
            state.copy(
                openTabs = newTabs,
                selectedNodeId = null,
                croppingImageId = null,
                cropWorldRect = null
            )
        }
        scheduleAutoSave()
    }

    fun onCurrentPageChanged(pageIndex: Int) {
        _uiState.update { state ->
            val maxIdx = (state.activeDocument?.pageCount ?: 1).coerceAtLeast(1) - 1
            val safe = pageIndex.coerceIn(0, maxIdx)
            if (state.currentPagedPageIndex == safe) state else state.copy(currentPagedPageIndex = safe)
        }
    }

    fun goToPagedPage(pageIndex: Int) {
        val doc = _uiState.value.activeDocument ?: return
        if (doc.mode != NoteMode.PAGED) return
        val safe = pageIndex.coerceIn(0, doc.pageCount.coerceAtLeast(1) - 1)
        _uiState.update { it.copy(currentPagedPageIndex = safe, viewportCommand = ViewportCommand.GoToPage(safe)) }
    }

    fun updatePaperSettings(
        background: PaperBackground? = null,
        gridPattern: GridPattern? = null,
        gridSpacing: Float? = null,
        gridOpacity: Float? = null,
        showPageFooter: Boolean? = null,
        pagePreset: PagePreset? = null
    ) {
        mutateActiveDocument(recordUndo = false) { doc ->
            val clearCustom = pagePreset != null && pagePreset != doc.pagePreset
            doc.copy(
                paperBackground = background ?: doc.paperBackground,
                gridPattern = gridPattern ?: doc.gridPattern,
                gridSpacing = gridSpacing?.coerceIn(18f, 72f) ?: doc.gridSpacing,
                gridOpacity = gridOpacity?.coerceIn(0.35f, 1.45f) ?: doc.gridOpacity,
                showPageFooter = showPageFooter ?: doc.showPageFooter,
                pagePreset = pagePreset ?: doc.pagePreset,
                customPageWidth = if (clearCustom) 0f else doc.customPageWidth,
                customPageHeight = if (clearCustom) 0f else doc.customPageHeight
            )
        }
        if (pagePreset != null && _uiState.value.activeDocument?.mode == NoteMode.PAGED) {
            issueViewportCommand(ViewportCommand.FitPageWidth(_uiState.value.currentPagedPageIndex))
        }
    }

    fun setPagedTemplate(pageIndex: Int, pattern: GridPattern, applyToAll: Boolean) {
        mutateActiveDocument(recordUndo = true) { doc ->
            PagedNotebookPolicy.setTemplate(doc, pageIndex, pattern, applyToAll)
        }
        postMessage(
            if (applyToAll) "已将全部页面设为「${pattern.displayName}」"
            else "已将第 ${pageIndex + 1} 页设为「${pattern.displayName}」"
        )
    }

    fun addPagedPage(jumpToNew: Boolean = true) {
        var newIdx = 0
        mutateActiveDocument(recordUndo = true) { doc ->
            val updated = PagedNotebookPolicy.appendPage(doc)
            newIdx = updated.pageCount - 1
            updated
        }
        if (jumpToNew) {
            _uiState.update { it.copy(currentPagedPageIndex = newIdx, viewportCommand = ViewportCommand.GoToPage(newIdx)) }
        }
        postMessage("已新增第 ${newIdx + 1} 页")
    }

    fun insertPagedPageAfter(afterIndex: Int) {
        val targetIdx = afterIndex + 1
        mutateActiveDocument(recordUndo = true) { doc ->
            PagedNotebookPolicy.insertPageAfter(doc, afterIndex)
        }
        _uiState.update { it.copy(currentPagedPageIndex = targetIdx, viewportCommand = ViewportCommand.GoToPage(targetIdx)) }
        postMessage("已在第 ${afterIndex + 1} 页后插入新页")
    }

    fun duplicatePagedPage(pageIndex: Int) {
        val targetIdx = pageIndex + 1
        mutateActiveDocument(recordUndo = true) { doc ->
            PagedNotebookPolicy.duplicatePage(doc, pageIndex)
        }
        _uiState.update { it.copy(currentPagedPageIndex = targetIdx, viewportCommand = ViewportCommand.GoToPage(targetIdx)) }
        postMessage("已复制第 ${pageIndex + 1} 页")
    }

    fun clearPagedPage(pageIndex: Int) {
        mutateActiveDocument(recordUndo = true, clearSelection = true) { doc ->
            PagedNotebookPolicy.clearPage(doc, pageIndex)
        }
        _uiState.update { it.copy(selectedNodeId = null, croppingImageId = null, cropWorldRect = null) }
        postMessage("已清空第 ${pageIndex + 1} 页内容（可撤销恢复）")
    }

    fun clearCurrentPageOrCanvas() {
        val state = _uiState.value
        val doc = state.activeDocument ?: return
        if (doc.mode == NoteMode.PAGED) {
            clearPagedPage(state.currentPagedPageIndex)
            return
        }
        mutateActiveDocument(recordUndo = true, clearSelection = true) { cur ->
            val keptTextBoxes = cur.textBoxes.filter { it.locked || !cur.isLayerVisible(it.layerId) || cur.isLayerLocked(it.layerId) }
            val keptStickies = cur.stickyNotes.filter { it.locked || !cur.isLayerVisible(it.layerId) || cur.isLayerLocked(it.layerId) }
            val keptImages = cur.images.filter { it.locked || !cur.isLayerVisible(it.layerId) || cur.isLayerLocked(it.layerId) }
            val keptNodeIds = (keptTextBoxes.map { it.id } + keptStickies.map { it.id } + keptImages.map { it.id }).toSet()
            cur.copy(
                strokes = cur.strokes.filter { !cur.isLayerVisible(it.layerId) || cur.isLayerLocked(it.layerId) },
                tapes = cur.tapes.filter { !cur.isLayerVisible(it.layerId) || cur.isLayerLocked(it.layerId) },
                textBoxes = keptTextBoxes,
                stickyNotes = keptStickies,
                images = keptImages,
                connectors = cur.connectors.filter { it.fromNodeId in keptNodeIds && it.toNodeId in keptNodeIds }
            )
        }
        _uiState.update { it.copy(selectedNodeId = null, croppingImageId = null, cropWorldRect = null) }
        postMessage("已清空当前画布（可撤销恢复）")
    }

    fun deletePagedPage(pageIndex: Int) {
        var nextPageIdx = 0
        val prevCount = _uiState.value.activeDocument?.pageCount ?: 1
        mutateActiveDocument(recordUndo = true) { doc ->
            val updated = PagedNotebookPolicy.deletePage(doc, pageIndex)
            nextPageIdx = pageIndex.coerceIn(0, updated.pageCount.coerceAtLeast(1) - 1)
            updated
        }
        _uiState.update { it.copy(currentPagedPageIndex = nextPageIdx, viewportCommand = ViewportCommand.GoToPage(nextPageIdx)) }
        postMessage(if (prevCount <= 1) "已清空当前页" else "已删除第 ${pageIndex + 1} 页")
    }

    fun addTextBox(worldX: Float, worldY: Float, initialText: String = ""): String {
        val activeLayer = _uiState.value.activeDocument?.activeLayerId ?: BASE_LAYER_ID
        val tb = TextBoxItem(
            x = worldX - 150f,
            y = worldY - 60f,
            width = 320f,
            height = 160f,
            text = initialText,
            layerId = activeLayer
        )
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(textBoxes = doc.textBoxes + tb)
        }
        _uiState.update { it.copy(selectedNodeId = tb.id) }
        return tb.id
    }

    fun updateTextBox(id: String, text: String, colorArgb: Int, fontSize: Float, linkedFrameId: String?, locked: Boolean) {
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(
                textBoxes = doc.textBoxes.map {
                    if (it.id == id) it.copy(
                        text = text,
                        colorArgb = colorArgb,
                        fontSize = fontSize.coerceIn(12f, 44f),
                        linkedFrameId = linkedFrameId,
                        locked = locked
                    ) else it
                }
            )
        }
    }

    fun deleteTextBox(id: String) {
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(
                textBoxes = doc.textBoxes.filterNot { it.id == id },
                connectors = doc.connectors.filterNot { it.fromNodeId == id || it.toNodeId == id }
            )
        }
        _uiState.update { it.copy(selectedNodeId = null) }
        postMessage("已删除文本框")
    }

    /**
     * Silently cleans up a freshly created empty TextBox if the user cancels/dismisses before typing anything.
     */
    fun discardEmptyTextBox(id: String) {
        _uiState.update { state ->
            val tab = state.activeTab ?: return@update state
            val target = tab.document.textBoxes.firstOrNull { it.id == id } ?: return@update state
            if (target.text.isNotBlank()) return@update state
            val cleanedDoc = tab.document.copy(
                textBoxes = tab.document.textBoxes.filterNot { it.id == id },
                connectors = tab.document.connectors.filterNot { it.fromNodeId == id || it.toNodeId == id }
            )
            tab.undoRedo.discardLatestIfMatches(cleanedDoc)
            val newTabs = state.openTabs.toMutableList().apply {
                this[state.activeTabIndex] = tab.copy(document = cleanedDoc, revision = tab.revision + 1)
            }
            state.copy(
                openTabs = newTabs,
                selectedNodeId = if (state.selectedNodeId == id) null else state.selectedNodeId
            )
        }
        scheduleAutoSave()
    }

    fun adjustTextBoxFontSize(id: String, deltaSp: Float) {
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(
                textBoxes = doc.textBoxes.map {
                    if (it.id == id) it.copy(fontSize = (it.fontSize + deltaSp).coerceIn(12f, 44f)) else it
                }
            )
        }
    }

    fun toggleCardLock(id: String) {
        var nowLocked = false
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(
                textBoxes = doc.textBoxes.map {
                    if (it.id == id) {
                        nowLocked = !it.locked
                        it.copy(locked = nowLocked)
                    } else it
                },
                stickyNotes = doc.stickyNotes.map {
                    if (it.id == id) {
                        nowLocked = !it.locked
                        it.copy(locked = nowLocked)
                    } else it
                }
            )
        }
        postMessage(if (nowLocked) "已锁定卡片位置" else "已解锁卡片，可拖动移动与缩放")
    }

    fun addStickyNote(worldX: Float, worldY: Float, bgColor: Int = PresetPalette.stickyColors.first()): String {
        val activeLayer = _uiState.value.activeDocument?.activeLayerId ?: BASE_LAYER_ID
        val note = StickyNoteItem(
            x = worldX - 110f,
            y = worldY - 90f,
            width = 230f,
            height = 200f,
            text = "",
            bgColorArgb = bgColor,
            layerId = activeLayer
        )
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(stickyNotes = doc.stickyNotes + note)
        }
        _uiState.update { it.copy(selectedNodeId = note.id) }
        return note.id
    }

    fun updateStickyNote(id: String, text: String, bgColorArgb: Int, linkedFrameId: String?, locked: Boolean) {
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(
                stickyNotes = doc.stickyNotes.map {
                    if (it.id == id) it.copy(
                        text = text,
                        bgColorArgb = bgColorArgb,
                        linkedFrameId = linkedFrameId,
                        locked = locked
                    ) else it
                }
            )
        }
    }

    fun deleteStickyNote(id: String) {
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(
                stickyNotes = doc.stickyNotes.filterNot { it.id == id },
                connectors = doc.connectors.filterNot { it.fromNodeId == id || it.toNodeId == id }
            )
        }
        _uiState.update { it.copy(selectedNodeId = null) }
        postMessage("已删除便利贴")
    }

    /**
     * Silently cleans up a freshly created empty StickyNote if the user cancels/dismisses before typing anything.
     */
    fun discardEmptyStickyNote(id: String) {
        _uiState.update { state ->
            val tab = state.activeTab ?: return@update state
            val target = tab.document.stickyNotes.firstOrNull { it.id == id } ?: return@update state
            if (target.text.isNotBlank()) return@update state
            val cleanedDoc = tab.document.copy(
                stickyNotes = tab.document.stickyNotes.filterNot { it.id == id },
                connectors = tab.document.connectors.filterNot { it.fromNodeId == id || it.toNodeId == id }
            )
            tab.undoRedo.discardLatestIfMatches(cleanedDoc)
            val newTabs = state.openTabs.toMutableList().apply {
                this[state.activeTabIndex] = tab.copy(document = cleanedDoc, revision = tab.revision + 1)
            }
            state.copy(
                openTabs = newTabs,
                selectedNodeId = if (state.selectedNodeId == id) null else state.selectedNodeId
            )
        }
        scheduleAutoSave()
    }

    fun selectNode(nodeId: String?) {
        _uiState.update { state ->
            val clearCrop = state.croppingImageId != null && state.croppingImageId != nodeId
            state.copy(
                selectedNodeId = nodeId,
                croppingImageId = if (clearCrop) null else state.croppingImageId,
                cropWorldRect = if (clearCrop) null else state.cropWorldRect
            )
        }
    }

    fun startImageCrop(imageId: String) {
        val doc = _uiState.value.activeDocument ?: return
        val img = doc.images.firstOrNull { it.id == imageId } ?: return
        if (img.locked) {
            postMessage("请先解锁图片再进行裁剪")
            return
        }
        _uiState.update {
            it.copy(
                selectedNodeId = img.id,
                croppingImageId = img.id,
                cropWorldRect = img.bounds
            )
        }
    }

    fun updateCropRectLive(rect: WorldRect) {
        _uiState.update { it.copy(cropWorldRect = rect) }
    }

    fun confirmImageCrop() {
        val state = _uiState.value
        val imgId = state.croppingImageId ?: return
        val cropRect = state.cropWorldRect ?: return
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(
                images = doc.images.map { img ->
                    if (img.id == imgId) ImageTransformEngine.commitWorldCropToImage(img, cropRect) else img
                }
            )
        }
        _uiState.update {
            it.copy(
                selectedNodeId = imgId,
                croppingImageId = null,
                cropWorldRect = null
            )
        }
        postMessage("已完成矩形裁剪")
    }

    fun cancelImageCrop() {
        _uiState.update { it.copy(croppingImageId = null, cropWorldRect = null) }
    }

    fun resetImageCropToFull(imageId: String) {
        var newBounds: WorldRect? = null
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(
                images = doc.images.map { img ->
                    if (img.id == imageId) {
                        val reset = ImageTransformEngine.resetCropToFullImage(img)
                        newBounds = reset.bounds
                        reset
                    } else img
                }
            )
        }
        _uiState.update { state ->
            if (state.croppingImageId == imageId && newBounds != null) {
                state.copy(cropWorldRect = newBounds)
            } else state
        }
        postMessage("已还原原图完整区域")
    }

    fun rotateImage90(imageId: String) {
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(
                images = doc.images.map { img ->
                    if (img.id == imageId) ImageTransformEngine.rotateImage90(img) else img
                }
            )
        }
    }

    fun toggleImageLock(imageId: String) {
        var nowLocked = false
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(
                images = doc.images.map { img ->
                    if (img.id == imageId) {
                        nowLocked = !img.locked
                        img.copy(
                            locked = nowLocked,
                            layerId = if (nowLocked) BASE_LAYER_ID else img.layerId
                        )
                    } else img
                }
            )
        }
        if (nowLocked) {
            _uiState.update { it.copy(selectedNodeId = null, croppingImageId = null, cropWorldRect = null) }
            postMessage("已置底锁定图片，现在可直接用笔在图上批注")
        } else {
            postMessage("已解锁图片，可拖拽移动与缩放")
        }
    }

    fun handleConnectorNodeTap(nodeId: String) {
        val currentFrom = _uiState.value.pendingConnectorFromId
        if (currentFrom == null) {
            _uiState.update { it.copy(pendingConnectorFromId = nodeId) }
            postMessage("已选起点，再点击目标卡片即可连线")
        } else if (currentFrom == nodeId) {
            _uiState.update { it.copy(pendingConnectorFromId = null) }
        } else {
            val style = _uiState.value.connectorStyle
            val color = _uiState.value.activePenSlot.colorArgb
            mutateActiveDocument(recordUndo = true) { doc ->
                val exists = doc.connectors.any { it.fromNodeId == currentFrom && it.toNodeId == nodeId }
                if (exists) doc
                else doc.copy(
                    connectors = doc.connectors + ConnectorItem(
                        fromNodeId = currentFrom,
                        toNodeId = nodeId,
                        colorArgb = color,
                        style = style
                    )
                )
            }
            _uiState.update { it.copy(pendingConnectorFromId = null) }
            postMessage("已创建跟随连线")
        }
    }

    fun moveNodeLive(nodeId: String, dx: Float, dy: Float) {
        mutateActiveDocument(recordUndo = false) { doc ->
            doc.copy(
                textBoxes = doc.textBoxes.map { if (it.id == nodeId) it.copy(x = it.x + dx, y = it.y + dy) else it },
                stickyNotes = doc.stickyNotes.map { if (it.id == nodeId) it.copy(x = it.x + dx, y = it.y + dy) else it },
                images = doc.images.map { if (it.id == nodeId) it.copy(x = it.x + dx, y = it.y + dy) else it },
                frames = doc.frames.map { if (it.id == nodeId) it.copy(x = it.x + dx, y = it.y + dy) else it }
            )
        }
    }

    fun resizeNodeLive(nodeId: String, x: Float, y: Float, width: Float, height: Float) {
        val safeW = width.coerceIn(56f, 3000f)
        val safeH = height.coerceIn(44f, 3000f)
        mutateActiveDocument(recordUndo = false) { doc ->
            doc.copy(
                textBoxes = doc.textBoxes.map { if (it.id == nodeId) it.copy(x = x, y = y, width = safeW, height = safeH) else it },
                stickyNotes = doc.stickyNotes.map { if (it.id == nodeId) it.copy(x = x, y = y, width = safeW, height = safeH) else it },
                images = doc.images.map { if (it.id == nodeId) it.copy(x = x, y = y, width = safeW, height = safeH) else it }
            )
        }
    }

    fun updateImageProps(
        id: String,
        alpha: Float,
        rotationDeg: Float,
        scaleMultiplier: Float = 1f,
        locked: Boolean? = null,
        cropLeft: Float? = null,
        cropTop: Float? = null,
        cropRight: Float? = null,
        cropBottom: Float? = null
    ) {
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(
                images = doc.images.map { img ->
                    if (img.id == id) {
                        val oldQuad = (((kotlin.math.round(img.rotationDeg / 90f).toInt()) % 4) + 4) % 4
                        val normalizedRot = ((rotationDeg % 360f) + 360f) % 360f
                        val newQuad = (((kotlin.math.round(normalizedRot / 90f).toInt()) % 4) + 4) % 4
                        val swapped = (oldQuad % 2) != (newQuad % 2)
                        val baseW = if (swapped) img.height else img.width
                        val baseH = if (swapped) img.width else img.height
                        val nw = (baseW * scaleMultiplier).coerceIn(80f, 2400f)
                        val nh = (baseH * scaleMultiplier).coerceIn(80f, 2400f)
                        val cx = img.x + img.width * 0.5f
                        val cy = img.y + img.height * 0.5f
                        val cl = (cropLeft ?: img.cropLeft).coerceIn(0f, 0.85f)
                        val ct = (cropTop ?: img.cropTop).coerceIn(0f, 0.85f)
                        val cr = (cropRight ?: img.cropRight).coerceIn(cl + 0.1f, 1f)
                        val cb = (cropBottom ?: img.cropBottom).coerceIn(ct + 0.1f, 1f)
                        img.copy(
                            x = cx - nw * 0.5f,
                            y = cy - nh * 0.5f,
                            alpha = alpha.coerceIn(0.15f, 1f),
                            rotationDeg = normalizedRot,
                            width = nw,
                            height = nh,
                            locked = locked ?: img.locked,
                            cropLeft = cl,
                            cropTop = ct,
                            cropRight = cr,
                            cropBottom = cb,
                            layerId = if (locked == true) BASE_LAYER_ID else img.layerId
                        )
                    } else img
                }
            )
        }
    }

    fun deleteImage(id: String) {
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(
                images = doc.images.filterNot { it.id == id },
                connectors = doc.connectors.filterNot { it.fromNodeId == id || it.toNodeId == id }
            )
        }
        _uiState.update { it.copy(selectedNodeId = null, croppingImageId = null, cropWorldRect = null) }
    }

    fun addFrameAnchor(name: String, x: Float, y: Float, width: Float = 900f, height: Float = 600f) {
        val doc = _uiState.value.activeDocument ?: return
        val frame = FrameAnchor(
            name = name.ifBlank { "画板 ${doc.frames.size + 1}" },
            x = x,
            y = y,
            width = width.coerceAtLeast(240f),
            height = height.coerceAtLeast(180f),
            order = doc.frames.size
        )
        mutateActiveDocument(recordUndo = true) { d -> d.copy(frames = d.frames + frame) }
        postMessage("已新建画板：${frame.name}")
    }

    fun deleteFrameAnchor(frameId: String) {
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(frames = doc.frames.filterNot { it.id == frameId })
        }
    }

    // region Lasso operations

    fun setLassoSelection(selection: LassoSelection) {
        _uiState.update { state ->
            val tab = state.activeTab ?: return@update state
            val newTabs = state.openTabs.toMutableList().apply {
                this[state.activeTabIndex] = tab.copy(selection = selection)
            }
            if (!selection.isEmpty) {
                state.copy(
                    openTabs = newTabs,
                    selectedNodeId = null,
                    croppingImageId = null,
                    cropWorldRect = null
                )
            } else {
                state.copy(openTabs = newTabs)
            }
        }
    }

    fun translateLassoLive(dx: Float, dy: Float) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.selection.isEmpty) return
        mutateActiveDocument(recordUndo = false) { doc ->
            LassoEngine.translateSelection(doc, tab.selection, dx, dy)
        }
    }

    fun transformLasso(scaleFactor: Float, angleRad: Float) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.selection.isEmpty) return
        val pivotX = tab.selection.bounds.centerX
        val pivotY = tab.selection.bounds.centerY
        transformLassoAtPivot(scaleFactor, angleRad, pivotX, pivotY)
    }

    fun transformLassoAtPivot(scaleFactor: Float, angleRad: Float, pivotX: Float, pivotY: Float) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.selection.isEmpty) return
        mutateActiveDocument(recordUndo = true) { doc ->
            LassoEngine.transformSelection(doc, tab.selection, scaleFactor, angleRad, pivotX, pivotY)
        }
    }

    fun recolorLasso(colorArgb: Int) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.selection.isEmpty) return
        mutateActiveDocument(recordUndo = true) { doc ->
            LassoEngine.recolorSelection(doc, tab.selection, colorArgb)
        }
    }

    fun duplicateLasso() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.selection.isEmpty) return
        var newSel = tab.selection
        mutateActiveDocument(recordUndo = true) { doc ->
            val (updated, sel) = LassoEngine.duplicateSelection(doc, tab.selection)
            newSel = sel
            updated
        }
        setLassoSelection(newSel)
        postMessage("已复制选中内容")
    }

    fun deleteLasso() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.selection.isEmpty) return
        mutateActiveDocument(recordUndo = true, clearSelection = true) { doc ->
            LassoEngine.deleteSelection(doc, tab.selection)
        }
    }

    fun packLassoAsFrame(frameName: String) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.selection.isEmpty) return
        mutateActiveDocument(recordUndo = true, clearSelection = true) { doc ->
            LassoEngine.packSelectionAsFrame(doc, tab.selection, frameName)
        }
        postMessage("已打包为画板区域")
    }

    fun saveLassoAsSticker(name: String) {
        val tab = _uiState.value.activeTab ?: return
        val sticker = LassoEngine.extractSelectionAsSticker(tab.document, tab.selection, name)
        if (sticker == null) {
            postMessage("请先套索选中至少一条手写笔画")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val lib = repository.addSticker(sticker)
            _uiState.update { it.copy(library = lib.copy(preferences = it.preferences)) }
            postMessage("已收藏到贴纸库：${sticker.name}")
        }
    }

    fun placeStickerAt(sticker: StickerAsset, worldX: Float, worldY: Float) {
        val ox = worldX - sticker.bounds.width * 0.5f
        val oy = worldY - sticker.bounds.height * 0.5f
        val activeLayer = _uiState.value.activeDocument?.activeLayerId ?: BASE_LAYER_ID
        val placed = sticker.strokes.map { s ->
            val pts = s.points.map { it.copy(x = it.x + ox, y = it.y + oy) }
            s.copy(id = newId(), points = pts, bounds = Stroke.computeBounds(pts, s.baseWidth * 1.5f), layerId = activeLayer)
        }
        mutateActiveDocument(recordUndo = true) { doc ->
            doc.copy(strokes = doc.strokes + placed)
        }
        postMessage("已放置贴纸：${sticker.name}")
    }

    fun deleteSticker(stickerId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val lib = repository.deleteSticker(stickerId)
            _uiState.update { it.copy(library = lib.copy(preferences = it.preferences)) }
        }
    }

    // endregion

    // region Import & Export

    fun importImageToActiveNote(uri: Uri, worldX: Float, worldY: Float) {
        val doc = _uiState.value.activeDocument ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val item = withContext(Dispatchers.IO) {
                runCatching { exportImportManager.importImageFromUri(doc.id, uri, worldX, worldY) }.getOrNull()
            }
            _uiState.update { it.copy(isBusy = false) }
            if (item != null) {
                val placed = item.copy(layerId = BASE_LAYER_ID)
                mutateActiveDocument(recordUndo = true) { d -> d.copy(images = d.images + placed) }
                _uiState.update {
                    it.copy(
                        selectedNodeId = placed.id,
                        croppingImageId = null,
                        cropWorldRect = null
                    )
                }
                postMessage("已插入并选中图片：可直接用笔/手指缩放移动或点「矩形裁剪」")
            } else {
                postMessage("图片读取失败")
            }
        }
    }

    fun importPdfIntoActiveNote(uri: Uri, startX: Float, startY: Float) {
        val doc = _uiState.value.activeDocument ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val items = withContext(Dispatchers.IO) {
                runCatching { exportImportManager.importPdfPagesFromUri(doc.id, uri, startX, startY) }
                    .getOrDefault(emptyList())
            }
            _uiState.update { it.copy(isBusy = false) }
            if (items.isNotEmpty()) {
                val lockedPdfPages = items.map { it.copy(locked = true, layerId = BASE_LAYER_ID) }
                mutateActiveDocument(recordUndo = true) { d -> d.copy(images = d.images + lockedPdfPages) }
                postMessage("已拆页贴入 ${items.size} 页 PDF（已自动置底锁定防误拖）")
            } else {
                postMessage("未能读取 PDF 内容")
            }
        }
    }

    fun createNoteFromPdf(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = withContext(Dispatchers.IO) {
                val (doc, _) = repository.createNote(
                    title = "PDF 批注无界板",
                    mode = NoteMode.INFINITE,
                    folderId = _uiState.value.selectedFolderId
                )
                val pages = runCatching { exportImportManager.importPdfPagesFromUri(doc.id, uri, 80f, 80f) }
                    .getOrDefault(emptyList())
                    .map { it.copy(locked = true, layerId = BASE_LAYER_ID) }
                val frames = pages.mapIndexed { idx, img ->
                    FrameAnchor(
                        name = "PDF 第${idx + 1}页",
                        x = img.x - 24f,
                        y = img.y - 24f,
                        width = img.width + 48f,
                        height = img.height + 48f,
                        order = idx
                    )
                }
                val finalDoc = doc.copy(images = pages, frames = frames)
                val lib = repository.saveDocument(finalDoc)
                runCatching { exportImportManager.renderAndSaveThumbnail(finalDoc) }
                finalDoc to lib
            }
            _uiState.update { it.copy(isBusy = false) }
            openDocumentInTab(result.first, result.second)
            postMessage("已导入 ${result.first.images.size} 页 PDF（底图已自动锁定）")
        }
    }

    fun importBnoteFile(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val doc = withContext(Dispatchers.IO) {
                runCatching { exportImportManager.importBnoteArchive(uri) }.getOrNull()
            }
            val lib = withContext(Dispatchers.IO) { repository.loadOrSeedLibrary() }
            _uiState.update { it.copy(isBusy = false, library = lib.copy(preferences = it.preferences)) }
            if (doc != null) {
                openDocumentInTab(doc, lib)
                postMessage("已导入笔记：${doc.title}")
            } else {
                postMessage("无法解析 .bnote 备份文件")
            }
        }
    }

    fun exportActiveAsPng(forceLightPaper: Boolean, onReady: (File, String) -> Unit) {
        val doc = _uiState.value.activeDocument ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val file = withContext(Dispatchers.IO) {
                runCatching { exportImportManager.exportToPng(doc, forceLightPaper = forceLightPaper) }.getOrNull()
            }
            _uiState.update { it.copy(isBusy = false) }
            if (file != null) onReady(file, "image/png") else postMessage("导出 PNG 失败")
        }
    }

    fun exportActiveAsPdf(forceLightPaper: Boolean, onReady: (File, String) -> Unit) {
        val doc = _uiState.value.activeDocument ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val file = withContext(Dispatchers.IO) {
                runCatching { exportImportManager.exportToPdf(doc, forceLightPaper = forceLightPaper) }.getOrNull()
            }
            _uiState.update { it.copy(isBusy = false) }
            if (file != null) onReady(file, "application/pdf") else postMessage("导出 PDF 失败")
        }
    }

    fun exportActiveAsBnote(onReady: (File, String) -> Unit) {
        val doc = _uiState.value.activeDocument ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val file = withContext(Dispatchers.IO) {
                runCatching { exportImportManager.exportBnoteArchive(doc) }.getOrNull()
            }
            _uiState.update { it.copy(isBusy = false) }
            if (file != null) onReady(file, "application/octet-stream") else postMessage("导出备份包失败")
        }
    }

    // endregion

    // Throttled persistence: fast compact JSON save after 650ms idle, thumbnail regeneration after 10s idle or tab exit!
    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(650L)
            persistActiveDocumentOnly()
        }
        thumbnailThrottleJob?.cancel()
        thumbnailThrottleJob = viewModelScope.launch {
            delay(10_000L)
            regenerateActiveThumbnail()
        }
    }

    fun flushActiveDocumentSave(regenerateThumbnail: Boolean = true) {
        autoSaveJob?.cancel()
        thumbnailThrottleJob?.cancel()
        viewModelScope.launch(Dispatchers.IO) {
            persistActiveDocumentOnly()
            if (regenerateThumbnail) {
                regenerateActiveThumbnail()
            }
        }
    }

    private suspend fun persistActiveDocumentOnly() {
        val doc = _uiState.value.activeDocument ?: return
        withContext(Dispatchers.IO) {
            val lib = repository.saveDocument(doc)
            _uiState.update { it.copy(library = lib.copy(preferences = it.preferences)) }
        }
    }

    private suspend fun regenerateActiveThumbnail() {
        val doc = _uiState.value.activeDocument ?: return
        withContext(Dispatchers.IO) {
            runCatching { exportImportManager.renderAndSaveThumbnail(doc) }
            val lib = repository.bumpThumbnailVersion(doc.id)
            _uiState.update { it.copy(library = lib.copy(preferences = it.preferences)) }
        }
    }
}
