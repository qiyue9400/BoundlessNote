package com.boundlessnote.app.engine

import com.boundlessnote.app.model.AudioClip
import com.boundlessnote.app.model.ConnectorItem
import com.boundlessnote.app.model.FrameAnchor
import com.boundlessnote.app.model.ImageItem
import com.boundlessnote.app.model.LayerItem
import com.boundlessnote.app.model.NoteDocument
import com.boundlessnote.app.model.StickyNoteItem
import com.boundlessnote.app.model.Stroke
import com.boundlessnote.app.model.TapeStroke
import com.boundlessnote.app.model.TextBoxItem

data class CanvasSnapshot(
    val layers: List<LayerItem>,
    val activeLayerId: String,
    val strokes: List<Stroke>,
    val tapes: List<TapeStroke>,
    val audioClips: List<AudioClip>,
    val textBoxes: List<TextBoxItem>,
    val stickyNotes: List<StickyNoteItem>,
    val images: List<ImageItem>,
    val connectors: List<ConnectorItem>,
    val frames: List<FrameAnchor>,
    val pageCount: Int,
    val pageTemplates: Map<Int, com.boundlessnote.app.model.GridPattern> = emptyMap()
) {
    companion object {
        fun from(doc: NoteDocument): CanvasSnapshot = CanvasSnapshot(
            layers = doc.layers,
            activeLayerId = doc.activeLayerId,
            strokes = doc.strokes,
            tapes = doc.tapes,
            audioClips = doc.audioClips,
            textBoxes = doc.textBoxes,
            stickyNotes = doc.stickyNotes,
            images = doc.images,
            connectors = doc.connectors,
            frames = doc.frames,
            pageCount = doc.pageCount,
            pageTemplates = doc.pageTemplates
        )
    }

    fun applyTo(doc: NoteDocument): NoteDocument = doc.copy(
        layers = layers,
        activeLayerId = activeLayerId,
        strokes = strokes,
        tapes = tapes,
        audioClips = audioClips,
        textBoxes = textBoxes,
        stickyNotes = stickyNotes,
        images = images,
        connectors = connectors,
        frames = frames,
        pageCount = pageCount,
        pageTemplates = pageTemplates
    )
}

class UndoRedoManager(private val maxHistory: Int = 100) {
    private val undoStack = ArrayDeque<CanvasSnapshot>()
    private val redoStack = ArrayDeque<CanvasSnapshot>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoDepth: Int get() = undoStack.size
    val redoDepth: Int get() = redoStack.size

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }

    fun recordBeforeMutation(current: NoteDocument) {
        undoStack.addLast(CanvasSnapshot.from(current))
        while (undoStack.size > maxHistory) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun undo(current: NoteDocument): NoteDocument? {
        if (undoStack.isEmpty()) return null
        val prev = undoStack.removeLast()
        redoStack.addLast(CanvasSnapshot.from(current))
        return prev.applyTo(current)
    }

    fun redo(current: NoteDocument): NoteDocument? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        undoStack.addLast(CanvasSnapshot.from(current))
        return next.applyTo(current)
    }

    /**
     * Pops the most recent undo snapshot only when it matches [targetDoc] exactly
     * (used when silently discarding a newly created empty TextBox/StickyNote on Cancel).
     */
    fun discardLatestIfMatches(targetDoc: NoteDocument) {
        val top = undoStack.lastOrNull() ?: return
        if (top == CanvasSnapshot.from(targetDoc)) {
            undoStack.removeLast()
        }
    }
}
